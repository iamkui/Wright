package com.kingzcheung.xime.zhiyi

import com.kingzcheung.xime.model.ModelManager
import com.kingzcheung.xime.service.CandidateAction
import com.kingzcheung.xime.service.InferenceClient
import com.kingzcheung.xime.service.XimeInputMethodService
import com.kingzcheung.xime.settings.DoublePinyinSchemes
import com.kingzcheung.xime.settings.InputLanguage
import com.kingzcheung.xime.settings.InputMode
import com.kingzcheung.xime.settings.SettingsPreferences
import com.kingzcheung.xime.ui.keyboard.isT9Schema
import com.kingzcheung.xime.util.FileLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 知意 Laya 扩展模型运行时协调器（挂在 [XimeInputMethodService] 内）。
 *
 * 在 Rime 返回候选并完成主线程渲染后异步运行（不阻塞逐键输入）：
 * 1. **结合上文挑首选**（~45ms 防抖）：读取光标前上文，对同长度候选打分重排，显著更优时提至首位并标 `✦`；
 * 2. **按拼音生成整句**（~150ms 停顿防抖）：3 个及以上拼音音节时结合上文生成整句，与当前首选比对后置于首选或次选。
 */
internal class ZhiyiContextCoordinator(private val service: XimeInputMethodService) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val client = InferenceClient(service.applicationContext).apply {
        onDisconnected = { loadedModelId = null }
    }

    @Volatile
    private var loadedModelId: String? = null
    private val loadMutex = Mutex()
    private var activeJob: Job? = null

    /** 当有新的一帧组合态上屏到候选栏后调用（主线程调用，立即返回）。 */
    fun onCompositionApplied(
        engineRevision: Long,
        inputText: String,
        preeditText: String,
        candidates: List<String>,
        comments: List<String>,
        isAsciiMode: Boolean,
        hasPrevPage: Boolean,
    ) {
        activeJob?.cancel()
        activeJob = null

        if (isAsciiMode || hasPrevPage || inputText.isEmpty() || candidates.isEmpty()) return
        if (!ZhiyiModelCatalog.isAnyFeatureEnabled(service)) return
        if (service.isSecretEditor() || SettingsPreferences.isIncognito(service)) return

        val ui = service.uiState.value
        val profile = ui.inputProfile
        if (profile.language != InputLanguage.CHINESE || profile.mode != InputMode.KEYBOARD) return
        if (ui.toolPanelVisible && ui.toolPanelInputFocused) return

        val isT9 = isT9Schema(ui.currentSchemaId)
        if (isT9 && service.t9PartialSegments.isNotEmpty()) return

        val installed = ZhiyiModelCatalog.resolveInstalled(service) ?: return
        val (modelId, onnxFile, modelDir) = installed

        val rankEnabled = ZhiyiModelCatalog.isRankEnabled(service)
        val composeEnabled = ZhiyiModelCatalog.isComposeEnabled(service)

        val doublePinyin = DoublePinyinSchemes.find(ui.currentSchemaId)
        val firstComment = comments.firstOrNull().orEmpty()
        val units = ZhiyiPinyinExtractor.extractUnits(preeditText, inputText, firstComment, doublePinyin)
        val syllables = units.map { it.second }

        val shouldRank = rankEnabled && candidates.size >= 2
        val shouldCompose = composeEnabled && units.size in MIN_COMPOSE_SYLLABLES..MAX_COMPOSE_SYLLABLES
        if (!shouldRank && !shouldCompose) return

        // 在主线程轻读一次光标前上文（TrackedInputConnection 优先命中内存缓存，密码框上面已短路）
        val rawBefore = runCatching {
            service.currentInputConnection?.getTextBeforeCursor(MAX_CONTEXT_CHARS, 0)?.toString()
        }.getOrNull().orEmpty()
        val leftContext = sanitizeContext(rawBefore, preeditText)

        // 若没有上文且不满足整句生成条件，跳过无意义推理
        if (leftContext.isEmpty() && !shouldCompose && syllables.size < 2) return

        val snapshotCandidates = candidates.toList()
        val expectedInput = if (isT9) preeditText else inputText

        activeJob = scope.launch {
            if (!ensureModelLoaded(modelId, onnxFile.absolutePath, modelDir.absolutePath)) return@launch

            // 阶段 1：结合上文挑首选（轻防抖 45ms，合并极快连击）
            if (shouldRank) {
                delay(RANK_DEBOUNCE_MS)
                if (!stillMatches(engineRevision, expectedInput)) return@launch
                runRankPass(modelId, leftContext, syllables, snapshotCandidates, engineRevision, expectedInput, isT9)
            }

            // 阶段 2：按拼音结合上文生成整句（停顿防抖 150ms）
            if (shouldCompose) {
                delay(if (shouldRank) (COMPOSE_DEBOUNCE_MS - RANK_DEBOUNCE_MS).coerceAtLeast(60L) else COMPOSE_DEBOUNCE_MS)
                if (!stillMatches(engineRevision, expectedInput)) return@launch
                runComposePass(modelId, leftContext, units, syllables, rankEnabled, engineRevision, expectedInput, isT9)
            }
        }
    }

    fun cancelPending() {
        activeJob?.cancel()
        activeJob = null
    }

    /** 键盘弹出时提前在后台预加载知意模型，避免首词输入等待冷启动加载。 */
    fun preloadIfEnabled() {
        if (!ZhiyiModelCatalog.isAnyFeatureEnabled(service)) return
        if (service.isSecretEditor() || SettingsPreferences.isIncognito(service)) return
        val installed = ZhiyiModelCatalog.resolveInstalled(service) ?: return
        val (modelId, onnxFile, modelDir) = installed
        if (loadedModelId == modelId && client.isBound()) return
        scope.launch {
            ensureModelLoaded(modelId, onnxFile.absolutePath, modelDir.absolutePath)
        }
    }

    /** 键盘隐藏一段时间后由服务释放 `:inference` 中的知意模型，降低常驻内存。 */
    fun releaseWhileHidden() {
        cancelPending()
        val id = loadedModelId ?: return
        loadedModelId = null
        scope.launch {
            if (client.isBound()) {
                client.unloadModel(id)
            }
        }
    }

    fun destroy() {
        cancelPending()
        val id = loadedModelId
        loadedModelId = null
        if (id != null && client.isBound()) {
            runCatching {
                scope.launch {
                    client.unloadModel(id)
                    client.unbind()
                }
            }
        } else {
            runCatching { client.unbind() }
        }
        scope.cancel()
    }

    private suspend fun ensureModelLoaded(modelId: String, onnxPath: String, modelDirPath: String): Boolean =
        loadMutex.withLock {
            if (!client.ensureBound()) return@withLock false
            if (loadedModelId == modelId && client.isModelLoaded(modelId)) return@withLock true
            val ok = client.loadModel(modelId, onnxPath, modelDirPath)
            if (ok) {
                loadedModelId = modelId
                FileLogger.i(TAG, "Loaded Zhiyi model=$modelId")
            }
            ok
        }

    private suspend fun runRankPass(
        modelId: String,
        leftContext: String,
        syllables: List<String>,
        candidates: List<String>,
        engineRevision: Long,
        expectedInput: String,
        isT9: Boolean,
    ) {
        val first = candidates.firstOrNull() ?: return
        val targetLen = cjkLength(first)
        if (targetLen <= 0) return

        // 只在不少于首选字长的完整候选之间挑首选，避免把单字/半截词错提到整词前面；
        // 同时保留如 xianshi -> 西安市 (3字) 与 显示 (2字) 这类同音不同切分的完整词。
        val pool = ArrayList<String>(MAX_RANK_CANDIDATES)
        val seen = HashSet<String>()
        for (c in candidates) {
            if (pool.size >= MAX_RANK_CANDIDATES) break
            if (cjkLength(c) >= targetLen && seen.add(c)) {
                pool.add(c)
            }
        }
        if (pool.size < 2) return

        // 若候选词字长与音节切分数不一致（例如 xianshi -> 显示(2字) 与 西安市(3字) 混排），
        // 不再传入固定 2 槽位的 syllables，避免模型槽位长度偏置把 3 字词压低。
        val rankSyllables = if (pool.any { cjkLength(it) != syllables.size }) emptyList() else syllables
        val scored = client.zhiyiChoose(modelId, leftContext, rankSyllables, pool)
        if (scored.size < 2) return

        val (bestCand, bestScore) = scored.first()
        val firstScore = scored.firstOrNull { it.first == first }?.second ?: return

        withContext(Dispatchers.Main) {
            val now = service.candidateState.value
            if (!isSameSession(now, engineRevision, expectedInput)) return@withContext
            if (bestCand == first) {
                // 模型同样认可当前首选，只在上下文明确且显著领先第二名时给出星标
                val secondScore = scored.getOrNull(1)?.second ?: Float.NEGATIVE_INFINITY
                if (leftContext.isNotEmpty() && bestScore - secondScore >= CONFIRM_STAR_MARGIN) {
                    service.candidateState.value = now.copy(zhiyiRecommendedText = first)
                }
                return@withContext
            }
            if (bestScore - firstScore < RANK_PROMOTE_MARGIN) return@withContext

            val winnerIdx = now.candidates.indexOf(bestCand)
            if (winnerIdx <= 0) return@withContext

            val reorderedCands = promoteIndex(now.candidates, winnerIdx)
            val reorderedComments = if (now.candidateComments.size == now.candidates.size) {
                promoteIndex(now.candidateComments, winnerIdx)
            } else {
                now.candidateComments
            }
            val baseActions = if (now.candidateActions.size == now.candidates.size) {
                now.candidateActions
            } else {
                List(now.candidates.size) { i -> CandidateAction.engine(i) }
            }
            val reorderedActions = promoteIndex(baseActions, winnerIdx).toMutableList()
            if (isT9) {
                // T9 路径不能依赖 engineIndex，改为直接提交所选完整候选文本
                reorderedActions[0] = CandidateAction.plugin(bestCand)
            }

            service.candidateState.value = now.copy(
                candidates = reorderedCands,
                candidateComments = reorderedComments,
                candidateActions = reorderedActions,
                zhiyiRecommendedText = bestCand,
            )
        }
    }

    private suspend fun runComposePass(
        modelId: String,
        leftContext: String,
        units: List<Pair<String, String>>,
        syllables: List<String>,
        rankEnabled: Boolean,
        engineRevision: Long,
        expectedInput: String,
        isT9: Boolean,
    ) {
        val composed = client.zhiyiCompose(modelId, leftContext, units, topK = 3)
        val bestSentence = composed.firstOrNull()?.first?.takeIf {
            it.isNotEmpty() && cjkLength(it) == units.size
        } ?: return

        // 在主线程先读取当前首选，决定是直接确认、提升还是与首选做一次轻量对比
        val currentFirst = withContext(Dispatchers.Main) {
            val now = service.candidateState.value
            if (!isSameSession(now, engineRevision, expectedInput)) null
            else now.candidates.firstOrNull()
        } ?: return

        if (bestSentence == currentFirst) {
            withContext(Dispatchers.Main) {
                val now = service.candidateState.value
                if (isSameSession(now, engineRevision, expectedInput) && now.candidates.firstOrNull() == bestSentence) {
                    service.candidateState.value = now.copy(zhiyiRecommendedText = bestSentence)
                }
            }
            return
        }

        // 若当前首选字长不足（Rime 没拼出完整整句），整句直接放到首位；
        // 否则用同模型 choose 对比「当前首选 vs 生成整句」，胜出放首位，否则放次选供点选。
        val preferFirst = if (cjkLength(currentFirst) != units.size) {
            true
        } else if (rankEnabled) {
            val cmp = client.zhiyiChoose(modelId, leftContext, syllables, listOf(currentFirst, bestSentence))
            val curScore = cmp.firstOrNull { it.first == currentFirst }?.second
            val genScore = cmp.firstOrNull { it.first == bestSentence }?.second
            curScore != null && genScore != null && (genScore - curScore) >= COMPOSE_PROMOTE_MARGIN
        } else {
            true
        }

        withContext(Dispatchers.Main) {
            val now = service.candidateState.value
            if (!isSameSession(now, engineRevision, expectedInput)) return@withContext

            val existingIdx = now.candidates.indexOf(bestSentence)
            val baseActions = if (now.candidateActions.size == now.candidates.size) {
                now.candidateActions
            } else {
                List(now.candidates.size) { i -> CandidateAction.engine(i) }
            }

            if (existingIdx >= 0) {
                if (preferFirst && existingIdx > 0) {
                    val newCands = promoteIndex(now.candidates, existingIdx)
                    val newComments = if (now.candidateComments.size == now.candidates.size) {
                        promoteIndex(now.candidateComments, existingIdx)
                    } else now.candidateComments
                    val newActions = promoteIndex(baseActions, existingIdx).toMutableList()
                    if (isT9) newActions[0] = CandidateAction.plugin(bestSentence)
                    service.candidateState.value = now.copy(
                        candidates = newCands,
                        candidateComments = newComments,
                        candidateActions = newActions,
                        zhiyiRecommendedText = bestSentence,
                    )
                } else if (existingIdx == 0) {
                    service.candidateState.value = now.copy(zhiyiRecommendedText = bestSentence)
                }
                return@withContext
            }

            // 引擎候选里没有这一句：作为新整句候选注入首位（或次选位）
            val insertPos = if (preferFirst) 0 else minOf(1, now.candidates.size)
            val newCands = now.candidates.toMutableList().apply { add(insertPos, bestSentence) }
            val newComments = if (now.candidateComments.size == now.candidates.size) {
                now.candidateComments.toMutableList().apply { add(insertPos, "") }
            } else now.candidateComments
            val newActions = baseActions.toMutableList().apply {
                add(insertPos, CandidateAction.plugin(bestSentence))
            }

            service.candidateState.value = now.copy(
                candidates = newCands,
                candidateComments = newComments,
                candidateActions = newActions,
                zhiyiRecommendedText = if (insertPos == 0) bestSentence else now.zhiyiRecommendedText,
            )
        }
    }

    private suspend fun stillMatches(engineRevision: Long, expectedInput: String): Boolean =
        withContext(Dispatchers.Main) { isSameSession(service.candidateState.value, engineRevision, expectedInput) }

    private fun isSameSession(
        now: com.kingzcheung.xime.service.CandidateState,
        engineRevision: Long,
        expectedInput: String,
    ): Boolean = now.isComposing &&
        !now.isShowingRecentClipboard &&
        !now.showsCalculator &&
        now.engineRevision == engineRevision &&
        now.inputText == expectedInput &&
        now.candidates.isNotEmpty()

    private fun sanitizeContext(rawBefore: String, preeditText: String): String {
        if (rawBefore.isEmpty()) return ""
        // 避免「编码显示在输入框」时把当前未上屏的 preedit 混进上文
        val trimmed = if (preeditText.isNotEmpty() && rawBefore.endsWith(preeditText)) {
            rawBefore.dropLast(preeditText.length)
        } else {
            rawBefore
        }
        return trimmed.trimEnd('\r', '\n')
    }

    companion object {
        private const val TAG = "ZhiyiContextCoordinator"
        private const val MAX_CONTEXT_CHARS = 160
        private const val MAX_RANK_CANDIDATES = 8
        private const val MIN_COMPOSE_SYLLABLES = 3
        private const val MAX_COMPOSE_SYLLABLES = 20
        private const val RANK_DEBOUNCE_MS = 45L
        private const val COMPOSE_DEBOUNCE_MS = 150L
        private const val RANK_PROMOTE_MARGIN = 0.35f
        private const val CONFIRM_STAR_MARGIN = 0.80f
        private const val COMPOSE_PROMOTE_MARGIN = 0.25f

        private fun cjkLength(text: String): Int {
            if (text.isEmpty()) return 0
            var count = 0
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                val isHan = (cp in 0x4E00..0x9FFF) || (cp in 0x3400..0x4DBF) || (cp in 0x20000..0x2FA1F)
                if (!isHan) return 0
                count++
                i += Character.charCount(cp)
            }
            return count
        }

        private fun <T> promoteIndex(list: List<T>, index: Int): List<T> {
            if (index <= 0 || index >= list.size) return list
            val out = ArrayList<T>(list.size)
            out.add(list[index])
            for (i in list.indices) {
                if (i != index) out.add(list[i])
            }
            return out
        }
    }
}
