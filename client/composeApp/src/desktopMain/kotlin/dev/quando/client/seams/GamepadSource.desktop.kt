package dev.quando.client.seams

import net.java.games.input.Controller
import net.java.games.input.ControllerEnvironment
import net.java.games.input.Event
import java.util.concurrent.atomic.AtomicBoolean

actual class GamepadSource actual constructor(private val listener: GamepadListener) {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null

    actual fun start() {
        if (!running.compareAndSet(false, true)) return
        val t = Thread(Runnable {
            var activeControllers = emptyList<Controller>()
            var lastConnectedSet = setOf<String>()

            while (running.get()) {
                try {
                    val environment = ControllerEnvironment.getDefaultEnvironment()
                    val controllers = environment.controllers?.filter {
                        it.type == Controller.Type.GAMEPAD || it.type == Controller.Type.JOYSTICK || it.type == Controller.Type.STICK
                    } ?: emptyList()

                    val currentNames = controllers.map { it.name }.toSet()
                    if (currentNames != lastConnectedSet) {
                        lastConnectedSet = currentNames
                        controllers.forEachIndexed { index, _ ->
                            listener.onConnected(index)
                        }
                    }
                    activeControllers = controllers

                    for ((index, controller) in activeControllers.withIndex()) {
                        if (controller.poll()) {
                            val queue = controller.queue
                            val event = Event()
                            while (queue.getNextDataEvent(event)) {
                                val component = event.component
                                val value = event.value
                                val buttonIndex = mapComponentToButtonIndex(component.name)
                                if (buttonIndex >= 0) {
                                    if (value > 0.5f) {
                                        listener.onButtonDown(index, buttonIndex)
                                    } else {
                                        listener.onButtonUp(index, buttonIndex)
                                    }
                                }
                            }
                        }
                    }
                    Thread.sleep(16)
                } catch (_: Exception) {
                    try { Thread.sleep(2000) } catch (_: Exception) {}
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
        worker?.interrupt()
        worker = null
    }

    private fun mapComponentToButtonIndex(name: String): Int {
        val lower = name.lowercase()
        return when {
            "0" in lower || "button 0" in lower || "a" in lower -> 0
            "1" in lower || "button 1" in lower || "b" in lower -> 1
            "2" in lower || "button 2" in lower || "x" in lower -> 2
            "3" in lower || "button 3" in lower || "y" in lower -> 3
            "4" in lower || "button 4" in lower || "l1" in lower || "lb" in lower -> 4
            "5" in lower || "button 5" in lower || "r1" in lower || "rb" in lower -> 5
            "6" in lower || "button 6" in lower || "l2" in lower || "lt" in lower -> 6
            "7" in lower || "button 7" in lower || "r2" in lower || "rt" in lower -> 7
            "8" in lower || "button 8" in lower || "select" in lower || "back" in lower -> 8
            "9" in lower || "button 9" in lower || "start" in lower || "menu" in lower -> 9
            "10" in lower || "button 10" in lower || "l3" in lower -> 10
            "11" in lower || "button 11" in lower || "r3" in lower -> 11
            "up" in lower || "hat up" in lower -> 12
            "down" in lower || "hat down" in lower -> 13
            "left" in lower || "hat left" in lower -> 14
            "right" in lower || "hat right" in lower -> 15
            "mode" in lower || "guide" in lower || "home" in lower -> 16
            else -> -1
        }
    }
}
