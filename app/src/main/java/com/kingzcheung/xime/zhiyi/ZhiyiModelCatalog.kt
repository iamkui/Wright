package com.kingzcheung.xime.zhiyi

import android.content.Context
import com.kingzcheung.xime.model.ModelCategory
import com.kingzcheung.xime.model.ModelFile
import com.kingzcheung.xime.model.ModelInfo
import com.kingzcheung.xime.model.ModelManager
import com.kingzcheung.xime.model.ModelVersion
import com.kingzcheung.xime.settings.SettingsPreferences
import java.io.File

/**
 * 知意输入法（Zhiyi IME）Laya 上文推荐与拼音整句扩展模型目录及配置。
 *
 * 模型来源：https://huggingface.co/zhiyi-ime（Apache-2.0 协议）
 * 推理方式：在独立 `:inference` 进程通过 ONNX Runtime CPU 运行，未下载时不占包体与内存。
 */
object ZhiyiModelCatalog {
    const val MODEL_MINI = "zhiyi-mini-e15m"
    const val MODEL_FEATHER = "zhiyi-feather-e25m"

    val ALL_MODEL_IDS = listOf(MODEL_MINI, MODEL_FEATHER)

    private const val MINI_BASE = "https://huggingface.co/zhiyi-ime/zhiyi-zhen-mini-E15M/resolve/main/onnx/w4/"
    private const val FEATHER_BASE = "https://huggingface.co/zhiyi-ime/zhiyi-zhen-feather-E25M/resolve/main/onnx/"

    const val FILE_MINI_ONNX = "laya.mini.w4.onnx"
    const val FILE_FEATHER_ONNX = "laya.feather.onnx"
    const val FILE_TOKENIZER = "tokenizer.json"
    const val FILE_CANDIDATE_TOKENIZER = "tokenizer.candidates.json"
    const val FILE_UNIFIED_VOCAB = "unified_vocab.json"

    private const val KEY_RANK_ENABLED = "zhiyi_laya_rank_enabled"
    private const val KEY_COMPOSE_ENABLED = "zhiyi_laya_compose_enabled"
    private const val KEY_SELECTED_MODEL = "zhiyi_laya_selected_model"

    private fun sharedFiles(baseUrl: String): List<ModelFile> = listOf(
        ModelFile(
            name = FILE_TOKENIZER,
            downloadUrl = baseUrl + FILE_TOKENIZER,
            sha256 = "c15b29233af2d53707b61d999037bef16433b48a652651521f038220eb4cf814",
            sizeBytes = 1038118L,
        ),
        ModelFile(
            name = FILE_CANDIDATE_TOKENIZER,
            downloadUrl = baseUrl + FILE_CANDIDATE_TOKENIZER,
            sha256 = "97c631b7faf0b3f4c8da62de17aa339fe7d26440182e490130a8e2108ee232fc",
            sizeBytes = 1038117L,
        ),
        ModelFile(
            name = FILE_UNIFIED_VOCAB,
            downloadUrl = baseUrl + FILE_UNIFIED_VOCAB,
            sha256 = "196812c096c7d2a54e5d1be020ca0850601ad21dca849f92dc53a766643cfb53",
            sizeBytes = 767371L,
        ),
    )

    val models: List<ModelInfo> = listOf(
        ModelInfo(
            id = MODEL_MINI,
            name = "知意上文模型 · 轻量版 (E15M)",
            description = "专为手机优化的 4-bit 轻量模型（约 17 MB，支持 32 token 上文）：结合光标前上文挑首选、按拼音生成整句，纯离线运行。Apache-2.0。",
            category = ModelCategory.OTHER,
            versions = listOf(
                ModelVersion(
                    version = "1225-w4",
                    size = "17.3 MB",
                    changelog = "知意 zhen-mini-E15M 手机 4-bit 版，支持结合上文挑首选与拼音整句生成。",
                    files = listOf(
                        ModelFile(
                            name = FILE_MINI_ONNX,
                            downloadUrl = MINI_BASE + FILE_MINI_ONNX,
                            sha256 = "e5f4c5181e2850d2a28b007e9ab008c33875a1152023e4865f69b3730847f694",
                            sizeBytes = 15341377L,
                        ),
                    ) + sharedFiles(MINI_BASE),
                )
            ),
        ),
        ModelInfo(
            id = MODEL_FEATHER,
            name = "知意上文模型 · 标准版 (E25M)",
            description = "高准确度完整版（约 38 MB，支持 128 token 长上文）：8 层编码器 + 4 层解码器，结合长上文挑首选与整句生成更准，纯离线运行。Apache-2.0。",
            category = ModelCategory.OTHER,
            versions = listOf(
                ModelVersion(
                    version = "1225",
                    size = "38.5 MB",
                    changelog = "知意 zhen-feather-E25M 完整版，支持 128 token 长上文挑首选与拼音整句生成。",
                    files = listOf(
                        ModelFile(
                            name = FILE_FEATHER_ONNX,
                            downloadUrl = FEATHER_BASE + FILE_FEATHER_ONNX,
                            sha256 = "7537f02420c77e34d5232c3e1f8a1004062a1ba81d4f7419b30eda44bbc66524",
                            sizeBytes = 37495418L,
                        ),
                    ) + sharedFiles(FEATHER_BASE),
                )
            ),
        ),
    )

    fun onnxFileName(modelId: String): String = when (modelId) {
        MODEL_FEATHER -> FILE_FEATHER_ONNX
        else -> FILE_MINI_ONNX
    }

    fun contextTokenLimit(modelId: String): Int = when (modelId) {
        MODEL_FEATHER -> 128
        else -> 32
    }

    fun isZhiyiModelId(modelId: String): Boolean = modelId in ALL_MODEL_IDS

    fun isRankEnabled(context: Context): Boolean =
        SettingsPreferences.getPrefsPublic(context).getBoolean(KEY_RANK_ENABLED, true)

    fun setRankEnabled(context: Context, enabled: Boolean) {
        SettingsPreferences.getPrefsPublic(context).edit().putBoolean(KEY_RANK_ENABLED, enabled).apply()
    }

    fun isComposeEnabled(context: Context): Boolean =
        SettingsPreferences.getPrefsPublic(context).getBoolean(KEY_COMPOSE_ENABLED, true)

    fun setComposeEnabled(context: Context, enabled: Boolean) {
        SettingsPreferences.getPrefsPublic(context).edit().putBoolean(KEY_COMPOSE_ENABLED, enabled).apply()
    }

    fun isAnyFeatureEnabled(context: Context): Boolean =
        isRankEnabled(context) || isComposeEnabled(context)

    fun selectedModelId(context: Context): String {
        val saved = SettingsPreferences.getPrefsPublic(context).getString(KEY_SELECTED_MODEL, null)
        return if (saved in ALL_MODEL_IDS) saved!! else MODEL_MINI
    }

    fun setSelectedModelId(context: Context, modelId: String) {
        if (modelId !in ALL_MODEL_IDS) return
        SettingsPreferences.getPrefsPublic(context).edit().putString(KEY_SELECTED_MODEL, modelId).apply()
    }

    /**
     * 解析当前可运行的知意扩展模型：(modelId, onnxFile, modelDir)。
     * 优先使用用户选中的已下载模型；若未下载则自动回退到另一档已下载模型；都未下载返回 null。
     */
    fun resolveInstalled(context: Context): Triple<String, File, File>? {
        val preferred = selectedModelId(context)
        val order = listOf(preferred) + ALL_MODEL_IDS.filterNot { it == preferred }
        for (id in order) {
            if (!ModelManager.isModelDownloaded(context, id)) continue
            val dir = ModelManager.getModelStorageDir(context, id) ?: continue
            val onnx = File(dir, onnxFileName(id))
            val tok = File(dir, FILE_TOKENIZER)
            val ctok = File(dir, FILE_CANDIDATE_TOKENIZER)
            val vocab = File(dir, FILE_UNIFIED_VOCAB)
            if (onnx.isFile && tok.isFile && ctok.isFile && vocab.isFile) {
                return Triple(id, onnx, dir)
            }
        }
        return null
    }
}
