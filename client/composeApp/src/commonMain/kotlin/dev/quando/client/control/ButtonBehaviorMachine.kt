package dev.quando.client.control

import dev.quando.client.model.Action

/**
 * Shared button-behavior state machine: a synchronous port of the legacy
 * activation logic in `web/js/grid.js` (handleButtonPress, completeButtonAction,
 * getActionConfig, updateGamepads, releaseHeldControls).
 *
 * Action types: `key` presses on activation and releases on completion (tap or
 * hold), `toggle` flips on an activated completion and stays held while on,
 * `type` fires its text on an activated completion. Unknown types do nothing.
 *
 * Modifier keys (Ctrl/Alt/Shift/Win) held on other controls or toggle-on
 * decorate key/toggle dispatches at activation time (`getActionConfig`).
 *
 * Fully synchronous: dispatches go straight to the [ActionSink]. Callers feed
 * pointer and gamepad events and query [isHeld]/[isToggledOn] for rendering.
 */
class ButtonBehaviorMachine(private val sink: ActionSink) {

    private var controls: List<ControlDescriptor> = emptyList()

    private val toggleStates = linkedMapOf<ControlId, Boolean>()
    private val toggleActions = linkedMapOf<ControlId, Action>()

    private val activePointers = linkedMapOf<Int, Activation>()
    private val activeGamepadButtons =
        linkedMapOf<GamepadButtonId, MutableList<Activation>>()

    private class Activation(val control: ControlDescriptor, val action: Action) {
        val actionType: String get() = control.action.type
        val controlId: ControlId get() = control.id
    }

    /**
     * Replaces the control registry. Like the legacy `renderLayouts`, all
     * held and toggled controls are released before the swap.
     */
    fun updateControls(controls: List<ControlDescriptor>) {
        releaseAll()
        this.controls = controls.toList()
    }

    /** Pointer down: key actions press immediately; toggle/type wait. */
    fun pointerDown(pointerId: Int, controlId: ControlId) {
        if (activePointers.containsKey(pointerId)) return
        val descriptor = controls.firstOrNull { it.id == controlId } ?: return
        activePointers[pointerId] = beginActivation(descriptor)
    }

    /** Pointer up; [activated] is false when the pointer left the button. */
    fun pointerUp(pointerId: Int, activated: Boolean) {
        val activation = activePointers.remove(pointerId) ?: return
        complete(activation, activated)
    }

    /** Pointer cancel or lost capture: completes without activation. */
    fun pointerCancel(pointerId: Int) {
        val activation = activePointers.remove(pointerId) ?: return
        complete(activation, activated = false)
    }

    /**
     * A gamepad button became pressed: activates every control whose gamepad
     * input matches the standard name for [buttonIndex]. Buttons already
     * active are ignored, matching the legacy poll.
     */
    fun gamepadButtonDown(gamepadIndex: Int, buttonIndex: Int) {
        val name = GAMEPAD_BUTTON_NAMES.getOrNull(buttonIndex) ?: return
        val normalizedName = name.substringBefore("/").trim()
        val id = GamepadButtonId(gamepadIndex, buttonIndex)
        if (activeGamepadButtons.containsKey(id)) return
        val states = mutableListOf<Activation>()
        activeGamepadButtons[id] = states
        for (descriptor in controls) {
            val inputName = descriptor.gamepadInput?.trim() ?: continue
            if (!inputName.equals(name, ignoreCase = true) && !inputName.equals(normalizedName, ignoreCase = true)) continue
            val activation = beginActivation(descriptor)
            states.add(activation)
            if (activation.actionType != "key") complete(activation, activated = true)
        }
    }

    /** A gamepad button was released: held key activations release. */
    fun gamepadButtonUp(gamepadIndex: Int, buttonIndex: Int) {
        val states = activeGamepadButtons.remove(GamepadButtonId(gamepadIndex, buttonIndex))
            ?: return
        finishGamepadStates(states)
    }

    /**
     * Releases everything held or toggled on, like the legacy
     * `releaseHeldControls`: pointer completions as drag-offs, gamepad key
     * releases, and releases for every toggle that is on.
     */
    fun releaseAll() {
        for (activation in activePointers.values) {
            complete(activation, activated = false)
        }
        activePointers.clear()
        for (states in activeGamepadButtons.values) {
            finishGamepadStates(states)
        }
        activeGamepadButtons.clear()
        for ((controlId, isOn) in toggleStates) {
            if (!isOn) continue
            val action = toggleActions.remove(controlId)
            if (action != null) sink.release(action.keys)
        }
        toggleStates.clear()
        toggleActions.clear()
    }

    /** True while the control is held by a pointer or gamepad button. */
    fun isHeld(controlId: ControlId): Boolean =
        activePointers.values.any { it.controlId == controlId } ||
            activeGamepadButtons.values.any { states ->
                states.any { it.controlId == controlId }
            }

    /** True while a toggle action is on. */
    fun isToggledOn(controlId: ControlId): Boolean = toggleStates[controlId] == true

    private fun beginActivation(descriptor: ControlDescriptor): Activation {
        val action = resolve(descriptor)
        if (descriptor.action.type == "key") {
            sink.press(action.keys)
        }
        return Activation(descriptor, action)
    }

    private fun complete(activation: Activation, activated: Boolean) {
        val isToggle = activation.actionType == "toggle"
        val toggleOn = toggleStates[activation.controlId] == true
        if (isToggle && activated) {
            val newState = !toggleOn
            toggleStates[activation.controlId] = newState
            if (newState) {
                toggleActions[activation.controlId] = activation.action
                sink.press(activation.action.keys)
            } else {
                val onAction = toggleActions.remove(activation.controlId)
                if (onAction != null) sink.release(onAction.keys)
            }
        } else if (activation.actionType == "key") {
            sink.release(activation.action.keys)
        } else if (activated && activation.actionType == "type") {
            sink.type(activation.action.text)
        }
    }

    private fun finishGamepadStates(states: List<Activation>) {
        for (activation in states) {
            if (activation.actionType == "key") complete(activation, activated = false)
        }
    }

    /**
     * Resolves the action for dispatch: key/toggle actions get modifier keys
     * from every toggle-on or held control appended, deduplicated by name.
     * Ports `getActionConfig` (`web/js/grid.js`).
     */
    private fun resolve(descriptor: ControlDescriptor): Action {
        val action = descriptor.action
        if (action.type != "key" && action.type != "toggle") return action

        val modifiers = linkedMapOf<String, String>()
        fun addModifiers(from: Action) {
            if (from.type != "key" && from.type != "toggle") return
            for (key in from.keys) {
                val name = modifierName(key) ?: continue
                val lowerKey = name.lowercase()
                if (lowerKey !in modifiers) {
                    modifiers[lowerKey] = name
                }
            }
        }

        for ((controlId, isOn) in toggleStates) {
            if (!isOn) continue
            controls.firstOrNull { it.id == controlId }?.let { addModifiers(it.action) }
        }
        for (activation in activePointers.values) {
            addModifiers(activation.control.action)
        }
        for (states in activeGamepadButtons.values) {
            for (activation in states) {
                addModifiers(activation.control.action)
            }
        }

        if (modifiers.isEmpty()) return action
        return action.copy(keys = action.keys + modifiers.values)
    }

    fun press(keys: List<String>) {
        sink.press(keys)
    }

    fun release(keys: List<String>) {
        sink.release(keys)
    }

    fun type(text: String) {
        sink.type(text)
    }
}
