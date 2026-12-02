// Grid renderer and event handler for the controller UI.
// Expects `layoutConfig` to be a global JS object with the server-provided config.

const GRID = (function () {
  let pressedButton = null;
  let actionType = null;
  let pendingAction = null;
  let glowTimer = null;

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

  function renderGrid(rows, container, orientation) {
    if (!container) return;

    const grid = document.createElement("div");
    grid.className = "grid " + orientation;
    grid.dataset.layout = orientation;

    rows.forEach((row) => {
      if (row.buttons.length === 0) return;

      const rowElement = document.createElement("div");
      rowElement.className = "grid-row";
      rowElement.style.gridTemplateColumns = `repeat(${row.buttons.length}, minmax(0, 1fr))`;

      row.buttons.forEach((btn) => {
        const el = document.createElement("button");
        el.className = "btn";
        el.textContent = btn.label;
        el.style.backgroundColor = btn.color || "#3498db";
        el.dataset.actionType = btn.action.type;
        el.dataset.config = JSON.stringify(btn.action);
        el.dataset.threshold = btn.threshold || 0;
        el.dataset.toggle = btn.toggle ? "true" : "false";
        // Initialize toggle state (default: off)
        toggleStates.set(el, false);
        rowElement.appendChild(el);
      });

      grid.appendChild(rowElement);
    });

    container.appendChild(grid);
  }

  function renderLayouts(config) {
    const layoutContainer = document.getElementById("layout-container");
    if (!layoutContainer) return;

    layoutContainer.replaceChildren();

    if (config.orientation === "auto") {
      const preferredOrientation = window.matchMedia("(orientation: portrait)").matches
        ? "portrait"
        : "landscape";
      const fallbackOrientation = preferredOrientation === "portrait" ? "landscape" : "portrait";
      const preferredLayout = config[preferredOrientation];
      const fallbackLayout = config[fallbackOrientation];
      const orientation = preferredLayout && preferredLayout.rows.length > 0
        ? preferredOrientation
        : fallbackOrientation;
      const layout = orientation === preferredOrientation ? preferredLayout : fallbackLayout;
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

  // ── Button event handlers ──────────────────────────────────

  function handleButtonPress(el, clientX, clientY) {
    // Clear any previous press
    if (pressedButton && pressedButton !== el) {
      handleDragOff(pressedButton, clientX, clientY);
    }

    pressedButton = el;
    actionType = el.dataset.actionType;
    pendingAction = JSON.parse(el.dataset.config);
    glowTimer = null;

    const threshold = parseInt(el.dataset.threshold, 10) || 0;
    const isToggle = el.dataset.toggle === "true";
    const toggleOn = toggleStates.get(el) || false;

    if (actionType === "key" && !isToggle) {
      // Hold-to-hold: press immediately
      sendAction("press", el, pendingAction);
      // Schedule glow if threshold > 0
      if (threshold > 0) {
        glowTimer = setTimeout(() => {
          el.classList.add("glow");
        }, threshold);
      }
    }
    // For action-type buttons and toggle buttons, don't fire yet — wait for release or drag-off
  }

  function handleDragOff(el, clientX, clientY) {
    if (!el || !pressedButton) return;

    const outside = isOutsideButton(el, clientX, clientY);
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
    } else if (actionType === "key") {
      releaseKey(el);
    } else if (!outside && (actionType === "sequence" || actionType === "type" || actionType === "click" || actionType === "move" || actionType === "goto")) {
      sendAction(actionType, el, pendingAction);
    }

    // Clean up
    if (glowTimer) {
      clearTimeout(glowTimer);
      glowTimer = null;
    }
    el.classList.remove("glow");

    actionType = null;
    pendingAction = null;
  }

  function finishPress(clientX, clientY) {
    if (!pressedButton) return;
    const el = pressedButton;
    handleDragOff(el, clientX, clientY);
    el.classList.remove("pressed");
    pressedButton = null;
  }

  function releaseIfOutside(clientX, clientY) {
    if (pressedButton && isOutsideButton(pressedButton, clientX, clientY)) {
      finishPress(clientX, clientY);
    }
  }

  // ── Action sending ─────────────────────────────────────────

  function sendAction(type, el, config) {
    const msg = { action: type };

    if (type === "key" || type === "press" || type === "release") {
      msg.key = config.key;
      if (config.modifiers && config.modifiers.length) {
        msg.modifiers = config.modifiers;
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

  function releaseKey(el) {
    const config = JSON.parse(el.dataset.config);
    sendAction("release", el, config);
    el.classList.remove("pressed");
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

  function setupEventListeners() {
    const gridContainer = document.getElementById("controller");
    if (!gridContainer) return;

    // ── Touch events ──

    gridContainer.addEventListener("touchstart", (e) => {
      const el = e.target.closest(".btn");
      if (!el) return;
      e.preventDefault();
      const touch = e.touches[0];
      handleButtonPress(el, touch.clientX, touch.clientY);
      el.classList.add("pressed");
    }, { passive: false });

    gridContainer.addEventListener("touchmove", (e) => {
      if (!pressedButton) return;
      e.preventDefault();
      const touch = e.touches[0];
      if (touch) releaseIfOutside(touch.clientX, touch.clientY);
    }, { passive: false });

    gridContainer.addEventListener("touchend", (e) => {
      if (!pressedButton) return;
      const touch = e.changedTouches[0];
      finishPress(touch.clientX, touch.clientY);
    });

    gridContainer.addEventListener("touchcancel", (e) => {
      if (!pressedButton) return;
      finishPress(0, 0);
    });

    // ── Mouse events ──

    gridContainer.addEventListener("mousedown", (e) => {
      const el = e.target.closest(".btn");
      if (!el) return;
      e.preventDefault();
      handleButtonPress(el, e.clientX, e.clientY);
      el.classList.add("pressed");
    });

    window.addEventListener("mousemove", (e) => {
      releaseIfOutside(e.clientX, e.clientY);
    });

    window.addEventListener("mouseup", (e) => {
      finishPress(e.clientX, e.clientY);
    });

    // ── Prevent context menu on buttons ──

    gridContainer.addEventListener("contextmenu", (e) => {
      if (e.target.closest(".btn")) {
        e.preventDefault();
      }
    });
  }

  // ── WebSocket error handling ───────────────────────────────

  function setupWSHandlers(renderedConfig) {
    if (!window._wsClient) return;

    let refreshStarted = false;
    const checkConfigAfterConnect = async () => {
      if (!renderedConfig || refreshStarted) return;
      const currentConfig = await fetchLayout();
      if (
        !refreshStarted &&
        currentConfig &&
        JSON.stringify(currentConfig) !== JSON.stringify(renderedConfig)
      ) {
        refreshStarted = true;
        window.location.reload();
      }
    };

    window._wsClient.onmessage = (data) => {
      if (data.action === "config_changed") {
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
    if (config && config.orientation === "auto") {
      renderLayouts(config);
    }
  }

  // ── Public API ─────────────────────────────────────────────

  return {
    async init() {
      // Try to get layout from server
      const config = await fetchLayout();
      const activeConfig = config || (typeof layoutConfig !== "undefined" ? layoutConfig : null);
      if (activeConfig) {
        // Fallback to server-injected config
        renderLayouts(activeConfig);
      }

      // Setup event listeners
      setupEventListeners();

      // Setup WebSocket
      setupWSHandlers(activeConfig);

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
