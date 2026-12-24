package com.kingzcheung.xime.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.kingzcheung.xime.BuildConfig
import com.kingzcheung.xime.model.DownloadMirrors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Wright 在线更新引擎（仅在「关于 → 检查更新」手动触发，不在打字服务中后台联网）。
 * 更新源：GitHub Releases（iamkui/Wright），并支持通过加速镜像（https://github.299993.xyz/）自动回退与加速下载。
 * 安全校验：HTTPS 下载 + SHA-256 完整性校验 + 安装包证书签名与当前已安装应用一致性校验。
 */
object WrightUpdater {
    const val REPO = "iamkui/Wright"
    const val REPO_URL = "https://github.com/$REPO"
    const val RELEASES_URL = "$REPO_URL/releases"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val MIRROR_LATEST_RELEASE_URL = "${DownloadMirrors.GITHUB_PROXY}$RELEASES_URL/latest"
    private val SHA256_REGEX = Regex("""\b([a-fA-F0-9]{64})\b""")
    private val ASSET_HREF_REGEX = Regex("""href="(/[^"]+/releases/download/[^"]+\.apk)"""", RegexOption.IGNORE_CASE)
    private val ASSET_DIGEST_REGEX = Regex("""sha256:([a-fA-F0-9]{64})""", RegexOption.IGNORE_CASE)
    private val MARKDOWN_BODY_REGEX = Regex("""<div[^>]*class="[^"]*markdown-body[^"]*"[^>]*>([\s\S]*?)</div>""", RegexOption.IGNORE_CASE)

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    data class ReleaseInfo(
        val versionName: String,
        val tagName: String,
        val releaseNotes: String,
        val htmlUrl: String,
        val apkName: String,
        val downloadUrl: String,
        val sizeBytes: Long,
        val expectedSha256: String?,
    )

    sealed class CheckResult {
        data class UpdateAvailable(val release: ReleaseInfo) : CheckResult()
        data class UpToDate(val latestVersion: String) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    sealed class DownloadResult {
        data class Ready(val apkFile: File, val sha256: String) : DownloadResult()
        data class Error(val message: String) : DownloadResult()
    }

    enum class InstallLaunchResult {
        LAUNCHED,
        NEEDS_PERMISSION,
        FAILED,
    }

    /** 检查 GitHub Releases 最新版本；若 api.github.com 不可达或限流，自动回退到加速镜像查询。 */
    suspend fun checkLatest(): CheckResult = withContext(Dispatchers.IO) {
        val apiResult = checkLatestViaApi()
        if (apiResult !is CheckResult.Error) return@withContext apiResult
        checkLatestViaMirror() ?: apiResult
    }

    private fun checkLatestViaApi(): CheckResult {
        return try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "Wright/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return CheckResult.Error("仓库尚未发布任何 Release 版本")
                }
                if (response.code == 403) {
                    return CheckResult.Error("GitHub 请求频率受限，请稍后重试或直接打开网页查看")
                }
                if (!response.isSuccessful) {
                    return CheckResult.Error("检查更新失败（HTTP ${response.code}）")
                }
                val body = response.body.string()
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                val remoteVersion = normalizeVersion(tagName)
                if (remoteVersion.isEmpty()) {
                    return CheckResult.Error("未解析到远端版本号")
                }
                if (compareVersions(remoteVersion, normalizeVersion(BuildConfig.VERSION_NAME)) <= 0) {
                    return CheckResult.UpToDate(remoteVersion)
                }

                val htmlUrl = json.optString("html_url").ifBlank { RELEASES_URL }
                val rawBody = json.optString("body").trim()
                val displayNotes = formatReleaseNotes(rawBody)
                val assets = json.optJSONArray("assets")
                val chosen = pickBestApkAsset(assets)
                    ?: return CheckResult.Error("发现新版本 $remoteVersion，但未找到适配当前设备的 APK 附件")

                val downloadUrl = chosen.optString("browser_download_url").trim()
                if (!downloadUrl.startsWith("https://")) {
                    return CheckResult.Error("下载链接不是安全的 HTTPS 地址")
                }
                val digest = chosen.optString("digest").trim()
                val shaFromDigest = digest.removePrefix("sha256:").takeIf {
                    digest.startsWith("sha256:", ignoreCase = true) && it.length == 64
                }
                val shaFromBody = SHA256_REGEX.find(rawBody)?.groupValues?.getOrNull(1)

                CheckResult.UpdateAvailable(
                    ReleaseInfo(
                        versionName = remoteVersion,
                        tagName = tagName,
                        releaseNotes = displayNotes,
                        htmlUrl = htmlUrl,
                        apkName = chosen.optString("name", "Wright-$remoteVersion.apk"),
                        downloadUrl = downloadUrl,
                        sizeBytes = chosen.optLong("size", -1L),
                        expectedSha256 = shaFromDigest ?: shaFromBody,
                    )
                )
            }
        } catch (e: Exception) {
            CheckResult.Error("网络请求失败：${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    /** 通过加速镜像（https://github.299993.xyz/）获取最新 Release 信息与 APK 下载地址。 */
    private fun checkLatestViaMirror(): CheckResult? {
        return try {
            val latestReq = Request.Builder()
                .url(MIRROR_LATEST_RELEASE_URL)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", "Wright/${BuildConfig.VERSION_NAME}")
                .build()
            val tagName = client.newCall(latestReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                JSONObject(resp.body.string()).optString("tag_name").trim()
            }
            val remoteVersion = normalizeVersion(tagName)
            if (remoteVersion.isEmpty()) return null
            if (compareVersions(remoteVersion, normalizeVersion(BuildConfig.VERSION_NAME)) <= 0) {
                return CheckResult.UpToDate(remoteVersion)
            }

            val assetsUrl = "${DownloadMirrors.GITHUB_PROXY}$RELEASES_URL/expanded_assets/$tagName"
            val assetsHtml = client.newCall(
                Request.Builder()
                    .url(assetsUrl)
                    .header("Cache-Control", "no-cache")
                    .header("User-Agent", "Wright/${BuildConfig.VERSION_NAME}")
                    .build()
            ).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body.string()
            }

            val apkPaths = ASSET_HREF_REGEX.findAll(assetsHtml).map { it.groupValues[1] }.distinct().toList()
            val chosenPath = pickBestApkPath(apkPaths) ?: return null
            val apkName = chosenPath.substringAfterLast('/')
            val downloadUrl = "https://github.com$chosenPath"

            // 提取与该 APK 同区块的 sha256 digest（若有）
            val apkIndex = assetsHtml.indexOf(chosenPath)
            val digestSlice = if (apkIndex >= 0) {
                assetsHtml.substring(apkIndex, minOf(assetsHtml.length, apkIndex + 2500))
            } else ""
            val expectedSha = ASSET_DIGEST_REGEX.find(digestSlice)?.groupValues?.getOrNull(1)

            // 尝试读取 Release 页面中的更新说明（失败不影响下载）
            val notes = runCatching {
                val pageUrl = "${DownloadMirrors.GITHUB_PROXY}$RELEASES_URL/tag/$tagName"
                client.newCall(
                    Request.Builder()
                        .url(pageUrl)
                        .header("Cache-Control", "no-cache")
                        .header("User-Agent", "Wright/${BuildConfig.VERSION_NAME}")
                        .build()
                ).execute().use { resp ->
                    if (!resp.isSuccessful) "" else extractNotesFromHtml(resp.body.string())
                }
            }.getOrDefault("")

            CheckResult.UpdateAvailable(
                ReleaseInfo(
                    versionName = remoteVersion,
                    tagName = tagName,
                    releaseNotes = formatReleaseNotes(notes),
                    htmlUrl = "$RELEASES_URL/tag/$tagName",
                    apkName = apkName,
                    downloadUrl = downloadUrl,
                    sizeBytes = -1L,
                    expectedSha256 = expectedSha,
                )
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun pickBestApkPath(paths: List<String>): String? {
        if (paths.isEmpty()) return null
        val abis = Build.SUPPORTED_ABIS.map { it.lowercase() }
        for (abi in abis) {
            paths.firstOrNull { it.lowercase().contains(abi) }?.let { return it }
        }
        val knownAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        return paths.firstOrNull { path ->
            val lower = path.lowercase()
            knownAbis.none { lower.contains(it) }
        } ?: paths.first()
    }

    private fun extractNotesFromHtml(html: String): String {
        val inner = MARKDOWN_BODY_REGEX.find(html)?.groupValues?.getOrNull(1) ?: return ""
        return inner
            .replace(Regex("""(?i)<br\s*/?>"""), "\n")
            .replace(Regex("""(?i)</(p|li|div|h[1-6])>"""), "\n")
            .replace(Regex("""(?i)<li[^>]*>"""), "• ")
            .replace(Regex("""<[^>]+>"""), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .trim()
    }

    /** 流式下载 APK 到应用私有缓存目录（按地区自动优先走加速镜像并在失败时回退原站），完成 SHA-256 与签名证书双重校验。 */
    suspend fun downloadAndVerify(
        context: Context,
        release: ReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): DownloadResult = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        // 清理旧缓存包，节省空间
        dir.listFiles()?.forEach { runCatching { it.delete() } }

        val safeName = release.apkName.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val partFile = File(dir, "$safeName.part")
        val targetFile = File(dir, safeName)

        val candidateUrls = DownloadMirrors.candidates(context, release.downloadUrl)
        var lastError = "下载失败"

        for (url in candidateUrls) {
            partFile.delete()
            targetFile.delete()
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Cache-Control", "no-cache")
                    .header("User-Agent", "Wright/${BuildConfig.VERSION_NAME}")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = "下载失败（HTTP ${response.code}）"
                        return@use
                    }
                    val body = response.body
                    val total = body.contentLength().takeIf { it > 0L } ?: release.sizeBytes
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L
                    var lastReportMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                digest.update(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReportMs >= 80L || (total > 0L && downloaded >= total)) {
                                    lastReportMs = now
                                    onProgress(downloaded, total)
                                }
                            }
                            output.flush()
                        }
                    }

                    val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                    val expected = release.expectedSha256
                    if (!expected.isNullOrBlank() && !actualSha256.equals(expected, ignoreCase = true)) {
                        partFile.delete()
                        lastError = "安装包 SHA-256 校验失败，文件可能已损坏或被篡改"
                        return@use
                    }

                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }

                    // 核验新 APK 与当前已安装应用的包名及签名证书一致
                    val verifyError = verifyPackageAndSignature(context, targetFile)
                    if (verifyError != null) {
                        targetFile.delete()
                        return@withContext DownloadResult.Error(verifyError)
                    }

                    return@withContext DownloadResult.Ready(targetFile, actualSha256)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                partFile.delete()
                targetFile.delete()
                throw e
            } catch (e: Exception) {
                partFile.delete()
                targetFile.delete()
                lastError = "下载中断：${e.localizedMessage ?: e.javaClass.simpleName}"
            }
        }
        DownloadResult.Error(lastError)
    }

    /** 调起系统安装器安装已校验的 APK；缺少「安装未知应用」权限时引导授权。 */
    fun launchInstall(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) return InstallLaunchResult.FAILED
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri(),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settingsIntent) }
            return InstallLaunchResult.NEEDS_PERMISSION
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            InstallLaunchResult.LAUNCHED
        } catch (_: Exception) {
            InstallLaunchResult.FAILED
        }
    }

    private fun pickBestApkAsset(assets: org.json.JSONArray?): JSONObject? {
        if (assets == null || assets.length() == 0) return null
        val apks = buildList {
            for (i in 0 until assets.length()) {
                val obj = assets.optJSONObject(i) ?: continue
                val name = obj.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) add(obj)
            }
        }.sortedByDescending { it.optString("updated_at") }
        if (apks.isEmpty()) return null
        val abis = Build.SUPPORTED_ABIS.map { it.lowercase() }
        for (abi in abis) {
            apks.firstOrNull { it.optString("name").lowercase().contains(abi) }?.let { return it }
        }
        val knownAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        return apks.firstOrNull { asset ->
            val lower = asset.optString("name").lowercase()
            knownAbis.none { lower.contains(it) }
        } ?: apks.first()
    }

    /** 清理 GitHub Release 自动附带的 Full Changelog 链接和安装包校验信息块，只保留面向用户的更新说明。 */
    internal fun formatReleaseNotes(raw: String): String {
        if (raw.isBlank()) return "包含功能优化与问题修复"
        val withoutPackageSection = raw
            .replace(Regex("""(?mi)^#{1,6}\s*安装包校验信息[\s\S]*$"""), "")
            .replace(Regex("""(?mi)^\s*(?:\*\*)?Full\s+Changelog(?:\*\*)?\s*:.*$"""), "")
            .replace(Regex("""(?mi)^\s*[-*]\s*(?:文件名|大小|SHA-?256)\s*[：:].*$"""), "")
            .replace(Regex("""<!--[\s\S]*?-->"""), "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
        return withoutPackageSection.ifBlank { "包含功能优化与问题修复" }
    }

    private fun verifyPackageAndSignature(context: Context, apkFile: File): String? {
        val pm = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } ?: return "无法解析安装包信息，文件可能不完整"

        if (archiveInfo.packageName != context.packageName) {
            return "安装包包名不匹配（${archiveInfo.packageName}），已阻止安装"
        }

        val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        }

        val installedSigners = signingCertDigests(installedInfo.signingInfo)
        val archiveSigners = signingCertDigests(archiveInfo.signingInfo)
        if (installedSigners.isEmpty() || archiveSigners.isEmpty() ||
            installedSigners.intersect(archiveSigners).isEmpty()
        ) {
            return "新安装包签名证书与当前应用不一致，请先备份数据后手动卸载旧版再安装"
        }
        return null
    }

    private fun signingCertDigests(signingInfo: android.content.pm.SigningInfo?): Set<String> {
        val signatures = signingInfo?.apkContentsSigners ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            md.reset()
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    internal fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").trim()

    internal fun compareVersions(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
