package com.github.gezimos.inkos.ui.keyboard

import android.view.KeyEvent

/**
 * Pure-Kotlin logical key abstraction for physical keyboards, D-Pads, and e-ink page keys.
 * Kept decoupled from Android's KeyEvent runtime so keyboard navigation controllers can be
 * exhaustively tested on the JVM.
 */
enum class NavKey {
    UP,
    DOWN,
    LEFT,
    RIGHT,
    ENTER,
    SPACE,
    TAB,
    ESCAPE,
    PAGE_UP,
    PAGE_DOWN,
    VOLUME_UP,
    VOLUME_DOWN,
    DELETE,
    SLASH,
    LEFT_BRACKET,
    RIGHT_BRACKET,
    F5,
    LETTER_C,
    LETTER_E,
    LETTER_F,
    LETTER_O,
    LETTER_R,
    LETTER_S,
    OTHER
}

data class KeyboardInput(
    val key: NavKey,
    val shift: Boolean = false,
    val ctrl: Boolean = false,
    val alt: Boolean = false
)

object AndroidNavKeyMapper {
    fun fromKeyEvent(keyCode: Int, event: KeyEvent): KeyboardInput {
        val navKey = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> NavKey.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> NavKey.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> NavKey.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> NavKey.RIGHT
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER -> NavKey.ENTER
            KeyEvent.KEYCODE_SPACE -> NavKey.SPACE
            KeyEvent.KEYCODE_TAB -> NavKey.TAB
            KeyEvent.KEYCODE_ESCAPE -> NavKey.ESCAPE
            KeyEvent.KEYCODE_PAGE_UP -> NavKey.PAGE_UP
            KeyEvent.KEYCODE_PAGE_DOWN -> NavKey.PAGE_DOWN
            KeyEvent.KEYCODE_VOLUME_UP -> NavKey.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> NavKey.VOLUME_DOWN
            KeyEvent.KEYCODE_DEL,
            KeyEvent.KEYCODE_FORWARD_DEL -> NavKey.DELETE
            KeyEvent.KEYCODE_SLASH -> NavKey.SLASH
            KeyEvent.KEYCODE_LEFT_BRACKET -> NavKey.LEFT_BRACKET
            KeyEvent.KEYCODE_RIGHT_BRACKET -> NavKey.RIGHT_BRACKET
            KeyEvent.KEYCODE_F5 -> NavKey.F5
            KeyEvent.KEYCODE_C -> NavKey.LETTER_C
            KeyEvent.KEYCODE_E -> NavKey.LETTER_E
            KeyEvent.KEYCODE_F -> NavKey.LETTER_F
            KeyEvent.KEYCODE_O -> NavKey.LETTER_O
            KeyEvent.KEYCODE_R -> NavKey.LETTER_R
            KeyEvent.KEYCODE_S -> NavKey.LETTER_S
            else -> {
                val unicode = event.unicodeChar.toChar()
                when (unicode) {
                    '/' -> NavKey.SLASH
                    '[' -> NavKey.LEFT_BRACKET
                    ']' -> NavKey.RIGHT_BRACKET
                    else -> NavKey.OTHER
                }
            }
        }
        return KeyboardInput(
            key = navKey,
            shift = event.isShiftPressed,
            ctrl = event.isCtrlPressed,
            alt = event.isAltPressed
        )
    }
}
