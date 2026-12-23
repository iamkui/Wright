package com.kingzcheung.xime.ui.theme

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kingzcheung.xime.settings.SettingsPreferences
import com.kingzcheung.xime.platform.AndroidPlatform

object IconAppearance {
    const val KEY_STYLE = "cyime_icon_style"
    const val KEY_LINKED = "cyime_icon_linked"
    const val KEY_FRAMED = "cyime_icon_framed"
    const val KEY_FOLLOW_THEME = "cyime_icon_follow_theme"
    var framed by mutableStateOf(true)
        private set
    /** 桌面图标改用键盘主题色的折面图标（带底板）；关闭时回到所选样式。 */
    var followTheme by mutableStateOf(false)
        private set
    var selected by mutableStateOf(VisualStyle.ORIGINAL)
        private set
    var linked by mutableStateOf(true)
        private set
    val effective: VisualStyle get() = if (linked) VisualStyles.current else selected

    fun reload(context: Context) {
        val prefs = SettingsPreferences.getPrefsPublic(context)
        linked = prefs.getBoolean(KEY_LINKED, true)
        framed = prefs.getBoolean(KEY_FRAMED, true)
        followTheme = prefs.getBoolean(KEY_FOLLOW_THEME, false)
        selected = VisualStyle.fromId(prefs.getString(KEY_STYLE, SettingsPreferences.getVisualStyle(context).id))
    }

    fun setKeyboardStyle(context: Context, style: VisualStyle) {
        reload(context)
        if (linked) LauncherIcons.apply(context, style)
        val editor = SettingsPreferences.getPrefsPublic(context).edit().putString(SettingsPreferences.KEY_VISUAL_STYLE, style.id)
        if (linked) { editor.putString(KEY_STYLE, style.id); selected = style }
        // 图标可以是玻璃、毛玻璃；键盘材质只画还在提供的三种。
        VisualStyles.current = VisualStyle.forKeyboard(style)
        editor.apply()
    }

    fun setIconStyle(context: Context, style: VisualStyle) {
        reload(context)
        if (linked) setKeyboardStyle(context, style) else {
            LauncherIcons.apply(context, style)
            selected = style
            SettingsPreferences.getPrefsPublic(context).edit().putString(KEY_STYLE, style.id).apply()
        }
    }

    fun setLinked(context: Context, value: Boolean) {
        val prefs = SettingsPreferences.getPrefsPublic(context)
        // Enabling the binding adopts the visible keyboard style; disabling keeps the visible pair.
        val icon = if (value) SettingsPreferences.getVisualStyle(context) else effective
        LauncherIcons.apply(context, icon)
        selected = icon
        linked = value
        prefs.edit().putBoolean(KEY_LINKED, value).putString(KEY_STYLE, icon.id).apply()
    }

    fun setFramed(context: Context, value: Boolean) {
        reload(context)
        LauncherIcons.apply(context, effective, value)
        framed = value
        SettingsPreferences.getPrefsPublic(context).edit().putBoolean(KEY_FRAMED, value).apply()
    }

    fun setFollowTheme(context: Context, value: Boolean) {
        reload(context)
        followTheme = value
        SettingsPreferences.getPrefsPublic(context).edit().putBoolean(KEY_FOLLOW_THEME, value).apply()
        LauncherIcons.apply(context, effective)
    }

    /**
     * 桌面图标三选一（用户 11-01）：只改和原来不同的那个值，少触发一次桌面刷新。
     * 原来两个开关的值照旧存着，见 [DesktopIconChoice.stored]。
     */
    fun setChoice(context: Context, choice: DesktopIconChoice) {
        reload(context)
        val (follow, link) = choice.stored(linked)
        if (link != linked) setLinked(context, link)
        if (follow != followTheme) setFollowTheme(context, follow)
    }

    /** 换键盘主题后：跟随主题时换桌面图标。 */
    fun onKeyboardThemeChanged(context: Context, themeId: String) {
        reload(context)
        if (followTheme) runCatching { LauncherIcons.apply(context, effective, themeId = themeId) }
    }
}

/**
 * 桌面图标三选一（用户 11-01：「同步图标与视觉样式」「桌面图标跟随主题色」两个开关合成一个选择）。
 * 存的仍是原来两个值，老用户不用迁移：跟随主题色优先（原来它开着时另一个不起作用）。
 */
enum class DesktopIconChoice(val label: String) {
    THEME("跟随主题色"), VISUAL_STYLE("跟随视觉样式"), CUSTOM("自己选");

    /** 写回（跟随主题色，同步视觉样式）；选跟随主题色时不动「同步」，切回来还是原来那种。 */
    fun stored(linked: Boolean): Pair<Boolean, Boolean> = when (this) {
        THEME -> true to linked
        VISUAL_STYLE -> false to true
        CUSTOM -> false to false
    }

    companion object {
        fun of(followTheme: Boolean, linked: Boolean): DesktopIconChoice = when {
            followTheme -> THEME
            linked -> VISUAL_STYLE
            else -> CUSTOM
        }
    }
}

/** 键盘主题 → 桌面图标配色（与 IconLab designs/cyime-caption.json 的配色同名）。 */
object ThemeIconColors {
    val ids = listOf("lavender", "softblue", "sakura", "sunset", "aurora", "mint", "cream", "desert", "mono")

    fun forTheme(themeId: String): String = when (themeId) {
        SoftBlueTheme.ID -> "softblue"
        PureBlackTheme.ID, TransparentGlassTheme.ID -> "mono"
        "sakura_pink" -> "sakura"
        "sunset_gradient" -> "sunset"
        "aurora_gradient" -> "aurora"
        "mint_green" -> "mint"
        "cream_beige" -> "cream"
        "olivcelso_desert" -> "desert"
        CustomImageTheme.ID -> forTheme(CustomImageTheme.baseThemeId)
        else -> "lavender"
    }
}

object LauncherIcons {
    fun component(context: Context, style: VisualStyle, framed: Boolean = IconAppearance.framed) = ComponentName(context.packageName,
        "com.kingzcheung.xime.launcher.Icon" + style.id.replaceFirstChar { it.uppercaseChar() } + if (framed) "" else "Bare")

    fun themeComponent(context: Context, color: String) = ComponentName(context.packageName,
        "com.kingzcheung.xime.launcher.IconTheme" + color.replaceFirstChar { it.uppercaseChar() })

    fun activeComponent(
        context: Context,
        style: VisualStyle,
        framed: Boolean = IconAppearance.framed,
        themeId: String = com.kingzcheung.xime.settings.SettingsPreferences.getKeyboardTheme(context),
    ): ComponentName =
        if (IconAppearance.followTheme) themeComponent(context, ThemeIconColors.forTheme(themeId))
        else component(context, style, framed)

    fun apply(context: Context, style: VisualStyle, framed: Boolean = IconAppearance.framed,
              themeId: String = com.kingzcheung.xime.settings.SettingsPreferences.getKeyboardTheme(context)) {
        // 已移除桌面图标入口，不再操作 PackageManager 组件开关。
    }
}
