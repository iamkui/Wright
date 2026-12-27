package com.kingzcheung.xime.zhiyi

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtLoggingLevel
import ai.onnxruntime.OrtSession
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * 知意输入法 Laya 模型推理引擎（支持 `zhiyi-mini-e15m` 15M 4-bit 与 `zhiyi-feather-e25m` 25M）。
 *
 * 在独立 `:inference` 进程中运行，提供两项核心能力：
 * 1. [choose]：结合光标前上文对候选词打分重排（挑首选）；
 * 2. [compose]：结合上文按拼音音节束搜索生成整句，并用同模型 LM 打分重排。
 */
internal class ZhiyiLayaEngine private constructor(
    val modelId: String,
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val tok: UnigramTokenizer,
    private val ctok: UnigramTokenizer,
    private val ctxLimit: Int,
    private val contextPrefix: String,
    private val contextPrefixIds: IntArray,
    private val maxSlots: Int,
    private val toneStride: Int,
    private val units: Array<String>,
    private val unitToId: HashMap<String, Int>,
    private val charsCount: Int,
    private val oldChars: Int,
    private val pyOldBySyllable: HashMap<String, IntArray>,
    private val tokenTexts: Array<String>,
    private val tokenCharLen: IntArray,
    private val tokenCharFlat: IntArray,
    private val maxTokenChars: Int,
    private val outputNames: Set<String>,
) {
    private val lock = Any()
    private val unitMaskCache = ConcurrentHashMap<Int, BooleanArray>()

    // 缓存最近一次 context_mode 的编码 KV（连续击键时光标前上文不变，直接复用避免重复跑 8 层编码器）
    private var cachedHeadIds: IntArray? = null
    private var cachedPresent0: FloatArray? = null
    private var cachedPresent0Shape: LongArray? = null
    private var cachedPresent1: FloatArray? = null
    private var cachedPresent1Shape: LongArray? = null
    private var cachedPresent2: FloatArray? = null
    private var cachedPresent2Shape: LongArray? = null
    private var cachedPresent3: FloatArray? = null
    private var cachedPresent3Shape: LongArray? = null
    private var cachedCrossK: FloatArray? = null
    private var cachedCrossKShape: LongArray? = null
    private var cachedCrossV: FloatArray? = null
    private var cachedCrossVShape: LongArray? = null
    private var cachedCrossMask: BooleanArray? = null
    private var cachedCrossMaskShape: LongArray? = null

    @Volatile
    private var closed = false

    private data class ContextCache(
        val headLen: Int,
        val tail0: Long,
        val tail1: Long,
        val p0: FloatArray, val p0Shape: LongArray,
        val p1: FloatArray, val p1Shape: LongArray,
        val p2: FloatArray, val p2Shape: LongArray,
        val p3: FloatArray, val p3Shape: LongArray,
        val ck: FloatArray, val ckShape: LongArray,
        val cv: FloatArray, val cvShape: LongArray,
        val cm: BooleanArray, val cmShape: LongArray,
    )

    private fun tailPair(head: IntArray): Pair<Long, Long> {
        val t0 = if (head.size >= 3) head[head.size - 3].toLong() else -1L
        val t1 = if (head.size >= 2) head[head.size - 2].toLong() else -1L
        return t0 to t1
    }

    private fun runContextMode(head: IntArray): ContextCache {
        val prev = cachedHeadIds
        if (prev != null && prev.contentEquals(head) && cachedPresent0 != null) {
            val (t0, t1) = tailPair(head)
            return ContextCache(
                headLen = head.size, tail0 = t0, tail1 = t1,
                p0 = cachedPresent0!!, p0Shape = cachedPresent0Shape!!,
                p1 = cachedPresent1!!, p1Shape = cachedPresent1Shape!!,
                p2 = cachedPresent2!!, p2Shape = cachedPresent2Shape!!,
                p3 = cachedPresent3!!, p3Shape = cachedPresent3Shape!!,
                ck = cachedCrossK!!, ckShape = cachedCrossKShape!!,
                cv = cachedCrossV!!, cvShape = cachedCrossVShape!!,
                cm = cachedCrossMask!!, cmShape = cachedCrossMaskShape!!,
            )
        }

        val (t0, t1) = tailPair(head)
        val inputIds = LongArray(head.size) { head[it].toLong() }
        val unitIds = LongArray(head.size)
        val emptyEnc = FloatArray(0)
        val emptyEncShape = longArrayOf(8L, 1L, 4L, 0L, 64L)
        val emptyChoiceShape = longArrayOf(1L, 1L, 4L, 0L, 64L)

        val tensors = ArrayList<OnnxTensor>(10)
        try {
            fun add(t: OnnxTensor): OnnxTensor { tensors.add(t); return t }
            val feeds = HashMap<String, OnnxTensor>(10)
            feeds["is_step"] = add(OnnxTensor.createTensor(env, false))
            feeds["input_ids"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(inputIds), longArrayOf(1L, head.size.toLong())))
            feeds["unit_ids"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(unitIds), longArrayOf(1L, head.size.toLong())))
            feeds["past_enc_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(emptyEnc), emptyEncShape))
            feeds["past_enc_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(emptyEnc), emptyEncShape))
            feeds["past_choice_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(emptyEnc), emptyChoiceShape))
            feeds["past_choice_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(emptyEnc), emptyChoiceShape))
            feeds["past_mask"] = add(createBoolTensor(BooleanArray(0), longArrayOf(1L, 0L)))
            feeds["marker_pos"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(0L)), longArrayOf(1L, 1L)))
            feeds["ctx_tail"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(t0, t1)), longArrayOf(1L, 2L)))

            val requested = setOf("present_0", "present_1", "present_2", "present_3", "cross_k_out", "cross_v_out", "cross_mask_out")
            session.run(feeds, requested).use { res ->
                val (p0, p0s) = readFloatTensor(res.get("present_0").get() as OnnxTensor)
                val (p1, p1s) = readFloatTensor(res.get("present_1").get() as OnnxTensor)
                val (p2, p2s) = readFloatTensor(res.get("present_2").get() as OnnxTensor)
                val (p3, p3s) = readFloatTensor(res.get("present_3").get() as OnnxTensor)
                val (ck, cks) = readFloatTensor(res.get("cross_k_out").get() as OnnxTensor)
                val (cv, cvs) = readFloatTensor(res.get("cross_v_out").get() as OnnxTensor)
                val (cm, cms) = readBoolTensor(res.get("cross_mask_out").get() as OnnxTensor)

                cachedHeadIds = head.copyOf()
                cachedPresent0 = p0; cachedPresent0Shape = p0s
                cachedPresent1 = p1; cachedPresent1Shape = p1s
                cachedPresent2 = p2; cachedPresent2Shape = p2s
                cachedPresent3 = p3; cachedPresent3Shape = p3s
                cachedCrossK = ck; cachedCrossKShape = cks
                cachedCrossV = cv; cachedCrossVShape = cvs
                cachedCrossMask = cm; cachedCrossMaskShape = cms

                return ContextCache(head.size, t0, t1, p0, p0s, p1, p1s, p2, p2s, p3, p3s, ck, cks, cv, cvs, cm, cms)
            }
        } finally {
            tensors.forEach { runCatching { it.close() } }
        }
    }

    /**
     * 结合上文对候选词打分重排（对应知意 `choose`）。
     *
     * @param context 光标前上文
     * @param syllables 拼音音节列表（支持完整音节 `"san"` 或首字母 `"s"`，可空）
     * @param candidates 待打分的候选词列表
     * @return 按分数降序排列的 `(候选词, score)`
     */
    fun choose(context: String, syllables: List<String>, candidates: List<String>): List<Pair<String, Float>> {
        if (closed || candidates.isEmpty()) return emptyList()
        synchronized(lock) {
            if (closed) return emptyList()
            val ctxIds = tok.encode(context)
            val tailStart = (ctxIds.size - ctxLimit).coerceAtLeast(0)
            val head = IntArray(ctxIds.size - tailStart + 2)
            head[0] = BOS
            for (i in tailStart until ctxIds.size) head[1 + i - tailStart] = ctxIds[i]
            head[head.lastIndex] = EOS

            val cache = runContextMode(head)

            val idsList = ArrayList<Long>(64)
            val unitsList = ArrayList<Long>(64)
            for (raw in syllables.take(maxSlots)) {
                val clean = raw.lowercase()
                val uid = unitToId["f:$clean"] ?: unitToId["p:$clean"] ?: continue
                idsList.add(MASK.toLong())
                unitsList.add(uid.toLong())
            }
            idsList.add(EOS.toLong())
            unitsList.add(0L)

            val markers = ArrayList<Long>(candidates.size)
            val validCands = ArrayList<String>(candidates.size)
            for (cand in candidates) {
                val cids = ctok.encode(cand)
                if (cids.isEmpty()) continue
                markers.add(idsList.size.toLong())
                validCands.add(cand)
                val limit = minOf(cids.size, MAX_CAND_TOKENS)
                for (i in 0 until limit) {
                    idsList.add(cids[i].toLong())
                    unitsList.add(0L)
                }
            }
            if (validCands.isEmpty()) return emptyList()
            idsList.add(EOS.toLong())
            unitsList.add(0L)

            val seqLen = idsList.size.toLong()
            val idsArr = LongArray(idsList.size) { idsList[it] }
            val unitsArr = LongArray(unitsList.size) { unitsList[it] }
            val markersArr = LongArray(markers.size) { markers[it] }
            val pastMask = BooleanArray(cache.headLen) { true }

            val tensors = ArrayList<OnnxTensor>(10)
            try {
                fun add(t: OnnxTensor): OnnxTensor { tensors.add(t); return t }
                val feeds = HashMap<String, OnnxTensor>(10)
                feeds["is_step"] = add(OnnxTensor.createTensor(env, false))
                feeds["input_ids"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(idsArr), longArrayOf(1L, seqLen)))
                feeds["unit_ids"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(unitsArr), longArrayOf(1L, seqLen)))
                feeds["past_enc_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(cache.p0), cache.p0Shape))
                feeds["past_enc_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(cache.p1), cache.p1Shape))
                feeds["past_choice_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(cache.p2), cache.p2Shape))
                feeds["past_choice_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(cache.p3), cache.p3Shape))
                feeds["past_mask"] = add(createBoolTensor(pastMask, longArrayOf(1L, cache.headLen.toLong())))
                feeds["marker_pos"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(markersArr), longArrayOf(1L, markersArr.size.toLong())))
                feeds["ctx_tail"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(cache.tail0, cache.tail1)), longArrayOf(1L, 2L)))

                session.run(feeds, setOf("logits")).use { res ->
                    val (logits, _) = readFloatTensor(res.get("logits").get() as OnnxTensor)
                    val out = ArrayList<Pair<String, Float>>(validCands.size)
                    for (i in validCands.indices) {
                        val s = logits.getOrElse(i) { Float.NEGATIVE_INFINITY }
                        if (s.isFinite()) out.add(validCands[i] to s)
                    }
                    out.sortByDescending { it.second }
                    return out
                }
            } finally {
                tensors.forEach { runCatching { it.close() } }
            }
        }
    }

    /**
     * 结合上文按拼音音节生成整句，并用同模型解码器 LM 打分重排（对应知意 `compose_lm`）。
     *
     * @param context 光标前上文
     * @param rawUnits 音节序列，每项为 `(kind, text)`，如 `("f", "qu")` 或 `("p", "w")`
     */
    fun compose(
        context: String,
        rawUnits: List<Pair<String, String>>,
        topK: Int = 3,
        beam: Int = 6,
        lmWeight: Float = 0.5f,
    ): List<Pair<String, Float>> {
        if (closed || rawUnits.isEmpty()) return emptyList()
        synchronized(lock) {
            if (closed) return emptyList()
            val generated = composeBeam(context, rawUnits, k = maxOf(topK, 4), beam = beam)
            if (generated.size < 2 || lmWeight <= 0f) return generated.take(topK)
            val lmScores = lmScore(context, generated.map { it.first })
            if (lmScores.size != generated.size) return generated.take(topK)
            return generated.mapIndexed { idx, (sentence, compScore) ->
                sentence to (compScore + lmWeight * lmScores[idx])
            }.sortedByDescending { it.second }.take(topK)
        }
    }

    private fun unitMaskZhHans(unitId: Int): BooleanArray {
        unitMaskCache[unitId]?.let { return it }
        val mask = BooleanArray(charsCount)
        if (unitId > 0 && unitId < units.size) {
            val spec = units[unitId]
            val colon = spec.indexOf(':')
            if (colon > 0) {
                val kind = spec.substring(0, colon)
                val syl = spec.substring(colon + 1)
                if (kind == "f") {
                    pyOldBySyllable[syl]?.forEach { ci ->
                        if (ci < oldChars) mask[ci] = true
                    }
                } else if (kind == "p") {
                    for ((candSyl, chars) in pyOldBySyllable) {
                        if (candSyl.startsWith(syl)) {
                            for (ci in chars) {
                                if (ci < oldChars) mask[ci] = true
                            }
                        }
                    }
                }
            }
        }
        unitMaskCache[unitId] = mask
        return mask
    }

    private data class CompBeam(
        val score: Float,
        val tokens: IntArray,
        val offset: Int,
        val parentRow: Int,
    )

    private fun composeBeam(
        context: String,
        rawUnits: List<Pair<String, String>>,
        k: Int,
        beam: Int,
    ): List<Pair<String, Float>> {
        // 1. 构造编码输入：<bos> 已输入的上文: context <eos> <mask> x syllables <eos>
        val fullCtx = tok.encode(contextPrefix + context)
        val ctxIds = if (fullCtx.size > COMP_CTX) {
            val keep = (COMP_CTX - contextPrefixIds.size).coerceAtLeast(0)
            IntArray(contextPrefixIds.size + keep).apply {
                System.arraycopy(contextPrefixIds, 0, this, 0, contextPrefixIds.size)
                System.arraycopy(fullCtx, fullCtx.size - keep, this, contextPrefixIds.size, keep)
            }
        } else {
            fullCtx
        }

        val cappedUnits = rawUnits.take(maxSlots)
        val idsList = ArrayList<Long>(ctxIds.size + cappedUnits.size + 4)
        val uidsList = ArrayList<Long>(ctxIds.size + cappedUnits.size + 4)
        idsList.add(BOS.toLong()); uidsList.add(0L)
        for (id in ctxIds) { idsList.add(id.toLong()); uidsList.add(0L) }
        idsList.add(EOS.toLong()); uidsList.add(0L)

        val slots = IntArray(cappedUnits.size)
        val plainUnits = IntArray(cappedUnits.size)
        for (j in cappedUnits.indices) {
            val (kind, syl) = cappedUnits[j]
            val clean = syl.lowercase()
            val u = unitToId["$kind:$clean"]
                ?: if (kind == "f") unitToId["p:$clean"] else unitToId["f:$clean"]
            if (u == null || u <= 0) return emptyList()
            slots[j] = idsList.size
            plainUnits[j] = u
            idsList.add(MASK.toLong())
            uidsList.add(u.toLong())
        }
        idsList.add(EOS.toLong()); uidsList.add(0L)

        val nSlots = slots.size
        val lastIdx = idsList.size - 1
        val encIdsArr = LongArray(idsList.size) { idsList[it] }
        val encUidsArr = LongArray(uidsList.size) { uidsList[it] }

        // 2. 跑一次 composition 编码器
        val ck: FloatArray
        val ckShape: LongArray
        val cv: FloatArray
        val cvShape: LongArray
        val cm: BooleanArray
        val cmShape: LongArray
        val slotStates: FloatArray
        val slotHidden: Int

        val encTensors = ArrayList<OnnxTensor>(4)
        try {
            fun add(t: OnnxTensor): OnnxTensor { encTensors.add(t); return t }
            val feeds = HashMap<String, OnnxTensor>(4)
            feeds["is_step"] = add(OnnxTensor.createTensor(env, false))
            feeds["is_compose"] = add(OnnxTensor.createTensor(env, true))
            feeds["input_ids"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(encIdsArr), longArrayOf(1L, encIdsArr.size.toLong())))
            feeds["unit_ids"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(encUidsArr), longArrayOf(1L, encUidsArr.size.toLong())))

            val req = setOf("cross_k_out", "cross_v_out", "cross_mask_out", "slot_states")
            session.run(feeds, req).use { res ->
                val ckPair = readFloatTensor(res.get("cross_k_out").get() as OnnxTensor)
                val cvPair = readFloatTensor(res.get("cross_v_out").get() as OnnxTensor)
                val cmPair = readBoolTensor(res.get("cross_mask_out").get() as OnnxTensor)
                val slPair = readFloatTensor(res.get("slot_states").get() as OnnxTensor)
                ck = ckPair.first; ckShape = ckPair.second
                cv = cvPair.first; cvShape = cvPair.second
                cm = cmPair.first; cmShape = cmPair.second
                slotStates = slPair.first
                slotHidden = slPair.second.last().toInt()
            }
        } finally {
            encTensors.forEach { runCatching { it.close() } }
        }

        // 3. 每个音节槽位的允许字符表 A[slot][charId]
        val allowedPerSlot = Array(nSlots) { s -> unitMaskZhHans(plainUnits[s]) }

        // 4. 自回归束搜索（最多 COMP_T 步）
        val decLayers = ckShape[0].toInt()
        val decHeads = ckShape[2].toInt()
        val decHeadDim = ckShape[4].toInt()
        val crossSeqLen = ckShape[3].toInt()

        var beams = listOf(CompBeam(0f, IntArray(0), 0, 0))
        val done = HashMap<String, Float>()
        var cacheK: FloatArray? = null
        var cacheV: FloatArray? = null
        var cacheMask: BooleanArray? = null
        var cacheBatch = 0
        var cacheSeqLen = 0

        for (step in 0 until COMP_T) {
            if (beams.isEmpty()) break
            val bCount = beams.size

            val pastSeqLen: Int
            val pastK: FloatArray
            val pastV: FloatArray
            val pastMask: BooleanArray
            if (step == 0) {
                pastSeqLen = 1
                pastK = FloatArray(decLayers * bCount * decHeads * 1 * decHeadDim)
                pastV = FloatArray(decLayers * bCount * decHeads * 1 * decHeadDim)
                pastMask = BooleanArray(bCount) { false }
            } else {
                pastSeqLen = cacheSeqLen
                val sel = IntArray(bCount) { beams[it].parentRow }
                pastK = gatherKvBatch(cacheK!!, decLayers, cacheBatch, decHeads * pastSeqLen * decHeadDim, sel)
                pastV = gatherKvBatch(cacheV!!, decLayers, cacheBatch, decHeads * pastSeqLen * decHeadDim, sel)
                pastMask = gatherMaskBatch(cacheMask!!, pastSeqLen, sel)
            }

            // 构造 slot_x: (bCount, slotHidden)
            val slotX = FloatArray(bCount * slotHidden)
            val prevTokens = LongArray(bCount)
            val posArr = LongArray(bCount) { step.toLong() }
            for (j in 0 until bCount) {
                val b = beams[j]
                val ptr = if (b.offset < nSlots) slots[b.offset] else lastIdx
                System.arraycopy(slotStates, ptr * slotHidden, slotX, j * slotHidden, slotHidden)
                prevTokens[j] = if (b.tokens.isNotEmpty()) b.tokens[b.tokens.lastIndex].toLong() else 0L
            }

            val repCk = repeatCrossKv(ck, decLayers, decHeads * crossSeqLen * decHeadDim, bCount)
            val repCv = repeatCrossKv(cv, decLayers, decHeads * crossSeqLen * decHeadDim, bCount)
            val repCm = repeatCrossMask(cm, crossSeqLen, bCount)

            val stepTensors = ArrayList<OnnxTensor>(10)
            val logits: FloatArray
            val vocabN: Int
            val nextK: FloatArray
            val nextV: FloatArray
            val nextSeqLen: Int
            try {
                fun add(t: OnnxTensor): OnnxTensor { stepTensors.add(t); return t }
                val feeds = HashMap<String, OnnxTensor>(10)
                feeds["is_step"] = add(OnnxTensor.createTensor(env, true))
                feeds["dec_comp"] = add(OnnxTensor.createTensor(env, true))
                feeds["slot_x"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(slotX), longArrayOf(bCount.toLong(), slotHidden.toLong())))
                feeds["prev"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(prevTokens), longArrayOf(bCount.toLong())))
                feeds["pos"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(posArr), longArrayOf(bCount.toLong())))
                val pShape = longArrayOf(decLayers.toLong(), bCount.toLong(), decHeads.toLong(), pastSeqLen.toLong(), decHeadDim.toLong())
                feeds["dec_past_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(pastK), pShape))
                feeds["dec_past_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(pastV), pShape))
                feeds["dec_past_mask"] = add(createBoolTensor(pastMask, longArrayOf(bCount.toLong(), pastSeqLen.toLong())))
                val cShape = longArrayOf(decLayers.toLong(), bCount.toLong(), decHeads.toLong(), crossSeqLen.toLong(), decHeadDim.toLong())
                feeds["cross_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(repCk), cShape))
                feeds["cross_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(repCv), cShape))
                feeds["cross_mask"] = add(createBoolTensor(repCm, longArrayOf(bCount.toLong(), crossSeqLen.toLong())))

                session.run(feeds, setOf("logits", "present_0", "present_1")).use { res ->
                    val lgPair = readFloatTensor(res.get("logits").get() as OnnxTensor)
                    val kPair = readFloatTensor(res.get("present_0").get() as OnnxTensor)
                    val vPair = readFloatTensor(res.get("present_1").get() as OnnxTensor)
                    logits = lgPair.first
                    vocabN = lgPair.second.last().toInt()
                    nextK = kPair.first
                    nextV = vPair.first
                    nextSeqLen = kPair.second[3].toInt()
                }
            } finally {
                stepTensors.forEach { runCatching { it.close() } }
            }

            cacheK = nextK
            cacheV = nextV
            cacheBatch = bCount
            cacheSeqLen = nextSeqLen
            cacheMask = appendTrueColumn(pastMask, bCount, pastSeqLen)

            val nextBeams = ArrayList<CompBeam>(bCount * beam)
            for (j in 0 until bCount) {
                val b = beams[j]
                val rowOff = j * vocabN
                // 计算 log_softmax
                var maxLg = Float.NEGATIVE_INFINITY
                for (t in 0 until vocabN) {
                    val v = logits[rowOff + t]
                    if (v > maxLg) maxLg = v
                }
                var sumExp = 0.0
                for (t in 0 until vocabN) {
                    sumExp += exp((logits[rowOff + t] - maxLg).toDouble())
                }
                val logZ = maxLg + ln(sumExp).toFloat()

                val left = nSlots - b.offset
                if (left == 0) {
                    // 所有音节已写完，仅允许 <eos>
                    val eosLp = logits[rowOff + EOS] - logZ
                    if (eosLp > -1e8f) {
                        val sentence = buildString {
                            for (t in b.tokens) append(tokenTexts[t])
                        }
                        if (sentence.isNotEmpty()) {
                            val total = b.score + eosLp
                            val prevDone = done[sentence]
                            done[sentence] = if (prevDone == null) total else logAddExp(prevDone, total)
                        }
                    }
                    continue
                }

                if (step >= COMP_T - 1) continue

                // 选出满足当前剩余音节约束的 Top-beam 个 token
                val topIds = IntArray(beam) { -1 }
                val topScores = FloatArray(beam) { Float.NEGATIVE_INFINITY }
                var minIdx = 0
                var minVal = Float.NEGATIVE_INFINITY

                for (t in 0 until vocabN) {
                    val tl = tokenCharLen[t]
                    if (tl <= 0 || tl > left) continue
                    val rawLg = logits[rowOff + t]
                    if (rawLg <= -5e3f) continue
                    val lp = rawLg - logZ
                    if (lp <= minVal) continue

                    // 逐字核对是否符合接下来 tl 个音节的允许字集
                    var ok = true
                    val flatBase = t * maxTokenChars
                    for (cIdx in 0 until tl) {
                        val chId = tokenCharFlat[flatBase + cIdx]
                        if (!allowedPerSlot[b.offset + cIdx][chId]) {
                            ok = false
                            break
                        }
                    }
                    if (!ok) continue

                    topIds[minIdx] = t
                    topScores[minIdx] = lp
                    // 更新当前 top-beam 里的最小值下标
                    minIdx = 0
                    minVal = topScores[0]
                    for (m in 1 until beam) {
                        if (topScores[m] < minVal) {
                            minVal = topScores[m]
                            minIdx = m
                        }
                    }
                }

                for (m in 0 until beam) {
                    val tid = topIds[m]
                    if (tid < 0 || topScores[m] < -1e8f) continue
                    val nextToks = IntArray(b.tokens.size + 1)
                    System.arraycopy(b.tokens, 0, nextToks, 0, b.tokens.size)
                    nextToks[b.tokens.size] = tid
                    nextBeams.add(CompBeam(b.score + topScores[m], nextToks, b.offset + tokenCharLen[tid], j))
                }
            }

            nextBeams.sortByDescending { it.score }
            beams = if (nextBeams.size > beam) nextBeams.subList(0, beam) else nextBeams
            if (done.size >= k) {
                val kthBest = done.values.sortedDescending()[k - 1]
                if (beams.isEmpty() || beams[0].score < kthBest) break
            }
        }

        return done.entries.sortedByDescending { it.value }.take(k).map { it.key to it.value }
    }

    /** 用解码器做语言模型打分（对应知意 `lm_score`）。 */
    private fun lmScore(context: String, sentences: List<String>): FloatArray {
        val ctxIds = tok.encode(context)
        val tailStart = (ctxIds.size - ctxLimit).coerceAtLeast(0)
        val head = IntArray(ctxIds.size - tailStart + 2)
        head[0] = BOS
        for (i in tailStart until ctxIds.size) head[1 + i - tailStart] = ctxIds[i]
        head[head.lastIndex] = EOS

        val cache = runContextMode(head)
        val seqs = sentences.map { ctok.encode(it) }
        val n = seqs.size
        val maxT = seqs.maxOfOrNull { it.size } ?: 0
        val totals = FloatArray(n)
        if (n == 0 || maxT == 0) return totals

        val decLayers = cache.ckShape[0].toInt()
        val decHeads = cache.ckShape[2].toInt()
        val crossSeqLen = cache.ckShape[3].toInt()
        val decHeadDim = cache.ckShape[4].toInt()

        var pastSeqLen = 1
        var pastK = FloatArray(decLayers * n * decHeads * 1 * decHeadDim)
        var pastV = FloatArray(decLayers * n * decHeads * 1 * decHeadDim)
        var pastMask = BooleanArray(n) { false }
        var prev = LongArray(n) { 0L }

        val repCk = repeatCrossKv(cache.ck, decLayers, decHeads * crossSeqLen * decHeadDim, n)
        val repCv = repeatCrossKv(cache.cv, decLayers, decHeads * crossSeqLen * decHeadDim, n)
        val repCm = repeatCrossMask(cache.cm, crossSeqLen, n)
        val cShape = longArrayOf(decLayers.toLong(), n.toLong(), decHeads.toLong(), crossSeqLen.toLong(), decHeadDim.toLong())

        for (step in 0 until maxT) {
            val posArr = LongArray(n) { step.toLong() }
            val stepTensors = ArrayList<OnnxTensor>(9)
            val logits: FloatArray
            val vocabN: Int
            val nextK: FloatArray
            val nextV: FloatArray
            val nextSeqLen: Int
            try {
                fun add(t: OnnxTensor): OnnxTensor { stepTensors.add(t); return t }
                val feeds = HashMap<String, OnnxTensor>(9)
                feeds["is_step"] = add(OnnxTensor.createTensor(env, true))
                feeds["prev"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(prev), longArrayOf(n.toLong())))
                feeds["pos"] = add(OnnxTensor.createTensor(env, LongBuffer.wrap(posArr), longArrayOf(n.toLong())))
                val pShape = longArrayOf(decLayers.toLong(), n.toLong(), decHeads.toLong(), pastSeqLen.toLong(), decHeadDim.toLong())
                feeds["dec_past_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(pastK), pShape))
                feeds["dec_past_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(pastV), pShape))
                feeds["dec_past_mask"] = add(createBoolTensor(pastMask, longArrayOf(n.toLong(), pastSeqLen.toLong())))
                feeds["cross_k"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(repCk), cShape))
                feeds["cross_v"] = add(OnnxTensor.createTensor(env, FloatBuffer.wrap(repCv), cShape))
                feeds["cross_mask"] = add(createBoolTensor(repCm, longArrayOf(n.toLong(), crossSeqLen.toLong())))

                session.run(feeds, setOf("logits", "present_0", "present_1")).use { res ->
                    val lgPair = readFloatTensor(res.get("logits").get() as OnnxTensor)
                    val kPair = readFloatTensor(res.get("present_0").get() as OnnxTensor)
                    val vPair = readFloatTensor(res.get("present_1").get() as OnnxTensor)
                    logits = lgPair.first
                    vocabN = lgPair.second.last().toInt()
                    nextK = kPair.first
                    nextV = vPair.first
                    nextSeqLen = kPair.second[3].toInt()
                }
            } finally {
                stepTensors.forEach { runCatching { it.close() } }
            }

            pastK = nextK
            pastV = nextV
            pastMask = appendTrueColumn(pastMask, n, pastSeqLen)
            pastSeqLen = nextSeqLen

            val nextPrev = LongArray(n)
            for (j in 0 until n) {
                val seq = seqs[j]
                if (step >= seq.size) {
                    nextPrev[j] = 0L
                    continue
                }
                val targetId = seq[step]
                nextPrev[j] = targetId.toLong()
                val rowOff = j * vocabN
                var maxLg = Float.NEGATIVE_INFINITY
                for (t in 0 until vocabN) {
                    var v = logits[rowOff + t]
                    if (v < -5e3f) v += 1e4f
                    if (v > maxLg) maxLg = v
                }
                var sumExp = 0.0
                for (t in 0 until vocabN) {
                    var v = logits[rowOff + t]
                    if (v < -5e3f) v += 1e4f
                    sumExp += exp((v - maxLg).toDouble())
                }
                var targetLg = logits[rowOff + targetId]
                if (targetLg < -5e3f) targetLg += 1e4f
                totals[j] += targetLg - (maxLg + ln(sumExp).toFloat())
            }
            prev = nextPrev
        }
        return totals
    }

    private fun createBoolTensor(data: BooleanArray, shape: LongArray): OnnxTensor {
        val bytes = ByteArray(data.size) { if (data[it]) 1.toByte() else 0.toByte() }
        return OnnxTensor.createTensor(env, ByteBuffer.wrap(bytes), shape, OnnxJavaType.BOOL)
    }

    private fun readFloatTensor(tensor: OnnxTensor): Pair<FloatArray, LongArray> {
        val shape = tensor.info.shape
        val buf = tensor.floatBuffer
        val out = FloatArray(buf.remaining())
        buf.get(out)
        return out to shape
    }

    private fun readBoolTensor(tensor: OnnxTensor): Pair<BooleanArray, LongArray> {
        val shape = tensor.info.shape
        val buf = tensor.byteBuffer
        val out = BooleanArray(buf.remaining()) { buf.get().toInt() != 0 }
        return out to shape
    }

    fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            cachedHeadIds = null
            cachedPresent0 = null; cachedPresent1 = null
            cachedPresent2 = null; cachedPresent3 = null
            cachedCrossK = null; cachedCrossV = null; cachedCrossMask = null
            unitMaskCache.clear()
            runCatching { session.close() }
        }
    }

    companion object {
        private const val TAG = "ZhiyiLayaEngine"
        private const val EOS = 1
        private const val BOS = 2
        private const val MASK = 4
        private const val MAX_CAND_TOKENS = 16
        private const val COMP_CTX = 160
        private const val COMP_T = 21

        private fun logAddExp(a: Float, b: Float): Float {
            val m = max(a, b)
            return m + ln(exp((a - m).toDouble()) + exp((b - m).toDouble())).toFloat()
        }

        private fun gatherKvBatch(src: FloatArray, layers: Int, oldBatch: Int, stride: Int, sel: IntArray): FloatArray {
            val newBatch = sel.size
            val out = FloatArray(layers * newBatch * stride)
            for (l in 0 until layers) {
                val srcLayerBase = l * oldBatch * stride
                val dstLayerBase = l * newBatch * stride
                for (b in 0 until newBatch) {
                    System.arraycopy(src, srcLayerBase + sel[b] * stride, out, dstLayerBase + b * stride, stride)
                }
            }
            return out
        }

        private fun gatherMaskBatch(src: BooleanArray, seqLen: Int, sel: IntArray): BooleanArray {
            val newBatch = sel.size
            val out = BooleanArray(newBatch * seqLen)
            for (b in 0 until newBatch) {
                System.arraycopy(src, sel[b] * seqLen, out, b * seqLen, seqLen)
            }
            return out
        }

        private fun appendTrueColumn(src: BooleanArray, batch: Int, seqLen: Int): BooleanArray {
            val newLen = seqLen + 1
            val out = BooleanArray(batch * newLen)
            for (b in 0 until batch) {
                System.arraycopy(src, b * seqLen, out, b * newLen, seqLen)
                out[b * newLen + seqLen] = true
            }
            return out
        }

        private fun repeatCrossKv(src: FloatArray, layers: Int, stride: Int, batch: Int): FloatArray {
            if (batch == 1) return src
            val out = FloatArray(layers * batch * stride)
            for (l in 0 until layers) {
                val srcOff = l * stride
                val dstLayerBase = l * batch * stride
                for (b in 0 until batch) {
                    System.arraycopy(src, srcOff, out, dstLayerBase + b * stride, stride)
                }
            }
            return out
        }

        private fun repeatCrossMask(src: BooleanArray, seqLen: Int, batch: Int): BooleanArray {
            if (batch == 1) return src
            val out = BooleanArray(batch * seqLen)
            for (b in 0 until batch) {
                System.arraycopy(src, 0, out, b * seqLen, seqLen)
            }
            return out
        }

        fun load(modelId: String, onnxPath: String, modelDirPath: String): ZhiyiLayaEngine? {
            return try {
                val onnxFile = File(onnxPath)
                val dir = File(modelDirPath)
                val tokFile = File(dir, ZhiyiModelCatalog.FILE_TOKENIZER)
                val ctokFile = File(dir, ZhiyiModelCatalog.FILE_CANDIDATE_TOKENIZER)
                val vocabFile = File(dir, ZhiyiModelCatalog.FILE_UNIFIED_VOCAB)
                if (!onnxFile.isFile || !tokFile.isFile || !ctokFile.isFile || !vocabFile.isFile) {
                    Log.e(TAG, "Missing Zhiyi model files in $modelDirPath")
                    return null
                }

                val tok = UnigramTokenizer.load(tokFile)
                val ctok = UnigramTokenizer.load(ctokFile)
                val uv = JSONObject(vocabFile.readText(Charsets.UTF_8))

                val contextPrefix = uv.getString("context_prefix")
                val contextPrefixIds = tok.encode(contextPrefix)
                val maxSlots = uv.optInt("max_slots", 24)
                val ml = uv.getJSONObject("ml")
                val toneStride = ml.optInt("tone_stride", 3833)
                val oldChars = ml.optInt("old_chars", 6163)

                val unitsArr = uv.getJSONArray("units")
                val units = Array(unitsArr.length()) { unitsArr.getString(it) }
                val unitToId = HashMap<String, Int>(units.size * 4 / 3 + 16)
                for (i in units.indices) unitToId[units[i]] = i

                val charsArr = uv.getJSONArray("chars")
                val charsCount = charsArr.length()
                val charToId = HashMap<Char, Int>(charsCount * 4 / 3 + 16)
                for (i in 0 until charsCount) {
                    val s = charsArr.getString(i)
                    if (s.length == 1) charToId[s[0]] = i
                }

                // 简体拼音读音倒排索引：syllable -> int[] charIds
                val readingsObj = uv.getJSONObject("readings")
                val bySylBuilder = HashMap<String, ArrayList<Int>>(512)
                val keys = readingsObj.keys()
                while (keys.hasNext()) {
                    val chStr = keys.next()
                    if (chStr.length != 1) continue
                    val ci = charToId[chStr[0]] ?: continue
                    val rs = readingsObj.getJSONArray(chStr)
                    for (r in 0 until rs.length()) {
                        val syl = rs.getString(r)
                        bySylBuilder.getOrPut(syl) { ArrayList() }.add(ci)
                    }
                }
                val pyOldBySyllable = HashMap<String, IntArray>(bySylBuilder.size * 4 / 3 + 16)
                for ((syl, list) in bySylBuilder) {
                    pyOldBySyllable[syl] = IntArray(list.size) { list[it] }
                }

                // 预计算每个 candidate token 的简体字序列，用于整句束搜索剪枝
                val vocabN = ctok.vocabSize
                val tokenTexts = Array(vocabN) { ctok.decodePieceStripped(it) }
                val tokenCharLen = IntArray(vocabN)
                var maxTokenChars = 1
                for (i in 0 until vocabN) {
                    val t = tokenTexts[i]
                    if (t.isNotEmpty() && i != EOS && t.all { it in charToId }) {
                        if (t.length > maxTokenChars) maxTokenChars = t.length
                    }
                }
                val tokenCharFlat = IntArray(vocabN * maxTokenChars) { -1 }
                for (i in 0 until vocabN) {
                    val t = tokenTexts[i]
                    if (t.isNotEmpty() && i != EOS && t.all { it in charToId }) {
                        tokenCharLen[i] = t.length
                        val base = i * maxTokenChars
                        for (c in t.indices) {
                            tokenCharFlat[base + c] = charToId.getValue(t[c])
                        }
                    }
                }

                val env = OrtEnvironment.getEnvironment()
                val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                val session = OrtSession.SessionOptions().use { opts ->
                    opts.setIntraOpNumThreads(threads)
                    opts.setInterOpNumThreads(1)
                    opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                    opts.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
                    runCatching { opts.addConfigEntry("session.intra_op.allow_spinning", "0") }
                    env.createSession(onnxFile.absolutePath, opts)
                }

                val ctxLimit = ZhiyiModelCatalog.contextTokenLimit(modelId)
                Log.i(TAG, "Loaded Zhiyi Laya model=$modelId ctx=$ctxLimit threads=$threads outputs=${session.outputNames}")
                ZhiyiLayaEngine(
                    modelId = modelId,
                    env = env,
                    session = session,
                    tok = tok,
                    ctok = ctok,
                    ctxLimit = ctxLimit,
                    contextPrefix = contextPrefix,
                    contextPrefixIds = contextPrefixIds,
                    maxSlots = maxSlots,
                    toneStride = toneStride,
                    units = units,
                    unitToId = unitToId,
                    charsCount = charsCount,
                    oldChars = oldChars,
                    pyOldBySyllable = pyOldBySyllable,
                    tokenTexts = tokenTexts,
                    tokenCharLen = tokenCharLen,
                    tokenCharFlat = tokenCharFlat,
                    maxTokenChars = maxTokenChars,
                    outputNames = session.outputNames,
                )
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to load Zhiyi Laya model=$modelId", e)
                null
            }
        }
    }
}
