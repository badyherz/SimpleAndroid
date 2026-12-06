package com.simpleandroid.travellogcompanion.ui

import androidx.compose.runtime.compositionLocalOf
import com.simpleandroid.travellogcompanion.data.LanguageManager

/**
 * The texts of the chosen language. A new instance is made whenever the language changes, so every screen
 * that reads texts through it is drawn again.
 */
class Tr(private val manager: LanguageManager, val language: String) {
    operator fun invoke(key: String, vararg values: Pair<String, Any?>): String =
        manager.translate(key, values.toMap())
}

val LocalTr = compositionLocalOf<Tr> { error("no texts provided") }
