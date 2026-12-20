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
            KeyEvent.VK_A -> 0
            KeyEvent.VK_B -> 1
            KeyEvent.VK_X -> 2
            KeyEvent.VK_Y -> 3
            KeyEvent.VK_L -> 4
            KeyEvent.VK_R -> 5
            KeyEvent.VK_PAGE_UP -> 6
            KeyEvent.VK_PAGE_DOWN -> 7
            KeyEvent.VK_BACK_SPACE -> 8
            KeyEvent.VK_ENTER -> 9
            KeyEvent.VK_UP -> 12
            KeyEvent.VK_DOWN -> 13
            KeyEvent.VK_LEFT -> 14
            KeyEvent.VK_RIGHT -> 15
            else -> -1
        }
    }
}
