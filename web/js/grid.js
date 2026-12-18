// Grid renderer and event handler for the controller UI.
// Expects `layoutConfig` to be a global JS object with the server-provided config.

const GRID = (function () {
  const activePointers = new Map();
  const activeGamepadButtons = new Map();
  const pressedCounts = new Map();
  const undoStack = [];
  const redoStack = [];
  let activeConfig = null;
  let currentMode = "control";
  let editMode = false;
  let editorRevision = "";
  let selectedButton = null;
  let openingEditor = false;
  let savingButton = false;
  let addingButton = false;
  let activeFileName = "config.yaml";
  let selectedLayout = null;
  let selectedRow = 0;
  let selectedButtonIndex = 0;
  let clipboardComponent = null;
  let suppressClickAfterDrag = false;

  function gamepadInputLabel(gamepadInput) {
    const select = document.getElementById("field-gamepad-input");
    const value = gamepadInput || "";
    if (select) {
      const option = [...select.options].find((opt) => !opt.dataset.custom && opt.value === value);
      if (option) return option.textContent;
    }
    return value || "(none)";
  }

  function getCurrentLayoutName(config) {
    const layoutContainer = document.getElementById("layout-container");
    const currentOrientation = layoutContainer ? layoutContainer.querySelector(".grid")?.dataset.layout : null;
    if (currentOrientation) return currentOrientation;
    if (config.orientation === "auto") {
      return autoOrientation(config);
    }
    const usePortrait = config.orientation === "portrait" &&
      config.portrait && config.portrait.rows && config.portrait.rows.length > 0;
    return usePortrait ? "portrait" : (config.landscape ? "landscape" : "portrait");
  }

  const standardKeys = [
    "Shift", "Ctrl", "Control", "Alt", "Win", "Meta", "Cmd",
    "PageUp", "PageDown", "Home", "End", "Insert", "Delete",
    "Backspace", "Enter", "Space", "Tab", "Escape",
    "Up", "Down", "Left", "Right",
    "CapsLock", "PrintScreen", "ScrollLock", "Pause",
    "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12",
    "VolumeUp", "VolumeDown", "VolumeMute"
  ];

  function normalizeKeyName(k) {
    if (!k) return k;
    if (k.length === 1) return k;
    return k.charAt(0).toUpperCase() + k.slice(1);
  }

  function isKeyValid(k) {
    if (!k) return false;
    const norm = normalizeKeyName(k);
    if (standardKeys.some((sk) => sk.toLowerCase() === norm.toLowerCase())) return true;
    if (/^[a-zA-Z0-9]$/.test(norm)) return true;
    return false;
  }

  // ── Toggle state: maps button element -> boolean (on/off) ──
  const toggleStates = new Map();
  const toggleActions = new Map();

  // ── Helper Utilities ───────────────────────────────────────

  function showDialog(dialog) {
    if (!dialog) return;
    if (typeof dialog.showModal === "function") {
      dialog.showModal();
    } else {
      dialog.setAttribute("open", "");
    }
  }

  function saveClientState() {
    try {
      const state = {
        editMode,
        selectedLayout,
        selectedRow,
        selectedButtonIndex,
        clipboardComponent,
      };
      sessionStorage.setItem("quando_client_state", JSON.stringify(state));
    } catch (e) {
      // Ignore
    }
  }

  async function apiFetch(url, options = {}) {
    const resp = await fetch(url, options);
    if (!resp.ok) {
      const errText = await resp.text();
      throw new Error(errText.trim() || "HTTP " + resp.status);
    }
    const contentType = resp.headers.get("content-type");
    if (contentType && contentType.includes("application/json")) {
      return await resp.json();
    }
    return await resp.text();
  }

  function getSelectedComponent() {
    if (!editMode || !activeConfig) return null;
    const layoutName = selectedLayout || getCurrentLayoutName(activeConfig);
    const rows = activeConfig[layoutName]?.rows;
    if (!Array.isArray(rows) || selectedRow < 0 || selectedRow >= rows.length) return null;
    const buttons = rows[selectedRow]?.buttons;
    if (!Array.isArray(buttons) || selectedButtonIndex < 0 || selectedButtonIndex >= buttons.length) return null;
    return {
      layout: layoutName,
      row: selectedRow,
      index: selectedButtonIndex,
      component: buttons[selectedButtonIndex],
    };
  }

  function updateClipboardButtons() {
    const copyBtn = document.getElementById("copy-button");
    const cutBtn = document.getElementById("cut-button");
    const pasteBtn = document.getElementById("paste-button");
    const deleteBtn = document.getElementById("delete-button");
    const hasSelection = getSelectedComponent() !== null;
    const busy = savingButton || addingButton || openingEditor;
    if (copyBtn) copyBtn.disabled = !editMode || busy || !hasSelection;
    if (cutBtn) cutBtn.disabled = !editMode || busy || !hasSelection;
    if (deleteBtn) deleteBtn.disabled = !editMode || busy || !hasSelection;
    if (pasteBtn) pasteBtn.disabled = !editMode || busy || !clipboardComponent || !activeConfig;
  }

  function updateUndoRedoButtons() {
    const historyControls = document.getElementById("history-controls");
    const undoBtn = document.getElementById("undo-button");
    const redoBtn = document.getElementById("redo-button");
    if (historyControls) {
      historyControls.hidden = currentMode !== "edit";
    }
    if (undoBtn) undoBtn.disabled = !editMode || undoStack.length === 0;
    if (redoBtn) redoBtn.disabled = !editMode || redoStack.length === 0;
    updateClipboardButtons();
  }

  function updateModeUI() {
    const controlBtn = document.getElementById("mode-control-btn");
    const editBtn = document.getElementById("mode-edit-btn");

    if (controlBtn) {
      controlBtn.classList.toggle("active", currentMode === "control");
      controlBtn.setAttribute("aria-checked", String(currentMode === "control"));
    }
    if (editBtn) {
      editBtn.classList.toggle("active", currentMode === "edit");
      editBtn.setAttribute("aria-checked", String(currentMode === "edit"));
    }

    updateUndoRedoButtons();
  }

  async function undoButtonEdit() {
    if (undoStack.length === 0 || !editMode || savingButton) return;
    const currentSnapshot = {
      yaml: (await editorSnapshot()).yaml,
      config: JSON.parse(JSON.stringify(activeConfig)),
      revision: editorRevision,
      selectedRow: selectedRow,
      selectedButton: selectedButtonIndex,
      layout: selectedLayout,
    };
    const prevState = undoStack.pop();
    redoStack.push(currentSnapshot);
    updateUndoRedoButtons();
    savingButton = true;
    try {
      const result = await apiFetch("/api/config/yaml", {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ yaml: prevState.yaml, revision: editorRevision }),
      });
      activeConfig = prevState.config;
      editorRevision = result.revision;
      if (prevState.selectedRow !== undefined && prevState.selectedButton !== undefined) {
        selectedRow = prevState.selectedRow;
        selectedButtonIndex = prevState.selectedButton;
        if (prevState.layout) selectedLayout = prevState.layout;
      }
      renderLayouts(activeConfig, selectedLayout);
      updateUndoRedoButtons();
      saveClientState();
      showError("Undo applied.");
    } catch (error) {
      redoStack.pop();
      undoStack.push(prevState);
      updateUndoRedoButtons();
      showError("Could not undo: " + error.message);
    } finally {
      savingButton = false;
      updateUndoRedoButtons();
    }
  }

  async function redoButtonEdit() {
    if (redoStack.length === 0 || !editMode || savingButton) return;
    const currentSnapshot = {
      yaml: (await editorSnapshot()).yaml,
      config: JSON.parse(JSON.stringify(activeConfig)),
      revision: editorRevision,
      selectedRow: selectedRow,
      selectedButton: selectedButtonIndex,
      layout: selectedLayout,
    };
    const nextState = redoStack.pop();
    undoStack.push(currentSnapshot);
    updateUndoRedoButtons();
    savingButton = true;
    try {
      const result = await apiFetch("/api/config/yaml", {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ yaml: nextState.yaml, revision: editorRevision }),
      });
      activeConfig = nextState.config;
      editorRevision = result.revision;
      if (nextState.selectedRow !== undefined && nextState.selectedButton !== undefined) {
        selectedRow = nextState.selectedRow;
        selectedButtonIndex = nextState.selectedButton;
        if (nextState.layout) selectedLayout = nextState.layout;
      }
      renderLayouts(activeConfig, selectedLayout);
      updateUndoRedoButtons();
      saveClientState();
      showError("Redo applied.");
    } catch (error) {
      undoStack.pop();
      redoStack.push(nextState);
      updateUndoRedoButtons();
      showError("Could not redo: " + error.message);
    } finally {
      savingButton = false;
      updateUndoRedoButtons();
    }
  }

  // ── Layout & Config Management ─────────────────────────────

  async function fetchLayout() {
    try {
      return await apiFetch("/api/config");
    } catch {
      return null;
    }
  }

  async function fetchConfigs() {
    try {
      return await apiFetch("/api/configs");
    } catch {
      return null;
    }
  }

  async function updateConfigState() {
    const data = await fetchConfigs();
    if (data && data.active) {
      activeFileName = data.active;
    }
    return data;
  }

  // ── Menu Setup ─────────────────────────────────────────────

  function setupMenu() {
    const menuButton = document.getElementById("menu-button");
    const menuDropdown = document.getElementById("menu-dropdown");
    const openMenuBtn = document.getElementById("menu-open");
    const saveAsMenuBtn = document.getElementById("menu-save-as");
    const deleteMenuBtn = document.getElementById("menu-delete");
    const undoButton = document.getElementById("undo-button");
    const redoButton = document.getElementById("redo-button");
    const copyButton = document.getElementById("copy-button");
    const cutButton = document.getElementById("cut-button");
    const pasteButton = document.getElementById("paste-button");
    const deleteButton = document.getElementById("delete-button");
    const controlBtn = document.getElementById("mode-control-btn");
    const editBtn = document.getElementById("mode-edit-btn");

    const openDialog = document.getElementById("open-dialog");
    const openForm = document.getElementById("open-form");
    const openSelect = document.getElementById("open-file-select");
    const openError = document.getElementById("open-error");
    const openCancel = document.getElementById("open-cancel");

    const saveAsDialog = document.getElementById("save-as-dialog");
    const saveAsForm = document.getElementById("save-as-form");
    const saveAsInput = saveAsForm ? saveAsForm.querySelector("input[name='filename']") : null;
    const saveAsError = document.getElementById("save-as-error");
    const saveAsCancel = document.getElementById("save-as-cancel");

    const deleteDialog = document.getElementById("delete-dialog");
    const deleteForm = document.getElementById("delete-form");
    const deleteMessage = document.getElementById("delete-message");
    const deleteError = document.getElementById("delete-error");
    const deleteCancel = document.getElementById("delete-cancel");

    if (menuButton && menuDropdown) {
      menuButton.addEventListener("click", (e) => {
        e.stopPropagation();
        menuDropdown.hidden = !menuDropdown.hidden;
      });

      document.addEventListener("click", (e) => {
        if (!menuContainerContains(e.target)) {
          menuDropdown.hidden = true;
        }
      });

      document.addEventListener("keydown", (e) => {
        if (e.key === "Escape") {
          menuDropdown.hidden = true;
          if (openDialog?.open) openDialog.close();
          if (saveAsDialog?.open) saveAsDialog.close();
          if (deleteDialog?.open) deleteDialog.close();
        }
        if (!document.querySelector("dialog[open]") && !isEditableInput(e.target)) {
          if ((e.key === "Delete" || e.key === "Backspace") && !e.ctrlKey && !e.metaKey && !e.altKey) {
            if (editMode && getSelectedComponent()) {
              e.preventDefault();
              void deleteSelectedComponent();
            }
          } else if ((e.ctrlKey || e.metaKey) && !e.altKey) {
            const key = e.key.toLowerCase();
            if (key === "z" && !e.shiftKey) {
              if (editMode && undoStack.length > 0) {
                e.preventDefault();
                void undoButtonEdit();
              }
            } else if ((key === "y" && !e.shiftKey) || (key === "z" && e.shiftKey)) {
              if (editMode && redoStack.length > 0) {
                e.preventDefault();
                void redoButtonEdit();
              }
            } else if (key === "c" && !e.shiftKey) {
              if (editMode && getSelectedComponent()) {
                e.preventDefault();
                copySelectedComponent();
              }
            } else if (key === "x" && !e.shiftKey) {
              if (editMode && getSelectedComponent()) {
                e.preventDefault();
                void cutSelectedComponent();
              }
            } else if (key === "v" && !e.shiftKey) {
              if (editMode && clipboardComponent && activeConfig) {
                e.preventDefault();
                void pasteClipboardComponent();
              }
            }
          }
        }
      });
    }

    if (undoButton) {
      undoButton.addEventListener("click", () => void undoButtonEdit());
    }
    if (redoButton) {
      redoButton.addEventListener("click", () => void redoButtonEdit());
    }
    if (copyButton) {
      copyButton.addEventListener("click", () => copySelectedComponent());
    }
    if (cutButton) {
      cutButton.addEventListener("click", () => void cutSelectedComponent());
    }
    if (pasteButton) {
      pasteButton.addEventListener("click", () => void pasteClipboardComponent());
    }
    if (deleteButton) {
      deleteButton.addEventListener("click", () => void deleteSelectedComponent());
    }
    if (controlBtn) controlBtn.addEventListener("click", (e) => { e.stopPropagation(); void switchMode("control"); });
    if (editBtn) editBtn.addEventListener("click", (e) => { e.stopPropagation(); void switchMode("edit"); });

    const modeToggle = document.getElementById("mode-toggle");
    if (modeToggle) {
      modeToggle.addEventListener("click", (e) => {
        if (e.target === modeToggle || e.target.tagName !== "BUTTON") {
          void switchMode();
        }
      });
    }

    function menuContainerContains(target) {
      const container = document.getElementById("menu-container");
      return container && container.contains(target);
    }

    // Open setup
    if (openMenuBtn && openDialog && openForm && openSelect) {
      openMenuBtn.addEventListener("click", async () => {
        menuDropdown.hidden = true;
        const data = await updateConfigState();
        if (data?.files) {
          openSelect.innerHTML = "";
          data.files.forEach((file) => {
            const option = document.createElement("option");
            option.value = file;
            option.textContent = file;
            if (file === activeFileName) option.selected = true;
            openSelect.appendChild(option);
          });
          openSelect.value = activeFileName;
        }
        if (openError) openError.textContent = "";
        showDialog(openDialog);
      });

      if (openCancel) {
        openCancel.addEventListener("click", () => openDialog.close());
      }

      openForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const selectedFile = openSelect.value;
        if (!selectedFile) return;

        try {
          await apiFetch("/api/config/select", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ file: selectedFile }),
          });
          openDialog.close();
          undoStack.length = 0;
          redoStack.length = 0;
          updateUndoRedoButtons();
          await updateConfigState();
          const currentConfig = await fetchLayout();
          if (currentConfig) {
            activeConfig = currentConfig;
            renderLayouts(activeConfig);
          }
        } catch (err) {
          if (openError) openError.textContent = err.message || "Could not open configuration";
        }
      });
    }

    // Save As setup
    if (saveAsMenuBtn && saveAsDialog && saveAsForm) {
      saveAsMenuBtn.addEventListener("click", async () => {
        menuDropdown.hidden = true;
        await updateConfigState();
        let currentName = (activeFileName || "config.yaml").replace(/\.(yaml|yml)$/i, "");
        if (saveAsInput) saveAsInput.value = currentName;
        if (saveAsError) saveAsError.textContent = "";
        showDialog(saveAsDialog);
        if (saveAsInput) {
          saveAsInput.focus();
          saveAsInput.select();
        }
      });

      if (saveAsCancel) {
        saveAsCancel.addEventListener("click", () => saveAsDialog.close());
      }

      saveAsForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!saveAsInput) return;
        let name = saveAsInput.value.trim();
        if (!name) return;
        name += ".yaml";

        try {
          await apiFetch("/api/config/saveas", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ file: name }),
          });
          saveAsDialog.close();
          undoStack.length = 0;
          redoStack.length = 0;
          updateUndoRedoButtons();
          await updateConfigState();
          const currentConfig = await fetchLayout();
          if (currentConfig) {
            activeConfig = currentConfig;
            renderLayouts(activeConfig);
          }
        } catch (err) {
          if (saveAsError) saveAsError.textContent = err.message || "Could not save configuration";
        }
      });
    }

    // Delete setup
    if (deleteMenuBtn && deleteDialog && deleteForm) {
      deleteMenuBtn.addEventListener("click", async () => {
        menuDropdown.hidden = true;
        await updateConfigState();
        if (deleteMessage) {
          deleteMessage.textContent = `Are you sure you want to delete configuration "${activeFileName}"?`;
        }
        if (deleteError) deleteError.textContent = "";
        showDialog(deleteDialog);
      });

      if (deleteCancel) {
        deleteCancel.addEventListener("click", () => deleteDialog.close());
      }

      deleteForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
          await apiFetch("/api/config", { method: "DELETE" });
          deleteDialog.close();
          undoStack.length = 0;
          redoStack.length = 0;
          updateUndoRedoButtons();
          await updateConfigState();
          const currentConfig = await fetchLayout();
          if (currentConfig) {
            activeConfig = currentConfig;
            renderLayouts(activeConfig);
          }
        } catch (err) {
          if (deleteError) deleteError.textContent = err.message || "Could not delete configuration";
        }
      });
    }
  }

  // ── Rendering & Contrast ───────────────────────────────────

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
    const rowCount = rows.filter((row) => row.buttons.length > 0).length;
    grid.style.setProperty("--row-gap", rowCount > 1
      ? `min(4px, ${40 / (rowCount - 1)}vh)` : "4px");

    rows.forEach((row, rowIndex) => {
      if (row.buttons.length === 0) return;

      const totalWeight = row.buttons.reduce((sum, b) => sum + (b.weight && b.weight > 0 ? b.weight : 100), 0);
      const rowWeight = (row.weight && row.weight > 0) ? row.weight : 100;

      const rowElement = document.createElement("div");
      rowElement.className = "grid-row";
      rowElement.style.flex = `${rowWeight} 1 0%`;
      rowElement.style.gridTemplateColumns = row.buttons
        .map((b) => `${b.weight && b.weight > 0 ? b.weight : 100}fr`)
        .join(" ");
      rowElement.style.setProperty("--column-count", row.buttons.length);
      rowElement.style.setProperty("--column-gap", row.buttons.length > 1
        ? `min(4px, ${50 / (row.buttons.length - 1)}cqw)` : "4px");

      row.buttons.forEach((btn, buttonIndex) => {
        const isLabel = btn.kind === "label";
        const isConfiguring = editMode;
        const isSelected = isConfiguring && orientation === selectedLayout && rowIndex === selectedRow && buttonIndex === selectedButtonIndex;
        const btnWeight = btn.weight && btn.weight > 0 ? btn.weight : 100;

        const el = document.createElement(isLabel && !isConfiguring ? "div" : "button");
        el.className = isLabel ? "btn grid-label" : "btn";
        if (isSelected) el.classList.add("selected");
        if (isLabel && isConfiguring) el.setAttribute("aria-label", `Edit label ${btn.label || "(empty)"}`);
        if (isLabel && !isConfiguring && !btn.label) el.setAttribute("aria-hidden", "true");
        el.style.backgroundColor = btn.color || (isLabel ? "transparent" : "#3498db");
        el.style.setProperty("--item-weight", btnWeight);
        el.style.setProperty("--total-weight", totalWeight);
        el.dataset.actionType = (btn.action || {}).type || "";
        el.dataset.config = JSON.stringify(btn.action || {});
        el.dataset.gamepadInput = btn.gamepad_input || "";
        el.dataset.layout = orientation;
        el.dataset.row = rowIndex;
        el.dataset.button = buttonIndex;
        // Initialize toggle state (default: off)
        toggleStates.set(el, false);

        const displayLabel = btn.kind === "game_button" ? gamepadInputLabel(btn.gamepad_input) : btn.label;
        el.textContent = displayLabel;
        rowElement.appendChild(el);

        if (isConfiguring && isSelected) {
          let prevWeight = 0;
          for (let i = 0; i < buttonIndex; i++) {
            prevWeight += (row.buttons[i].weight && row.buttons[i].weight > 0 ? row.buttons[i].weight : 100);
          }
          const centerFraction = (prevWeight + 0.5 * btnWeight) / totalWeight;
          const rightFraction = (prevWeight + btnWeight) / totalWeight;

          const edit = document.createElement("button");
          edit.type = "button";
          edit.className = "button-edit";
          edit.dataset.button = buttonIndex;
          const editIcon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
          editIcon.setAttribute("viewBox", "0 0 24 24");
          editIcon.setAttribute("aria-hidden", "true");
          const editPath = document.createElementNS("http://www.w3.org/2000/svg", "path");
          editPath.setAttribute("d", "M17 3a2.828 2.828 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z");
          editIcon.appendChild(editPath);
          edit.appendChild(editIcon);
          const editItem = isLabel ? "label" : (btn.kind === "game_button" ? "game button" : "button");
          edit.title = `Edit ${editItem}`;
          edit.setAttribute("aria-label", `Edit ${editItem} ${displayLabel || "(empty)"}`);
          edit.style.left = `calc(${100 * centerFraction}% + var(--column-gap) * ${centerFraction - 0.5})`;
          rowElement.appendChild(edit);
        }
      });

      if (editMode && orientation === selectedLayout && rowIndex === selectedRow) {
        let prevWeight = 0;
        for (let i = 0; i < selectedButtonIndex; i++) {
          prevWeight += (row.buttons[i].weight && row.buttons[i].weight > 0 ? row.buttons[i].weight : 100);
        }
        const selBtn = row.buttons[selectedButtonIndex];
        const selBtnWeight = selBtn && selBtn.weight && selBtn.weight > 0 ? selBtn.weight : 100;

        const leftFraction = prevWeight / totalWeight;
        const rightFraction = (prevWeight + selBtnWeight) / totalWeight;
        const centerFraction = (prevWeight + 0.5 * selBtnWeight) / totalWeight;

        const leftEdge = `calc(${100 * leftFraction}% + var(--column-gap) * ${leftFraction} + 2px)`;
        const rightEdge = `calc(${100 * rightFraction}% + var(--column-gap) * ${rightFraction - 1} - 2px)`;
        const center = `calc(${100 * centerFraction}% + var(--column-gap) * ${centerFraction - 0.5})`;
        const addButton = (index, side, position) => {
          const button = document.createElement("button");
          button.type = "button";
          button.className = "button-add button-add-" + position;
          button.dataset.button = index;
          button.dataset.side = side;
          button.textContent = "+";
          const between = side === "after" && index < row.buttons.length - 1;
          button.title = "Insert Button";
          const itemName = (item) => item.label || (item.kind === "label" ? "(empty label)" : "(unnamed button)");
          button.setAttribute("aria-label", between
            ? `Insert button between ${itemName(row.buttons[index])} and ${itemName(row.buttons[index + 1])}`
            : `Add button to the ${side === "before" ? "left" : "right"} of ${itemName(row.buttons[index])}`);
          button.style.left = position === "left" ? leftEdge : rightEdge;
          rowElement.appendChild(button);
        };
        if (selectedButtonIndex === 0) {
          addButton(0, "before", "left");
        } else {
          addButton(selectedButtonIndex - 1, "after", "left");
        }
        addButton(selectedButtonIndex, "after", "right");

        const addRowButton = (side, position) => {
          const button = document.createElement("button");
          button.type = "button";
          button.className = "row-add row-add-" + position;
          button.dataset.side = side;
          button.textContent = "+";
          const direction = side === "before" ? "above" : "below";
          button.setAttribute("aria-label", "Add row " + direction + " row " + (rowIndex + 1));
          button.title = "Insert Row";

          button.style.left = center;

          rowElement.appendChild(button);
        };
        addRowButton("before", "top");
        addRowButton("after", "bottom");
      }

      grid.appendChild(rowElement);
    });

    if (editMode) {
      const visibleRows = grid.querySelectorAll(".grid-row");
      if (visibleRows.length === 0) {
        const button = document.createElement("button");
        button.type = "button";
        button.className = "row-add empty-row-add";
        button.dataset.side = "before";
        button.textContent = "+";
        button.title = "Insert Row";
        button.setAttribute("aria-label", "Add first row");
        grid.appendChild(button);
      }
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
    const fallback = preferred === "portrait" ? "landscape" : "portrait";
    const layout = config[preferred];
    const other = config[fallback];
    if (layout && layout.rows && layout.rows.length > 0) return preferred;
    if (other && other.rows && other.rows.length > 0) return fallback;
    return layout && Array.isArray(layout.rows) ? preferred : fallback;
  }

  function renderLayouts(config, selectedLayout = null) {
    const layoutContainer = document.getElementById("layout-container");
    if (!layoutContainer) return;

    releaseHeldControls();
    layoutContainer.replaceChildren();

    if (selectedLayout) {
      renderGrid(config[selectedLayout].rows || [], layoutContainer, selectedLayout);
    } else if (config.orientation === "auto") {
      const orientation = autoOrientation(config);
      const layout = config[orientation];
      renderGrid(layout && layout.rows ? layout.rows : [], layoutContainer, orientation);
    } else {
      const usePortrait = config.orientation === "portrait" &&
        config.portrait && config.portrait.rows && config.portrait.rows.length > 0;
      const layout = usePortrait
        ? config.portrait
        : config.landscape || config.portrait;
      renderGrid(layout && layout.rows ? layout.rows : [], layoutContainer, usePortrait ? "portrait" : "landscape");
    }
    updateClipboardButtons();
  }

  // ── Drag-off & Action Configuration ────────────────────────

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
    if (config.type !== "key" && config.type !== "toggle") {
      return config;
    }

    const modifiers = new Map();
    const addActiveModifier = (button) => {
      const buttonConfig = JSON.parse(button.dataset.config);
      if (buttonConfig.type !== "key" && buttonConfig.type !== "toggle") return;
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
      if (state.el.isConnected) {
        addActiveModifier(state.el);
      }
    });
    activeGamepadButtons.forEach((states) => {
      states.forEach((state) => {
        if (state.el.isConnected) addActiveModifier(state.el);
      });
    });

    if (modifiers.size > 0) {
      config.keys = [...(config.keys || []), ...modifiers.values()];
    }
    return config;
  }

  // ── Button Event Handlers ──────────────────────────────────

  function handleButtonPress(el) {
    const state = {
      el,
      actionType: el.dataset.actionType,
      pendingAction: getActionConfig(el),
    };

    const isToggle = state.actionType === "toggle";

    if (state.actionType === "key" && !isToggle) {
      sendAction("press", el, state.pendingAction);
    }
    return state;
  }

  function handleDragOff(state, clientX, clientY, cancelled) {
    const outside = cancelled || isOutsideButton(state.el, clientX, clientY);
    completeButtonAction(state, !outside);
  }

  function completeButtonAction(state, activated) {
    const { el, actionType, pendingAction } = state;
    const isToggle = actionType === "toggle";
    const toggleOn = toggleStates.get(el) || false;

    if (isToggle && activated) {
      const newState = !toggleOn;
      toggleStates.set(el, newState);
      el.classList.toggle("toggle-on", newState);

      if (newState) {
        toggleActions.set(el, pendingAction);
        sendAction("press", el, pendingAction);
      } else {
        sendAction("release", el, toggleActions.get(el));
        toggleActions.delete(el);
      }
    } else if (actionType === "key" && !isToggle) {
      sendAction("release", el, pendingAction);
    } else if (activated && actionType === "type") {
      sendAction(actionType, el, pendingAction);
    }
  }

  function markPressed(el) {
    pressedCounts.set(el, (pressedCounts.get(el) || 0) + 1);
    el.classList.add("pressed");
  }

  function unmarkPressed(el) {
    const pressedCount = (pressedCounts.get(el) || 1) - 1;
    if (pressedCount === 0) {
      pressedCounts.delete(el);
      el.classList.remove("pressed");
    } else {
      pressedCounts.set(el, pressedCount);
    }
  }

  function finishPress(pointerId, clientX, clientY, cancelled) {
    const state = activePointers.get(pointerId);
    if (!state) return;

    activePointers.delete(pointerId);
    handleDragOff(state, clientX, clientY, cancelled);

    unmarkPressed(state.el);
  }

  // ── Action Sending & Error Display ─────────────────────────

  function sendAction(type, el, config) {
    const msg = { action: type };

    if (type === "key" || type === "press" || type === "release") {
      if (config.keys != null) {
        msg.keys = config.keys;
      }
    } else if (type === "type") {
      msg.text = config.text;
    }

    if (window._wsClient) {
      const err = window._wsClient.send(msg);
      if (err) {
        showError(err.message);
      }
    }
  }

  let toastTimer = null;
  function showError(message) {
    console.info(message);
    const toast = document.getElementById("error-toast");
    if (!toast) return;
    toast.textContent = message;
    toast.classList.add("visible");
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove("visible"), 3000);
  }

  // ── Event Delegation & Editor Actions ──────────────────────

  async function insertButton(selection) {
    if (!selection || addingButton || openingEditor || !editMode ||
        document.getElementById("button-dialog").open || document.getElementById("mode-edit-btn").disabled) return;
    const { el, side, kind } = selection;
    const layout = el ? el.dataset.layout : selection.layout;
    const row = el ? Number(el.dataset.row) : 0;
    const index = el ? Number(el.dataset.button) : 0;
    addingButton = true;
    const modeButton = document.getElementById("mode-edit-btn");
    modeButton.disabled = true;
    let originalConfig = null;
    try {
      originalConfig = activeConfig;
      const rows = [...(activeConfig[layout].rows || [])];
      let newRow = 0;
      let newIndex = 0;
      if (kind === "row") {
        newRow = rows.length === 0 ? 0 : row + (side === "after" ? 1 : 0);
        rows.splice(newRow, 0, { buttons: [{ kind: "label", label: "", color: "", action: {} }] });
      } else {
        newRow = row;
        newIndex = index + (side === "after" ? 1 : 0);
        const buttons = [...rows[row].buttons];
        buttons.splice(newIndex, 0, {
          label: "New button", color: "#3498db", action: { type: "key", keys: [] },
        });
        rows[row] = { ...rows[row], buttons };
      }
      activeConfig = { ...activeConfig, [layout]: { ...activeConfig[layout], rows } };
      selectedRow = newRow;
      selectedButtonIndex = newIndex;
      selectedLayout = layout;
      renderLayouts(activeConfig, layout);
      const added = document.querySelector(`.btn[data-layout="${layout}"][data-row="${newRow}"][data-button="${newIndex}"]`);
      if (!added) throw new Error("Could not find the new component in the layout");
      await openButtonEditor(added, { originalConfig, anchorRow: row, anchorButton: index, side, kind });
      if (!document.getElementById("button-dialog").open) {
        activeConfig = originalConfig;
        renderLayouts(activeConfig, layout);
      }
    } catch (error) {
      activeConfig = originalConfig;
      renderLayouts(activeConfig, layout);
      showError("Could not add " + kind + ": " + error.message);
    } finally {
      addingButton = false;
      modeButton.disabled = false;
      updateClipboardButtons();
    }
  }

  function cloneComponent(component) {
    return JSON.parse(JSON.stringify(component));
  }

  function isEditableInput(target) {
    return target instanceof HTMLElement &&
      (target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName));
  }

  function componentChangesForPaste(component) {
    const kind = component.kind === "label"
      ? "label"
      : (component.kind === "game_button" ? "game_button" : "button");
    const changes = {
      kind,
      color: component.color || (kind === "label" ? "" : "#3498db"),
    };
    if (kind !== "game_button") {
      changes.label = component.label || "";
    }
    if (component.weight && component.weight > 0) {
      changes.weight = component.weight;
    }
    if (kind === "game_button") {
      changes.gamepad_input = component.gamepad_input || "";
    }
    if (kind !== "label") {
      const action = component.action || {};
      const actionChanges = {
        type: action.type || "",
      };
      if (Array.isArray(action.keys) && action.keys.length > 0) {
        actionChanges.keys = [...action.keys];
      }
      if (action.type === "type" || action.text) {
        actionChanges.text = action.text || "";
      }
      changes.action = actionChanges;
    }
    return changes;
  }

  function copySelectedComponent() {
    if (!editMode || savingButton || addingButton || openingEditor) return;
    const sel = getSelectedComponent();
    if (!sel) return;
    clipboardComponent = cloneComponent(sel.component);
    saveClientState();
    updateClipboardButtons();
    showError("Component copied.");
  }

  async function patchWithUndo(target, snapshot, undoSelection) {
    const response = await fetch("/api/config/yaml", {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ revision: snapshot.revision, ...target }),
    });
    const conflict = response.status === 409;
    if (!response.ok) {
      const err = new Error((await response.text()).trim() || "HTTP " + response.status);
      err.conflict = conflict;
      throw err;
    }
    const result = await response.json();
    undoStack.push({
      yaml: snapshot.yaml,
      config: snapshot.config,
      revision: snapshot.revision,
      selectedRow: undoSelection.row,
      selectedButton: undoSelection.index,
      layout: undoSelection.layout,
    });
    redoStack.length = 0;
    return result;
  }

  async function deleteSelectedComponent() {
    if (!editMode || savingButton || addingButton || openingEditor) return;
    const sel = getSelectedComponent();
    if (!sel) return;
    savingButton = true;
    updateClipboardButtons();
    let conflict = false;
    try {
      const snapshot = await editorSnapshot();
      const result = await patchWithUndo(
        { layout: sel.layout, row: sel.row, button: sel.index, delete: true },
        snapshot,
        sel
      );
      activeConfig = result.config;
      editorRevision = result.revision;
      const rows = activeConfig[sel.layout]?.rows || [];
      selectedLayout = sel.layout;
      if (rows.length === 0) {
        selectedRow = 0;
        selectedButtonIndex = 0;
      } else {
        selectedRow = Math.min(sel.row, rows.length - 1);
        const btnLen = rows[selectedRow]?.buttons?.length || 0;
        selectedButtonIndex = btnLen > 0 ? Math.min(sel.index, btnLen - 1) : 0;
      }
      renderLayouts(activeConfig, sel.layout);
      saveClientState();
      showError("Component deleted.");
    } catch (error) {
      conflict = Boolean(error.conflict);
      showError("Could not delete component: " + error.message);
    } finally {
      savingButton = false;
      updateUndoRedoButtons();
      if (conflict) void refreshEditor();
    }
  }

  async function cutSelectedComponent() {
    if (!editMode || savingButton || addingButton || openingEditor) return;
    const sel = getSelectedComponent();
    if (!sel) return;
    const cutCopy = cloneComponent(sel.component);
    savingButton = true;
    updateClipboardButtons();
    let conflict = false;
    try {
      const snapshot = await editorSnapshot();
      const result = await patchWithUndo(
        { layout: sel.layout, row: sel.row, button: sel.index, delete: true },
        snapshot,
        sel
      );
      clipboardComponent = cutCopy;
      activeConfig = result.config;
      editorRevision = result.revision;
      const rows = activeConfig[sel.layout]?.rows || [];
      selectedLayout = sel.layout;
      if (rows.length === 0) {
        selectedRow = 0;
        selectedButtonIndex = 0;
      } else {
        selectedRow = Math.min(sel.row, rows.length - 1);
        const btnLen = rows[selectedRow]?.buttons?.length || 0;
        selectedButtonIndex = btnLen > 0 ? Math.min(sel.index, btnLen - 1) : 0;
      }
      renderLayouts(activeConfig, sel.layout);
      saveClientState();
      showError("Component cut.");
    } catch (error) {
      conflict = Boolean(error.conflict);
      showError("Could not cut component: " + error.message);
    } finally {
      savingButton = false;
      updateUndoRedoButtons();
      if (conflict) void refreshEditor();
    }
  }

  async function pasteClipboardComponent() {
    if (!editMode || !clipboardComponent || !activeConfig || savingButton || addingButton || openingEditor) return;
    const layout = selectedLayout || getCurrentLayoutName(activeConfig);
    const rows = activeConfig[layout]?.rows || [];
    const changes = componentChangesForPaste(clipboardComponent);
    let target;
    let nextRow = 0;
    let nextIndex = 0;
    let undoSelection;

    if (rows.length === 0) {
      target = { layout, row: 0, insert_row: "before", changes };
      undoSelection = { layout, row: 0, index: 0 };
    } else {
      const row = Math.max(0, Math.min(selectedRow, rows.length - 1));
      const buttons = rows[row]?.buttons || [];
      if (buttons.length === 0) {
        target = { layout, row, insert_row: "after", changes };
        nextRow = row + 1;
        nextIndex = 0;
        undoSelection = { layout, row, index: 0 };
      } else {
        const index = Math.max(0, Math.min(selectedButtonIndex, buttons.length - 1));
        target = { layout, row, button: index, insert: "after", changes };
        nextRow = row;
        nextIndex = index + 1;
        undoSelection = { layout, row, index };
      }
    }

    savingButton = true;
    updateClipboardButtons();
    let conflict = false;
    try {
      const snapshot = await editorSnapshot();
      const result = await patchWithUndo(target, snapshot, undoSelection);
      activeConfig = result.config;
      editorRevision = result.revision;
      selectedLayout = layout;
      selectedRow = nextRow;
      selectedButtonIndex = nextIndex;
      renderLayouts(activeConfig, layout);
      saveClientState();
      showError("Component pasted.");
    } catch (error) {
      conflict = Boolean(error.conflict);
      showError("Could not paste component: " + error.message);
    } finally {
      savingButton = false;
      updateUndoRedoButtons();
      if (conflict) void refreshEditor();
    }
  }

  function setupEventListeners() {
    const gridContainer = document.getElementById("controller");
    if (!gridContainer) return;

    setupDragAndDrop();

    gridContainer.addEventListener("pointerdown", (e) => {
      const el = e.target.closest(".btn");
      if (!el || el.classList.contains("grid-label") || currentMode !== "control" || activePointers.has(e.pointerId)) return;
      e.preventDefault();
      const state = handleButtonPress(el);
      activePointers.set(e.pointerId, state);
      markPressed(el);
      el.setPointerCapture(e.pointerId);
    });

    gridContainer.addEventListener("click", (e) => {
      if (suppressClickAfterDrag) {
        // A drag just ended and the browser synthesized a click on the common
        // ancestor of the pointerdown/pointerup targets. Consume it so it
        // cannot select or open a component, but never leave the flag set:
        // control clicks (which are siblings of .btn, never drag targets)
        // must still pass through.
        suppressClickAfterDrag = false;
        if (e.target.closest(".btn")) return;
      }
      const editControl = e.target.closest(".button-edit");
      if (editControl && editMode) {
        const el = editControl.parentElement.querySelector(`.btn[data-button="${editControl.dataset.button}"]`);
        void openButtonEditor(el);
        return;
      }
      const buttonControl = e.target.closest(".button-add");
      if (buttonControl && editMode) {
        const el = buttonControl.parentElement.querySelector(`.btn[data-button="${buttonControl.dataset.button}"]`);
        void insertButton({ el, side: buttonControl.dataset.side, kind: "button" });
        return;
      }
      const rowControl = e.target.closest(".row-add");
      if (rowControl && editMode) {
        const el = rowControl.parentElement.querySelector(".btn");
        void insertButton({ el, layout: rowControl.parentElement.dataset.layout, side: rowControl.dataset.side, kind: "row" });
        return;
      }
      const el = e.target.closest(".btn");
      if (!editMode || !el || addingButton) return;
      const layout = el.dataset.layout;
      const row = Number(el.dataset.row);
      const button = Number(el.dataset.button);
      if (layout === selectedLayout && row === selectedRow && button === selectedButtonIndex) {
        void openButtonEditor(el);
        return;
      }
      selectedLayout = layout;
      selectedRow = row;
      selectedButtonIndex = button;
      renderLayouts(activeConfig, selectedLayout);
      saveClientState();
    });

    gridContainer.addEventListener("dblclick", (e) => {
      if (suppressClickAfterDrag || !editMode) return;
      if (e.target.closest(".button-edit") || e.target.closest(".button-add") || e.target.closest(".row-add")) return;
      const el = e.target.closest(".btn");
      if (!el || addingButton) return;
      const layout = el.dataset.layout;
      const row = Number(el.dataset.row);
      const button = Number(el.dataset.button);
      selectedLayout = layout;
      selectedRow = row;
      selectedButtonIndex = button;
      renderLayouts(activeConfig, selectedLayout);
      saveClientState();
      const current = document.querySelector(`.btn[data-layout="${layout}"][data-row="${row}"][data-button="${button}"]`);
      void openButtonEditor(current || el);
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

    gridContainer.addEventListener("contextmenu", (e) => {
      if (e.target.closest(".btn")) {
        e.preventDefault();
      }
    });
  }

  // Mirrors the server's move semantics (cmd/server/button_editor.go) so the
  // selection can follow the moved component after a successful drop.
  function computeMovedPosition(source, target) {
    const layout = target.layout;
    const rows = activeConfig[layout]?.rows || [];
    const srcButtons = rows[source.row]?.buttons || [];
    if (source.row === target.row &&
        (source.button === target.button + 1 || source.button === target.button - 1)) {
      // Adjacent swap: the moved component takes the target's former slot.
      return { layout, row: target.row, button: target.button };
    }
    let tgtRow = target.row;
    let tgtBtn = target.button;
    if (srcButtons.length === 1) {
      // The source row is removed entirely.
      if (source.row < tgtRow) tgtRow--;
    } else if (source.row === tgtRow && source.button < tgtBtn) {
      tgtBtn--;
    }
    // "right"/"bottom" insert after the target; "left" (and same-row "top") insert before it.
    const insertAfter = target.position === "right" || target.position === "bottom";
    return { layout, row: tgtRow, button: insertAfter ? tgtBtn + 1 : tgtBtn };
  }

  function setupDragAndDrop() {
    const gridContainer = document.getElementById("controller");
    if (!gridContainer) return;

    let dragSource = null;
    let dragTarget = null;
    let isDraggingComponent = false;
    let dragStartX = 0;
    let dragStartY = 0;
    let lastMoveX = 0;
    let lastMoveY = 0;
    let lastDragTargetKey = null;
    const hysteresisThreshold = 6;

    gridContainer.addEventListener("pointerdown", (e) => {
      if (!editMode) return;
      suppressClickAfterDrag = false;
      const el = e.target.closest(".btn");
      if (!el || el.classList.contains("grid-label") || e.target.closest(".button-edit") || e.target.closest(".button-add")) return;
      dragStartX = e.clientX;
      dragStartY = e.clientY;
      dragSource = {
        layout: el.dataset.layout,
        row: Number(el.dataset.row),
        button: Number(el.dataset.button),
        el,
      };
      isDraggingComponent = false;
      dragTarget = null;
      lastDragTargetKey = null;
    });

    gridContainer.addEventListener("pointermove", (e) => {
      if (!editMode || !dragSource) return;
      const dx = e.clientX - dragStartX;
      const dy = e.clientY - dragStartY;
      if (!isDraggingComponent && Math.hypot(dx, dy) > 8) {
        isDraggingComponent = true;
        dragSource.el.classList.add("dragging");
      }
      if (!isDraggingComponent) return;

      if (dragTarget && Math.hypot(e.clientX - lastMoveX, e.clientY - lastMoveY) < hysteresisThreshold) {
        return;
      }

      e.preventDefault();
      const elemBelow = document.elementFromPoint(e.clientX, e.clientY);
      const targetBtn = elemBelow ? elemBelow.closest(".btn") : null;

      if (targetBtn && targetBtn !== dragSource.el) {
        const rect = targetBtn.getBoundingClientRect();
        const relY = (e.clientY - rect.top) / rect.height;
        const relX = (e.clientX - rect.left) / rect.width;

        let position = "right";
        const isSameTargetBtn = dragTarget && dragTarget.row === Number(targetBtn.dataset.row) && dragTarget.layout === targetBtn.dataset.layout;

        if (isSameTargetBtn && (dragTarget.position === "top" || dragTarget.position === "bottom") && relY >= 0.15 && relY <= 0.85) {
          position = dragTarget.position;
        } else if (isSameTargetBtn && (dragTarget.position === "left" || dragTarget.position === "right") && relY >= 0.08 && relY <= 0.92) {
          position = dragTarget.position;
        } else {
          if (relY < 0.08) {
            position = "top";
          } else if (relY > 0.92) {
            position = "bottom";
          } else if (relX < 0.5) {
            position = "left";
          } else {
            position = "right";
          }
        }

        const newTarget = {
          layout: targetBtn.dataset.layout,
          row: Number(targetBtn.dataset.row),
          button: Number(targetBtn.dataset.button),
          position,
        };

        const targetKey = `${newTarget.layout}-${newTarget.row}-${newTarget.button}-${newTarget.position}`;

        if (targetKey !== lastDragTargetKey) {
          dragTarget = newTarget;
          lastDragTargetKey = targetKey;
          lastMoveX = e.clientX;
          lastMoveY = e.clientY;

          gridContainer.querySelectorAll(".btn").forEach(b => {
            b.classList.remove("drop-left", "drop-right", "drop-top", "drop-bottom");
          });
          if (position === "top") targetBtn.classList.add("drop-top");
          else if (position === "bottom") targetBtn.classList.add("drop-bottom");
          else if (position === "left") targetBtn.classList.add("drop-left");
          else targetBtn.classList.add("drop-right");
        }
      }
    });

    const finishDragDrop = async (e) => {
      if (!dragSource) return;
      if (isDraggingComponent) {
        e.preventDefault();
        suppressClickAfterDrag = true;
        dragSource.el.classList.remove("dragging");
        gridContainer.querySelectorAll(".btn").forEach(b => {
          b.classList.remove("drop-left", "drop-right", "drop-top", "drop-bottom");
        });

        const source = dragSource;
        const target = dragTarget;
        dragSource = null;
        dragTarget = null;
        lastDragTargetKey = null;
        isDraggingComponent = false;

        if (!target || (source.layout === target.layout && source.row === target.row && source.button === target.button)) {
          return;
        }

        savingButton = true;
        try {
          const snapshot = await editorSnapshot();
          editorRevision = snapshot.revision;
          const response = await fetch("/api/config/yaml", {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              revision: editorRevision,
              layout: source.layout,
              row: source.row,
              button: source.button,
              target_row: target.row,
              target_button: target.button,
              position: target.position,
            }),
          });
          if (!response.ok) {
            throw new Error((await response.text()).trim() || "HTTP " + response.status);
          }
          const result = await response.json();

          const moved = computeMovedPosition(source, target);
          undoStack.push({
            yaml: snapshot.yaml,
            config: snapshot.config,
            revision: snapshot.revision,
            selectedRow: source.row,
            selectedButton: source.button,
            layout: source.layout,
          });
          redoStack.length = 0;
          updateUndoRedoButtons();

          activeConfig = result.config;
          editorRevision = result.revision;
          selectedLayout = moved.layout;
          selectedRow = moved.row;
          selectedButtonIndex = moved.button;
          renderLayouts(activeConfig, selectedLayout);
          saveClientState();
          showError("Component moved.");
        } catch (error) {
          // The server applies moves atomically, so a failed PATCH leaves the
          // on-disk config unchanged and activeConfig untouched.
          showError("Could not move component: " + error.message);
        } finally {
          savingButton = false;
          updateUndoRedoButtons();
        }
      } else {
        dragSource = null;
        isDraggingComponent = false;
      }
    };

    gridContainer.addEventListener("pointerup", finishDragDrop);
    gridContainer.addEventListener("pointercancel", finishDragDrop);
  }

  async function editorSnapshot(params = "") {
    return await apiFetch("/api/config/yaml?parsed=1" + params, { cache: "no-store" });
  }

  function releaseHeldControls() {
    for (const pointerId of Array.from(activePointers.keys())) {
      finishPress(pointerId, 0, 0, true);
    }
    activeGamepadButtons.forEach((states, id) => {
      finishGamepadButtons(states);
      activeGamepadButtons.set(id, []);
    });
    toggleActions.forEach((action, button) => {
      sendAction("release", button, action);
      button.classList.remove("toggle-on");
    });
    toggleActions.clear();
    toggleStates.clear();
  }

  async function switchMode(targetMode = null) {
    const menuDropdown = document.getElementById("menu-dropdown");
    if (menuDropdown) menuDropdown.hidden = true;
    try {
      const snapshot = await editorSnapshot();
      activeConfig = snapshot.config;
      editorRevision = snapshot.revision;

      if (targetMode) {
        currentMode = targetMode;
      } else {
        if (currentMode === "control") currentMode = "edit";
        else currentMode = "control";
      }
      editMode = currentMode === "edit";

      if (currentMode === "edit") {
        if (!selectedLayout) {
          selectedLayout = getCurrentLayoutName(snapshot.config);
        }
        selectedRow = 0;
        selectedButtonIndex = 0;
      }

      renderLayouts(activeConfig);
      document.getElementById("controller").classList.toggle("editing", currentMode === "edit");
      updateUndoRedoButtons();
      updateModeUI();
      saveClientState();
    } catch (error) {
      showError("Could not switch mode: " + error.message);
      updateModeUI();
    }
  }

  function updateActionFields() {
    const form = document.getElementById("button-form");
    const kind = form.elements.kind.value;
    const isLabel = kind === "label";
    const isGameButton = kind === "game_button";

    const labelRow = form.elements.label?.closest(".form-row");
    if (labelRow) {
      labelRow.hidden = isGameButton;
    }

    form.querySelectorAll("[data-button-only]").forEach((group) => {
      group.hidden = isLabel;
    });

    form.querySelectorAll("[data-game-button-only]").forEach((group) => {
      group.hidden = !isGameButton;
    });

    const actionRow = form.elements.type.closest(".form-row, label");
    if (actionRow) {
      actionRow.hidden = isLabel;
    }

    form.querySelectorAll("[data-action]").forEach((group) => {
      const activeType = form.elements.type.value;
      const actions = group.dataset.action.split(/\s+/);
      group.hidden = isLabel || !actions.includes(activeType);
    });
  }

  function pickerColor(el) {
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 1;
    const context = canvas.getContext("2d");
    if (!context) throw new Error("Colour picker is unavailable");
    context.fillStyle = getComputedStyle(document.body).backgroundColor;
    context.fillRect(0, 0, 1, 1);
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
    const limit = landscape ? Math.max(160, available) : Math.max(160, viewport * 0.5);
    dialog.style.setProperty("--editor-limit", limit + "px");
    const dialogRect = dialog.getBoundingClientRect();
    const size = landscape ? dialogRect.width : dialogRect.height;
    const inset = Math.max(0, Math.min(viewport * 0.1, viewport * 0.5 - size, available - size));
    dialog.style.setProperty("--editor-inset", inset + "px");
  }

  function previewButton() {
    if (!selectedButton) return;
    const fields = document.getElementById("button-form").elements;
    const layout = selectedButton.layout;
    const row = selectedButton.row;
    const index = selectedButton.index;
    const button = selectedButton.button;

    if (fields.weight) {
      const w = parseFloat(fields.weight.value);
      button.weight = (!isNaN(w) && w > 0) ? w : 100;
    }
    if (fields.row_weight) {
      const rw = parseFloat(fields.row_weight.value);
      const rowObj = activeConfig[layout].rows[row];
      if (rowObj) {
        rowObj.weight = (!isNaN(rw) && rw > 0) ? rw : 100;
      }
    }

    renderLayouts(activeConfig, layout);

    const el = document.querySelector(`.btn[data-layout="${layout}"][data-row="${row}"][data-button="${index}"]`);
    if (el && el.isConnected) {
      selectedButton.el = el;
      const gamepadSelect = fields.gamepad_input;
      const selectedOpt = gamepadSelect?.options?.[gamepadSelect.selectedIndex];
      el.textContent = fields.kind.value === "game_button"
        ? (selectedOpt ? selectedOpt.textContent : gamepadInputLabel(gamepadSelect?.value))
        : fields.label.value;
      el.classList.toggle("grid-label", fields.kind.value === "label");
      el.style.backgroundColor = fields.color.value === selectedButton.pickerColor
        ? selectedButton.originalColor : fields.color.value;
      const canvas = document.createElement("canvas");
      canvas.width = canvas.height = 1;
      const context = canvas.getContext("2d", { willReadFrequently: true });
      if (context) {
        updateButtonContrast(context, el);
      }
    }
  }

  async function openButtonEditor(el, newRow = null) {
    if (openingEditor || document.getElementById("button-dialog").open) return;
    const layout = el.dataset.layout;
    const row = Number(el.dataset.row);
    const index = Number(el.dataset.button);
    const revision = editorRevision;
    const button = activeConfig[layout].rows[row].buttons[index];
    const action = button.action || {};
    if (!editMode || revision !== editorRevision || !el.isConnected) return;
    const form = document.getElementById("button-form");
    const fields = form.elements;
    let kindValue = "button";
    if (button.kind === "label") {
      kindValue = "label";
    } else if (button.kind === "game_button") {
      kindValue = "game_button";
    }
    fields.kind.value = kindValue;
    fields.label.value = button.label || "";
    try {
      fields.color.value = pickerColor(el);
    } catch (error) {
      showError("Could not open button: " + error.message);
      return;
    }
    const customOption = fields.type.querySelector("option[data-custom]");
    if (customOption) customOption.remove();
    if (fields.gamepad_input) {
      const customGamepadOption = fields.gamepad_input.querySelector("option[data-custom]");
      if (customGamepadOption) customGamepadOption.remove();
      const gamepadInput = button.gamepad_input || "";
      if (![...fields.gamepad_input.options].some((option) => option.value === gamepadInput)) {
        const option = document.createElement("option");
        option.value = gamepadInput;
        option.textContent = gamepadInput;
        option.dataset.custom = "true";
        fields.gamepad_input.appendChild(option);
      }
      fields.gamepad_input.value = gamepadInput;
    }
    if (button.kind === "label") {
      fields.type.value = "key";
    } else if (![...fields.type.options].some((option) => option.value === action.type)) {
      const option = document.createElement("option");
      option.value = action.type || "";
      option.textContent = action.type || "(no action)";
      option.dataset.custom = "true";
      fields.type.appendChild(option);
      fields.type.value = option.value;
    } else {
      fields.type.value = action.type || "";
    }
    const joinedKeys = (action.keys || []).map((k) => {
      if (k === "AudioVolumeUp") return "VolumeUp";
      if (k === "AudioVolumeDown") return "VolumeDown";
      if (k === "AudioVolumeMute") return "VolumeMute";
      return k;
    }).join(" ");
    fields.keys.value = joinedKeys ? joinedKeys + " " : "";
    const backdrop = document.getElementById("key-backdrop");
    if (backdrop) {
      const parts = fields.keys.value.split(/(\s+)/);
      backdrop.innerHTML = parts.map((part) => {
        if (/^\s+$/.test(part)) {
          return part.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
        }
        const trimmed = part.trim();
        if (!trimmed) return "";
        const escaped = trimmed.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
        if (!isKeyValid(trimmed)) {
          return `<span class="invalid-key">${escaped}</span>`;
        }
        return escaped;
      }).join("");
    }
    fields.text.value = action.text || "";
    const rowObj = activeConfig[layout].rows[row];
    if (fields.weight) {
      fields.weight.value = (button.weight && button.weight > 0) ? button.weight : 100;
    }
    if (fields.row_weight) {
      fields.row_weight.value = (rowObj.weight && rowObj.weight > 0) ? rowObj.weight : 100;
    }
    selectedButton = {
      layout, row, index, button, rowObj, revision, el, newRow,
      isNew: newRow !== null, labelDefaultsApplied: false,
      pickerColor: fields.color.value, originalColor: el.style.backgroundColor,
      originalLabel: button.label || "",
      originalColorValue: fields.color.value,
      originalKind: kindValue,
      originalGamepadInput: button.gamepad_input || "",
      originalWeight: (button.weight && button.weight > 0) ? button.weight : 100,
      originalRowWeight: (rowObj.weight && rowObj.weight > 0) ? rowObj.weight : 100,
      originalActionType: action.type || "",
      originalKeys: [...(action.keys || [])],
      originalText: action.text || "",
      originalContrast: ["needs-dark-text", "needs-dark-text-active", "contrast-unknown"]
        .filter((name) => el.classList.contains(name)),
    };
    document.getElementById("button-error").textContent = "";
    updateActionFields();
    updateSaveButton();
    showDialog(document.getElementById("button-dialog"));
    document.getElementById("controller").classList.add("button-dialog-open");
    positionButtonEditor();
    if (kindValue === "game_button" && fields.gamepad_input) {
      fields.gamepad_input.focus();
    } else {
      fields.label.focus();
    }
  }

  function buttonChanges() {
    const form = document.getElementById("button-form");
    const fields = form.elements;
    if (!selectedButton) return {};
    const changes = {};
    const actionChanges = {};

    const kind = fields.kind.value;
    if (kind !== selectedButton.originalKind) {
      changes.kind = kind;
    }

    if (kind === "game_button") {
      if (selectedButton.originalLabel !== "" && kind === selectedButton.originalKind) {
        changes.label = "";
      }
    } else {
      const labelVal = fields.label.value;
      if (labelVal !== selectedButton.originalLabel) {
        changes.label = labelVal;
      }
    }

    const colorVal = fields.color.value;
    if (colorVal !== selectedButton.originalColorValue) {
      changes.color = colorVal;
    }

    if (fields.weight) {
      const w = parseFloat(fields.weight.value);
      const currentWeight = (!isNaN(w) && w > 0) ? w : 100;
      if (currentWeight !== selectedButton.originalWeight) {
        changes.weight = currentWeight;
      }
    }

    if (fields.row_weight) {
      const rw = parseFloat(fields.row_weight.value);
      const currentRowWeight = (!isNaN(rw) && rw > 0) ? rw : 100;
      if (currentRowWeight !== selectedButton.originalRowWeight) {
        changes.row_weight = currentRowWeight;
      }
    }

    if (kind === "label") return changes;

    if (kind === "game_button" && fields.gamepad_input) {
      const gamepadInput = fields.gamepad_input.value;
      if (gamepadInput !== selectedButton.originalGamepadInput) {
        changes.gamepad_input = gamepadInput;
      }
    }

    const type = fields.type.value;
    if (type !== selectedButton.originalActionType) {
      actionChanges.type = type;
    }

    if (type === "key" || type === "toggle") {
      const tokens = fields.keys.value.split(/\s+/).map((key) => key.trim()).filter(Boolean);
      const validKeys = [...new Set(tokens.filter((k) => isKeyValid(k)).map((k) => normalizeKeyName(k)))];
      if (JSON.stringify(validKeys) !== JSON.stringify(selectedButton.originalKeys)) {
        actionChanges.keys = validKeys;
      }
    } else if (type === "type") {
      const textVal = fields.text.value;
      if (textVal !== selectedButton.originalText) {
        actionChanges.text = textVal;
      }
    }

    if (Object.keys(actionChanges).length > 0) {
      changes.action = actionChanges;
    }
    return changes;
  }

  function updateSaveButton() {
    document.getElementById("button-save").disabled =
      savingButton || !selectedButton || (!selectedButton.newRow && Object.keys(buttonChanges()).length === 0);
  }

  async function saveButton(event) {
    event.preventDefault();
    if (!selectedButton || savingButton) return;
    const form = event.currentTarget;
    const fields = form.elements;

    if (fields.keys && fields.kind && fields.kind.value !== "label") {
      const tokens = fields.keys.value.split(/\s+/).map((key) => key.trim()).filter(Boolean);
      const invalidKeys = tokens.filter((k) => !isKeyValid(k));
      if (invalidKeys.length > 0) {
        showError("Removed invalid key(s): " + invalidKeys.join(", "));
      }
    }

    const changes = buttonChanges();
    const kind = fields.kind?.value;
    const type = fields.type?.value;
    const isKeyWithoutKeys = kind !== "label" && (type === "key" || type === "toggle") &&
      (changes.action?.keys ?? selectedButton.button.action?.keys ?? []).length === 0;

    if (!selectedButton.newRow && !Object.keys(changes).length) {
      return;
    }
    savingButton = true;
    form.querySelector("fieldset").disabled = true;
    document.getElementById("button-error").textContent = "";
    try {
      const snapshot = await editorSnapshot();
      const draft = selectedButton.newRow;
      const target = !draft
        ? { row: selectedButton.row, button: selectedButton.index }
        : draft.kind === "row"
          ? { row: draft.anchorRow, insert_row: draft.side }
          : { row: draft.anchorRow, button: draft.anchorButton, insert: draft.side };
      const request = { revision: selectedButton.revision, layout: selectedButton.layout, ...target, changes };
      const result = await apiFetch("/api/config/yaml", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(request),
      });
      // Only record history once the server accepted the change.
      undoStack.push({
        yaml: snapshot.yaml,
        config: snapshot.config,
        revision: snapshot.revision,
        selectedRow: selectedButton.row,
        selectedButton: selectedButton.index,
        layout: selectedButton.layout,
      });
      redoStack.length = 0;
      updateUndoRedoButtons();
      const savedLayout = selectedButton.layout;
      activeConfig = result.config;
      editorRevision = result.revision;
      selectedButton = null;
      renderLayouts(activeConfig, savedLayout);
      document.getElementById("button-dialog").close();

      if (isKeyWithoutKeys) {
        showError("Warning: No valid action (keys) has been set.");
      }
    } catch (error) {
      document.getElementById("button-error").textContent = error.message;
    } finally {
      savingButton = false;
      form.querySelector("fieldset").disabled = false;
      updateSaveButton();
      updateUndoRedoButtons();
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

  function setupKeyAutocomplete() {
    const form = document.getElementById("button-form");
    if (!form) return;
    const textarea = form.elements.keys;
    if (!textarea) return;

    function updateKeyChipsFilter() {
      const pos = textarea.selectionStart;
      const val = textarea.value;
      let start = pos;
      while (start > 0 && !/\s/.test(val[start - 1])) {
        start--;
      }
      const currentWord = val.substring(start, pos).trim();

      const chips = form.querySelectorAll(".key-chip");
      chips.forEach((chip) => {
        const keyName = chip.dataset.key;
        if (!keyName) return;
        const isPermanentlyUnsafe = chip.hasAttribute("title") && chip.getAttribute("title") === "Unsafe";
        if (isPermanentlyUnsafe) return;

        if (currentWord.length === 0) {
          chip.disabled = false;
        } else {
          const matches = keyName.toLowerCase().startsWith(currentWord.toLowerCase());
          chip.disabled = !matches;
        }
      });
    }

    function updateKeyBackdrop() {
      const backdrop = document.getElementById("key-backdrop");
      if (!backdrop) return;
      const val = textarea.value;
      const parts = val.split(/(\s+)/);
      backdrop.innerHTML = parts.map((part) => {
        if (/^\s+$/.test(part)) {
          return part.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
        }
        const trimmed = part.trim();
        if (!trimmed) return "";
        const escaped = trimmed.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");
        if (!isKeyValid(trimmed)) {
          return `<span class="invalid-key">${escaped}</span>`;
        }
        return escaped;
      }).join("");
    }

    textarea.addEventListener("input", () => {
      updateKeyChipsFilter();
      updateKeyBackdrop();
    });
    textarea.addEventListener("click", () => {
      updateKeyChipsFilter();
      updateKeyBackdrop();
    });
    textarea.addEventListener("keyup", () => {
      updateKeyChipsFilter();
      updateKeyBackdrop();
    });

    const chipsContainer = form.querySelector(".key-chips");
    if (chipsContainer) {
      chipsContainer.addEventListener("click", (e) => {
        const chip = e.target.closest(".key-chip");
        if (!chip || chip.disabled) return;
        const keyName = chip.dataset.key;
        if (!keyName) return;
        const val = textarea.value;
        const pos = textarea.selectionStart;

        let start = pos;
        while (start > 0 && !/\s/.test(val[start - 1])) {
          start--;
        }
        let end = pos;
        while (end < val.length && !/\s/.test(val[end])) {
          end++;
        }
        const currentWord = val.substring(start, end).trim();

        let newVal, newPos;
        if (currentWord.length > 0 && keyName.toLowerCase().startsWith(currentWord.toLowerCase())) {
          newVal = val.substring(0, start) + keyName + " " + val.substring(end);
          newPos = start + keyName.length + 1;
        } else {
          const before = val.substring(0, pos);
          const after = val.substring(pos);
          const separator = before.length > 0 && !/\s$/.test(before) ? " " : "";
          const addition = separator + keyName + " ";
          newVal = before + addition + after;
          newPos = before.length + addition.length;
        }

        textarea.value = newVal;
        textarea.setSelectionRange(newPos, newPos);
        textarea.focus();
        updateKeyChipsFilter();
        updateKeyBackdrop();
        textarea.dispatchEvent(new Event("input", { bubbles: true }));
      });
    }

    document.addEventListener("pointerdown", (e) => {
      const textarea = form.elements.keys;
      const chips = form.querySelector(".key-chips");
      if (!textarea) return;

      if (document.activeElement === textarea) {
        const target = e.target;
        if (!textarea.contains(target) && (!chips || !chips.contains(target))) {
          textarea.blur();
        }
      }
    });

    updateKeyChipsFilter();
    updateKeyBackdrop();
  }

  function setupEditor() {
    const form = document.getElementById("button-form");
    form.elements.kind.addEventListener("change", updateActionFields);
    form.elements.type.addEventListener("change", updateActionFields);
    form.elements.kind.addEventListener("change", () => {
      if (form.elements.kind.value === "label" && selectedButton &&
          selectedButton.isNew && !selectedButton.labelDefaultsApplied) {
        try {
          form.elements.color.value = pickerColor(document.body);
        } catch (error) {
          showError("Could not select the background colour: " + error.message);
          return;
        }
        form.elements.label.value = "";
        selectedButton.labelDefaultsApplied = true;
      }
      updateActionFields();
      previewButton();
      updateSaveButton();
    });
    form.addEventListener("input", updateSaveButton);
    form.addEventListener("change", updateSaveButton);
    const previewChangedField = (event) => {
      if (["label", "color", "weight", "row_weight", "gamepad_input"].includes(event.target.name)) previewButton();
    };
    form.addEventListener("input", previewChangedField);
    form.addEventListener("change", previewChangedField);
    form.addEventListener("submit", saveButton);
    const rowWeightInput = form.elements.row_weight;
    if (rowWeightInput) {
      const showHeightTip = () => {
        showError("This sets the height for all components in the row");
      };
      rowWeightInput.addEventListener("focus", showHeightTip);
      rowWeightInput.addEventListener("input", showHeightTip);
    }
    setupKeyAutocomplete();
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
      document.getElementById("controller").classList.remove("button-dialog-open");
      if (selectedButton && selectedButton.newRow) {
        activeConfig = selectedButton.newRow.originalConfig;
        renderLayouts(activeConfig, selectedButton.layout);
      } else if (selectedButton) {
        selectedButton.button.weight = selectedButton.originalWeight;
        const rowObj = activeConfig[selectedButton.layout]?.rows[selectedButton.row];
        if (rowObj) rowObj.weight = selectedButton.originalRowWeight;
        renderLayouts(activeConfig, selectedButton.layout);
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

  // ── WebSocket Handlers & Status ─────────────────────────────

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
        saveClientState();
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
        saveClientState();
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

  function updateStatus(state) {
    const indicator = document.getElementById("status-indicator");
    if (indicator) {
      const connected = state === "connected";
      indicator.classList.toggle("connected", connected);
      indicator.setAttribute("aria-label", connected ? "Server connected" : "Server disconnected");
    }
  }

  function setupGamepadStatus() {
    window.addEventListener("gamepadconnected", updateGamepads);
    window.addEventListener("gamepaddisconnected", updateGamepads);
    document.addEventListener("visibilitychange", () => {
      if (document.hidden) {
        activeGamepadButtons.forEach((states, id) => {
          finishGamepadButtons(states);
          activeGamepadButtons.set(id, []);
        });
      } else {
        updateGamepads();
      }
    });
    updateGamepads();
    requestAnimationFrame(pollGamepads);
  }

  const gamepadButtonNames = [
    "A", "B", "X", "Y", "L1", "R1", "L2", "R2", "Select",
    "Start", "L3", "R3", "Up", "Down", "Left", "Right", "Home",
  ];

  function finishGamepadButtons(states) {
    states.forEach((state) => {
      if (state.actionType === "key") completeButtonAction(state, false);
      unmarkPressed(state.el);
    });
  }

  let gamepadErrorReported = false;

  function updateGamepads() {
    const pressed = new Map();
    let gamepads = [];
    try {
      if (typeof navigator.getGamepads === "function") gamepads = navigator.getGamepads();
      gamepadErrorReported = false;
    } catch (error) {
      if (!gamepadErrorReported) showError("Could not read gamepads: " + error.message);
      gamepadErrorReported = true;
    }
    const indicator = document.getElementById("gamepad-indicator");
    if (indicator) {
      const available = Array.from(gamepads).some((gamepad) => gamepad && gamepad.connected);
      indicator.classList.toggle("connected", available);
      indicator.setAttribute("aria-label", available ? "Gamepad available" : "Gamepad unavailable");
    }
    for (const gamepad of gamepads) {
      if (!gamepad || !gamepad.connected) continue;
      gamepadButtonNames.forEach((name, index) => {
        if (!gamepad.buttons[index]?.pressed) return;
        const id = `${gamepad.index}:${index}`;
        pressed.set(id, name);
      });
    }
    activeGamepadButtons.forEach((states, id) => {
      if (pressed.has(id)) return;
      finishGamepadButtons(states);
      activeGamepadButtons.delete(id);
    });
    pressed.forEach((name, id) => {
      if (activeGamepadButtons.has(id)) return;
      const states = [];
      activeGamepadButtons.set(id, states);
      if (currentMode !== "control" || document.hidden) return;
      const buttons = document.querySelectorAll("#layout-container .btn[data-gamepad-input]");
      buttons.forEach((el) => {
        if (el.dataset.gamepadInput !== name) return;
        const state = handleButtonPress(el);
        states.push(state);
        markPressed(el);
        if (state.actionType !== "key") completeButtonAction(state, true);
      });
    });
  }

  function pollGamepads() {
    updateGamepads();
    requestAnimationFrame(pollGamepads);
  }

  // ── Orientation Handling ───────────────────────────────────

  function handleOrientationChange(config) {
    if (config && config.orientation === "auto" && !document.getElementById("button-dialog").open) {
      const grid = document.querySelector("#layout-container .grid");
      if (!grid || grid.dataset.layout !== autoOrientation(config)) renderLayouts(config);
    }
  }

  // ── Public API ─────────────────────────────────────────────

  return {
    async init() {
      await updateConfigState();
      setupMenu();
      updateModeUI();
      updateUndoRedoButtons();

      try {
        const saved = sessionStorage.getItem("quando_client_state");
        if (saved) {
          const state = JSON.parse(saved);
          if (state.editMode) {
            currentMode = "edit";
            editMode = true;
            document.getElementById("controller").classList.add("editing");
            updateModeUI();
          }
          if (state.selectedLayout) selectedLayout = state.selectedLayout;
          if (typeof state.selectedRow === "number") selectedRow = state.selectedRow;
          if (typeof state.selectedButtonIndex === "number") selectedButtonIndex = state.selectedButtonIndex;
          if (state.clipboardComponent && typeof state.clipboardComponent === "object") {
            clipboardComponent = state.clipboardComponent;
          }
        }
      } catch (e) {
        // Ignore
      }

      (async () => {
        const config = await fetchLayout();
        activeConfig = config || (typeof layoutConfig !== "undefined" ? layoutConfig : null);
        if (activeConfig) {
          renderLayouts(activeConfig);
        }
        updateClipboardButtons();
      })();

      setupEventListeners();
      setupEditor();
      setupWSHandlers();
      setupGamepadStatus();

      const orientationMedia = window.matchMedia("(orientation: landscape)");
      const onOrientationChange = () => {
        handleOrientationChange(activeConfig);
      };
      orientationMedia.addEventListener("change", onOrientationChange);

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
