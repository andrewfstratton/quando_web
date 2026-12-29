package dev.quando.client.seams

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent

/**
 * Android implementation of [GamepadSource] using [InputManager] and gamepad [KeyEvent] and [MotionEvent] mapping.
 */
actual class GamepadSource actual constructor(private val listener: GamepadListener) {
    private var inputManager: InputManager? = null
    private var listenerRegistered = false
    private val activeButtons = mutableMapOf<Int, MutableSet<Int>>() // deviceId -> set of active button indices
    private val hatState = mutableMapOf<Int, Pair<Int, Int>>() // deviceId -> (hatXDir, hatYDir)

    private val deviceListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            listener.onConnected(deviceId)
        }

        override fun onInputDeviceRemoved(deviceId: Int) {
            activeButtons.remove(deviceId)?.let { pressed ->
                for (btnIdx in pressed) {
                    listener.onButtonUp(deviceId, btnIdx)
                }
            }
            hatState.remove(deviceId)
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
            activeInstance = this
        } catch (_: Exception) {
        }
    }

    actual fun stop() {
        if (activeInstance == this) {
            activeInstance = null
        }
        for ((deviceId, pressed) in activeButtons) {
            for (btnIdx in pressed) {
                listener.onButtonUp(deviceId, btnIdx)
            }
        }
        activeButtons.clear()
        hatState.clear()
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
            !event.isFromSource(InputDevice.SOURCE_JOYSTICK) &&
            !event.isFromSource(InputDevice.SOURCE_DPAD)) {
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
            val pressedSet = activeButtons.getOrPut(deviceId) { mutableSetOf() }
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (pressedSet.add(buttonIndex)) {
                    listener.onButtonDown(deviceId, buttonIndex)
                }
                return true
            } else if (event.action == KeyEvent.ACTION_UP) {
                if (pressedSet.remove(buttonIndex)) {
                    listener.onButtonUp(deviceId, buttonIndex)
                }
                return true
            }
        }
        return false
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_GAMEPAD) &&
            !event.isFromSource(InputDevice.SOURCE_JOYSTICK) &&
            !event.isFromSource(InputDevice.SOURCE_DPAD)) {
            return false
        }
        val deviceId = event.deviceId
        val pressedSet = activeButtons.getOrPut(deviceId) { mutableSetOf() }

        // D-pad Hat axes (HAT_X, HAT_Y)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val xDir = when {
            hatX < -0.5f -> -1 // Left
            hatX > 0.5f -> 1   // Right
            else -> 0
        }
        val yDir = when {
            hatY < -0.5f -> -1 // Up
            hatY > 0.5f -> 1   // Down
            else -> 0
        }

        val (prevX, prevY) = hatState[deviceId] ?: (0 to 0)
        if (xDir != prevX || yDir != prevY) {
            hatState[deviceId] = xDir to yDir
            // Left / Right updates
            val leftBtn = 14
            val rightBtn = 15
            if (prevX == -1) { pressedSet.remove(leftBtn); listener.onButtonUp(deviceId, leftBtn) }
            if (prevX == 1) { pressedSet.remove(rightBtn); listener.onButtonUp(deviceId, rightBtn) }
            if (xDir == -1) { if (pressedSet.add(leftBtn)) listener.onButtonDown(deviceId, leftBtn) }
            if (xDir == 1) { if (pressedSet.add(rightBtn)) listener.onButtonDown(deviceId, rightBtn) }

            // Up / Down updates
            val upBtn = 12
            val downBtn = 13
            if (prevY == -1) { pressedSet.remove(upBtn); listener.onButtonUp(deviceId, upBtn) }
            if (prevY == 1) { pressedSet.remove(downBtn); listener.onButtonUp(deviceId, downBtn) }
            if (yDir == -1) { if (pressedSet.add(upBtn)) listener.onButtonDown(deviceId, upBtn) }
            if (yDir == 1) { if (pressedSet.add(downBtn)) listener.onButtonDown(deviceId, downBtn) }
        }

        // Analog triggers L2 / R2 (AXIS_LTRIGGER, AXIS_RTRIGGER, AXIS_BRAKE, AXIS_GAS)
        val lTrigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)
        )
        val rTrigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)
        )
        val l2Btn = 6
        val r2Btn = 7
        val l2Pressed = lTrigger > 0.5f
        val r2Pressed = rTrigger > 0.5f

        if (l2Pressed != pressedSet.contains(l2Btn)) {
            if (l2Pressed) {
                pressedSet.add(l2Btn)
                listener.onButtonDown(deviceId, l2Btn)
            } else {
                pressedSet.remove(l2Btn)
                listener.onButtonUp(deviceId, l2Btn)
            }
        }
        if (r2Pressed != pressedSet.contains(r2Btn)) {
            if (r2Pressed) {
                pressedSet.add(r2Btn)
                listener.onButtonDown(deviceId, r2Btn)
            } else {
                pressedSet.remove(r2Btn)
                listener.onButtonUp(deviceId, r2Btn)
            }
        }

        return true
    }

    companion object {
        private var activeInstance: GamepadSource? = null

        fun dispatchKeyEvent(event: KeyEvent): Boolean {
            return activeInstance?.handleKeyEvent(event) == true
        }

        fun dispatchMotionEvent(event: MotionEvent): Boolean {
            return activeInstance?.handleMotionEvent(event) == true
        }
    }
}
