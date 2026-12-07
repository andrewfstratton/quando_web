// Grid renderer and event handler for the controller UI.
// Expects `layoutConfig` to be a global JS object with the server-provided config.

const GRID = (function () {
  const activePointers = new Map();
  const pressedCounts = new Map();
  let activeConfig = null;
  let editMode = false;
  let editorRevision = "";
  let selectedButton = null;
  let openingEditor = false;
  let savingButton = false;
  let addingButton = false;
  let insertHover = null;

  // ── Toggle state: maps button element -> boolean (on/off) ──
  const toggleStates = new Map();

  // ── Layout config ──────────────────────────────────────────

  async function fetchLayout() {
    try {
      const resp = await fetch("/api/config");
      if (!resp.ok) throw new Error("HTTP " + resp.status);
      return await resp.json();
    } catch {
      return null;
    }
  }

  // ── Rendering ──────────────────────────────────────────────

  function needsDarkText(context, el, brightened) {
    const backgrounds = [];
    for (let node = el; node; node = node.parentElement) {
      backgrounds.push(getComputedStyle(node).backgroundColor);
    }
    if (brightened) {
      context.clearRect(0, 0, 1, 1);
      context.fillStyle = backgrounds[0];
      context.fillRect(0, 0, 1, 1);
      const foreground = context.getImageData(0, 0, 1, 1).data;
      const brighter = (value) => Math.min(255, value * 1.2);
      backgrounds[0] = `rgba(${brighter(foreground[0])}, ${brighter(foreground[1])}, ${brighter(foreground[2])}, ${foreground[3] / 255})`;
    }
    context.fillStyle = "#fff";
    context.fillRect(0, 0, 1, 1);
    for (let i = backgrounds.length - 1; i >= 0; i--) {
      context.fillStyle = backgrounds[i];
      context.fillRect(0, 0, 1, 1);
    }
    const pixels = context.getImageData(0, 0, 1, 1).data;
    const linear = (value) => {
      const channel = value / 255;
      return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
    };
    const luminance = 0.2126 * linear(pixels[0]) + 0.7152 * linear(pixels[1]) + 0.0722 * linear(pixels[2]);
    return luminance >= 0.60;
  }

  function updateButtonContrast(context, button) {
    button.classList.toggle("needs-dark-text", needsDarkText(context, button, false));
    button.classList.toggle("needs-dark-text-active", needsDarkText(context, button, true));
  }

  function renderGrid(rows, container, orientation) {
    if (!container) return;

    const grid = document.createElement("div");
    grid.className = "grid " + orientation;
    grid.dataset.layout = orientation;

    rows.forEach((row, rowIndex) => {
      if (row.buttons.length === 0) return;

      const rowElement = document.createElement("div");
      rowElement.className = "grid-row";
      rowElement.style.gridTemplateColumns = `repeat(${row.buttons.length}, minmax(0, 1fr))`;

      row.buttons.forEach((btn, buttonIndex) => {
        const el = document.createElement("button");
        el.className = "btn";
        el.textContent = btn.label;
        el.style.backgroundColor = btn.color || "#3498db";
        el.dataset.actionType = btn.action.type;
        el.dataset.config = JSON.stringify(btn.action);
        el.dataset.toggle = btn.toggle ? "true" : "false";
        el.dataset.layout = orientation;
        el.dataset.row = rowIndex;
        el.dataset.button = buttonIndex;
        // Initialize toggle state (default: off)
        toggleStates.set(el, false);
        rowElement.appendChild(el);
      });

      grid.appendChild(rowElement);
    });

    if (editMode) {
      const visibleRows = grid.querySelectorAll(".grid-row");
      visibleRows.forEach((row, index) => {
        const rowNumber = Number(row.querySelector(".btn").dataset.row) + 1;
        const addRow = (side, position) => {
          const button = document.createElement("button");
          button.type = "button";
          button.className = "row-add row-add-" + position;
          button.dataset.side = side;
          button.textContent = "+ row";
          const direction = side === "before" ? "above" : "below";
          button.setAttribute("aria-label", "Add row " + direction + " row " + rowNumber);
          button.title = "Add row " + direction;
          row.appendChild(button);
        };
        if (index === 0) addRow("before", "top");
        addRow("after", index === visibleRows.length - 1 ? "bottom" : "between");
      });
    }

    container.appendChild(grid);
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 1;
    const context = canvas.getContext("2d", { willReadFrequently: true });
    const buttons = grid.querySelectorAll(".btn");
    if (!context) {
      buttons.forEach((button) => button.classList.add("contrast-unknown"));
      showError("Could not check button contrast; showing outlined text.");
      return;
    }
    buttons.forEach((button) => updateButtonContrast(context, button));
  }

  function autoOrientation(config) {
    const preferred = window.matchMedia("(orientation: portrait)").matches ? "portrait" : "landscape";
    const layout = config[preferred];
    return layout && layout.rows.length > 0 ? preferred : (preferred === "portrait" ? "landscape" : "portrait");
  }

  function renderLayouts(config, selectedLayout = null) {
    const layoutContainer = document.getElementById("layout-container");
    if (!layoutContainer) return;

    clearInsertHover();
    layoutContainer.replaceChildren();

    if (selectedLayout) {
      renderGrid(config[selectedLayout].rows, layoutContainer, selectedLayout);
      return;
    }

    if (config.orientation === "auto") {
      const orientation = autoOrientation(config);
      const layout = config[orientation];
      renderGrid(layout ? layout.rows : [], layoutContainer, orientation);
      return;
    }

    const usePortrait = config.orientation === "portrait" &&
      config.portrait && config.portrait.rows.length > 0;
    const layout = usePortrait
      ? config.portrait
      : config.landscape || config.portrait;
    renderGrid(layout ? layout.rows : [], layoutContainer, usePortrait ? "portrait" : "landscape");
  }

  // ── Drag-off detection ─────────────────────────────────────

  function isOutsideButton(el, x, y) {
    const rect = el.getBoundingClientRect();
    return (
      x < rect.left ||
      x > rect.right ||
      y < rect.top ||
      y > rect.bottom
    );
  }

  function modifierName(key) {
    switch (key.trim().toLowerCase()) {
      case "ctrl":
      case "control":
        return "Ctrl";
      case "alt":
        return "Alt";
      case "shift":
        return "Shift";
      case "win":
      case "meta":
      case "cmd":
        return "Win";
      default:
        return null;
    }
  }

  function getActionConfig(el) {
    const config = JSON.parse(el.dataset.config);
    if (config.type !== "key" || el.dataset.toggle === "true") {
      return config;
    }

    const modifiers = new Map();
    const addActiveModifier = (button) => {
      const buttonConfig = JSON.parse(button.dataset.config);
      if (buttonConfig.type !== "key") return;
      const keys = buttonConfig.keys || [];
      for (const key of keys) {
        const modifier = modifierName(key);
        if (modifier) modifiers.set(modifier.toLowerCase(), modifier);
      }
    };

    toggleStates.forEach((isOn, button) => {
      if (isOn && button.isConnected) addActiveModifier(button);
    });
    activePointers.forEach((state) => {
      if (state.el.isConnected && state.el.dataset.toggle !== "true") {
        addActiveModifier(state.el);
      }
    });

    if (modifiers.size > 0) {
      config.keys = [...(config.keys || []), ...modifiers.values()];
    }
    return config;
  }

  // ── Button event handlers ──────────────────────────────────

  function handleButtonPress(el) {
    const state = {
      el,
      actionType: el.dataset.actionType,
      pendingAction: getActionConfig(el),
      glowTimer: null,
    };

    const threshold = activeConfig ? activeConfig.glow_threshold : 0;
    const isToggle = el.dataset.toggle === "true";
    const toggleOn = toggleStates.get(el) || false;

    if (state.actionType === "key" && !isToggle) {
      // Hold-to-hold: press immediately
      sendAction("press", el, state.pendingAction);
      // Schedule glow if threshold > 0
      if (threshold > 0) {
        state.glowTimer = setTimeout(() => {
          el.classList.add("glow");
        }, threshold);
      }
    }
    // For action-type buttons and toggle buttons, don't fire yet — wait for release or drag-off
    return state;
  }

  function handleDragOff(state, clientX, clientY, cancelled) {
    const { el, actionType, pendingAction } = state;
    const outside = cancelled || isOutsideButton(el, clientX, clientY);
    const isToggle = el.dataset.toggle === "true";
    const toggleOn = toggleStates.get(el) || false;

    if (isToggle && !outside) {
      // Toggle button: flip state and send appropriate action
      const newState = !toggleOn;
      toggleStates.set(el, newState);
      el.classList.toggle("toggle-on", newState);

      if (newState) {
        // Button becoming ON: send press action
        sendAction("press", el, pendingAction);
      } else {
        // Button becoming OFF: send release action (except for "type" which does nothing)
        if (actionType !== "type") {
          sendAction("release", el, pendingAction);
        }
      }
    } else if (actionType === "key" && !isToggle) {
      sendAction("release", el, pendingAction);
    } else if (!outside && (actionType === "sequence" || actionType === "type" || actionType === "click" || actionType === "move" || actionType === "goto")) {
      sendAction(actionType, el, pendingAction);
    }

    // Clean up
    if (state.glowTimer) {
      clearTimeout(state.glowTimer);
      state.glowTimer = null;
    }
    el.classList.remove("glow");
  }

  function finishPress(pointerId, clientX, clientY, cancelled) {
    const state = activePointers.get(pointerId);
    if (!state) return;

    activePointers.delete(pointerId);
    handleDragOff(state, clientX, clientY, cancelled);

    const { el } = state;
    const pressedCount = (pressedCounts.get(el) || 1) - 1;
    if (pressedCount === 0) {
      pressedCounts.delete(el);
      el.classList.remove("pressed");
    } else {
      pressedCounts.set(el, pressedCount);
    }
  }

  // ── Action sending ─────────────────────────────────────────

  function sendAction(type, el, config) {
    const msg = { action: type };

    if (type === "key" || type === "press" || type === "release") {
      if (config.keys != null) {
        msg.keys = config.keys;
      }
    } else if (type === "type") {
      msg.text = config.text;
    } else if (type === "click") {
      msg.button = config.button || "left";
    } else if (type === "move") {
      msg.dx = config.dx || 0;
      msg.dy = config.dy || 0;
    } else if (type === "goto") {
      msg.x = config.x || 0;
      msg.y = config.y || 0;
    } else if (type === "sequence") {
      msg.steps = config.steps;
    }

    if (window._wsClient) {
      const err = window._wsClient.send(msg);
      if (err) {
        showError(err.message);
      }
    }
  }

  // ── Error display ──────────────────────────────────────────

  function showError(message) {
    const toast = document.getElementById("error-toast");
    if (!toast) return;
    toast.textContent = message;
    toast.classList.add("visible");
    setTimeout(() => toast.classList.remove("visible"), 3000);
  }

  // ── Event delegation ───────────────────────────────────────

  function clearInsertHover() {
    insertHover = null;
    document.getElementById("add-button").hidden = true;
  }

  function updateInsertHover(event) {
    const addButton = document.getElementById("add-button");
    if (!editMode || addingButton || openingEditor || document.getElementById("edit-mode").disabled ||
        document.getElementById("button-dialog").open ||
        event.pointerType === "touch") {
      clearInsertHover();
      return;
    }
    if (event.target === addButton && insertHover) return;
    if (event.buttons) {
      clearInsertHover();
      return;
    }
    const el = event.target.closest(".btn");
    if (!el || !document.getElementById("controller").contains(el)) {
      clearInsertHover();
      return;
    }
    const rect = el.getBoundingClientRect();
    const x = (event.clientX - rect.left) / rect.width;
    const side = x >= 0 && x <= 0.08 ? "before" : x >= 0.92 && x <= 1 ? "after" : null;
    if (!side) {
      clearInsertHover();
      return;
    }
    if (insertHover && insertHover.el === el && insertHover.side === side) return;
    clearInsertHover();
    insertHover = { el, side, kind: "button" };
    const neighbor = side === "before" ? el.previousElementSibling : el.nextElementSibling;
    let left = side === "before" ? rect.left + rect.width * 0.04 : rect.right - rect.width * 0.04;
    if (neighbor && neighbor.classList.contains("btn")) {
      const adjacent = neighbor.getBoundingClientRect();
      left = side === "before" ? (adjacent.right + rect.left) / 2 : (rect.right + adjacent.left) / 2;
    }
    addButton.style.left = Math.max(0, Math.min(window.innerWidth - 28, left - 14)) + "px";
    addButton.style.top = Math.max(0, Math.min(window.innerHeight - 28, rect.top + rect.height / 2 - 14)) + "px";
    addButton.setAttribute("aria-label", "Add button " + side + " " + el.textContent);
    addButton.title = side === "before" ? "Add button to the left" : "Add button to the right";
    addButton.hidden = false;
  }

  async function insertButton(selection) {
    if (!selection || addingButton || openingEditor || !editMode ||
        document.getElementById("button-dialog").open || document.getElementById("edit-mode").disabled) return;
    const { el, side, kind } = selection;
    const layout = el.dataset.layout;
    const row = Number(el.dataset.row);
    const index = Number(el.dataset.button);
    const revision = editorRevision;
    clearInsertHover();
    addingButton = true;
    const modeButton = document.getElementById("edit-mode");
    modeButton.disabled = true;
    let conflict = false;
    const request = kind === "row"
      ? { revision, layout, row, insert_row: side }
      : { revision, layout, row, button: index, insert: side };
    try {
      const response = await fetch("/api/config/yaml", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(request),
      });
      conflict = response.status === 409;
      if (!response.ok) throw new Error((await response.text()).trim());
      const result = await response.json();
      activeConfig = result.config;
      editorRevision = result.revision;
      renderLayouts(activeConfig, layout);
      const newRow = kind === "row" ? row + (side === "after" ? 1 : 0) : row;
      const newIndex = kind === "row" ? 0 : index + (side === "after" ? 1 : 0);
      const added = document.querySelector(`.btn[data-layout="${layout}"][data-row="${newRow}"][data-button="${newIndex}"]`);
      if (!added) throw new Error("Could not find the new button in the layout");
      added.scrollIntoView({ block: "nearest", inline: "nearest" });
      await openButtonEditor(added, "[]\n");
    } catch (error) {
      showError("Could not add " + kind + ": " + error.message);
    } finally {
      addingButton = false;
      modeButton.disabled = false;
      if (conflict) void refreshEditor();
    }
  }

  function setupEventListeners() {
    const gridContainer = document.getElementById("controller");
    if (!gridContainer) return;

    gridContainer.addEventListener("pointerdown", (e) => {
      const el = e.target.closest(".btn");
      if (!el || editMode || activePointers.has(e.pointerId)) return;
      e.preventDefault();
      const state = handleButtonPress(el);
      activePointers.set(e.pointerId, state);
      pressedCounts.set(el, (pressedCounts.get(el) || 0) + 1);
      el.classList.add("pressed");
      el.setPointerCapture(e.pointerId);
    });

    gridContainer.addEventListener("click", (e) => {
      const rowControl = e.target.closest(".row-add");
      if (rowControl && editMode) {
        const el = rowControl.parentElement.querySelector(".btn");
        void insertButton({ el, side: rowControl.dataset.side, kind: "row" });
        return;
      }
      const el = e.target.closest(".btn");
      if (editMode && el && !addingButton) void openButtonEditor(el);
    });

    gridContainer.addEventListener("pointermove", (e) => {
      const state = activePointers.get(e.pointerId);
      if (!state) return;
      if (isOutsideButton(state.el, e.clientX, e.clientY)) {
        finishPress(e.pointerId, e.clientX, e.clientY);
      }
    });

    gridContainer.addEventListener("pointerup", (e) => {
      finishPress(e.pointerId, e.clientX, e.clientY);
    });

    gridContainer.addEventListener("pointercancel", (e) => {
      finishPress(e.pointerId, 0, 0, true);
    });

    gridContainer.addEventListener("lostpointercapture", (e) => {
      finishPress(e.pointerId, 0, 0, true);
    });

    // ── Prevent context menu on buttons ──

    gridContainer.addEventListener("contextmenu", (e) => {
      if (e.target.closest(".btn")) {
        e.preventDefault();
      }
    });
    document.addEventListener("pointermove", updateInsertHover);
    document.addEventListener("pointerout", (event) => {
      if (!event.relatedTarget) clearInsertHover();
    });
    document.addEventListener("scroll", (event) => {
      if (document.getElementById("layout-container").contains(event.target)) clearInsertHover();
    }, true);
    window.addEventListener("resize", clearInsertHover);
    document.getElementById("add-button").addEventListener("click", () => void insertButton(insertHover));
  }

  async function editorSnapshot(params = "") {
    const response = await fetch("/api/config/yaml?parsed=1" + params, { cache: "no-store" });
    if (!response.ok) throw new Error((await response.text()).trim());
    return response.json();
  }

  function releaseHeldControls() {
    for (const pointerId of Array.from(activePointers.keys())) {
      finishPress(pointerId, 0, 0, true);
    }
    toggleStates.forEach((isOn, button) => {
      if (isOn && button.dataset.actionType === "key") {
        sendAction("release", button, JSON.parse(button.dataset.config));
      }
    });
    toggleStates.clear();
  }

  async function switchMode() {
    const modeButton = document.getElementById("edit-mode");
    clearInsertHover();
    modeButton.disabled = true;
    try {
      const snapshot = await editorSnapshot();
      if (!editMode) releaseHeldControls();
      activeConfig = snapshot.config;
      editorRevision = snapshot.revision;
      editMode = !editMode;
      renderLayouts(activeConfig);
      modeButton.setAttribute("aria-pressed", String(editMode));
      modeButton.title = editMode ? "Switch to control mode" : "Switch to edit mode";
      document.getElementById("controller").classList.toggle("editing", editMode);
    } catch (error) {
      showError("Could not switch mode: " + error.message);
    } finally {
      modeButton.disabled = false;
    }
  }

  function updateActionFields() {
    const form = document.getElementById("button-form");
    form.querySelectorAll("[data-action]").forEach((group) => {
      group.hidden = group.dataset.action !== form.elements.type.value;
    });
  }

  function pickerColor(el) {
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 1;
    const context = canvas.getContext("2d");
    if (!context) throw new Error("Colour picker is unavailable");
    context.fillStyle = getComputedStyle(el).backgroundColor;
    context.fillRect(0, 0, 1, 1);
    const pixels = context.getImageData(0, 0, 1, 1).data;
    return "#" + Array.from(pixels.slice(0, 3), (value) => value.toString(16).padStart(2, "0")).join("");
  }

  function positionButtonEditor() {
    const dialog = document.getElementById("button-dialog");
    if (!selectedButton || !dialog.open || !selectedButton.el.isConnected) return;

    const rect = selectedButton.el.getBoundingClientRect();
    const landscape = window.matchMedia("(orientation: landscape)").matches;
    const side = landscape
      ? (rect.left + rect.width / 2 < window.innerWidth / 2 ? "right" : "left")
      : (rect.top + rect.height / 2 < window.innerHeight / 2 ? "bottom" : "top");
    dialog.dataset.side = side;
    const viewport = landscape ? window.innerWidth : window.innerHeight;
    const available = side === "left" ? rect.left : side === "right" ? viewport - rect.right
      : side === "top" ? rect.top : viewport - rect.bottom;
    // Keep the editor usable when the selected button fills most of the screen.
    dialog.style.setProperty("--editor-limit", Math.max(160, available) + "px");
    const dialogRect = dialog.getBoundingClientRect();
    const size = landscape ? dialogRect.width : dialogRect.height;
    const inset = Math.max(0, Math.min(viewport * 0.1, viewport * 0.5 - size, available - size));
    dialog.style.setProperty("--editor-inset", inset + "px");
  }

  function previewButton() {
    if (!selectedButton || !selectedButton.el.isConnected) return;
    const fields = document.getElementById("button-form").elements;
    const el = selectedButton.el;
    el.textContent = fields.label.value;
    el.style.backgroundColor = fields.color.value === selectedButton.pickerColor
      ? selectedButton.originalColor : fields.color.value;
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 1;
    const context = canvas.getContext("2d", { willReadFrequently: true });
    if (!context) {
      el.classList.remove("needs-dark-text", "needs-dark-text-active");
      el.classList.add("contrast-unknown");
      showError("Could not check button contrast; showing outlined text.");
      return;
    }
    updateButtonContrast(context, el);
  }

  async function openButtonEditor(el, initialSteps) {
    if (openingEditor || document.getElementById("button-dialog").open) return;
    clearInsertHover();
    const layout = el.dataset.layout;
    const row = Number(el.dataset.row);
    const index = Number(el.dataset.button);
    const revision = editorRevision;
    const button = activeConfig[layout].rows[row].buttons[index];
    const action = button.action || {};
    let steps = initialSteps || "[]\n";
    if (action.type === "sequence" && initialSteps === undefined) {
      openingEditor = true;
      try {
        const query = new URLSearchParams({ layout, row, button: index, revision });
        const snapshot = await editorSnapshot("&" + query);
        steps = snapshot.steps;
      } catch (error) {
        showError("Could not open button: " + error.message);
        return;
      } finally {
        openingEditor = false;
      }
    }
    if (!editMode || revision !== editorRevision || !el.isConnected) return;
    const form = document.getElementById("button-form");
    const fields = form.elements;
    fields.label.value = button.label || "";
    try {
      fields.color.value = pickerColor(el);
    } catch (error) {
      showError("Could not open button: " + error.message);
      return;
    }
    fields.toggle.checked = Boolean(button.toggle);
    const customOption = form.querySelector("option[data-custom]");
    if (customOption) customOption.remove();
    if (![...fields.type.options].some((option) => option.value === action.type)) {
      const option = document.createElement("option");
      option.value = action.type || "";
      option.textContent = action.type || "(no action)";
      option.dataset.custom = "true";
      fields.type.appendChild(option);
    }
    fields.type.value = action.type || "";
    fields.keys.value = (action.keys || []).join("\n");
    fields.steps.value = steps;
    fields.text.value = action.text || "";
    fields.button.value = action.button || "";
    fields.dx.value = action.dx || 0;
    fields.dy.value = action.dy || 0;
    fields.x.value = action.x || 0;
    fields.y.value = action.y || 0;
    selectedButton = {
      layout, row, index, button, steps, revision, el,
      pickerColor: fields.color.value, originalColor: el.style.backgroundColor,
      originalContrast: ["needs-dark-text", "needs-dark-text-active", "contrast-unknown"]
        .filter((name) => el.classList.contains(name)),
    };
    document.getElementById("button-error").textContent = "";
    updateActionFields();
    updateSaveButton();
    document.getElementById("button-dialog").showModal();
    positionButtonEditor();
  }

  function buttonChanges() {
    const form = document.getElementById("button-form");
    const fields = form.elements;
    const original = selectedButton.button;
    const action = original.action || {};
    const changes = {};
    const actionChanges = {};
    const changed = (target, key, value, previous) => {
      if (JSON.stringify(value) !== JSON.stringify(previous)) target[key] = value;
    };
    changed(changes, "label", fields.label.value, original.label || "");
    changed(changes, "color", fields.color.value, selectedButton.pickerColor);
    changed(changes, "toggle", fields.toggle.checked, Boolean(original.toggle));
    const type = fields.type.value;
    changed(actionChanges, "type", type, action.type || "");
    if (type === "key") {
      const keys = fields.keys.value.split("\n").map((key) => key.trim()).filter(Boolean);
      changed(actionChanges, "keys", keys, action.keys || []);
    } else if (type === "sequence") {
      changed(actionChanges, "steps", fields.steps.value, action.type === "sequence" ? selectedButton.steps : "");
    } else if (type === "type") {
      changed(actionChanges, "text", fields.text.value, action.text || "");
    } else if (type === "click") {
      changed(actionChanges, "button", fields.button.value, action.button || "");
    } else if (type === "move") {
      changed(actionChanges, "dx", Number(fields.dx.value || 0), action.dx || 0);
      changed(actionChanges, "dy", Number(fields.dy.value || 0), action.dy || 0);
    } else if (type === "goto") {
      changed(actionChanges, "x", Number(fields.x.value || 0), action.x || 0);
      changed(actionChanges, "y", Number(fields.y.value || 0), action.y || 0);
    }
    if (Object.keys(actionChanges).length) changes.action = actionChanges;
    return changes;
  }

  function updateSaveButton() {
    document.getElementById("button-save").disabled =
      savingButton || !selectedButton || Object.keys(buttonChanges()).length === 0;
  }

  async function saveButton(event) {
    event.preventDefault();
    if (!selectedButton || savingButton) return;
    const form = event.currentTarget;
    const changes = buttonChanges();
    if (!Object.keys(changes).length) {
      return;
    }
    savingButton = true;
    form.querySelector("fieldset").disabled = true;
    document.getElementById("button-error").textContent = "";
    try {
      const response = await fetch("/api/config/yaml", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          revision: selectedButton.revision, layout: selectedButton.layout,
          row: selectedButton.row, button: selectedButton.index, changes,
        }),
      });
      if (!response.ok) throw new Error((await response.text()).trim());
      const result = await response.json();
      activeConfig = result.config;
      editorRevision = result.revision;
      renderLayouts(activeConfig);
      document.getElementById("button-dialog").close();
    } catch (error) {
      document.getElementById("button-error").textContent = error.message;
    } finally {
      savingButton = false;
      form.querySelector("fieldset").disabled = false;
      updateSaveButton();
    }
  }

  async function refreshEditor() {
    if (addingButton) return;
    const revision = editorRevision;
    try {
      const snapshot = await editorSnapshot();
      if (addingButton || !editMode || editorRevision !== revision || snapshot.revision === editorRevision) return;
      if (document.getElementById("button-dialog").open) {
        document.getElementById("button-error").textContent =
          "Configuration changed elsewhere. Copy your edits, cancel, and select the button again.";
        return;
      }
      activeConfig = snapshot.config;
      editorRevision = snapshot.revision;
      renderLayouts(activeConfig);
    } catch (error) {
      showError("Could not refresh configuration: " + error.message);
    }
  }

  function setupEditor() {
    document.getElementById("edit-mode").addEventListener("click", switchMode);
    const form = document.getElementById("button-form");
    form.elements.type.addEventListener("change", updateActionFields);
    form.addEventListener("input", updateSaveButton);
    form.addEventListener("change", updateSaveButton);
    const previewChangedField = (event) => {
      if (event.target.name === "label" || event.target.name === "color") previewButton();
    };
    form.addEventListener("input", previewChangedField);
    form.addEventListener("change", previewChangedField);
    form.addEventListener("submit", saveButton);
    const dialog = document.getElementById("button-dialog");
    let backdropPressed = false;
    const outsideDialog = (event) => {
      const rect = dialog.getBoundingClientRect();
      return event.clientX < rect.left || event.clientX > rect.right ||
        event.clientY < rect.top || event.clientY > rect.bottom;
    };
    dialog.addEventListener("cancel", (event) => {
      if (savingButton) event.preventDefault();
    });
    dialog.addEventListener("pointerdown", (event) => {
      backdropPressed = !savingButton && event.target === dialog && outsideDialog(event);
    });
    dialog.addEventListener("pointercancel", () => {
      backdropPressed = false;
    });
    dialog.addEventListener("click", (event) => {
      if (backdropPressed && !savingButton && event.target === dialog && outsideDialog(event)) {
        dialog.close();
      }
      backdropPressed = false;
    });
    dialog.addEventListener("close", () => {
      if (selectedButton && selectedButton.el.isConnected) {
        selectedButton.el.textContent = selectedButton.button.label || "";
        selectedButton.el.style.backgroundColor = selectedButton.originalColor;
        for (const name of ["needs-dark-text", "needs-dark-text-active", "contrast-unknown"]) {
          selectedButton.el.classList.toggle(name, selectedButton.originalContrast.includes(name));
        }
      }
      selectedButton = null;
      handleOrientationChange(activeConfig);
      if (editMode) void refreshEditor();
    });
    document.getElementById("button-cancel").addEventListener("click", () => {
      dialog.close();
    });
    window.addEventListener("resize", positionButtonEditor);
    new ResizeObserver(positionButtonEditor).observe(dialog);
  }

  // ── WebSocket error handling ───────────────────────────────

  function setupWSHandlers() {
    if (!window._wsClient) return;

    let refreshStarted = false;
    const checkConfigAfterConnect = async () => {
      if (!activeConfig || refreshStarted) return;
      if (editMode) {
        await refreshEditor();
        return;
      }
      const currentConfig = await fetchLayout();
      if (
        !editMode &&
        !refreshStarted &&
        currentConfig &&
        JSON.stringify(currentConfig) !== JSON.stringify(activeConfig)
      ) {
        refreshStarted = true;
        window.location.reload();
      }
    };

    window._wsClient.onmessage = (data) => {
      if (data.action === "config_changed") {
        if (editMode) {
          void refreshEditor();
          return;
        }
        refreshStarted = true;
        window.location.reload();
        return;
      }
      if (data.error) {
        showError(data.message || "Unknown error");
      }
    };

    window._wsClient.onopen = () => {
      updateStatus("connected");
      void checkConfigAfterConnect();
    };

    window._wsClient.onclose = () => {
      updateStatus("disconnected");
    };

    const socket = window._wsClient.ws;
    if (window._wsClient.connected) {
      updateStatus("connected");
      void checkConfigAfterConnect();
    } else if (!socket || socket.readyState !== WebSocket.CONNECTING) {
      updateStatus("disconnected");
    }
  }

  // ── Status bar ─────────────────────────────────────────────

  function updateStatus(state) {
    const indicator = document.getElementById("status-indicator");
    const text = document.getElementById("status-text");
    if (indicator) {
      indicator.classList.toggle("connected", state === "connected");
    }
    if (text) {
      text.textContent =
        state === "connected"
          ? "Connected"
          : "Disconnected";
    }
  }

  // ── Orientation handling ───────────────────────────────────

  function handleOrientationChange(config) {
    if (config && config.orientation === "auto" && !document.getElementById("button-dialog").open) {
      const grid = document.querySelector("#layout-container .grid");
      if (!grid || grid.dataset.layout !== autoOrientation(config)) renderLayouts(config);
    }
  }

  // ── Public API ─────────────────────────────────────────────

  return {
    async init() {
      // Try to get layout from server
      const config = await fetchLayout();
      activeConfig = config || (typeof layoutConfig !== "undefined" ? layoutConfig : null);
      if (activeConfig) {
        // Fallback to server-injected config
        renderLayouts(activeConfig);
      }

      // Setup event listeners
      setupEventListeners();
      setupEditor();

      // Setup WebSocket
      setupWSHandlers();

      // Listen for orientation changes
      const orientationMedia = window.matchMedia("(orientation: landscape)");
      const onOrientationChange = () => {
        handleOrientationChange(activeConfig);
      };
      if (orientationMedia.addEventListener) {
        orientationMedia.addEventListener("change", onOrientationChange);
      } else if (orientationMedia.addListener) {
        orientationMedia.addListener(onOrientationChange);
      }

      // Hide loading overlay
      const overlay = document.getElementById("loading-overlay");
      if (overlay) overlay.classList.add("hidden");
    },
  };
})();

// Initialize when DOM is ready
if (document.readyState === "loading") {
  document.addEventListener("DOMContentLoaded", () => GRID.init());
} else {
  GRID.init();
}
