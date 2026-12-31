package dev.quando.client.editor

import dev.quando.client.model.Action
import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.Row
import dev.quando.client.model.View
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ComponentEditorTest {
    @Test
    fun selectingAgainOpensTheEditorForButtonsAndLabels() {
        val config = Config(touch = View(portrait = Layout(listOf(Row(listOf(
            Button(label = "Button"),
            Button(kind = "label", label = "Label"),
        ))))))
        val button = EditorSelection.ButtonSelection("touch.portrait", 0, 0)
        val label = EditorSelection.ButtonSelection("touch.portrait", 0, 1)
        val (selected, firstOpens) = EditorState(config = config).activateComponent(button)
        assertFalse(firstOpens)
        assertEquals("touch.portrait", selected.activeLayoutName)
        assertEquals("Button", selected.selectedComponent()?.second?.label)
        assertTrue(selected.activateComponent(button).second)
        val (selectedLabel, labelOpens) = selected.activateComponent(label)
        assertFalse(labelOpens)
        assertEquals("Label", selectedLabel.selectedComponent()?.second?.label)
        assertTrue(selectedLabel.activateComponent(label).second)
    }

    @Test
    fun editsProduceTargetedChangesAndPreserveUnchangedFields() {
        val button = Button(label = "Old", color = "#123456", action = Action(type = "toggle", keys = listOf("Ctrl", "A")))
        val original = ComponentDraft.from(button, Row(weight = 100.0))
        val changes = original.copy(label = "New", actionType = "key", keys = "Shift B", weight = "125").changes(original)
        val payload = PatchConfigPayload("revision", "touch.portrait", 1, 2, changes = changes)
        val json = Json.encodeToString(payload)
        assertTrue(json.contains("\"label\":\"New\""))
        assertTrue(json.contains("\"type\":\"key\""))
        assertTrue(json.contains("\"keys\":[\"Shift\",\"B\"]"))
        assertFalse(json.contains("\"color\""))
        assertFalse(json.contains("\"row_weight\""))
        assertEquals(PatchConfigChanges(), original.changes(original))
    }

    @Test
    fun labelsDoNotSendActionsAndInvalidWeightsAreRejected() {
        val original = ComponentDraft.from(Button(action = Action(keys = listOf("A"))), Row())
        val changes = original.copy(kind = "label", label = "Caption").changes(original)
        assertEquals("label", changes.kind)
        assertEquals(null, changes.action)
        assertEquals(null, changes.gamepadInput)
        assertFailsWith<IllegalArgumentException> { original.copy(weight = "0").changes(original) }
        assertFailsWith<IllegalArgumentException> { original.copy(rowWeight = "NaN").changes(original) }
    }

    @Test
    fun quickAddGroupsHaveCorrectNamesAndKeyLists() {
        assertEquals(5, quickAddGroups.size)
        assertEquals("Modifier/Lock", quickAddGroups[0].name)
        assertEquals(listOf("Shift", "Ctrl", "Alt", "Win", "CapsLock", "NumLock", "ScrollLock"), quickAddGroups[0].keys)

        assertEquals("Navigation", quickAddGroups[1].name)
        assertEquals(listOf("Left", "Right", "Up", "Down", "PageUp", "PageDown", "Home", "End"), quickAddGroups[1].keys)

        assertEquals("Whitespace/Edit", quickAddGroups[2].name)
        assertEquals(listOf("Backspace", "Tab", "Enter", "Escape", "Space", "Insert", "Delete"), quickAddGroups[2].keys)

        assertEquals("System", quickAddGroups[3].name)
        assertEquals(listOf("PrintScreen", "Pause", "Menu"), quickAddGroups[3].keys)

        assertEquals("Function", quickAddGroups[4].name)
        assertEquals(listOf("F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"), quickAddGroups[4].keys)
    }

    @Test
    fun returnToMinMinusOneDisplaysEmptyAndRejectsNegativeValues() {
        val button = Button(returnToMin = -1)
        val original = ComponentDraft.from(button, Row())
        assertEquals("", original.returnToMin)

        val changes = original.copy(returnToMin = "5").changes(original)
        assertEquals(5, changes.returnToMin)

        val disabledChanges = original.copy(returnToMin = "").changes(original)
        assertEquals(-1, disabledChanges.returnToMin)

        assertFailsWith<IllegalArgumentException> { original.copy(returnToMin = "-2").changes(original) }
        assertFailsWith<IllegalArgumentException> { original.copy(returnToMin = "100").changes(original) }
    }

    @Test
    fun timedKeyUsesSinglePulsesPerSecondSetting() {
        val button = Button(action = Action(type = "timed_key", minHz = 4.0, maxHz = 4.0))
        val original = ComponentDraft.from(button, Row())
        assertEquals("4.0", original.minHz)

        val changes = original.copy(actionType = "timed_key", minHz = "6.5").changes(original)
        assertEquals(6.5, changes.action?.minHz)
        assertEquals(6.5, changes.action?.maxHz)
    }
}

