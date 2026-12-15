const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const path = require("node:path");

function createHarness() {
  const messages = [];
  const listeners = {};
  const buttons = [];
  let gamepads = [];
  const indicator = element("", "", []);
  const document = {
    hidden: false,
    readyState: "loading",
    addEventListener(name, callback) { listeners[name] = callback; },
    getElementById(id) { return id === "gamepad-indicator" ? indicator : null; },
    querySelectorAll() { return buttons; },
  };
  const window = {
    addEventListener(name, callback) { listeners[name] = callback; },
    _wsClient: { send(message) { messages.push(JSON.parse(JSON.stringify(message))); return null; } },
  };
  const context = vm.createContext({
    document, window,
    navigator: { getGamepads: () => gamepads },
    requestAnimationFrame() {},
    console,
  });
  const source = fs.readFileSync(path.join(__dirname, "grid.js"), "utf8");
  const marker = "    async init() {";
  assert.ok(source.includes(marker));
  vm.runInContext(source.replace(marker, `    test: {
      setupGamepadStatus, updateGamepads, releaseHeldControls, deleteSelectedComponent,
      setMode(mode) { currentMode = mode; },
    },
${marker}`), context);
  const api = vm.runInContext("GRID.test", context);
  api.setupGamepadStatus();
  return {
    api, buttons, messages, listeners, indicator, document,
    setGamepads(value) { gamepads = value; },
  };
}

function element(input, type, keys) {
  const classes = new Set();
  return {
    dataset: { gamepadInput: input, actionType: type, config: JSON.stringify({ type, keys }) },
    isConnected: true,
    classList: {
      add(name) { classes.add(name); },
      remove(name) { classes.delete(name); },
      toggle(name, on) { if (on) classes.add(name); else classes.delete(name); },
      contains(name) { return classes.has(name); },
    },
    setAttribute(name, value) { this[name] = value; },
  };
}

function gamepad(index, pressed = [], mapping = "standard") {
  return {
    index, connected: true, mapping,
    buttons: Array.from({ length: 17 }, (_, i) => ({ pressed: pressed.includes(i) })),
  };
}

test("gamepad edges activate every matching component and release on disconnect", () => {
  const h = createHarness();
  const first = element("A", "key", ["a"]);
  const second = element("A", "key", ["b"]);
  const unrelated = element("B", "key", ["c"]);
  h.buttons.push(first, second, unrelated);
  h.setGamepads([gamepad(0, [0])]);
  h.api.updateGamepads();
  h.api.updateGamepads();
  assert.deepEqual(h.messages, [
    { action: "press", keys: ["a"] }, { action: "press", keys: ["b"] },
  ]);
  assert.equal(first.classList.contains("pressed"), true);
  assert.equal(unrelated.classList.contains("pressed"), false);
  h.setGamepads([]);
  h.listeners.gamepaddisconnected();
  assert.deepEqual(h.messages.slice(2), [
    { action: "release", keys: ["a"] }, { action: "release", keys: ["b"] },
  ]);
  assert.equal(first.classList.contains("pressed"), false);
  assert.equal(h.indicator["aria-label"], "Gamepad unavailable");
});

test("toggles switch once on press and release their original key combination", () => {
  const h = createHarness();
  const modifier = element("B", "key", ["Ctrl"]);
  const toggle = element("A", "toggle", ["x"]);
  h.buttons.push(modifier, toggle);
  h.setGamepads([gamepad(0, [1])]);
  h.api.updateGamepads();
  h.setGamepads([gamepad(0, [0, 1])]);
  h.api.updateGamepads();
  h.api.updateGamepads();
  h.setGamepads([gamepad(0, [])]);
  h.api.updateGamepads();
  h.setGamepads([gamepad(0, [0])]);
  h.api.updateGamepads();
  assert.deepEqual(h.messages, [
    { action: "press", keys: ["Ctrl"] },
    { action: "press", keys: ["x", "Ctrl"] },
    { action: "release", keys: ["Ctrl"] },
    { action: "release", keys: ["x", "Ctrl"] },
  ]);
  assert.equal(toggle.classList.contains("toggle-on"), false);
});

test("multiple gamepads and mode changes keep held keys balanced", () => {
  const h = createHarness();
  const button = element("A", "key", ["a"]);
  h.buttons.push(button);
  h.setGamepads([gamepad(0, [0]), gamepad(1, [0])]);
  h.api.updateGamepads();
  h.setGamepads([gamepad(0, []), gamepad(1, [0])]);
  h.api.updateGamepads();
  assert.equal(button.classList.contains("pressed"), true);
  h.api.releaseHeldControls();
  h.api.setMode("edit");
  h.api.updateGamepads();
  h.api.setMode("control");
  h.api.updateGamepads();
  assert.deepEqual(h.messages, [
    { action: "press", keys: ["a"] }, { action: "press", keys: ["a"] },
    { action: "release", keys: ["a"] }, { action: "release", keys: ["a"] },
  ]);
  h.setGamepads([gamepad(1, [])]);
  h.api.updateGamepads();
  h.setGamepads([gamepad(1, [0])]);
  h.api.updateGamepads();
  assert.deepEqual(h.messages.at(-1), { action: "press", keys: ["a"] });
});

test("hidden pages release held keys and controllers with empty mapping trigger input", () => {
  const h = createHarness();
  h.buttons.push(element("A", "key", ["a"]));
  h.setGamepads([gamepad(0, [0], "")]);
  h.api.updateGamepads();
  assert.equal(h.messages.length, 1);
  assert.deepEqual(h.messages[0], { action: "press", keys: ["a"] });
  assert.equal(h.indicator["aria-label"], "Gamepad available");
  h.document.hidden = true;
  h.listeners.visibilitychange();
  h.document.hidden = false;
  h.listeners.visibilitychange();
  assert.deepEqual(h.messages, [
    { action: "press", keys: ["a"] }, { action: "release", keys: ["a"] },
  ]);
});

test("releases in the same frame are processed before new modifier combinations", () => {
  const h = createHarness();
  h.buttons.push(element("B", "key", ["Ctrl"]), element("A", "key", ["a"]));
  h.setGamepads([gamepad(0, [1])]);
  h.api.updateGamepads();
  h.setGamepads([gamepad(0, [0])]);
  h.api.updateGamepads();
  assert.deepEqual(h.messages, [
    { action: "press", keys: ["Ctrl"] },
    { action: "release", keys: ["Ctrl"] },
    { action: "press", keys: ["a"] },
  ]);
});

test("all standard gamepad inputs use the configured mapping", () => {
  const h = createHarness();
  const names = [
    "A", "B", "X", "Y", "L1", "R1", "L2", "R2", "Select",
    "Start", "L3", "R3", "Up", "Down", "Left", "Right", "Home",
  ];
  names.forEach((name) => h.buttons.push(element(name, "key", [name])));
  names.forEach((name, index) => {
    h.setGamepads([gamepad(0, [index])]);
    h.api.updateGamepads();
    assert.deepEqual(h.messages.at(-1), { action: "press", keys: [name] });
  });
  h.setGamepads([]);
  h.api.updateGamepads();
  assert.deepEqual(h.messages.at(-1), { action: "release", keys: ["Home"] });
});

test("text actions fire once on press and toggles are released on layout cleanup", () => {
  const h = createHarness();
  const text = element("A", "type", []);
  text.dataset.config = JSON.stringify({ type: "type", text: "hello" });
  h.buttons.push(text, element("B", "toggle", ["b"]));
  h.setGamepads([gamepad(0, [0, 1])]);
  h.api.updateGamepads();
  h.api.updateGamepads();
  h.api.releaseHeldControls();
  assert.deepEqual(h.messages, [
    { action: "type", text: "hello" },
    { action: "press", keys: ["b"] },
    { action: "release", keys: ["b"] },
  ]);
});

test("deleteSelectedComponent is available for deleting selected components", () => {
  const h = createHarness();
  assert.equal(typeof h.api.deleteSelectedComponent, "function");
});
