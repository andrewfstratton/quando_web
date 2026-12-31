package dev.quando.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.quando.client.QuandoBackground
import dev.quando.client.connection.ConnectionStatus
import dev.quando.client.control.ButtonBehaviorMachine
import dev.quando.client.control.ControlDescriptor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.quando.client.control.ControlId
import dev.quando.client.editor.DropPosition
import dev.quando.client.editor.computeDropPosition
import dev.quando.client.model.Button
import dev.quando.client.model.Config
import dev.quando.client.model.Layout
import dev.quando.client.model.resolveLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Active visual drop target indicator. */
data class ActiveDropIndicator(
    val targetControlId: ControlId,
    val position: DropPosition
)

/**
 * Parses hex color strings (e.g., "#3498db" or "#f00") into Compose [Color].
 * Falls back to [defaultColor] if parsing fails.
 */
fun parseColor(colorStr: String, defaultColor: Color): Color {
    if (colorStr.startsWith("#") && (colorStr.length == 7 || colorStr.length == 4)) {
        return try {
            val hex = colorStr.removePrefix("#")
            val fullHex = if (hex.length == 3) {
                "${hex[0]}${hex[0]}${hex[1]}${hex[1]}${hex[2]}${hex[2]}"
            } else {
                hex
            }
            val colorLong = fullHex.toLong(16) or 0xFF000000L
            Color(colorLong)
        } catch (_: Exception) {
            defaultColor
        }
    }
    return defaultColor
}

/**
 * Display label for a `game_button` control, porting `gamepadInputLabel`
 * (`web/js/grid.js`): every editor select option has its value equal to its
 * text, so the display is the raw value, or `"(none)"` when unset.
 */
internal fun gamepadInputLabel(gamepadInput: String?): String =
    if (gamepadInput.isNullOrEmpty()) "(none)" else gamepadInput

/** Legacy default button color (`renderGrid` in `web/js/grid.js`: `#3498db`). */
internal val DEFAULT_BUTTON_COLOR = Color(0xFF3498DB)

/**
 * Builds the machine's control registry from the resolved [layout]. Every
 * rendered control is included, labels included: `renderGrid` stamps
 * `data-gamepad-input` on every element and the legacy gamepad poll
 * (`updateGamepads` in `web/js/grid.js`) activates any element with a
 * matching input regardless of its label class.
 */
internal fun buildControlDescriptors(layoutName: String, layout: Layout): List<ControlDescriptor> =
    layout.rows.flatMapIndexed { rowIndex, row ->
        row.buttons.mapIndexed { buttonIndex, button ->
            ControlDescriptor(
                id = ControlId(layoutName, rowIndex, buttonIndex),
                gamepadInput = button.gamepadInput,
                action = button.action,
            )
        }
    }

/**
 * Renders the control-mode layout with weighted rows, labels, and buttons
 * matching the legacy web client. Pointer activation is wired through
 * [machine]: each button feeds its pointer events to the state machine,
 * which dispatches resolved actions through its sink onto the live
 * connection.
 */
@Composable
fun ControlModeView(
    config: Config,
    machine: ButtonBehaviorMachine,
    detectedOrientation: String = "landscape",
    view: String = "touch",
    connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTED,
    gamepadConnected: Boolean = false,
    gamepadVersion: Int = 0,
    selectedId: ControlId? = null,
    onSelectControl: ((ControlId) -> Unit)? = null,
    onEditControl: ((ControlId) -> Unit)? = null,
    onMoveComponent: ((sourceRow: Int, sourceButton: Int, targetRow: Int, targetButton: Int, dropPosition: DropPosition) -> Unit)? = null,
    onToggleEditMode: (() -> Unit)? = null,
    isEditMode: Boolean = false,
) {
    val (layoutName, layout) = resolveLayout(config, view, detectedOrientation)
    val rows = layout.rows
    val componentBounds = remember { mutableStateMapOf<ControlId, Rect>() }
    val activeDropIndicator = remember { mutableStateOf<ActiveDropIndicator?>(null) }

    remember(config, detectedOrientation) {
        val (_, touchLayout) = resolveLayout(config, "touch", detectedOrientation)
        val (_, gamepadLayout) = resolveLayout(config, "gamepad", detectedOrientation)
        val touchDescriptors = buildControlDescriptors("touch.$detectedOrientation", touchLayout)
        val gamepadDescriptors = buildControlDescriptors("gamepad.$detectedOrientation", gamepadLayout)
        machine.updateControls(touchDescriptors + gamepadDescriptors)
    }

    val activationVersion = remember { mutableStateOf(0) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (rows.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No controls configured")
                }
            } else {
                val totalRowWeight = rows.sumOf { if (it.weight > 0) it.weight else 100.0 }.toFloat()
                rows.forEachIndexed { rowIndex, row ->
                    val rowWeight = (if (row.weight > 0) row.weight else 100.0).toFloat()
                    val rowModifier = Modifier
                        .fillMaxWidth()
                        .weight(rowWeight / totalRowWeight)

                    val indicator = activeDropIndicator.value
                    val isRowTarget = indicator != null && indicator.targetControlId.row == rowIndex
                    val rowDropPos = if (isRowTarget) indicator.position else null

                    Box(modifier = rowModifier) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val buttons = row.buttons
                            if (buttons.isNotEmpty()) {
                                val totalButtonWeight = buttons.sumOf { if (it.weight > 0) it.weight else 100.0 }.toFloat()
                                buttons.forEachIndexed { buttonIndex, button ->
                                    val buttonWeight = (if (button.weight > 0) button.weight else 100.0).toFloat()
                                    val buttonModifier = Modifier
                                        .fillMaxHeight()
                                        .weight(buttonWeight / totalButtonWeight)

                                    val controlId = ControlId(layoutName, rowIndex, buttonIndex)
                                    if (button.kind == "trigger" || button.kind == "game_trigger") {
                                        TriggerComponent(
                                            button = button,
                                            modifier = buttonModifier,
                                            machine = machine,
                                            controlId = controlId,
                                            isSelected = (selectedId == controlId),
                                            onSelectControl = onSelectControl,
                                            onEditControl = onEditControl,
                                            onMoveComponent = onMoveComponent,
                                            componentBounds = componentBounds,
                                            activeDropIndicator = activeDropIndicator,
                                            isEditMode = isEditMode,
                                        )
                                    } else {
                                        ControlComponent(
                                            button = button,
                                            modifier = buttonModifier,
                                            machine = machine,
                                            controlId = controlId,
                                            isSelected = (selectedId == controlId),
                                            onSelectControl = onSelectControl,
                                            onEditControl = onEditControl,
                                            onMoveComponent = onMoveComponent,
                                            componentBounds = componentBounds,
                                            activeDropIndicator = activeDropIndicator,
                                            isEditMode = isEditMode,
                                            activationVersion = activationVersion,
                                            gamepadVersion = gamepadVersion,
                                        )
                                    }
                                }
                            }
                        }

                        if (rowDropPos == DropPosition.Top) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(Color(0xFFF1C40F), RoundedCornerShape(2.dp))
                            )
                        }
                        if (rowDropPos == DropPosition.Bottom) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .background(Color(0xFFF1C40F), RoundedCornerShape(2.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TriggerComponent(
    button: Button,
    modifier: Modifier,
    machine: ButtonBehaviorMachine,
    controlId: ControlId,
    isSelected: Boolean = false,
    onSelectControl: ((ControlId) -> Unit)? = null,
    onEditControl: ((ControlId) -> Unit)? = null,
    onMoveComponent: ((sourceRow: Int, sourceButton: Int, targetRow: Int, targetButton: Int, dropPosition: DropPosition) -> Unit)? = null,
    componentBounds: MutableMap<ControlId, Rect> = remember { mutableStateMapOf() },
    activeDropIndicator: MutableState<ActiveDropIndicator?>,
    isEditMode: Boolean,
) {
    val isGameTrigger = button.kind == "game_trigger"
    val displayText = if (isGameTrigger) {
        if (button.gamepadInput.equals("R2", ignoreCase = true)) "Right Trigger" else "Left Trigger"
    } else {
        button.label
    }

    val baseColor = parseColor(button.color, DEFAULT_BUTTON_COLOR)
    val shape = RoundedCornerShape(8.dp)
    val baseModifier = if (isSelected) modifier.border(2.dp, Color(0xFFF1C40F), shape) else modifier

    if (isEditMode) {
        DisposableEffect(controlId) {
            onDispose { componentBounds.remove(controlId) }
        }
        var coordinates: LayoutCoordinates? by remember { mutableStateOf(null) }
        Box(
            modifier = baseModifier
                .onGloballyPositioned {
                    coordinates = it
                    componentBounds[controlId] = it.boundsInRoot()
                }
                .pointerInput(controlId) {
                    detectTapGestures(
                        onTap = { onSelectControl?.invoke(controlId) },
                        onDoubleTap = {
                            onSelectControl?.invoke(controlId)
                            onEditControl?.invoke(controlId)
                        },
                        onLongPress = {
                            onSelectControl?.invoke(controlId)
                            onEditControl?.invoke(controlId)
                        }
                    )
                }
                .pointerInput(controlId, "drag") {
                    var currentPosition = Offset.Zero
                    var totalDrag = 0f
                    detectDragGestures(
                        onDragStart = { offset ->
                            onSelectControl?.invoke(controlId)
                            totalDrag = 0f
                            currentPosition = offset
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalDrag += dragAmount.getDistance()
                            currentPosition = change.position

                            if (totalDrag >= 5f) {
                                val coords = coordinates ?: return@detectDragGestures
                                val releaseRoot = coords.positionInRoot() + currentPosition
                                var matchedTarget: ControlId? = null
                                var matchedRelX = 0.5f
                                var matchedRelY = 0.5f
                                for ((targetId, rect) in componentBounds) {
                                    if (rect.contains(releaseRoot) && targetId != controlId) {
                                        matchedTarget = targetId
                                        matchedRelX = (releaseRoot.x - rect.left) / rect.width
                                        matchedRelY = (releaseRoot.y - rect.top) / rect.height
                                        break
                                    }
                                }
                                if (matchedTarget != null) {
                                    val dropPos = computeDropPosition(matchedRelX.coerceIn(0f, 1f), matchedRelY.coerceIn(0f, 1f))
                                    activeDropIndicator.value = ActiveDropIndicator(matchedTarget, dropPos)
                                } else {
                                    activeDropIndicator.value = null
                                }
                            }
                        },
                        onDragEnd = {
                            val indicator = activeDropIndicator.value
                            activeDropIndicator.value = null
                            if (totalDrag >= 5f && indicator != null) {
                                onMoveComponent?.invoke(
                                    controlId.row,
                                    controlId.button,
                                    indicator.targetControlId.row,
                                    indicator.targetControlId.button,
                                    indicator.position
                                )
                            }
                        },
                        onDragCancel = {
                            activeDropIndicator.value = null
                        }
                    )
                }
                .shadow(elevation = 2.dp, shape = shape)
                .background(baseColor, shape),
            contentAlignment = Alignment.Center
        ) {
            ControlLabel(displayText, Color.White)
        }
        return
    }

    var triggerValue by remember(controlId) { mutableStateOf(0f) }
    val scope = rememberCoroutineScope()
    var decayJob by remember(controlId) { mutableStateOf<Job?>(null) }

    val orientation = button.orientation ?: "horizontal"
    val inverted = button.inverted == true
    val returnToMin = button.returnToMin ?: -1
    val action = button.action
    val actionType = action.type
    val keys = action.keys
    val text = action.text
    val minHz = action.minHz ?: 3.0
    val maxHz = action.maxHz ?: 10.0

    var keyActive by remember(controlId) { mutableStateOf(false) }
    var toggleOn by remember(controlId) { mutableStateOf(false) }

    LaunchedEffect(triggerValue, actionType) {
        val active = triggerValue >= 0.5f
        if (actionType == "key") {
            if (active && !keyActive) {
                machine.press(keys)
                keyActive = true
            } else if (!active && keyActive) {
                machine.release(keys)
                keyActive = false
            }
        } else if (actionType == "toggle") {
            if (active && !keyActive) {
                toggleOn = !toggleOn
                if (toggleOn) machine.press(keys) else machine.release(keys)
                keyActive = true
            } else if (!active && keyActive) {
                keyActive = false
            }
        } else if (actionType == "type" && active && !keyActive) {
            machine.type(text)
            keyActive = true
        } else if (actionType == "type" && !active) {
            keyActive = false
        }
    }

    if (actionType == "timed_key") {
        val triggerValueState = rememberUpdatedState(triggerValue)
        LaunchedEffect(controlId, actionType) {
            try {
                while (true) {
                    val v = triggerValueState.value
                    if (v > 0f) {
                        val f = 1.0 + v * 9.0
                        val periodMs = (1000.0 / f).toLong().coerceAtLeast(10L)
                        val onMs = (periodMs * v).toLong()
                        val offMs = periodMs - onMs
                        if (onMs > 0) {
                            machine.press(keys)
                            delay(onMs)
                        }
                        if (offMs > 0) {
                            machine.release(keys)
                            delay(offMs)
                        }
                    } else {
                        machine.release(keys)
                        delay(50L)
                    }
                }
            } finally {
                machine.release(keys)
            }
        }
    }

    DisposableEffect(controlId) {
        onDispose {
            decayJob?.cancel()
            if (keyActive || toggleOn) {
                machine.release(keys)
            }
        }
    }

    Box(
        modifier = baseModifier
            .shadow(elevation = 2.dp, shape = shape)
            .background(baseColor.copy(alpha = 0.3f), shape)
            .pointerInput(controlId) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown()
                        down.consume()
                        decayJob?.cancel()
                        decayJob = null

                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val rawDown = if (orientation == "vertical") {
                            when {
                                down.position.y < 0f -> 1f
                                down.position.y > h -> 0f
                                else -> 1f - (down.position.y / h).coerceIn(0f, 1f)
                            }
                        } else {
                            when {
                                down.position.x < 0f -> 0f
                                down.position.x > w -> 1f
                                else -> (down.position.x / w).coerceIn(0f, 1f)
                            }
                        }
                        triggerValue = if (inverted) 1f - rawDown else rawDown

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    break
                                }
                                change.consume()
                                val x = change.position.x
                                val y = change.position.y

                                if (orientation == "vertical") {
                                    if (x < -w * 0.5f || x > w * 1.5f) {
                                        // Dragged to the side -> release behavior
                                        break
                                    }
                                    val raw = when {
                                        y < 0f -> 1f // Dragged off max top
                                        y > h -> 0f // Dragged off min bottom
                                        else -> 1f - (y / h).coerceIn(0f, 1f)
                                    }
                                    triggerValue = if (inverted) 1f - raw else raw
                                } else {
                                    if (y < -h * 0.5f || y > h * 1.5f) {
                                        // Dragged to the side -> release behavior
                                        break
                                    }
                                    val raw = when {
                                        x < 0f -> 0f // Dragged off min left
                                        x > w -> 1f // Dragged off max right
                                        else -> (x / w).coerceIn(0f, 1f)
                                    }
                                    triggerValue = if (inverted) 1f - raw else raw
                                }
                            }
                        } finally {
                            decayJob = handleTriggerRelease(scope, triggerValue, returnToMin) { newVal -> triggerValue = newVal }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (orientation == "vertical") {
                        Modifier.fillMaxHeight(triggerValue.coerceIn(0f, 1f)).align(Alignment.BottomCenter)
                    } else {
                        Modifier.fillMaxWidth(triggerValue.coerceIn(0f, 1f)).align(Alignment.CenterStart)
                    }
                )
                .background(baseColor, shape)
        )

        ControlLabel(displayText, Color.White)
    }
}

private fun handleTriggerRelease(
    scope: kotlinx.coroutines.CoroutineScope,
    currentValue: Float,
    returnToMin: Int,
    onUpdateValue: (Float) -> Unit
): Job? {
    if (returnToMin == 0) {
        onUpdateValue(0f)
        return null
    } else if (returnToMin > 0) {
        val decaySeconds = currentValue * returnToMin
        if (decaySeconds > 0f) {
            return scope.launch {
                val startVal = currentValue
                val durationMs = (decaySeconds * 1000f).toLong().coerceAtLeast(50L)
                val steps = 20
                val stepTime = durationMs / steps
                for (i in steps downTo 0) {
                    delay(stepTime)
                    onUpdateValue(startVal * (i.toFloat() / steps))
                }
            }
        } else {
            onUpdateValue(0f)
            return null
        }
    }
    return null
}

/**
 * Renders one component. Labels are inert in control mode; in edit mode
 * every component can be selected on click, and edited on hold/long-press.
 */
@Composable
private fun ControlComponent(
    button: Button,
    modifier: Modifier,
    machine: ButtonBehaviorMachine,
    controlId: ControlId,
    isSelected: Boolean = false,
    onSelectControl: ((ControlId) -> Unit)? = null,
    onEditControl: ((ControlId) -> Unit)? = null,
    onMoveComponent: ((sourceRow: Int, sourceButton: Int, targetRow: Int, targetButton: Int, dropPosition: DropPosition) -> Unit)? = null,
    componentBounds: MutableMap<ControlId, Rect> = remember { mutableStateMapOf() },
    activeDropIndicator: MutableState<ActiveDropIndicator?>,
    isEditMode: Boolean,
    activationVersion: MutableState<Int>,
    gamepadVersion: Int = 0,
) {
    val _ = activationVersion.value
    val _2 = gamepadVersion
    val isLabel = button.kind == "label"
    val held = machine.isHeld(controlId)
    val toggleOn = machine.isToggledOn(controlId)

    val baseColor = parseColor(
        button.color,
        if (isLabel) Color.Transparent else DEFAULT_BUTTON_COLOR,
    )
    val active = held || toggleOn
    val displayColor = if (active) brightenedForActiveState(baseColor) else baseColor
    val contrastBase = if (baseColor.alpha == 0f) QuandoBackground else baseColor
    val darkText = if (active) {
        needsDarkTextActive(contrastBase)
    } else {
        needsDarkText(contrastBase)
    }
    val textColor = if (darkText) Color.Black else Color.White

    val displayText = if (button.kind == "game_button") {
        gamepadInputLabel(button.gamepadInput)
    } else {
        button.label
    }

    if (isLabel && !isEditMode) {
        Box(
            modifier = modifier.background(displayColor),
            contentAlignment = Alignment.Center,
        ) {
            ControlLabel(displayText, textColor)
        }
        return
    }

    if (isEditMode) {
        DisposableEffect(controlId) {
            onDispose { componentBounds.remove(controlId) }
        }
    }

    var coordinates: LayoutCoordinates? by remember { mutableStateOf(null) }

    val shape = RoundedCornerShape(if (isLabel) 0.dp else 8.dp)
    val baseModifier = if (isSelected) {
        modifier.border(2.dp, Color(0xFFF1C40F), shape)
    } else {
        modifier
    }

    val inputModifier = if (isEditMode) {
        Modifier
            .onGloballyPositioned {
                coordinates = it
                componentBounds[controlId] = it.boundsInRoot()
            }
            .pointerInput(controlId) {
                detectTapGestures(
                    onTap = { onSelectControl?.invoke(controlId) },
                    onDoubleTap = {
                        onSelectControl?.invoke(controlId)
                        onEditControl?.invoke(controlId)
                    },
                    onLongPress = {
                        onSelectControl?.invoke(controlId)
                        onEditControl?.invoke(controlId)
                    }
                )
            }
            .pointerInput(controlId, "drag") {
                var currentPosition = Offset.Zero
                var totalDrag = 0f
                detectDragGestures(
                    onDragStart = { offset ->
                        onSelectControl?.invoke(controlId)
                        totalDrag = 0f
                        currentPosition = offset
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        totalDrag += dragAmount.getDistance()
                        currentPosition = change.position

                        if (totalDrag >= 5f) {
                            val coords = coordinates ?: return@detectDragGestures
                            val releaseRoot = coords.positionInRoot() + currentPosition
                            var matchedTarget: ControlId? = null
                            var matchedRelX = 0.5f
                            var matchedRelY = 0.5f
                            for ((targetId, rect) in componentBounds) {
                                if (rect.contains(releaseRoot) && targetId != controlId) {
                                    matchedTarget = targetId
                                    matchedRelX = (releaseRoot.x - rect.left) / rect.width
                                    matchedRelY = (releaseRoot.y - rect.top) / rect.height
                                    break
                                }
                            }
                            if (matchedTarget != null) {
                                val dropPos = computeDropPosition(matchedRelX.coerceIn(0f, 1f), matchedRelY.coerceIn(0f, 1f))
                                activeDropIndicator.value = ActiveDropIndicator(matchedTarget, dropPos)
                            } else {
                                activeDropIndicator.value = null
                            }
                        }
                    },
                    onDragEnd = {
                        val indicator = activeDropIndicator.value
                        activeDropIndicator.value = null
                        if (totalDrag >= 5f && indicator != null) {
                            onMoveComponent?.invoke(
                                controlId.row,
                                controlId.button,
                                indicator.targetControlId.row,
                                indicator.targetControlId.button,
                                indicator.position
                            )
                        }
                    },
                    onDragCancel = {
                        activeDropIndicator.value = null
                    }
                )
            }
    } else {
        Modifier
            .pointerInput(controlId) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            val pointerId = change.id.value.toInt()
                            if (change.changedToDownIgnoreConsumed()) {
                                machine.pointerDown(pointerId, controlId)
                                activationVersion.value += 1
                            } else if (change.previousPressed) {
                                val inBounds = change.position.x >= 0f &&
                                    change.position.x <= size.width &&
                                    change.position.y >= 0f &&
                                    change.position.y <= size.height
                                if (!change.pressed || !inBounds) {
                                    val activated =
                                        !change.pressed && inBounds && !change.isConsumed
                                    machine.pointerUp(pointerId, activated)
                                    activationVersion.value += 1
                                }
                            }
                        }
                    }
                }
            }
    }

    val isDropTarget = activeDropIndicator.value?.targetControlId == controlId
    val dropPos = if (isDropTarget) activeDropIndicator.value?.position else null

    Box(
        modifier = baseModifier
            .then(inputModifier)
            .shadow(elevation = if (isLabel) 0.dp else 2.dp, shape = shape)
            .background(displayColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        ControlLabel(displayText, textColor)

        // Visual insertion point indicators (vertical left/right within button)
        if (dropPos == DropPosition.Left) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(4.dp)
                    .background(Color(0xFFF1C40F), RoundedCornerShape(2.dp))
            )
        }
        if (dropPos == DropPosition.Right) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(4.dp)
                    .background(Color(0xFFF1C40F), RoundedCornerShape(2.dp))
            )
        }
    }
}

/** Centered control text, matching the legacy `.btn` typography. */
@Composable
private fun ControlLabel(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}
