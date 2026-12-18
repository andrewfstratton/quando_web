const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const path = require("node:path");

// Loads grid.js and exposes the pure drag helpers through the same injection
// seam used by grid_gamepad_test.js. grid.js defers init() behind a DOM-ready
// guard, so loading with readyState "loading" never touches the DOM or fetch.
function loadDragApi() {
  const source = fs.readFileSync(path.join(__dirname, "grid.js"), "utf8");
  const marker = "    async init() {";
  assert.ok(source.includes(marker), "grid.js init marker not found");
  const context = vm.createContext({
    console,
    // grid.js ends with a DOM-ready guard that reads document.readyState at
    // load; "loading" makes it defer init() so no DOM or fetch is required.
    document: {
      readyState: "loading",
      addEventListener: () => {},
      getElementById: () => null,
      querySelectorAll: () => [],
    },
    window: { addEventListener: () => {} },
  });
  vm.runInContext(source.replace(marker, `    test: {
      computeDropPosition,
    },
${marker}`), context);
  return vm.runInContext("GRID.test", context);
}

const api = loadDragApi();

test("computeDropPosition picks the edge bands before the halves", () => {
  const { computeDropPosition } = api;
  // Middle band: the left/right half decides insert-before/after.
  assert.equal(computeDropPosition(0.1, 0.5), "left");
  assert.equal(computeDropPosition(0.9, 0.5), "right");
  // Exact half counts as right (strict < 0.5).
  assert.equal(computeDropPosition(0.5, 0.5), "right");
  // Edge bands win over the halves regardless of relX.
  assert.equal(computeDropPosition(0.9, 0.01), "top");
  assert.equal(computeDropPosition(0.1, 0.99), "bottom");
});

test("computeDropPosition band boundaries are exclusive", () => {
  const { computeDropPosition } = api;
  // relY < 0.08 is top; relY === 0.08 falls through to the middle band.
  assert.equal(computeDropPosition(0.5, 0.079), "top");
  assert.equal(computeDropPosition(0.25, 0.08), "left");
  // relY > 0.92 is bottom; relY === 0.92 falls through to the middle band.
  assert.equal(computeDropPosition(0.5, 0.921), "bottom");
  assert.equal(computeDropPosition(0.75, 0.92), "right");
});

test("computeDropPosition never carries a side over between hovers", () => {
  const { computeDropPosition } = api;
  // Regression for the reported defect: a stale hover used to stick the wrong
  // side when the pointer crossed onto another button in the row, so dragging
  // to the left-most slot landed on the wrong side. Each result must track its
  // own input with no carry-over from a previous hover.
  assert.equal(computeDropPosition(0.9, 0.5), "right"); // approach from the right
  assert.equal(computeDropPosition(0.25, 0.5), "left"); // now on the left half
  assert.equal(computeDropPosition(0.9, 0.5), "right");
  assert.equal(computeDropPosition(0.25, 0.5), "left");
});
