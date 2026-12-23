package com.kingzcheung.xime.settings

import android.content.SharedPreferences

/** 键面光效只有一个选择。旧版允许单独开炫光，读取时不改写原来的底色设置。 */
enum class KeyFaceLight(val highlight: Boolean, val glow: Boolean) {
    OFF(false, false), HIGHLIGHT(true, false), GLOW(true, true);

    companion object {
        fun from(highlight: Boolean, glow: Boolean) = when {
            glow -> GLOW
            highlight -> HIGHLIGHT
            else -> OFF
        }
    }
}

/** 键面炫光样式（需「键面光效」选「炫光」时生效）。 */
enum class KeyGlowStyle(val id: String, val label: String, val description: String) {
    RIPPLE("ripple", "水波涟漪", "从落点向外柔和扩散一圈径向光波"),
    EDGE_SWEEP("edge_sweep", "流光描边", "沿键帽圆角快速扫过一圈细腻流光边框"),
    SPOTLIGHT("spotlight", "柔焦聚光", "手指落点亮起无硬边的柔和背光聚光灯"),
    SHEEN("sheen", "顶部高光扫过", "45° 斜向陶瓷/金属高光带从键面掠过"),
    INK_BLOOM("ink_bloom", "水墨晕染", "从落点柔和晕开墨韵与微朱红光边"),
    SQUARES("squares", "旋转方块", "经典炫光方块粒子");

    companion object {
        fun fromId(id: String?): KeyGlowStyle = entries.firstOrNull { it.id == id } ?: EDGE_SWEEP
    }
}

/** 键帽物理动效样式（需开启「键帽动效」时生效）。 */
enum class KeyMotionStyle(val id: String, val label: String, val description: String) {
    TACTILE("tactile", "机械下沉", "按下微沉 + 极微幅收缩，抬手干脆阻尼回弹"),
    SPRING("spring", "果冻弹性", "按下横向微扁，松手带 Q 弹过冲回位"),
    TILT_3D("tilt3d", "落点微倾 3D", "随手指点击偏左/右/上/下产生真实 3D 微倾"),
    SCALE("scale", "等比缩放", "经典键帽等比缩放回弹");

    companion object {
        fun fromId(id: String?): KeyMotionStyle = entries.firstOrNull { it.id == id } ?: TACTILE
    }
}

/** Independent effects, with a read-only fallback for the former combined switch. */
object KeyEffectPreferences {
    // 旧版本总是画按压底色。老用户未选新档位时保持原来的显示。
    const val HIGHLIGHT = "key_press_highlight"
    fun highlightEnabled(prefs: SharedPreferences): Boolean = prefs.getBoolean(HIGHLIGHT, true)

    const val GLOW = "key_glow_enabled"
    const val ANIMATION = "key_animation_enabled"
    const val GLOW_STYLE = "key_glow_style"
    const val MOTION_STYLE = "key_motion_style"

    fun glowEnabled(prefs: SharedPreferences): Boolean = prefs.getBoolean(GLOW, false)

    fun animationEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(ANIMATION, glowEnabled(prefs))

    fun glowStyle(prefs: SharedPreferences): KeyGlowStyle =
        KeyGlowStyle.fromId(prefs.getString(GLOW_STYLE, null))

    fun setGlowStyle(prefs: SharedPreferences, style: KeyGlowStyle) {
        prefs.edit().putString(GLOW_STYLE, style.id).apply()
    }

    fun motionStyle(prefs: SharedPreferences): KeyMotionStyle =
        KeyMotionStyle.fromId(prefs.getString(MOTION_STYLE, null))

    fun setMotionStyle(prefs: SharedPreferences, style: KeyMotionStyle) {
        prefs.edit().putString(MOTION_STYLE, style.id).apply()
    }

    fun setFaceLight(prefs: SharedPreferences, light: KeyFaceLight) {
        // 老版回弹跟随炫光，先记住当前回弹值，切换光效才不会改变键帽动作。
        prefs.edit().putBoolean(ANIMATION, animationEnabled(prefs))
            .putBoolean(HIGHLIGHT, light.highlight)
            .putBoolean(GLOW, light.glow).apply()
    }

    fun setGlowEnabled(prefs: SharedPreferences, enabled: Boolean) {
        // Freeze the old animation value before changing the legacy combined switch.
        prefs.edit().putBoolean(ANIMATION, animationEnabled(prefs))
            .putBoolean(GLOW, enabled).apply()
    }

    fun setAnimationEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(ANIMATION, enabled).apply()
    }

    /**
     * 候选出现动效（默认关，他 12-13「打字出来候选之后的晃动…默认关掉」）：工具栏和候选互换、实体键盘候选条换一批时，
     * 新内容从下方 8dp 滑上来并淡入（1.16.10 起 cySwapFadeIn 加了位移），连续打字看着像在晃。关着时直接换，不动。
     */
    const val CANDIDATE_MOTION = "candidate_motion_enabled"
    fun candidateMotionEnabled(prefs: SharedPreferences): Boolean = prefs.getBoolean(CANDIDATE_MOTION, false)
    fun setCandidateMotionEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(CANDIDATE_MOTION, enabled).apply()
    }
}
