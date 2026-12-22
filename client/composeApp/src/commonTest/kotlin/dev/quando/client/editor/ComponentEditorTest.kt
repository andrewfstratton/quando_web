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
        assertEquals("Modifiers & Lock Keys", quickAddGroups[0].name)
        assertEquals(listOf("Shift", "Ctrl", "Alt", "Win"), quickAddGroups[0].subGroups[0].keys)
        assertEquals(listOf("CapsLock", "NumLock", "ScrollLock"), quickAddGroups[0].subGroups[1].keys)

        assertEquals("Navigation & Arrow Keys", quickAddGroups[1].name)
        assertEquals(listOf("Left", "Right", "Up", "Down"), quickAddGroups[1].subGroups[0].keys)
        assertEquals(listOf("PageUp", "PageDown", "Home", "End"), quickAddGroups[1].subGroups[1].keys)

        assertEquals("Whitespace & Editing Keys", quickAddGroups[2].name)
        assertEquals(listOf("Backspace", "Tab", "Enter", "Escape", "Space"), quickAddGroups[2].subGroups[0].keys)
        assertEquals(listOf("Insert", "Delete"), quickAddGroups[2].subGroups[1].keys)

        assertEquals("System Keys", quickAddGroups[3].name)
        assertEquals(listOf("PrintScreen", "Pause", "Menu"), quickAddGroups[3].subGroups[0].keys)

        assertEquals("Function Keys", quickAddGroups[4].name)
        assertEquals(listOf("F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12"), quickAddGroups[4].subGroups[0].keys)
    }
}
