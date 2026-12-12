// Grid renderer and event handler for the controller UI.
// Expects `layoutConfig` to be a global JS object with the server-provided config.

const GRID = (function () {
  const activePointers = new Map();
  const pressedCounts = new Map();
  const undoStack = [];
  const redoStack = [];
  let activeConfig = null;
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

  // ── Helper Utilities ───────────────────────────────────────

  function showDialog(dialog) {
    if (!dialog) return;
    if (typeof dialog.showModal === "function") {
      dialog.showModal();
    } else {
      dialog.setAttribute("open", "");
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

  function updateUndoRedoButtons() {
    const historyControls = document.getElementById("history-controls");
    const undoBtn = document.getElementById("undo-button");
    const redoBtn = document.getElementById("redo-button");
    if (historyControls) {
      historyControls.hidden = !editMode;
    }
    if (undoBtn) undoBtn.disabled = !editMode || undoStack.length === 0;
    if (redoBtn) redoBtn.disabled = !editMode || undoStack.length === 0;
  }

  function updateModeUI() {
    const controlBtn = document.getElementById("mode-control-btn");
    const editBtn = document.getElementById("mode-edit-btn");
    if (controlBtn && editBtn) {
      controlBtn.classList.toggle("active", !editMode);
      controlBtn.setAttribute("aria-checked", String(!editMode));
      editBtn.classList.toggle("active", editMode);
      editBtn.setAttribute("aria-checked", String(editMode));
      controlBtn.disabled = false;
      editBtn.disabled = false;
    }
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
      const restoredButton = document.querySelector(`.btn[data-layout="${selectedLayout}"][data-row="${selectedRow}"][data-button="${selectedButtonIndex}"]`);
      if (restoredButton) {
        restoredButton.click();
      }
      showError("Undo applied.");
    } catch (error) {
      redoStack.pop();
      undoStack.push(prevState);
      updateUndoRedoButtons();
      showError("Could not undo: " + error.message);
    } finally {
      savingButton = false;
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
      const restoredButton = document.querySelector(`.btn[data-layout="${selectedLayout}"][data-row="${selectedRow}"][data-button="${selectedButtonIndex}"]`);
      if (restoredButton) {
        restoredButton.click();
      }
      showError("Redo applied.");
    } catch (error) {
      undoStack.pop();
      redoStack.push(nextState);
      updateUndoRedoButtons();
      showError("Could not redo: " + error.message);
    } finally {
      savingButton = false;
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
        if ((e.ctrlKey || e.metaKey) && !document.querySelector("dialog[open]")) {
          const key = e.key.toLowerCase();
          if (key === "z" && !e.shiftKey) {
            if (editMode && undoStack.length > 0) {
              e.preventDefault();
              void undoButtonEdit();
            }
          } else if ((key === "y") || (key === "z" && e.shiftKey)) {
            if (editMode && redoStack.length > 0) {
              e.preventDefault();
              void redoButtonEdit();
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
    const modeToggle = document.getElementById("mode-toggle");
    if (modeToggle) {
      modeToggle.addEventListener("click", () => {
        void switchMode();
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
        const isSelected = editMode && orientation === selectedLayout && rowIndex === selectedRow && buttonIndex === selectedButtonIndex;
        const btnWeight = btn.weight && btn.weight > 0 ? btn.weight : 100;

        const el = document.createElement(isLabel && !editMode ? "div" : "button");
        el.className = isLabel ? "btn grid-label" : "btn";
        if (isSelected) el.classList.add("selected");
        if (isLabel && editMode) el.setAttribute("aria-label", `Edit label ${btn.label || "(empty)"}`);
        if (isLabel && !editMode && !btn.label) el.setAttribute("aria-hidden", "true");
        el.style.backgroundColor = btn.color || (isLabel ? "transparent" : "#3498db");
        el.style.setProperty("--item-weight", btnWeight);
        el.style.setProperty("--total-weight", totalWeight);
        el.dataset.actionType = (btn.action || {}).type || "";
        el.dataset.config = JSON.stringify(btn.action || {});
        el.dataset.toggle = btn.toggle ? "true" : "false";
        el.dataset.layout = orientation;
        el.dataset.row = rowIndex;
        el.dataset.button = buttonIndex;
        // Initialize toggle state (default: off)
        toggleStates.set(el, false);

        el.textContent = btn.label;
        rowElement.appendChild(el);

        if (editMode && isSelected) {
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
          const editItem = isLabel ? "label" : "button";
          edit.title = `Edit ${editItem}`;
          edit.setAttribute("aria-label", `Edit ${editItem} ${btn.label || "(empty)"}`);
          edit.style.left = `calc(${100 * centerFraction}% + var(--column-gap) * ${centerFraction - 0.5})`;
          rowElement.appendChild(edit);

          const weightEdit = document.createElement("button");
          weightEdit.type = "button";
          weightEdit.className = "button-weight-edit";
          weightEdit.dataset.button = buttonIndex;
          weightEdit.textContent = "%";
          weightEdit.title = `Edit ${editItem} width weight`;
          weightEdit.setAttribute("aria-label", `Edit width weight for ${editItem} ${btn.label || "(empty)"}`);
          weightEdit.style.left = `calc(${100 * rightFraction}% + var(--column-gap) * ${rightFraction - 1} - 2px)`;
          rowElement.appendChild(weightEdit);

          const remove = document.createElement("button");
          remove.type = "button";
          remove.className = "button-delete";
          remove.dataset.button = buttonIndex;
          const removeIcon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
          removeIcon.setAttribute("viewBox", "0 0 24 24");
          removeIcon.setAttribute("aria-hidden", "true");
          const removePath = document.createElementNS("http://www.w3.org/2000/svg", "path");
          removePath.setAttribute("d", "M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14M10 10v7M14 10v7");
          removeIcon.appendChild(removePath);
          remove.appendChild(removeIcon);
          const removeItem = isLabel ? "label" : "button";
          remove.title = "Delete Button";
          remove.setAttribute("aria-label", `Delete ${removeItem} ${btn.label || "(empty)"}`);
          remove.style.left = `calc(${100 * rightFraction}% + var(--column-gap) * ${rightFraction - 1} - 2px)`;
          rowElement.appendChild(remove);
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

    layoutContainer.replaceChildren();

    if (selectedLayout) {
      renderGrid(config[selectedLayout].rows || [], layoutContainer, selectedLayout);
      return;
    }

    if (config.orientation === "auto") {
      const orientation = autoOrientation(config);
      const layout = config[orientation];
      renderGrid(layout && layout.rows ? layout.rows : [], layoutContainer, orientation);
      return;
    }

    const usePortrait = config.orientation === "portrait" &&
      config.portrait && config.portrait.rows && config.portrait.rows.length > 0;
    const layout = usePortrait
      ? config.portrait
      : config.landscape || config.portrait;
    renderGrid(layout && layout.rows ? layout.rows : [], layoutContainer, usePortrait ? "portrait" : "landscape");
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

  // ── Button Event Handlers ──────────────────────────────────

  function handleButtonPress(el) {
    const state = {
      el,
      actionType: el.dataset.actionType,
      pendingAction: getActionConfig(el),
    };

    const isToggle = el.dataset.toggle === "true";

    if (state.actionType === "key" && !isToggle) {
      sendAction("press", el, state.pendingAction);
    }
    return state;
  }

  function handleDragOff(state, clientX, clientY, cancelled) {
    const { el, actionType, pendingAction } = state;
    const outside = cancelled || isOutsideButton(el, clientX, clientY);
    const isToggle = el.dataset.toggle === "true";
    const toggleOn = toggleStates.get(el) || false;

    if (isToggle && !outside) {
      const newState = !toggleOn;
      toggleStates.set(el, newState);
      el.classList.toggle("toggle-on", newState);

      if (newState) {
        sendAction("press", el, pendingAction);
      } else if (actionType !== "type") {
        sendAction("release", el, pendingAction);
      }
    } else if (actionType === "key" && !isToggle) {
      sendAction("release", el, pendingAction);
    } else if (!outside && actionType === "type") {
      sendAction(actionType, el, pendingAction);
    }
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

  function showError(message) {
    const toast = document.getElementById("error-toast");
    if (!toast) return;
    toast.textContent = message;
    toast.classList.add("visible");
    setTimeout(() => toast.classList.remove("visible"), 3000);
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
        rows.splice(newRow, 0, { buttons: [{ kind: "label", label: "", color: "", action: {}, toggle: false }] });
      } else {
        newRow = row;
        newIndex = index + (side === "after" ? 1 : 0);
        const buttons = [...rows[row].buttons];
        buttons.splice(newIndex, 0, {
          label: "New button", color: "#3498db", action: { type: "key", keys: [] }, toggle: false,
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
    }
  }

  async function deleteButton(el) {
    if (addingButton || openingEditor || !editMode ||
        document.getElementById("button-dialog").open || document.getElementById("mode-edit-btn").disabled) return;
    const layout = el.dataset.layout;
    const row = Number(el.dataset.row);
    const button = Number(el.dataset.button);
    const item = activeConfig[layout].rows[row].buttons[button];
    const label = item.label || "(unnamed)";
    const last = activeConfig[layout].rows[row].buttons.length === 1;
    const message = `Delete ${item.kind === "label" ? "label" : "button"} "${label}"?` +
      (last ? " This will also delete its row." : "");
    if (!window.confirm(message)) return;
    addingButton = true;
    const modeButton = document.getElementById("mode-edit-btn");
    modeButton.disabled = true;
    let conflict = false;
    try {
      const snapshot = await editorSnapshot();
      undoStack.push({
        yaml: snapshot.yaml,
        config: snapshot.config,
        revision: snapshot.revision,
        selectedRow: row,
        selectedButton: button,
        layout: layout,
      });
      redoStack.length = 0;
      updateUndoRedoButtons();

      const response = await fetch("/api/config/yaml", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ revision: editorRevision, layout, row, button, delete: true }),
      });
      conflict = response.status === 409;
      if (!response.ok) throw new Error((await response.text()).trim());
      const result = await response.json();
      activeConfig = result.config;
      editorRevision = result.revision;
      const rows = activeConfig[layout].rows || [];
      if (selectedRow >= rows.length) {
        selectedRow = Math.max(0, rows.length - 1);
      }
      if (rows[selectedRow] && selectedButtonIndex >= rows[selectedRow].buttons.length) {
        selectedButtonIndex = Math.max(0, rows[selectedRow].buttons.length - 1);
      }
      selectedLayout = layout;
      renderLayouts(activeConfig, layout);
    } catch (error) {
      showError("Could not delete button: " + error.message);
    } finally {
      addingButton = false;
      modeButton.disabled = false;
      if (conflict) void refreshEditor();
    }
  }

  let selectedWeightButton = null;

  function previewWeight() {
    if (!selectedWeightButton) return;
    const form = document.getElementById("weight-form");
    if (!form) return;
    const val = parseFloat(form.elements.weight.value);
    const rowVal = form.elements.row_weight ? parseFloat(form.elements.row_weight.value) : NaN;

    if (!isNaN(val) && val > 0) {
      selectedWeightButton.button.weight = val;
    }
    if (!isNaN(rowVal) && rowVal > 0) {
      selectedWeightButton.rowObj.weight = rowVal;
    }
    renderLayouts(activeConfig, selectedWeightButton.layout);
  }

  function positionWeightEditor() {
    const dialog = document.getElementById("weight-dialog");
    if (!selectedWeightButton || !dialog.open || !selectedWeightButton.el.isConnected) return;

    const rect = selectedWeightButton.el.getBoundingClientRect();
    const dialogRect = dialog.getBoundingClientRect();
    const dialogWidth = dialogRect.width || 280;
    const dialogHeight = dialogRect.height || 220;

    const landscape = window.matchMedia("(orientation: landscape)").matches;
    const gap = 12;

    let left, top;

    if (landscape) {
      if (rect.right + dialogWidth + gap <= window.innerWidth) {
        left = rect.right + gap;
      } else if (rect.left - dialogWidth - gap >= 0) {
        left = rect.left - dialogWidth - gap;
      } else {
        left = (window.innerWidth - dialogWidth) / 2;
      }
      top = rect.top + (rect.height - dialogHeight) / 2;
    } else {
      if (rect.bottom + dialogHeight + gap <= window.innerHeight) {
        top = rect.bottom + gap;
      } else if (rect.top - dialogHeight - gap >= 0) {
        top = rect.top - dialogHeight - gap;
      } else {
        top = (window.innerHeight - dialogHeight) / 2;
      }
      left = rect.left + (rect.width - dialogWidth) / 2;
    }

    left = Math.max(12, Math.min(window.innerWidth - dialogWidth - 12, left));
    top = Math.max(12, Math.min(window.innerHeight - dialogHeight - 12, top));

    dialog.style.position = "fixed";
    dialog.style.left = left + "px";
    dialog.style.top = top + "px";
    dialog.style.margin = "0";
  }

  async function openWeightEditor(el) {
    if (openingEditor || document.getElementById("weight-dialog").open || document.getElementById("button-dialog").open) return;
    const layout = el.dataset.layout;
    const row = Number(el.dataset.row);
    const index = Number(el.dataset.button);
    const button = activeConfig[layout].rows[row].buttons[index];
    const rowObj = activeConfig[layout].rows[row];
    if (!editMode || !el.isConnected) return;

    selectedWeightButton = {
      layout, row, index, button, rowObj, el, revision: editorRevision,
      originalWeight: button.weight,
      originalRowWeight: rowObj.weight,
    };

    const form = document.getElementById("weight-form");
    const weightVal = (button.weight && button.weight > 0) ? button.weight : 100;
    const rowWeightVal = (rowObj.weight && rowObj.weight > 0) ? rowObj.weight : 100;
    form.elements.weight.value = weightVal;
    if (form.elements.row_weight) {
      form.elements.row_weight.value = rowWeightVal;
    }
    document.getElementById("weight-error").textContent = "";

    showDialog(document.getElementById("weight-dialog"));
    document.getElementById("controller").classList.add("weight-dialog-open");
    requestAnimationFrame(() => positionWeightEditor());
    form.elements.weight.focus();
    form.elements.weight.select();
  }

  async function saveWeight(event) {
    event.preventDefault();
    if (!selectedWeightButton || savingButton) return;
    const form = event.currentTarget;
    const val = parseFloat(form.elements.weight.value);
    const rowVal = form.elements.row_weight ? parseFloat(form.elements.row_weight.value) : NaN;

    if (isNaN(val) || val <= 0) {
      document.getElementById("weight-error").textContent = "Width weight must be a positive number.";
      return;
    }
    if (!isNaN(rowVal) && rowVal <= 0) {
      document.getElementById("weight-error").textContent = "Row height weight must be a positive number.";
      return;
    }

    savingButton = true;
    form.querySelector("fieldset").disabled = true;
    document.getElementById("weight-error").textContent = "";

    try {
      const snapshot = await editorSnapshot();
      undoStack.push({
        yaml: snapshot.yaml,
        config: snapshot.config,
        revision: snapshot.revision,
        selectedRow: selectedWeightButton.row,
        selectedButton: selectedWeightButton.index,
        layout: selectedWeightButton.layout,
      });
      redoStack.length = 0;
      updateUndoRedoButtons();

      const changes = { weight: val };
      if (!isNaN(rowVal)) {
        changes.row_weight = rowVal;
      }

      const request = {
        revision: selectedWeightButton.revision,
        layout: selectedWeightButton.layout,
        row: selectedWeightButton.row,
        button: selectedWeightButton.index,
        changes: changes
      };

      const result = await apiFetch("/api/config/yaml", {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(request),
      });

      activeConfig = result.config;
      editorRevision = result.revision;
      const savedLayout = selectedWeightButton.layout;
      selectedWeightButton = null;
      renderLayouts(activeConfig, savedLayout);
      document.getElementById("weight-dialog").close();
    } catch (error) {
      document.getElementById("weight-error").textContent = error.message;
    } finally {
      savingButton = false;
      form.querySelector("fieldset").disabled = false;
    }
  }

  function setupEventListeners() {
    const gridContainer = document.getElementById("controller");
    if (!gridContainer) return;

    gridContainer.addEventListener("pointerdown", (e) => {
      const el = e.target.closest(".btn");
      if (!el || el.classList.contains("grid-label") || editMode || activePointers.has(e.pointerId)) return;
      e.preventDefault();
      const state = handleButtonPress(el);
      activePointers.set(e.pointerId, state);
      pressedCounts.set(el, (pressedCounts.get(el) || 0) + 1);
      el.classList.add("pressed");
      el.setPointerCapture(e.pointerId);
    });

    gridContainer.addEventListener("click", (e) => {
      const weightControl = e.target.closest(".button-weight-edit");
      if (weightControl && editMode) {
        const el = weightControl.parentElement.querySelector(`.btn[data-button="${weightControl.dataset.button}"]`);
        void openWeightEditor(el);
        return;
      }
      const deleteControl = e.target.closest(".button-delete");
      if (deleteControl && editMode) {
        const el = deleteControl.parentElement.querySelector(`.btn[data-button="${deleteControl.dataset.button}"]`);
        void deleteButton(el);
        return;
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
      if (editMode && el && !addingButton) {
        selectedLayout = el.dataset.layout;
        selectedRow = Number(el.dataset.row);
        selectedButtonIndex = Number(el.dataset.button);
        renderLayouts(activeConfig, selectedLayout);
      }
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

  async function editorSnapshot(params = "") {
    return await apiFetch("/api/config/yaml?parsed=1" + params, { cache: "no-store" });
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
    const controlBtn = document.getElementById("mode-control-btn");
    const editBtn = document.getElementById("mode-edit-btn");
    const menuDropdown = document.getElementById("menu-dropdown");
    if (menuDropdown) menuDropdown.hidden = true;
    if (controlBtn) controlBtn.disabled = true;
    if (editBtn) editBtn.disabled = true;
    try {
      const snapshot = await editorSnapshot();
      if (!editMode) releaseHeldControls();
      activeConfig = snapshot.config;
      editorRevision = snapshot.revision;
      editMode = !editMode;
      if (editMode) {
        selectedLayout = getCurrentLayoutName(snapshot.config);
        selectedRow = 0;
        selectedButtonIndex = 0;
      }
      renderLayouts(activeConfig);
      document.getElementById("controller").classList.toggle("editing", editMode);
      updateUndoRedoButtons();
      updateModeUI();
    } catch (error) {
      showError("Could not switch mode: " + error.message);
      updateModeUI();
    }
  }

  function updateActionFields() {
    const form = document.getElementById("button-form");
    const kind = form.elements.kind.value;
    const isLabel = kind === "label";
    const isToggle = kind === "toggle";

    form.querySelectorAll("[data-button-only]").forEach((group) => {
      group.hidden = isLabel;
    });

    const actionLabel = form.elements.type.closest("label");
    if (actionLabel) {
      actionLabel.hidden = isToggle || isLabel;
    }

    form.querySelectorAll("[data-action]").forEach((group) => {
      const activeType = isToggle ? "key" : form.elements.type.value;
      group.hidden = isLabel || group.dataset.action !== activeType;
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
    if (!selectedButton || !selectedButton.el.isConnected) return;
    const fields = document.getElementById("button-form").elements;
    const el = selectedButton.el;
    el.textContent = fields.label.value;
    el.classList.toggle("grid-label", fields.kind.value === "label");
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
    } else if (button.toggle) {
      kindValue = "toggle";
    }
    fields.kind.value = kindValue;
    fields.label.value = button.label || "";
    try {
      fields.color.value = pickerColor(el);
    } catch (error) {
      showError("Could not open button: " + error.message);
      return;
    }
    const customOption = form.querySelector("option[data-custom]");
    if (customOption) customOption.remove();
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
    if (fields.weight) {
      fields.weight.value = (button.weight && button.weight > 0) ? button.weight : 100;
    }
    selectedButton = {
      layout, row, index, button, revision, el, newRow,
      isNew: newRow !== null, labelDefaultsApplied: false,
      pickerColor: fields.color.value, originalColor: el.style.backgroundColor,
      originalContrast: ["needs-dark-text", "needs-dark-text-active", "contrast-unknown"]
        .filter((name) => el.classList.contains(name)),
    };
    document.getElementById("button-error").textContent = "";
    updateActionFields();
    updateSaveButton();
    showDialog(document.getElementById("button-dialog"));
    document.getElementById("controller").classList.add("button-dialog-open");
    positionButtonEditor();
    fields.label.focus();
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
    if (fields.weight) {
      const weightVal = parseFloat(fields.weight.value);
      if (!isNaN(weightVal) && weightVal > 0) {
        const origWeight = (original.weight && original.weight > 0) ? original.weight : 100;
        changed(changes, "weight", weightVal, origWeight);
      }
    }
    let originalKind = "button";
    if (original.kind === "label") {
      originalKind = "label";
    } else if (original.toggle) {
      originalKind = "toggle";
    }
    changed(changes, "kind", fields.kind.value, originalKind);
    const kind = fields.kind.value;
    if (kind === "label") return changes;
    const type = kind === "toggle" ? "key" : fields.type.value;
    changed(actionChanges, "type", type, action.type || "");
    if (type === "key") {
      const tokens = fields.keys.value.split(/\s+/).map((key) => key.trim()).filter(Boolean);
      const validKeys = [...new Set(tokens.filter((k) => isKeyValid(k)).map((k) => normalizeKeyName(k)))];
      changed(actionChanges, "keys", validKeys, action.keys || []);
    } else if (type === "type") {
      changed(actionChanges, "text", fields.text.value, action.text || "");
    }
    if (Object.keys(actionChanges).length) changes.action = actionChanges;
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
    const type = kind === "toggle" ? "key" : fields.type?.value;
    const isKeyWithoutKeys = kind !== "label" && type === "key" &&
      (changes.action?.keys ?? selectedButton.button.action?.keys ?? []).length === 0;

    if (!selectedButton.newRow && !Object.keys(changes).length) {
      return;
    }
    savingButton = true;
    form.querySelector("fieldset").disabled = true;
    document.getElementById("button-error").textContent = "";
    try {
      const snapshot = await editorSnapshot();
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
      activeConfig = result.config;
      editorRevision = result.revision;
      renderLayouts(activeConfig);
      selectedButton.newRow = null;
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
    const dropdown = document.getElementById("key-autocomplete");
    if (!textarea || !dropdown) return;

    function hideDropdown() {
      dropdown.hidden = true;
      dropdown.innerHTML = "";
    }

    function showDropdown(matches, queryStart, queryEnd) {
      if (matches.length === 0) {
        hideDropdown();
        return;
      }
      dropdown.innerHTML = "";
      matches.forEach((key, index) => {
        const item = document.createElement("div");
        item.className = "key-autocomplete-item" + (index === 0 ? " selected" : "");
        item.textContent = key;
        item.addEventListener("mousedown", (e) => {
          e.preventDefault();
          selectKey(key, queryStart, queryEnd);
        });
        dropdown.appendChild(item);
      });
      dropdown.hidden = false;
    }

    function selectKey(key, queryStart, queryEnd) {
      const val = textarea.value;
      const newVal = val.substring(0, queryStart) + key + val.substring(queryEnd);
      textarea.value = newVal;
      const newCursor = queryStart + key.length;
      textarea.setSelectionRange(newCursor, newCursor);
      textarea.focus();
      hideDropdown();
      textarea.dispatchEvent(new Event("input", { bubbles: true }));
    }

    function updateAutocomplete() {
      const pos = textarea.selectionStart;
      const val = textarea.value;
      let start = pos;
      while (start > 0 && !/\s/.test(val[start - 1])) {
        start--;
      }
      const currentWord = val.substring(start, pos).trim();

      if (currentWord.length === 0) {
        hideDropdown();
        return;
      }

      const matches = standardKeys.filter((k) =>
        k.toLowerCase().startsWith(currentWord.toLowerCase()) && k.toLowerCase() !== currentWord.toLowerCase()
      );
      showDropdown(matches, start, pos);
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
      updateAutocomplete();
      updateKeyBackdrop();
    });
    textarea.addEventListener("click", () => {
      updateAutocomplete();
      updateKeyBackdrop();
    });
    textarea.addEventListener("keydown", (e) => {
      if (e.key === "Enter") {
        if (!dropdown.hidden) {
          const selected = dropdown.querySelector(".key-autocomplete-item.selected");
          if (selected) {
            e.preventDefault();
            selected.dispatchEvent(new MouseEvent("mousedown"));
            return;
          }
        }
        e.preventDefault();
      }
    });
    textarea.addEventListener("keyup", (e) => {
      if (["ArrowUp", "ArrowDown", "Enter", "Tab"].includes(e.key) && !dropdown.hidden) {
        const items = dropdown.querySelectorAll(".key-autocomplete-item");
        const selected = dropdown.querySelector(".key-autocomplete-item.selected");
        let idx = Array.from(items).indexOf(selected);
        if (e.key === "ArrowDown") {
          e.preventDefault();
          idx = (idx + 1) % items.length;
          items.forEach((item, i) => item.classList.toggle("selected", i === idx));
        } else if (e.key === "ArrowUp") {
          e.preventDefault();
          idx = (idx - 1 + items.length) % items.length;
          items.forEach((item, i) => item.classList.toggle("selected", i === idx));
        } else if ((e.key === "Enter" || e.key === "Tab") && selected) {
          e.preventDefault();
          selected.dispatchEvent(new MouseEvent("mousedown"));
        }
        return;
      }
      updateAutocomplete();
      updateKeyBackdrop();
    });

    textarea.addEventListener("blur", () => {
      setTimeout(hideDropdown, 200);
    });

    const chipsContainer = form.querySelector(".key-chips");
    if (chipsContainer) {
      chipsContainer.addEventListener("click", (e) => {
        const chip = e.target.closest(".key-chip");
        if (!chip) return;
        const keyName = chip.dataset.key;
        if (!keyName) return;
        const val = textarea.value;
        const pos = textarea.selectionStart;
        const before = val.substring(0, pos);
        const after = val.substring(pos);
        const separator = before.length > 0 && !/\s$/.test(before) ? " " : "";
        const addition = separator + keyName + " ";
        const newVal = before + addition + after;
        textarea.value = newVal;
        const newPos = before.length + addition.length;
        textarea.setSelectionRange(newPos, newPos);
        textarea.focus();
        hideDropdown();
        textarea.dispatchEvent(new Event("input", { bubbles: true }));
      });
    }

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
      if (event.target.name === "label" || event.target.name === "color") previewButton();
    };
    form.addEventListener("input", previewChangedField);
    form.addEventListener("change", previewChangedField);
    form.addEventListener("submit", saveButton);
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
      } else if (selectedButton && selectedButton.el.isConnected) {
        selectedButton.el.textContent = selectedButton.button.label || "";
        selectedButton.el.style.backgroundColor = selectedButton.originalColor;
        selectedButton.el.classList.toggle("grid-label", selectedButton.button.kind === "label");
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

    const weightForm = document.getElementById("weight-form");
    if (weightForm) {
      weightForm.addEventListener("submit", saveWeight);
      weightForm.addEventListener("input", previewWeight);
      weightForm.addEventListener("change", previewWeight);
    }
    const weightCancel = document.getElementById("weight-cancel");
    if (weightCancel) {
      weightCancel.addEventListener("click", () => {
        const d = document.getElementById("weight-dialog");
        if (d) d.close();
      });
    }
    window.addEventListener("resize", positionWeightEditor);
    const weightDialog = document.getElementById("weight-dialog");
    if (weightDialog) {
      new ResizeObserver(positionWeightEditor).observe(weightDialog);
      weightDialog.addEventListener("close", () => {
        document.getElementById("controller").classList.remove("weight-dialog-open");
        if (selectedWeightButton) {
          selectedWeightButton.button.weight = selectedWeightButton.originalWeight;
          selectedWeightButton.rowObj.weight = selectedWeightButton.originalRowWeight;
          renderLayouts(activeConfig, selectedWeightButton.layout);
          selectedWeightButton = null;
        }
        if (editMode) void refreshEditor();
      });
      let weightBackdropPressed = false;
      weightDialog.addEventListener("pointerdown", (event) => {
        const rect = weightDialog.getBoundingClientRect();
        const outside = event.clientX < rect.left || event.clientX > rect.right ||
          event.clientY < rect.top || event.clientY > rect.bottom;
        weightBackdropPressed = !savingButton && event.target === weightDialog && outside;
      });
      weightDialog.addEventListener("click", (event) => {
        if (weightBackdropPressed && !savingButton && event.target === weightDialog) {
          const rect = weightDialog.getBoundingClientRect();
          const outside = event.clientX < rect.left || event.clientX > rect.right ||
            event.clientY < rect.top || event.clientY > rect.bottom;
          if (outside) weightDialog.close();
        }
        weightBackdropPressed = false;
      });
    }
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

  function updateStatus(state) {
    const indicator = document.getElementById("status-indicator");
    const text = document.getElementById("status-text");
    if (indicator) {
      indicator.classList.toggle("connected", state === "connected");
    }
    if (text) {
      text.textContent = state === "connected" ? "Connected" : "Disconnected";
    }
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

      (async () => {
        const config = await fetchLayout();
        activeConfig = config || (typeof layoutConfig !== "undefined" ? layoutConfig : null);
        if (activeConfig) {
          renderLayouts(activeConfig);
        }
      })();

      setupEventListeners();
      setupEditor();
      setupWSHandlers();

      const orientationMedia = window.matchMedia("(orientation: landscape)");
      const onOrientationChange = () => {
        handleOrientationChange(activeConfig);
      };
      if (orientationMedia.addEventListener) {
        orientationMedia.addEventListener("change", onOrientationGroupChange = () => { handleOrientationChange(activeConfig); }); // wait, standard listener
      }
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
