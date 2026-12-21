package dev.quando.client.seams

import java.util.concurrent.atomic.AtomicBoolean

actual class GamepadSource actual constructor(listener: GamepadListener) {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null

    actual fun start() {
        if (!running.compareAndSet(false, true)) return
        val t = Thread(Runnable {
            while (running.get()) {
                try {
                    Thread.sleep(100)
                } catch (_: Exception) {
                }
            }
        })
        t.name = "GamepadPollThread"
        t.isDaemon = true
        t.start()
        this.worker = t
    }

    actual fun stop() {
        running.set(false)
        this.worker = null
    }
}
