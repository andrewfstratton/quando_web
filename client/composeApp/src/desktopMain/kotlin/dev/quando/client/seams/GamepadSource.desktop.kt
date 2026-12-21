package dev.quando.client.seams

import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent
import java.util.concurrent.atomic.AtomicBoolean

actual class GamepadSource actual constructor(private val listener: GamepadListener) {
    private val running = AtomicBoolean(false)
    private val dispatcher = java.awt.KeyEventDispatcher { event ->
        if (running.get() && (event.id == KeyEvent.KEY_PRESSED || event.id == KeyEvent.KEY_RELEASED)) {
            val buttonIndex = mapKeyToButtonIndex(event.keyCode)
            if (buttonIndex >= 0) {
                if (event.id == KeyEvent.KEY_PRESSED) {
                    listener.onButtonDown(0, buttonIndex)
                } else {
                    listener.onButtonUp(0, buttonIndex)
                }
                return@KeyEventDispatcher true
            }
        }
        false
    }

    actual fun start() {
        if (!running.compareAndSet(false, true)) return
        listener.onConnected(0)
        try {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher)
        } catch (_: Exception) {}
    }

    actual fun stop() {
        if (running.compareAndSet(true, false)) {
            try {
                KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(dispatcher)
            } catch (_: Exception) {}
            listener.onDisconnected(0)
        }
    }

    private fun mapKeyToButtonIndex(keyCode: Int): Int {
        return when (keyCode) {
            KeyEvent.VK_A, KeyEvent.VK_SPACE -> 0 // A
            KeyEvent.VK_B, KeyEvent.VK_ESCAPE -> 1 // B
            KeyEvent.VK_X -> 2 // X
            KeyEvent.VK_Y -> 3 // Y
            KeyEvent.VK_Q, KeyEvent.VK_L -> 4 // L1
            KeyEvent.VK_E, KeyEvent.VK_R -> 5 // R1
            KeyEvent.VK_Z -> 6 // L2
            KeyEvent.VK_C -> 7 // R2
            KeyEvent.VK_S -> 8 // Select
            KeyEvent.VK_ENTER -> 9 // Start
            KeyEvent.VK_UP -> 12 // Up
            KeyEvent.VK_DOWN -> 13 // Down
            KeyEvent.VK_LEFT -> 14 // Left
            KeyEvent.VK_RIGHT -> 15 // Right
            KeyEvent.VK_H -> 16 // Home
            else -> -1
        }
    }
}
