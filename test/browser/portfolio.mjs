// Every scene of the portfolio (env/portfolio), alone in a page of a headless Chrome: what the library draws, without the
// interface of the portfolio.
//
//   node test/browser/portfolio.mjs <dir> [report.json]
//
// <dir> holds js/scenes.js, as `bb portfolio-check` builds it.
// 1. No error, and something displayed; the dialogs are opened by their button.
// 2. The canvas, the panel and the time picker answer to the keyboard and to the pointer.
// 3. Accessibility: tools/audit.mjs runs axe-core on every scene, in light and dark mode, at 1366 and 320 px.
import { existsSync, mkdtempSync, readFileSync, statSync } from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { extname, join, normalize } from "node:path";
import { auditDefects, openPage, sleep, until } from "./chrome.mjs";

const [dir, reportFile = join(mkdtempSync(join(tmpdir(), "portfolio-")), "report.json")] = process.argv.slice(2);
if (!dir || !existsSync(join(dir, "js/scenes.js"))) {
  console.error("No scenes under", dir, "- run bb portfolio-check");
  process.exit(2);
}

// The dark mode of a client: the variables of the palette
const PAGE = `<!DOCTYPE html>
<html lang="en">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Scenes of auto-sim</title>
    <style>
      :root { color-scheme: light dark; }
      body { font-family: sans-serif; background: #ffffff; color: #2c3e50; }
      @media (prefers-color-scheme: dark) {
        body { background: #1b1d22; color: #e8eaed; }
        :root { --sim-text: #e8eaed; --sim-muted: #a0a7b1; --sim-accent: #ff9f43; --sim-on-accent: #111111;
          --sim-accent-soft: #3a2a17; --sim-green: #66bb6a; --sim-red: #f06a6a; --sim-faded-green: #2f5d33;
          --sim-faded-red: #6e3535; --sim-line: #3a3f47; --sim-card: #1b1d22; --sim-soft: #22252b;
          --sim-band: #5a3d1a; --sim-curve: #e8eaed; }
      }
    </style>
  </head>
  <body><main><div id="scene"></div></main><script src="/js/scenes.js"></script></body>
</html>
`;
const TYPES = { ".js": "text/javascript", ".svg": "image/svg+xml", ".css": "text/css" };
const server = createServer((req, res) => {
  const { pathname } = new URL(req.url, "http://localhost");
  if (pathname === "/") return res.writeHead(200, { "Content-Type": "text/html; charset=utf-8" }).end(PAGE);
  if (pathname === "/favicon.ico") return res.writeHead(204).end();
  const file = [dir, "resources/public"]
    .map(root => [root, normalize(join(root, pathname))])
    .find(([root, f]) => f.startsWith(normalize(root)) && existsSync(f) && statSync(f).isFile())?.[1];
  if (!file) return res.writeHead(404).end();
  res.writeHead(200, { "Content-Type": TYPES[extname(file)] || "application/octet-stream" }).end(readFileSync(file));
});
await new Promise(r => server.listen(0, "127.0.0.1", r));
const baseUrl = `http://127.0.0.1:${server.address().port}`;

const failures = [];
let where = "list";
const { send, evaluate, press, kill } = await openPage({ onError: m => failures.push(`${where}: ${m}`) });
// What was found before a check which could not go on
process.on("uncaughtExceptionMonitor", () => {
  for (const f of failures) console.log(`  ${f}`);
});
const check = (what, expected, actual) => {
  if (JSON.stringify(expected) !== JSON.stringify(actual))
    failures.push(`${where}: ${what}: expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}`);
};
const open = async scene => {
  where = scene || "list";
  await send("Page.navigate", { url: `${baseUrl}/${scene ? `?scene=${scene}` : ""}` });
  await until(evaluate, scene ? "document.getElementById('scene')?.childElementCount" : "window.simScenes");
  await sleep(500);
};
await send("Emulation.setDeviceMetricsOverride", { width: 1366, height: 768, deviceScaleFactor: 1, mobile: false });

// 1. Every scene
await open();
const scenes = (await evaluate("window.simScenes")) || [];
check("scenes found", true, scenes.length > 20);
for (const scene of scenes) {
  await open(scene);
  check(
    "something is displayed",
    true,
    await evaluate("document.getElementById('scene').getBoundingClientRect().height > 5"),
  );
}

// 2. What the components answer
const button = text =>
  `[...document.querySelectorAll("button")].find(b => (b.ariaLabel || b.textContent) === "${text}")`;
const place = async text =>
  (await evaluate(
    `(() => { const b = ${button(text)}?.getBoundingClientRect(); return b && [Math.round(b.left), Math.round(b.top)]; })()`,
  )) || ["not there"];
const pressed = text => evaluate(`${button(text)}?.getAttribute("aria-pressed")`);
const click = text => evaluate(`${button(text)}?.click()`);
const mouse = (type, x, y) => send("Input.dispatchMouseEvent", { type, x, y, button: "left", clickCount: 1 });

await open("auto-sim.canvas-scenes/canvas-multi-select");
check("the elements are buttons", 4, await evaluate("document.querySelectorAll('[role=group] button').length"));
await click("Machine 1");
await click("Product 1");
await sleep(100);
check("both selected", ["true", "true"], [await pressed("Machine 1"), await pressed("Product 1")]);
await evaluate(`${button("Product 2")}?.focus()`);
const still = await place("Product 2");
await press("ArrowLeft", "ArrowLeft", 37);
await sleep(100);
check("the arrows move nothing until asked", still, await place("Product 2"));
await click("Move the elements");
await sleep(100);
await evaluate(`${button("Product 2")}?.focus()`);
const start = await place("Product 2");
await press("ArrowLeft", "ArrowLeft", 37);
await sleep(100);
check("then they move the one with the focus", [start[0] - 10, start[1]], await place("Product 2"));
const machine = await place("Machine 1");
await click("Down");
await sleep(100);
check("the buttons move the ones selected", [machine[0], machine[1] + 10], await place("Machine 1"));
check("and only them", [start[0] - 10, start[1]], await place("Product 2"));
const from = await place("Product 1");
await mouse("mousePressed", from[0] + 8, from[1] + 8);
await mouse("mouseMoved", from[0] + 48, from[1] + 28);
await mouse("mouseReleased", from[0] + 48, from[1] + 28);
await sleep(100);
check("dragged", [from[0] + 40, from[1] + 20], await place("Product 1"));
check("a drag selects nothing, and leaves the selection", "true", await pressed("Product 1"));
await click("Fit to the frame");
await send("Emulation.setDeviceMetricsOverride", { width: 700, height: 768, deviceScaleFactor: 1, mobile: false });
await sleep(300);
check(
  "the elements follow the frame",
  true,
  await evaluate(
    "[...document.querySelectorAll('[role=group] button')].every(b => b.getBoundingClientRect().right <= innerWidth)",
  ),
);
await send("Emulation.setDeviceMetricsOverride", { width: 1366, height: 768, deviceScaleFactor: 1, mobile: false });

await open("auto-sim.canvas-scenes/canvas-mono-select");
await click("Machine 1");
await click("Product 1");
await sleep(100);
check("one at a time", ["false", "true"], [await pressed("Machine 1"), await pressed("Product 1")]);

// A chart that draws nothing still takes its place: its pixels are read
const drawn = `[...document.querySelectorAll("#scene canvas")].map(c =>
  c.getContext("2d").getImageData(0, 0, c.width, c.height).data.some(v => v > 0))`;
const charts = scenes.filter(s => s.startsWith("auto-sim.chart-scenes/"));
check("every kind of chart has its scene", 5, charts.length);
for (const scene of charts) {
  await open(scene);
  check("the chart is drawn", [true], await evaluate(drawn));
}

await open("auto-sim.modal-scenes/simulation-control-panel-card");
await evaluate("document.querySelector('input').focus()");
await press("x", "KeyX", 88, "x");
await sleep(100);
const field = () =>
  evaluate(
    "(() => { const i = document.querySelector('input'); return [i.value, i.getAttribute('aria-invalid'), document.getElementById(i.getAttribute('aria-describedby'))?.textContent.length > 20]; })()",
  );
check("a text which is no iteration is refused, and told", true, (await field())[2] && (await field())[1] === "true");
await press("Backspace", "Backspace", 8);
await sleep(100);
check("corrected", ["3", "false", false], await field());

kill();
console.log(`Portfolio: ${scenes.length} scenes, ${failures.length} failures`);
for (const f of failures.slice(0, 40)) console.log("  " + f);

// 3. Accessibility
const pages = scenes.map(scene => `/?scene=${scene}`);
const defects = await auditDefects({ baseUrl, pages: ["/"], a11yPages: pages, a11yWidths: [1366, 320] }, reportFile);
server.close();
console.log(`Accessibility: ${defects.length} pages with defects (report: ${reportFile})`);
for (const d of defects.slice(0, 40)) console.log("  " + d);
process.exit(failures.length || defects.length ? 1 : 0);
