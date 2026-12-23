package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import com.kingzcheung.xime.ui.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.kingzcheung.xime.update.WrightUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kingzcheung.xime.BuildConfig
import com.kingzcheung.xime.settings.SettingsPreferences
import com.kingzcheung.xime.ui.theme.MaterialLevel
import com.kingzcheung.xime.ui.theme.VisualStyles
import com.kingzcheung.xime.ui.theme.visualMaterial
import com.kingzcheung.xime.model.DownloadMirrors
import com.kingzcheung.xime.util.FileLogger
import com.kingzcheung.xime.platform.AndroidPlatform

data class LicenseItem(
    val name: String,
    val license: String,
    val url: String
)

object AppInfo {
    val versionName: String = BuildConfig.VERSION_NAME
    val versionCode: Int = BuildConfig.VERSION_CODE
    val gitHash: String = BuildConfig.GIT_HASH
    
    val androidVersion: String = AndroidPlatform.versionLabel
    val deviceModel: String = AndroidPlatform.deviceLabel
    
    val dependencies = listOf(
        LicenseItem(
            name = "CyIME（上游项目，由 Cyletix 维护开发）",
            license = "GPL-3.0",
            url = "https://github.com/Cyletix/CyIME/blob/main/LICENSE"
        ),
        LicenseItem(
            name = "librime",
            license = "BSD-3-Clause",
            url = "https://github.com/rime/librime"
        ),
        LicenseItem(
            name = "AndroidX Core",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack/androidx"
        ),
        LicenseItem(
            name = "Jetpack Compose",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack/compose"
        ),
        LicenseItem(
            name = "Material Design Icons",
            license = "Apache-2.0",
            url = "https://fonts.google.com/icons"
        ),
        LicenseItem(
            name = "Kotlin",
            license = "Apache-2.0",
            url = "https://kotlinlang.org"
        ),
        LicenseItem(
            name = "Navigation Compose",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack/compose/navigation"
        ),
        LicenseItem(
            name = "Lifecycle",
            license = "Apache-2.0",
            url = "https://developer.android.com/jetpack/androidx/releases/lifecycle"
        ),
        LicenseItem(
            name = "Boost",
            license = "BSL-1.0",
            url = "https://www.boost.org"
        ),
        LicenseItem(
            name = "OpenCC (Open Chinese Convert)",
            license = "Apache-2.0",
            url = "https://github.com/BYVoid/OpenCC"
        ),
        LicenseItem(
            name = "KaTeX",
            license = "MIT",
            url = "https://github.com/KaTeX/KaTeX"
        ),
        LicenseItem(
            name = "Xime(CyIME 基于它开发)",
            license = "GPL-3.0",
            url = "https://github.com/ximeiorg/Xime"
        )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutContent(
    onBack: () -> Unit,
    onNavigateToPrivacy: () -> Unit,
    onNavigateToLicenses: () -> Unit,
    onNavigateToCredits: () -> Unit = {},
    onNavigateToLogViewer: () -> Unit = {},
    onNavigateToFeedback: () -> Unit = {},
    onNavigateToHandwritingCapture: () -> Unit = {},
    onNavigateToStorageSpace: () -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf("点击从 GitHub Releases 检查更新") }
    var pendingRelease by remember { mutableStateOf<WrightUpdater.ReleaseInfo?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(-1L) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose { downloadJob?.cancel() }
    }

    fun triggerCheckUpdate() {
        if (checkingUpdate) return
        checkingUpdate = true
        updateStatusText = "正在从 GitHub Releases 检查更新…"
        scope.launch {
            when (val result = WrightUpdater.checkLatest()) {
                is WrightUpdater.CheckResult.UpdateAvailable -> {
                    updateStatusText = "发现新版本 ${result.release.tagName}"
                    pendingRelease = result.release
                    downloadedApk = null
                    dialogError = null
                    needsInstallPermission = false
                }
                is WrightUpdater.CheckResult.UpToDate -> {
                    updateStatusText = "当前已是最新版本"
                }
                is WrightUpdater.CheckResult.Error -> {
                    updateStatusText = result.message
                }
            }
            checkingUpdate = false
        }
    }

    pendingRelease?.let { release ->
        AlertDialog(
            onDismissRequest = {
                if (!downloading) {
                    pendingRelease = null
                    dialogError = null
                    needsInstallPermission = false
                }
            },
            title = { Text("发现新版本 ${release.tagName}") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val sizeText = if (release.sizeBytes > 0L) {
                        String.format(java.util.Locale.ROOT, " · %.1f MB", release.sizeBytes / (1024f * 1024f))
                    } else ""
                    Text(
                        text = "${release.apkName}$sizeText",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = release.releaseNotes,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (downloading) {
                        if (totalBytes > 0L) {
                            val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                            Text(
                                text = String.format(
                                    java.util.Locale.ROOT,
                                    "正在下载并校验… %.1f / %.1f MB (%.0f%%)",
                                    downloadedBytes / (1024f * 1024f),
                                    totalBytes / (1024f * 1024f),
                                    progress * 100f,
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = String.format(
                                    java.util.Locale.ROOT,
                                    "正在下载… %.1f MB",
                                    downloadedBytes / (1024f * 1024f),
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    if (needsInstallPermission) {
                        Text(
                            text = "请在系统设置中允许 Wright 安装应用，返回后点击「立即安装」。",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    dialogError?.let { err ->
                        Text(
                            text = err,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                val readyApk = downloadedApk
                when {
                    downloading -> {
                        TextButton(onClick = {
                            downloadJob?.cancel()
                            downloadJob = null
                            downloading = false
                            dialogError = "已取消下载"
                        }) { Text("取消下载") }
                    }
                    readyApk != null && readyApk.exists() -> {
                        Button(onClick = {
                            when (WrightUpdater.launchInstall(context, readyApk)) {
                                WrightUpdater.InstallLaunchResult.LAUNCHED -> {
                                    needsInstallPermission = false
                                    pendingRelease = null
                                }
                                WrightUpdater.InstallLaunchResult.NEEDS_PERMISSION -> {
                                    needsInstallPermission = true
                                }
                                WrightUpdater.InstallLaunchResult.FAILED -> {
                                    dialogError = "无法拉起系统安装器，请改用浏览器下载安装"
                                }
                            }
                        }) { Text("立即安装") }
                    }
                    else -> {
                        Button(onClick = {
                            downloading = true
                            downloadedBytes = 0L
                            totalBytes = release.sizeBytes
                            dialogError = null
                            needsInstallPermission = false
                            downloadJob = scope.launch {
                                when (val dl = WrightUpdater.downloadAndVerify(context, release) { done, total ->
                                    downloadedBytes = done
                                    totalBytes = total
                                }) {
                                    is WrightUpdater.DownloadResult.Ready -> {
                                        downloading = false
                                        downloadedApk = dl.apkFile
                                        when (WrightUpdater.launchInstall(context, dl.apkFile)) {
                                            WrightUpdater.InstallLaunchResult.LAUNCHED -> {
                                                pendingRelease = null
                                            }
                                            WrightUpdater.InstallLaunchResult.NEEDS_PERMISSION -> {
                                                needsInstallPermission = true
                                            }
                                            WrightUpdater.InstallLaunchResult.FAILED -> {
                                                dialogError = "安装包校验已通过，但无法自动拉起安装器，请点击「立即安装」重试"
                                            }
                                        }
                                    }
                                    is WrightUpdater.DownloadResult.Error -> {
                                        downloading = false
                                        dialogError = dl.message
                                    }
                                }
                            }
                        }) { Text("下载并安装") }
                    }
                }
            },
            dismissButton = {
                if (!downloading) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { uriHandler.openUri(release.htmlUrl) }) {
                            Text("浏览器打开")
                        }
                        TextButton(onClick = {
                            pendingRelease = null
                            dialogError = null
                            needsInstallPermission = false
                        }) { Text("暂不更新") }
                    }
                }
            },
        )
    }
    
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("关于") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .settingsVerticalScroll()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App 信息
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .visualMaterial(VisualStyles.current, 12.dp, level = MaterialLevel.RAISED)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.kingzcheung.xime.R.drawable.wright_logo),
                            contentDescription = "Wright",
                            modifier = Modifier.size(72.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Wright",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "基于开源项目 CyIME（Cyletix）定制开发的输入法，特别鸣谢 CyIME 及其开源社区。支持全拼、双拼、九键、18 键与自建合并键，以及中文与英文输入；提供本地手写、离线语音识别与拍照识字。核心打字与本地模型完全离线运行，在线语音、文本校正、翻译与剪贴板跨设备同步仅在主动开启或触发时联网。基于 Rime 引擎，遵循 GNU GPLv3 开源协议。",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            
            SettingsSection(title = "更新与项目") {
                AboutSettingsRow(
                    icon = Icons.Outlined.SystemUpdate,
                    title = "检查更新",
                    subtitle = updateStatusText,
                    onClick = { triggerCheckUpdate() },
                    trailing = {
                        if (checkingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                AboutSettingsRow(
                    icon = Icons.Outlined.Code,
                    title = "Wright 开源仓库",
                    subtitle = "github.com/iamkui/Wright",
                    onClick = { uriHandler.openUri(WrightUpdater.REPO_URL) },
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            SettingsSection(title = "上游与鸣谢") {
                AboutSettingsRow(
                    icon = Icons.Outlined.Favorite,
                    title = "特别鸣谢 · CyIME",
                    subtitle = "Wright 基于 Cyletix 开源项目 CyIME 定制开发 · github.com/Cyletix/CyIME",
                    onClick = { uriHandler.openUri("https://github.com/Cyletix/CyIME") },
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                AboutSettingsRow(
                    icon = Icons.Outlined.Code,
                    title = "CyIME 开源仓库",
                    subtitle = "github.com/Cyletix/CyIME",
                    onClick = { uriHandler.openUri("https://github.com/Cyletix/CyIME") },
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                AboutSettingsRow(
                    icon = Icons.Outlined.Person,
                    title = "CyIME 作者主页",
                    subtitle = "Cyletix · github.com/Cyletix",
                    onClick = { uriHandler.openUri("https://github.com/Cyletix") },
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            SettingsSection(title = "诊断与存储") {
                AboutSettingsRow(
                    icon = Icons.Outlined.Storage,
                    title = "存储空间",
                    subtitle = "查看运行内存、本地存储占用并按项清理",
                    onClick = onNavigateToStorageSpace
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                AboutSettingsRow(
                    icon = Icons.Outlined.Description,
                    title = "使用文档",
                    subtitle = "查看在线功能说明与常见问题",
                    onClick = { uriHandler.openUri("https://github.com/Cyletix/CyIME/blob/main/docs/usage.md") },
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            SettingsSection(title = "许可与声明") {
                AboutSettingsRow(
                    icon = Icons.Outlined.PrivacyTip,
                    title = "隐私策略",
                    subtitle = "本地处理边界、可选联网功能与数据同步说明",
                    onClick = onNavigateToPrivacy
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                AboutSettingsRow(
                    icon = Icons.Outlined.Description,
                    title = "开源许可证",
                    subtitle = "GNU GPLv3 及第三方开源组件许可清单",
                    onClick = onNavigateToLicenses
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 56.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                AboutSettingsRow(
                    icon = Icons.Outlined.Favorite,
                    title = "鸣谢",
                    subtitle = "特别鸣谢 CyIME 及各上游项目、词库方案与社区贡献",
                    onClick = onNavigateToCredits
                )
            }
            
            // 设备信息
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .visualMaterial(VisualStyles.current, 12.dp, level = MaterialLevel.RAISED)
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "设备信息",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        InfoRow(label = "系统版本", value = AppInfo.androidVersion)
                        InfoRow(label = "设备型号", value = AppInfo.deviceModel)
                    }
                }
        }
    }
}

@Composable
private fun AboutSettingsRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .settingsSearchAnchor(title)
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyContent(
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("隐私策略") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.settingsGutterScroll(listState)
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .visualMaterial(VisualStyles.current, 12.dp, level = MaterialLevel.RAISED)
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Wright 隐私策略",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        PrivacySection(
                            title = "本地处理与存储",
                            content = "日常打字、词库、个人调频、手写识别、滑行输入、离线语音识别与拍照识字均在设备本地运行。设置、用户词库、短语与剪贴板历史默认仅保存在本机，备份文件仅导出至您手动选择的路径。您可随时在「存储空间」中查看并按项清理本地数据。"
                        )

                        PrivacySection(
                            title = "可选联网服务",
                            content = "网络权限仅用于手动下载输入方案、插件与离线模型，以及您主动开启的联网功能。启用在线语音识别、语音 AI 文本校正或在线翻译时，相应的音频或待处理文本会发往您所配置的服务接口，其数据处理遵循对应服务商的隐私政策；未开启时不会外传任何输入音频或文本。"
                        )

                        PrivacySection(
                            title = "剪贴板与跨设备同步",
                            content = "剪贴板历史默认仅存于本机，密码与验证码等敏感记录按设置自动遮罩或定时清理。仅当您主动配置剪贴板同步时，数据才会在局域网配对设备间通过 TLS 加密直传，或经端到端加密后同步至您自行配置的 WebDAV 服务器，不经过任何第三方中转服务。"
                        )

                        PrivacySection(
                            title = "诊断反馈与自愿贡献",
                            content = "「问题反馈」与「记录日志」仅在您手动开启时记录运行状态，按键与输入正文在落盘前即做脱敏替换；日志默认仅存于本机，只有在您主动分享诊断文件或跳转提交 GitHub Issue 时才会对外发出。「手写贡献」「贡献滑行轨迹」「贡献词库」与「错词反馈」均默认关闭，仅在您明确勾选条目或同意 CC0 1.0 协议后上传所选样本，日常输入原文绝不自动上传。"
                        )

                        PrivacySection(
                            title = "开源可审计",
                            content = "Wright 基于开源项目 CyIME 定制开发，遵循 GNU GPLv3 开源协议，本地存储与网络传输行为均可核验。"
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "更新日期：2026年12月10日",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacySection(title: String, content: String) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = content,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 20.sp
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesContent(
    onBack: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text("开源许可证") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.settingsGutterScroll(listState)
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(AppInfo.dependencies) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            uriHandler.openUri(item.url)
                        },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .visualMaterial(VisualStyles.current, 12.dp, level = MaterialLevel.RAISED)
                            .padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = item.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.license,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
