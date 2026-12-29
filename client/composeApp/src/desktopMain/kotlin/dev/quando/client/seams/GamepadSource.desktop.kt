package dev.quando.client.seams

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Structure
import java.util.concurrent.atomic.AtomicBoolean

interface XInputLibrary : Library {
    companion object {
        val INSTANCE: XInputLibrary by lazy {
            try {
                Native.load("xinput1_4", XInputLibrary::class.java)
            } catch (_: Throwable) {
                try {
                    Native.load("xinput9_1_0", XInputLibrary::class.java)
                } catch (_: Throwable) {
                    Native.load("xinput1_3", XInputLibrary::class.java)
                }
            }
        }
    }

    fun XInputGetState(dwUserIndex: Int, pState: XINPUT_STATE): Int
}

@Structure.FieldOrder("wButtons", "bLeftTrigger", "bRightTrigger", "sThumbLX", "sThumbLY", "sThumbRX", "sThumbRY")
class XINPUT_GAMEPAD : Structure() {
    @JvmField var wButtons: Short = 0
    @JvmField var bLeftTrigger: Byte = 0
    @JvmField var bRightTrigger: Byte = 0
    @JvmField var sThumbLX: Short = 0
    @JvmField var sThumbLY: Short = 0
    @JvmField var sThumbRX: Short = 0
    @JvmField var sThumbRY: Short = 0
}

@Structure.FieldOrder("dwPacketNumber", "Gamepad")
class XINPUT_STATE : Structure() {
    @JvmField var dwPacketNumber: Int = 0
    @JvmField var Gamepad: XINPUT_GAMEPAD = XINPUT_GAMEPAD()
}

actual class GamepadSource actual constructor(private val listener: GamepadListener) {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null

    actual fun start() {
        if (!running.compareAndSet(false, true)) return
        val t = Thread(Runnable {
            var connected = false
            val state = XINPUT_STATE()
            val currentlyPressed = mutableSetOf<Int>()

            while (running.get()) {
                try {
                    val lib = XInputLibrary.INSTANCE
                    val result = lib.XInputGetState(0, state)
                    val isConnected = (result == 0) // ERROR_SUCCESS

                    if (isConnected != connected) {
                        connected = isConnected
                        if (connected) {
                            listener.onConnected(0)
                        } else {
                            currentlyPressed.clear()
                            listener.onDisconnected(0)
                        }
                    }

                    if (connected) {
                        state.read()
                        val buttons = state.Gamepad.wButtons.toInt()
                        val lt = state.Gamepad.bLeftTrigger.toInt() and 0xFF
                        val rt = state.Gamepad.bRightTrigger.toInt() and 0xFF

                        val buttonMap = mapOf(
                            0 to ((buttons and 0x1000) != 0), // A
                            1 to ((buttons and 0x2000) != 0), // B
                            2 to ((buttons and 0x4000) != 0), // X
                            3 to ((buttons and 0x8000) != 0), // Y
                            4 to ((buttons and 0x0100) != 0), // L1
                            5 to ((buttons and 0x0200) != 0), // R1
                            6 to (lt > 128),                    // L2
                            7 to (rt > 128),                    // R2
                            8 to ((buttons and 0x0020) != 0), // Select
                            9 to ((buttons and 0x0010) != 0), // Start
                            10 to ((buttons and 0x0040) != 0), // L3
                            11 to ((buttons and 0x0080) != 0), // R3
                            12 to ((buttons and 0x0001) != 0), // Up
                            13 to ((buttons and 0x0002) != 0), // Down
                            14 to ((buttons and 0x0004) != 0), // Left
                            15 to ((buttons and 0x0008) != 0), // Right
                            16 to ((buttons and 0x0400) != 0)  // Home
                        )

                        for ((btnIdx, isPressed) in buttonMap) {
                            if (isPressed) {
                                if (currentlyPressed.add(btnIdx)) {
                                    listener.onButtonDown(0, btnIdx)
                                }
                            } else {
                                if (currentlyPressed.remove(btnIdx)) {
                                    listener.onButtonUp(0, btnIdx)
                                }
                            }
                        }
                    }

                    Thread.sleep(16)
                } catch (_: Throwable) {
                    try { Thread.sleep(2000) } catch (_: Exception) {}
                }
            }
        })
        t.name = "XInputPollThread"
        t.isDaemon = true
        t.start()
        this.worker = t
    }

    actual fun stop() {
        running.set(false)
        worker?.interrupt()
        worker = null
    }
}
