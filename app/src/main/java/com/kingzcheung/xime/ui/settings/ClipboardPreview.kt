package com.kingzcheung.xime.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kingzcheung.xime.clipboard.clipboardAutoCardLines

/** 设置页顶上的剪贴板样子里放什么图：不放、只放截图、截图和相册照片。 */
internal enum class ClipboardRecentImages { OFF, SCREENSHOTS, WITH_PHOTOS }

/**
 * 设置 › 剪贴板顶上的实时样子（用户 12-07：「1 行 2 行 4 行 8 行」这种数字档位不像产品，要所见即所得）。
 * 照键盘里剪贴板面板的样子画一个缩小的面板：顶栏、一条固定内容、几张文字卡、一张最近截图。
 * 下面改「排列」「文字大小」「最近图片」时这里马上跟着变，行数按面板里同一条规则（[clipboardAutoCardLines]）算，
 * 所以这里看到几行，键盘里就是几行。只是画出来看，不能点。
 */
@Composable
internal fun ClipboardLivePreview(
    textPercent: Int,
    list: Boolean,
    recentImages: ClipboardRecentImages,
    listPreviewLines: Int = 1,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    val panel = if (dark) lerp(colors.surface, colors.onSurface, .02f) else Color(0xFFF1F2F5)
    val card = if (dark) lerp(colors.surface, colors.onSurface, .085f) else Color.White
    val pinAccent = if (dark) Color(0xFFE06B47) else Color(0xFFC84B28)
    val fontScale = LocalDensity.current.fontScale
    // 预览的记录区按常见手机键盘算（约 220dp），和面板用同一条行数规则。
    val lines = clipboardAutoCardLines(PreviewRecordsHeightDp, textPercent, fontScale, list, listPreviewLines)
    val textSize = (14f * textPercent / 100f).sp
    val lineHeight = (19.5f * textPercent / 100f).sp
    val outline = colors.onSurface.copy(alpha = if (dark) .12f else .09f)
    fun Modifier.keycap(corner: Dp = 11.dp): Modifier {
        val shape = RoundedCornerShape(corner)
        return this
            .then(if (!dark) Modifier.shadow(1.dp, shape, ambientColor = Color.Black.copy(alpha = .05f)) else Modifier)
            .clip(shape)
            .background(card)
            .border(.5.dp, outline, shape)
    }
    @Composable
    fun TextCard(
        text: String,
        modifier: Modifier = Modifier,
        pinned: Boolean = false,
        tagIcon: ImageVector = Icons.AutoMirrored.Outlined.Notes,
        tagLabel: String = "文本",
        time: String = "刚刚",
        maxLines: Int = lines,
    ) {
        if (pinned) {
            Row(modifier.fillMaxWidth().keycap(10.dp).padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PushPin, null, Modifier.size(13.dp), tint = pinAccent)
                Spacer(Modifier.width(5.dp))
                androidx.compose.material3.Text(text, Modifier.weight(1f), color = colors.onSurface,
                    fontSize = textSize, lineHeight = lineHeight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.MoreHoriz, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant.copy(alpha = .7f))
            }
        } else {
            Column(modifier.fillMaxWidth().keycap(12.dp).padding(horizontal = 9.dp, vertical = 7.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(tagIcon, null, Modifier.size(11.dp), tint = colors.onSurfaceVariant)
                    Spacer(Modifier.width(3.dp))
                    com.kingzcheung.xime.ui.i18n.Text(tagLabel, color = colors.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(5.dp))
                    com.kingzcheung.xime.ui.i18n.Text(time, color = colors.onSurfaceVariant.copy(alpha = .65f), fontSize = 9.5.sp)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Outlined.MoreHoriz, null, Modifier.size(13.dp), tint = colors.onSurfaceVariant.copy(alpha = .75f))
                }
                Spacer(Modifier.height(3.dp))
                androidx.compose.material3.Text(text, color = colors.onSurface, fontSize = textSize, lineHeight = lineHeight,
                    maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    @Composable
    fun PictureCard(label: String, height: Dp, modifier: Modifier = Modifier, photo: Boolean = false) {
        val top = if (photo) Color(0xFF7FB3D5) else lerp(colors.primary, colors.surface, .55f)
        val bottom = if (photo) Color(0xFFF5CBA7) else lerp(colors.tertiary, colors.surface, .65f)
        Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(top, bottom))), contentAlignment = Alignment.BottomStart) {
            // 截图：画几条横线当成截下来的聊天；照片：一块天空和沙滩的渐变。
            if (!photo) Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(.7f, .45f, .8f, .5f).forEach { w ->
                    Box(Modifier.fillMaxWidth(w).height(8.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = .55f)))
                }
            }
            com.kingzcheung.xime.ui.i18n.Text(label, Modifier.padding(6.dp).clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = .35f)).padding(horizontal = 4.dp, vertical = 1.dp),
                color = Color.White, fontSize = 10.sp)
        }
    }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(panel)
        .border(.5.dp, outline, RoundedCornerShape(16.dp)).padding(8.dp)
        .semantics { contentDescription = "剪贴板预览" }.testTag("clipboard-live-preview"),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 顶栏：统一极简键帽导航条 + 高对比胶囊分类。
        Row(Modifier.fillMaxWidth().keycap(11.dp).padding(horizontal = 5.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically) {
            listOf("全部", "文字", "链接", "图片").forEachIndexed { i, tab ->
                val on = i == 0
                com.kingzcheung.xime.ui.i18n.Text(tab, Modifier.clip(RoundedCornerShape(7.dp))
                    .background(if (on) colors.onSurface else Color.Transparent)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                    color = if (on) colors.surface else colors.onSurfaceVariant, fontSize = 11.5.sp,
                    fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
            }
            Spacer(Modifier.weight(1f))
            listOf(if (list) Icons.Outlined.GridView else Icons.Outlined.ViewAgenda, Icons.Outlined.Search,
                Icons.Outlined.Add, Icons.Outlined.MoreHoriz).forEach {
                Icon(it, null, Modifier.padding(horizontal = 3.dp).size(14.dp), tint = colors.onSurfaceVariant)
            }
        }
        TextCard("收货地址：上海市徐汇区漕溪北路 88 号", pinned = true, maxLines = 1)
        val long = "明天下午三点在三楼会议室开会，记得带上周的数据和打印好的方案，会后一起去吃饭，地点我再发你。"
        val link = "https://github.com/iamkui/Wright"
        val showPhoto = recentImages == ClipboardRecentImages.WITH_PHOTOS
        if (list) {
            TextCard(long, time = "2分钟前")
            TextCard(link, tagIcon = Icons.Outlined.Link, tagLabel = "链接", time = "5分钟前")
            if (recentImages != ClipboardRecentImages.OFF) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PictureCard("截图", 64.dp, Modifier.width(64.dp))
                if (showPhoto) PictureCard("照片", 64.dp, Modifier.width(64.dp), photo = true)
            }
            TextCard("验证码 482916，5 分钟内有效", time = "12分钟前")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextCard(long, time = "2分钟前")
                    TextCard("验证码 482916，5 分钟内有效", time = "12分钟前")
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextCard(link, tagIcon = Icons.Outlined.Link, tagLabel = "链接", time = "5分钟前")
                    if (recentImages != ClipboardRecentImages.OFF) PictureCard("截图", 120.dp)
                    if (showPhoto) PictureCard("照片", 72.dp, photo = true)
                }
            }
        }
    }
}

private const val PreviewRecordsHeightDp = 220f
