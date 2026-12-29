package dev.quando.client.control

import dev.quando.client.model.Action
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ButtonBehaviorMachineTest {

    private class RecordingSink : ActionSink {
        val events = mutableListOf<String>()

        override fun press(keys: List<String>) {
            events.add("press:${keys.joinToString(",")}")
        }

        override fun release(keys: List<String>) {
            events.add("release:${keys.joinToString(",")}")
        }

        override fun type(text: String) {
            events.add("type:$text")
        }
    }

    private val sink = RecordingSink()
    private val machine = ButtonBehaviorMachine(sink)

    private fun id(button: Int) = ControlId("landscape", 0, button)

    private fun control(
        button: Int,
        type: String = "key",
        keys: List<String> = emptyList(),
        text: String = "",
        gamepadInput: String? = null,
    ) = ControlDescriptor(id(button), gamepadInput, Action(type, keys, text))

    @Test
    fun keyTapPressesOnDownAndReleasesOnUp() {
        machine.updateControls(listOf(control(0, keys = listOf("Space"))))

        machine.pointerDown(1, id(0))
        machine.pointerUp(1, activated = true)

        assertEquals(listOf("press:Space", "release:Space"), sink.events)
    }

    @Test
    fun keyHoldReleasesOnDragOff() {
        machine.updateControls(listOf(control(0, keys = listOf("Space"))))

        machine.pointerDown(1, id(0))
        machine.pointerUp(1, activated = false)

        assertEquals(listOf("press:Space", "release:Space"), sink.events)
    }

    @Test
    fun keyCancelReleasesHeldKeys() {
        machine.updateControls(listOf(control(0, keys = listOf("Space"))))

        machine.pointerDown(1, id(0))
        machine.pointerCancel(1)

        assertEquals(listOf("press:Space", "release:Space"), sink.events)
    }

    @Test
    fun multiKeyActionDispatchesTheWholeList() {
        machine.updateControls(
            listOf(control(0, keys = listOf("Alt", "Tab", "End")))
        )

        machine.pointerDown(1, id(0))
        machine.pointerUp(1, activated = true)

        assertEquals(
            listOf("press:Alt,Tab,End", "release:Alt,Tab,End"),
            sink.events,
        )
    }

    @Test
    fun secondPressWithSamePointerIdIsIgnored() {
        machine.updateControls(
            listOf(control(0, keys = listOf("a")), control(1, keys = listOf("b")))
        )

        machine.pointerDown(1, id(0))
        machine.pointerDown(1, id(1))

        assertEquals(listOf("press:a"), sink.events)
    }

    @Test
    fun pointerDownOnUnknownControlIsIgnored() {
        machine.updateControls(listOf(control(0, keys = listOf("a"))))

        machine.pointerDown(1, id(9))

        assertEquals(emptyList(), sink.events)
    }

    @Test
    fun togglePressesOnActivatedCompletionAndReleasesWhenToggledOff() {
        machine.updateControls(listOf(control(0, "toggle", keys = listOf("Shift"))))

        machine.pointerDown(1, id(0))
        assertEquals(emptyList(), sink.events)
        machine.pointerUp(1, activated = true)
        assertTrue(machine.isToggledOn(id(0)))
        assertEquals(listOf("press:Shift"), sink.events)

        machine.pointerDown(2, id(0))
        machine.pointerUp(2, activated = true)
        assertFalse(machine.isToggledOn(id(0)))
        assertEquals(listOf("press:Shift", "release:Shift"), sink.events)
    }

    @Test
    fun toggleDragOffLeavesStateUnchanged() {
        machine.updateControls(listOf(control(0, "toggle", keys = listOf("Shift"))))

        machine.pointerDown(1, id(0))
        machine.pointerUp(1, activated = false)
        assertEquals(emptyList(), sink.events)
        assertFalse(machine.isToggledOn(id(0)))

        machine.pointerDown(2, id(0))
        machine.pointerUp(2, activated = true)
        machine.pointerDown(3, id(0))
        machine.pointerUp(3, activated = false)
        assertEquals(listOf("press:Shift"), sink.events)
        assertTrue(machine.isToggledOn(id(0)))
    }

    @Test
    fun typeActionFiresTextOnActivatedCompletion() {
        machine.updateControls(listOf(control(0, "type", text = "hello")))

        machine.pointerDown(1, id(0))
        assertEquals(emptyList(), sink.events)
        machine.pointerUp(1, activated = true)

        assertEquals(listOf("type:hello"), sink.events)
    }

    @Test
    fun typeActionDragOffDoesNothing() {
        machine.updateControls(listOf(control(0, "type", text = "hello")))

        machine.pointerDown(1, id(0))
        machine.pointerUp(1, activated = false)

        assertEquals(emptyList(), sink.events)
    }

    @Test
    fun unknownActionTypeDoesNothing() {
        machine.updateControls(
            listOf(control(0, "macro", keys = listOf("a"), text = "hi"))
        )

        machine.pointerDown(1, id(0))
        machine.pointerUp(1, activated = true)

        assertEquals(emptyList(), sink.events)
    }

    @Test
    fun heldModifierDecoratesOtherKeyDispatches() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("Ctrl")),
                control(1, keys = listOf("b")),
            )
        )

        machine.pointerDown(1, id(0))
        machine.pointerDown(2, id(1))
        machine.pointerUp(2, activated = true)
        machine.pointerUp(1, activated = true)

        assertEquals(
            listOf(
                "press:Ctrl",
                "press:b,Ctrl",
                "release:b,Ctrl",
                "release:Ctrl",
            ),
            sink.events,
        )
    }

    @Test
    fun toggleOnModifierDecoratesLaterDispatches() {
        machine.updateControls(
            listOf(
                control(0, "toggle", keys = listOf("Shift")),
                control(1, keys = listOf("a")),
            )
        )

        machine.pointerDown(1, id(0))
        machine.pointerUp(1, activated = true)
        machine.pointerDown(2, id(1))
        machine.pointerUp(2, activated = true)

        assertEquals(
            listOf("press:Shift", "press:a,Shift", "release:a,Shift"),
            sink.events,
        )
    }

    @Test
    fun duplicateModifierKeysAreDeduplicated() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("Shift")),
                control(1, keys = listOf("shift")),
                control(2, keys = listOf("b")),
            )
        )

        machine.pointerDown(1, id(0))
        machine.pointerDown(2, id(1))
        machine.pointerDown(3, id(2))

        assertEquals(
            listOf("press:Shift", "press:shift,Shift", "press:b,Shift"),
            sink.events,
        )
    }

    @Test
    fun nonModifierKeysDoNotDecorate() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("Tab")),
                control(1, keys = listOf("b")),
            )
        )

        machine.pointerDown(1, id(0))
        machine.pointerDown(2, id(1))

        assertEquals(listOf("press:Tab", "press:b"), sink.events)
    }

    @Test
    fun typeActionIsNotDecoratedByModifiers() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("Ctrl")),
                control(1, "type", text = "hi"),
            )
        )

        machine.pointerDown(1, id(0))
        machine.pointerDown(2, id(1))
        machine.pointerUp(2, activated = true)

        assertEquals(listOf("press:Ctrl", "type:hi"), sink.events)
    }

    @Test
    fun toggleReleaseUsesActionCapturedWhenTurnedOn() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("Ctrl")),
                control(1, "toggle", keys = listOf("Shift")),
            )
        )

        machine.pointerDown(1, id(0))
        machine.pointerDown(2, id(1))
        machine.pointerUp(2, activated = true)
        machine.pointerUp(1, activated = true)
        machine.pointerDown(3, id(1))
        machine.pointerUp(3, activated = true)

        assertEquals(
            listOf(
                "press:Ctrl",
                "press:Shift,Ctrl",
                "release:Ctrl",
                "release:Shift,Ctrl",
            ),
            sink.events,
        )
    }

    @Test
    fun gamepadPressActivatesEveryMatchingControlInOrder() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("x"), gamepadInput = "A"),
                control(1, "toggle", keys = listOf("y"), gamepadInput = "A"),
            )
        )

        machine.gamepadButtonDown(0, 0)
        assertTrue(machine.isHeld(id(0)))
        assertTrue(machine.isToggledOn(id(1)))
        assertEquals(listOf("press:x", "press:y"), sink.events)

        machine.gamepadButtonUp(0, 0)
        assertFalse(machine.isHeld(id(0)))
        assertTrue(machine.isToggledOn(id(1)))
        assertEquals(listOf("press:x", "press:y", "release:x"), sink.events)
    }

    @Test
    fun gamepadTypeButtonFiresOnPressAndIsQuietOnRelease() {
        machine.updateControls(
            listOf(control(0, "type", text = "hi", gamepadInput = "A"))
        )

        machine.gamepadButtonDown(0, 0)
        machine.gamepadButtonUp(0, 0)

        assertEquals(listOf("type:hi"), sink.events)
    }

    @Test
    fun repeatedGamepadButtonDownIsIgnored() {
        machine.updateControls(
            listOf(control(0, keys = listOf("x"), gamepadInput = "A"))
        )

        machine.gamepadButtonDown(0, 0)
        machine.gamepadButtonDown(0, 0)

        assertEquals(listOf("press:x"), sink.events)
    }

    @Test
    fun gamepadUnknownButtonIndexAndUnknownReleaseAreNoops() {
        machine.updateControls(
            listOf(control(0, keys = listOf("a"), gamepadInput = "A"))
        )

        machine.gamepadButtonDown(0, 99)
        machine.gamepadButtonDown(1, 3)
        machine.gamepadButtonUp(1, 3)
        machine.gamepadButtonUp(0, 99)

        assertEquals(emptyList(), sink.events)
    }

    @Test
    fun releaseAllReleasesHeldKeysAndTogglesOn() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("Ctrl")),
                control(1, "toggle", keys = listOf("Shift")),
                control(2, keys = listOf("b")),
            )
        )

        machine.pointerDown(1, id(0))
        machine.pointerDown(2, id(1))
        machine.pointerUp(2, activated = true)
        machine.pointerDown(3, id(2))

        machine.releaseAll()

        assertEquals(
            listOf(
                "press:Ctrl",
                "press:Shift,Ctrl",
                "press:b,Shift,Ctrl",
                "release:Ctrl",
                "release:b,Shift,Ctrl",
                "release:Shift,Ctrl",
            ),
            sink.events,
        )
        assertFalse(machine.isHeld(id(0)))
        assertFalse(machine.isToggledOn(id(1)))
    }

    @Test
    fun updateControlsReleasesHeldControlsBeforeSwap() {
        machine.updateControls(
            listOf(
                control(0, keys = listOf("Ctrl")),
                control(1, keys = listOf("a")),
            )
        )

        machine.pointerDown(1, id(0))
        machine.updateControls(listOf(control(5, keys = listOf("z"))))
        assertFalse(machine.isHeld(id(0)))

        machine.pointerDown(2, id(5))
        machine.pointerUp(2, activated = true)

        assertEquals(
            listOf("press:Ctrl", "release:Ctrl", "press:z", "release:z"),
            sink.events,
        )
    }

    @Test
    fun gamepadPressSetsHeldStateToTrueAndReleaseSetsItBackToFalse() {
        machine.updateControls(
            listOf(control(0, keys = listOf("a"), gamepadInput = "A"))
        )

        assertFalse(machine.isHeld(id(0)))

        machine.gamepadButtonDown(0, 0)
        assertTrue(machine.isHeld(id(0)))

        machine.gamepadButtonUp(0, 0)
        assertFalse(machine.isHeld(id(0)))
    }
}


