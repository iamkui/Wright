package com.kingzcheung.xime.zhiyi

import org.json.JSONObject
import java.io.File

/**
 * HuggingFace `tokenizer.json`（SentencePiece Unigram + Metaspace + ByteFallback）轻量快速实现。
 *
 * 与知意 `tokenizer.json`（prepend_scheme="always"）和 `tokenizer.candidates.json`（prepend_scheme="never"）
 * 的编码逻辑保持一致，无需额外原生 Rust 依赖。
 */
internal class UnigramTokenizer private constructor(
    private val pieces: Array<String>,
    private val scores: FloatArray,
    private val pieceToId: HashMap<String, Int>,
    private val byteTokenIds: IntArray,
    private val specialTokens: Map<String, Int>,
    private val maxPieceLen: Int,
    private val unkId: Int,
    private val byteFallback: Boolean,
    private val prependAlways: Boolean,
) {
    val vocabSize: Int get() = pieces.size

    /** 单 token 解码文本（去掉 Metaspace ▁ 与空白，供 Composer 校验字符集）。 */
    fun decodePieceStripped(id: Int): String {
        if (id !in pieces.indices) return ""
        val p = pieces[id]
        if (p.isEmpty()) return ""
        // 跳过特殊标记与单字节回退 token（<eos>, <pad>, <0xE4> 等）
        if (p.length >= 3 && p[0] == '<' && p[p.lastIndex] == '>') return ""
        if (p == "[@BOS@]") return ""
        return p.replace(METASPACE, "").replace(" ", "")
    }

    /** 对应 `tok.encode(text, add_special_tokens=False).ids`。 */
    fun encode(text: String): IntArray {
        if (text.isEmpty()) return IntArray(0)
        // Normalizer: Replace(" " -> "▁")
        val normalized = text.replace(' ', METASPACE_CHAR)
        val out = IntList(normalized.length + 4)

        // 先按 Metaspace 切块（split=true：每个 ▁ 作为新块开头）
        val chunks = splitMetaspace(normalized, prependAlways)
        for (chunk in chunks) {
            if (chunk.isEmpty()) continue
            encodeChunk(chunk, out)
        }
        return out.toIntArray()
    }

    private fun splitMetaspace(normalized: String, prepend: Boolean): List<String> {
        val src = if (prepend && normalized[0] != METASPACE_CHAR) "$METASPACE_CHAR$normalized" else normalized
        val result = ArrayList<String>(4)
        var start = 0
        for (i in 1 until src.length) {
            if (src[i] == METASPACE_CHAR) {
                result.add(src.substring(start, i))
                start = i
            }
        }
        if (start < src.length) {
            result.add(src.substring(start))
        }
        return result
    }

    private fun encodeChunk(chunk: String, out: IntList) {
        // 整块正好是 added/special token
        specialTokens[chunk]?.let { id ->
            out.add(id)
            return
        }
        val n = chunk.length
        // Viterbi DP：dp[i] = 覆盖 chunk[0 until i] 的最大对数分
        val dp = FloatArray(n + 1) { NEG_INF }
        val prevPos = IntArray(n + 1) { -1 }
        val prevId = IntArray(n + 1) { -1 }
        dp[0] = 0f

        for (i in 0 until n) {
            val base = dp[i]
            if (base <= NEG_INF_CHECK) continue

            val maxEnd = minOf(n, i + maxPieceLen)
            var matchedAny = false
            for (end in (i + 1)..maxEnd) {
                // 不在代理对中间切断
                if (end < n && Character.isHighSurrogate(chunk[end - 1]) && Character.isLowSurrogate(chunk[end])) {
                    continue
                }
                val id = pieceToId[chunk.substring(i, end)] ?: continue
                matchedAny = true
                val candidateScore = base + scores[id]
                if (candidateScore > dp[end]) {
                    dp[end] = candidateScore
                    prevPos[end] = i
                    prevId[end] = id
                }
            }

            if (!matchedAny) {
                // 推进一个完整 Unicode 码点，用 unk / byte_fallback 兜底
                val cpLen = Character.charCount(Character.codePointAt(chunk, i))
                val end = minOf(n, i + cpLen)
                val fallbackScore = base + UNK_PENALTY
                if (fallbackScore > dp[end]) {
                    dp[end] = fallbackScore
                    prevPos[end] = i
                    prevId[end] = FALLBACK_MARKER
                }
            }
        }

        // 回溯路径
        val revPos = IntList(n)
        val revId = IntList(n)
        var cur = n
        while (cur > 0) {
            val p = prevPos[cur]
            if (p < 0) break
            revPos.add(p)
            revId.add(prevId[cur])
            cur = p
        }

        // 逆序输出并展开 byte_fallback
        for (k in revId.size - 1 downTo 0) {
            val id = revId[k]
            if (id == FALLBACK_MARKER) {
                val start = revPos[k]
                val end = if (k > 0) revPos[k - 1] else n
                if (byteFallback) {
                    val bytes = chunk.substring(start, end).toByteArray(Charsets.UTF_8)
                    for (b in bytes) {
                        val bt = byteTokenIds[b.toInt() and 0xFF]
                        out.add(if (bt >= 0) bt else unkId)
                    }
                } else {
                    out.add(unkId)
                }
            } else {
                out.add(id)
            }
        }
    }

    private class IntList(initialCap: Int) {
        private var data = IntArray(initialCap.coerceAtLeast(8))
        var size: Int = 0
            private set

        fun add(v: Int) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }

        operator fun get(index: Int): Int = data[index]

        fun toIntArray(): IntArray = data.copyOf(size)
    }

    companion object {
        private const val METASPACE_CHAR = '\u2581'
        private const val METASPACE = "\u2581"
        private const val NEG_INF = -1e30f
        private const val NEG_INF_CHECK = -1e29f
        private const val UNK_PENALTY = -30f
        private const val FALLBACK_MARKER = -2

        fun load(file: File): UnigramTokenizer {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val model = root.getJSONObject("model")
            val unkId = model.optInt("unk_id", 3)
            val byteFallback = model.optBoolean("byte_fallback", true)
            val vocabArr = model.getJSONArray("vocab")
            val count = vocabArr.length()

            val pieces = Array(count) { "" }
            val scores = FloatArray(count)
            val specialIds = HashSet<Int>()
            val specialTokens = HashMap<String, Int>()
            val addedArr = root.optJSONArray("added_tokens")
            if (addedArr != null) {
                for (i in 0 until addedArr.length()) {
                    val item = addedArr.getJSONObject(i)
                    val id = item.getInt("id")
                    val content = item.getString("content")
                    specialIds.add(id)
                    specialTokens[content] = id
                }
            }

            val pieceToId = HashMap<String, Int>(count * 4 / 3 + 16)
            val byteTokenIds = IntArray(256) { -1 }
            var maxLen = 1

            for (i in 0 until count) {
                val pair = vocabArr.getJSONArray(i)
                val piece = pair.getString(0)
                val score = pair.getDouble(1).toFloat()
                pieces[i] = piece
                scores[i] = score

                // 识别 <0xXX> 字节回退 token
                if (piece.length == 6 && piece.startsWith("<0x") && piece[5] == '>') {
                    val byteVal = piece.substring(3, 5).toIntOrNull(16)
                    if (byteVal != null && byteVal in 0..255) {
                        byteTokenIds[byteVal] = i
                    }
                    continue
                }
                // 特殊 token 不参与普通文本 Viterbi 匹配
                if (i in specialIds) continue
                if (piece.isNotEmpty()) {
                    pieceToId.putIfAbsent(piece, i)
                    if (piece.length > maxLen) maxLen = piece.length
                }
            }

            val preTok = root.optJSONObject("pre_tokenizer")
            val prependAlways = preTok?.optString("prepend_scheme", "always") != "never"

            return UnigramTokenizer(
                pieces = pieces,
                scores = scores,
                pieceToId = pieceToId,
                byteTokenIds = byteTokenIds,
                specialTokens = specialTokens,
                maxPieceLen = maxLen,
                unkId = unkId,
                byteFallback = byteFallback,
                prependAlways = prependAlways,
            )
        }
    }
}
