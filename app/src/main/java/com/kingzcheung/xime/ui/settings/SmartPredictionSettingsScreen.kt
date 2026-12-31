package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import com.kingzcheung.xime.ui.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kingzcheung.xime.settings.SettingsPreferences
import com.kingzcheung.xime.viewmodel.SmartPredictionSettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartPredictionSettingsContent(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel: SmartPredictionSettingsViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val exportFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(viewModel::exportLearningData) }
    val importFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> pendingImport = uri }
    pendingImport?.let { uri ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("导入学习文件或文字") },
            text = { Text("新增：保留已学的，加入文件里的内容。\n替换：用文件内容替换已学的。\n也可以选普通文字文件，当作打过一遍来学。") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pendingImport = null; viewModel.importLearningData(uri, merge = false) }) { Text("替换") }
                    Button(onClick = { pendingImport = null; viewModel.importLearningData(uri, merge = true) }) { Text("新增") }
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pendingImport = null }) { Text("取消") } }
        )
    }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { message ->
            viewModel.showToast(message)
            viewModel.clearToast()
        }
    }

    KeyboardSettingsScaffold("智能联想", onBack, preview = pendingImport == null,
        example = if (uiState.isEnabled) com.kingzcheung.xime.keyboard.KeyboardPanelLaunch.Example.Associations
            else com.kingzcheung.xime.keyboard.KeyboardPanelLaunch.Example.Keyboard) { modifier ->
        val listState = rememberSettingsSearchListState()
        LazyColumn(
            state = listState,
            modifier = modifier.settingsGutterScroll(listState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = keyboardPreviewContentPadding(top = 8.dp, bottom = 8.dp)
        ) {
            item {
                PredictionSwitches(uiState.isEnabled, uiState.isLoading, viewModel::setEnabled)
            }

            item {
                ZhiyiContextModelSection()
            }

            if (uiState.isEnabled) {
                item {
                    var spaceCommitEnabled by remember {
                        mutableStateOf(SettingsPreferences.isSpaceCommitAssociationEnabled(context))
                    }
                    var singleMode by remember {
                        mutableStateOf(SettingsPreferences.isSingleAssociationMode(context))
                    }
                    Column { SettingsSection(title = "联想行为", content = {
                        SettingsToggleItem(
                            icon = Icons.Outlined.AutoAwesome,
                            title = "空格上屏联想候选",
                            subtitle = "有联想词时，按空格上屏第一个",
                            checked = spaceCommitEnabled,
                            onCheckedChange = {
                                spaceCommitEnabled = it
                                SettingsPreferences.setSpaceCommitAssociationEnabled(context, it)
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        // 12-07：「连续联想」「单次联想」原来是两行单选，合成一行分段按钮，说明跟着选中的那个走。
                        SettingsChoiceRow("联想方式",
                            if (singleMode) "选一个联想词就停，下次打字再出" else "选了联想词后接着出下一批，接不上时自动停",
                            searchKey = "连续联想") {
                            SettingsSegmented(listOf(false, true), singleMode, { if (it) "单次联想" else "连续联想" },
                                "association-mode", key = { if (it) "single" else "chain" }) {
                                singleMode = it
                                SettingsPreferences.setAssociationSingleMode(context, it)
                            }
                        }
                    })
                    // 「退格直接删字」「删字后给同音字」11-01 搬到 按键与手势 › 删除键，这里只指个路，不放第二个开关。
                    SettingsNote("退格直接删字、删字后给同音字在「按键与手势 › 删除键」。", jumps = listOf("按键与手势 › 删除键"))
                    }
                }
            }

            item {
                // 与键盘菜单「无痕」是同一个开关，两边改动立即互相反映。
                val toggles = com.kingzcheung.xime.ui.keyboard.rememberQuickToggleStates()
                SettingsSection(title = "无痕", content = {
                    SettingsToggleItem(
                        icon = Icons.Outlined.VisibilityOff,
                        title = "无痕模式",
                        subtitle = "不学习打过的词，不记录剪贴板",
                        checked = toggles.incognito,
                        onCheckedChange = { SettingsPreferences.setIncognito(context, it) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    // 删掉刚上屏的词不学习（B站反馈 10-31，默认关）；无痕开着时本来就什么都不学，置灰。
                    var unlearnRejected by remember { mutableStateOf(SettingsPreferences.isUnlearnRejectedCommit(context)) }
                    SettingsToggleItem(
                        icon = Icons.AutoMirrored.Outlined.Backspace,
                        title = "删掉刚打的词不学习",
                        subtitle = "刚上屏就删掉的词不记进词库",
                        checked = unlearnRejected,
                        onCheckedChange = {
                            unlearnRejected = it
                            SettingsPreferences.setUnlearnRejectedCommit(context, it)
                        },
                        lockMessage = if (toggles.incognito) "无痕模式开着时不需要" else null,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    // 锁定词序（专业打字手，11-18，默认关）：候选顺序固定，每个位置都能盲打。
                    var lockWordOrder by remember { mutableStateOf(SettingsPreferences.isLockWordOrder(context)) }
                    SettingsToggleItem(
                        icon = Icons.Outlined.Lock,
                        title = "锁定词序",
                        subtitle = "候选顺序固定，不随使用改变，也不记新词",
                        checked = lockWordOrder,
                        onCheckedChange = {
                            lockWordOrder = it
                            SettingsPreferences.setLockWordOrder(context, it)
                        },
                        lockMessage = if (toggles.incognito) "无痕模式开着时不需要" else null,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    // 学习标记（用户 11-19 要开关；11-25 小铅笔换成小圆点；11-27 他要笔／点／关自己选，默认点）：关掉只是不画，照常学习。
                    var learnedMarkStyle by remember { mutableStateOf(SettingsPreferences.learnedMarkStyle(context)) }
                    LearnedMarkChoice(learnedMarkStyle) {
                        learnedMarkStyle = it
                        SettingsPreferences.setLearnedMarkStyle(context, it)
                    }
                })
            }

            item {
                LearningDataControls(
                    unique = uiState.cacheSize, observations = uiState.observations,
                    phrasePairs = uiState.phrasePairs,
                    profileSize = uiState.profileSize, busy = uiState.isSaving,
                    status = uiState.learningStatus,
                    onSave = viewModel::saveUserData, onRefresh = viewModel::refreshCacheSize,
                    onExport = { exportFile.launch("Wright-personal-learning.json") },
                    // 不按类型筛：md、srt 等在很多手机上没有 text/plain 类型，选了再看内容是不是文字（用户 11-15：md 都选不了）
                    onImport = { importFile.launch(arrayOf("*/*")) }
                )
            }
        }
    }
}

@Composable
internal fun ZhiyiContextModelSection() {
    val context = LocalContext.current
    val modelVm: com.kingzcheung.xime.viewmodel.ModelManagementViewModel = viewModel()
    val modelState by modelVm.uiState.collectAsStateWithLifecycle()

    var selectedId by remember { mutableStateOf(com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.selectedModelId(context)) }
    var rankEnabled by remember { mutableStateOf(com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.isRankEnabled(context)) }
    var composeEnabled by remember { mutableStateOf(com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.isComposeEnabled(context)) }

    val activeItem = modelState.models.firstOrNull { it.model.id == selectedId }
    val installedAny = modelState.models.any { it.model.id in com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.ALL_MODEL_IDS && it.isDownloaded }
    val downloadState = activeItem?.downloadState ?: com.kingzcheung.xime.model.ModelDownloadState.Idle

    Column {
        SettingsSection(title = "知意上文模型（扩展）") {
            SettingsChoiceRow(
                title = "模型规格",
                detail = if (selectedId == com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.MODEL_FEATHER)
                    "标准版 E25M（约 38 MB，读 128 字长上文，准确度更高）"
                else
                    "轻量版 E15M（约 17 MB，4-bit 手机优化，读 32 字上文，更省内存）",
                searchKey = "知意上文模型",
            ) {
                SettingsSegmented(
                    options = com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.ALL_MODEL_IDS,
                    selected = selectedId,
                    label = { id ->
                        if (id == com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.MODEL_FEATHER) "标准版 E25M" else "轻量版 E15M"
                    },
                    tag = "zhiyi-model-tier",
                    key = { it },
                ) { id ->
                    selectedId = id
                    com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.setSelectedModelId(context, id)
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when {
                                activeItem?.isDownloaded == true -> "当前规格已下载，可离线运行"
                                downloadState is com.kingzcheung.xime.model.ModelDownloadState.Downloading ->
                                    "正在下载 ${(downloadState.progress * 100).toInt().coerceIn(0, 100)}%"
                                downloadState is com.kingzcheung.xime.model.ModelDownloadState.Error ->
                                    "下载失败：${downloadState.message}"
                                else -> "尚未下载（不下载不占体积与内存）"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (downloadState is com.kingzcheung.xime.model.ModelDownloadState.Error)
                                MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    when {
                        downloadState is com.kingzcheung.xime.model.ModelDownloadState.Downloading -> {
                            OutlinedButton(onClick = {}, enabled = false) {
                                Text("下载中")
                            }
                        }
                        activeItem?.isDownloaded == true -> {
                            OutlinedButton(onClick = { modelVm.deleteModel(selectedId) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("删除")
                            }
                        }
                        else -> {
                            Button(onClick = { modelVm.downloadModel(selectedId) }) {
                                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("下载")
                            }
                        }
                    }
                }
                if (downloadState is com.kingzcheung.xime.model.ModelDownloadState.Downloading) {
                    LinearProgressIndicator(
                        progress = { downloadState.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            SettingsToggleItem(
                icon = Icons.Outlined.AutoAwesome,
                title = "结合上文挑首选",
                subtitle = "读取光标前文字重排候选词，把更合语境的词推到首位并标 ✦（密码框与无痕模式不触发）",
                checked = rankEnabled,
                onCheckedChange = {
                    rankEnabled = it
                    com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.setRankEnabled(context, it)
                },
                lockMessage = if (!installedAny) "请先下载上方知意上文模型" else null,
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            SettingsToggleItem(
                icon = Icons.Outlined.AutoAwesome,
                title = "按拼音生成整句",
                subtitle = "连续输入 3 个及以上拼音音节并稍作停顿后，结合上文生成整句候选（支持全拼、自然码双拼与 18 键）",
                checked = composeEnabled,
                onCheckedChange = {
                    composeEnabled = it
                    com.kingzcheung.xime.zhiyi.ZhiyiModelCatalog.setComposeEnabled(context, it)
                },
                lockMessage = if (!installedAny) "请先下载上方知意上文模型" else null,
            )
        }
        SettingsNote("模型来自开源项目知意输入法（Zhiyi IME，Apache-2.0），全程在独立进程本机离线推理，不上传输入内容。")
    }
}

@Composable
internal fun PredictionSwitches(chineseEnabled: Boolean, loading: Boolean, onChineseChange: (Boolean) -> Unit) {
    SettingsSection(title = "功能开关") {
        SettingsToggleItem(
            icon = Icons.Outlined.AutoAwesome,
            title = "中文上屏联想",
            subtitle = "上屏后提示常接的中文词语",
            checked = chineseEnabled,
            onCheckedChange = onChineseChange,
            costItem = com.kingzcheung.xime.settings.PerformanceCosts.Item.PREDICTION,
            // 模型加载中不能再拨：加载在后台线程里取消不掉，这时关掉，加载跑完模型又装回去，开关显示关、联想实际还开着。
            enabled = !loading,
        )
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        HorizontalDivider()
        EnglishSuggestionToggles()
        HorizontalDivider()
        ContactsSuggestionToggle()
    }
}

@Composable
private fun ContactsSuggestionToggle() {
    val context = LocalContext.current
    fun hasPermission() = com.kingzcheung.xime.contacts.ContactSuggestions.hasPermission(context)
    var enabled by remember {
        mutableStateOf(SettingsPreferences.isContactsSuggestionsEnabled(context) && hasPermission())
    }
    var denied by rememberSaveable { mutableStateOf(false) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        denied = !granted
        SettingsPreferences.setContactsSuggestionsEnabled(context, granted)
        enabled = granted
        com.kingzcheung.xime.contacts.ContactSuggestions.sync(context)
    }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        val granted = hasPermission()
        if (denied && granted) {
            denied = false
            SettingsPreferences.setContactsSuggestionsEnabled(context, true)
            enabled = true
            com.kingzcheung.xime.contacts.ContactSuggestions.sync(context)
        } else {
            enabled = granted && SettingsPreferences.isContactsSuggestionsEnabled(context)
        }
    }
    SettingsToggleItem(
        icon = Icons.Outlined.Person,
        title = "通讯录人名联想",
        subtitle = "仅在内存索引联系人姓名（支持全拼/双拼/18键/九键），不写入词库与备份",
        checked = enabled,
        onCheckedChange = { checked ->
            denied = false
            if (checked && !hasPermission()) {
                launcher.launch(android.Manifest.permission.READ_CONTACTS)
            } else {
                SettingsPreferences.setContactsSuggestionsEnabled(context, checked)
                enabled = checked
                com.kingzcheung.xime.contacts.ContactSuggestions.sync(context)
            }
        },
    )
    if (denied) {
        Text(
            "未获得通讯录权限。请在系统设置 → 应用 → Wright → 权限里允许读取通讯录。",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
internal fun LearningDataControls(
    unique: Int, observations: Long, phrasePairs: Int = 0, profileSize: Int, busy: Boolean, status: String,
    onSave: () -> Unit, onRefresh: () -> Unit, onExport: () -> Unit, onImport: () -> Unit,
) {
    SettingsSection(title = "用户学习数据") {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("本机学习：$unique 种组合 · 累计 $observations 次")
            Text("词组搭配：$phrasePairs 种")
            if (profileSize > 0) Text("个人语料方案：$profileSize 条联想", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("打字时自动学习，可导入导出。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Stack actions so large fonts and narrow keyboards cannot clip labels.
            Button(onClick = onExport, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("导出文件") }
            OutlinedButton(onClick = onImport, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("导入学习文件") }
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
        }
    }
}
