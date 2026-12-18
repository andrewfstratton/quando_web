package dev.quando.client.seams

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent

/**
 * Android implementation of [GamepadSource] using [InputManager] and gamepad [KeyEvent] mapping.
 */
actual class GamepadSource actual constructor(private val listener: GamepadListener) {
    private var inputManager: InputManager? = null
    private var listenerRegistered = false

    private val deviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            listener.onConnected(deviceId)
        }

        override fun onInputDeviceRemoved(deviceId: Int) {
            listener.onDisconnected(deviceId)
        }

        override fun onInputDeviceChanged(deviceId: Int) {}
    }

    actual fun start() {
        try {
            val context = AndroidContext.applicationContext
            inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
            inputManager?.registerInputDeviceListener(deviceListener, null)
            listenerRegistered = true
        } catch (_: Exception) {
        }
    }

    actual fun stop() {
        if (listenerRegistered) {
            try {
                inputManager?.unregisterInputDeviceListener(deviceListener)
            } catch (_: Exception) {
            }
            listenerRegistered = false
        }
        inputManager = null
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_GAMEPAD) &&
            !event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            return false
        }
        val buttonIndex = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> 0
            KeyEvent.KEYCODE_BUTTON_B -> 1
            KeyEvent.KEYCODE_BUTTON_X -> 2
            KeyEvent.KEYCODE_BUTTON_Y -> 3
            KeyEvent.KEYCODE_BUTTON_L1 -> 4
            KeyEvent.KEYCODE_BUTTON_R1 -> 5
            KeyEvent.KEYCODE_BUTTON_L2 -> 6
            KeyEvent.KEYCODE_BUTTON_R2 -> 7
            KeyEvent.KEYCODE_BUTTON_SELECT -> 8
            KeyEvent.KEYCODE_BUTTON_START -> 9
            KeyEvent.KEYCODE_BUTTON_THUMBL -> 10
            KeyEvent.KEYCODE_BUTTON_THUMBR -> 11
            KeyEvent.KEYCODE_DPAD_UP -> 12
            KeyEvent.KEYCODE_DPAD_DOWN -> 13
            KeyEvent.KEYCODE_DPAD_LEFT -> 14
            KeyEvent.KEYCODE_DPAD_RIGHT -> 15
            KeyEvent.KEYCODE_BUTTON_MODE -> 16
            else -> -1
        }
        if (buttonIndex >= 0) {
            val deviceId = event.deviceId
            if (event.action == KeyEvent.ACTION_DOWN) {
                listener.onButtonDown(deviceId, buttonIndex)
                return true
            } else if (event.action == KeyEvent.ACTION_UP) {
                listener.onButtonUp(deviceId, buttonIndex)
                return true
            }
        }
        return false
    }
}
