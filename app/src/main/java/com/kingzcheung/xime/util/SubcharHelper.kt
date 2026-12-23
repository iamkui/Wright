package com.kingzcheung.xime.util

import android.content.Context
import android.util.Log

object SubcharHelper {
    private const val TAG = "SubcharHelper"
    private const val SUBCHAR_DIR = "subchar"
    
    @Volatile
    private var availableSvgs: Set<String> = emptySet()

    @Volatile
    var isInitialized: Boolean = false
        private set

    fun init(context: Context) {
        if (isInitialized) return
        try {
            val files = context.assets.list(SUBCHAR_DIR) ?: emptyArray()
            availableSvgs = files
                .filter { it.endsWith(".svg") }
                .map { it.removeSuffix(".svg") }
                .toSet()
            isInitialized = true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to list subchar directory: ${e.message}")
            availableSvgs = emptySet()
        }
    }
    
    fun hasSvg(char: String): Boolean {
        return availableSvgs.contains(char)
    }
    
    fun getSvgPath(char: String): String? {
        return if (hasSvg(char)) "$SUBCHAR_DIR/$char.svg" else null
    }
    
    fun parseSwipeDownText(text: String): List<CharInfo> {
        return text.map { char ->
            CharInfo(
                char = char.toString(),
                hasSvg = hasSvg(char.toString())
            )
        }
    }
    
    fun getCharsWithSvg(text: String): List<String> {
        return text.filter { hasSvg(it.toString()) }.map { it.toString() }
    }
    
    fun getCharsWithoutSvg(text: String): String {
        return text.filter { !hasSvg(it.toString()) }
    }
}

data class CharInfo(
    val char: String,
    val hasSvg: Boolean
)