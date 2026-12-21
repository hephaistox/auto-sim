// The release bundle of the Monte-Carlo demonstrator, opened as the landing serves it (#47; PRD constraint « Règles web
// du socle pour un démonstrateur intégré à la landing »): the exact Content-Security-Policy of the landing, a host page
// with nothing inline, the bundle under /demos/montecarlo/.
//
//   node test/browser/montecarlo_landing.mjs <public-dir> [report.json] [--only=csp|story|a11y]
//
// <public-dir> holds demos/montecarlo/js/montecarlo.js, as `bb montecarlo-release` builds it.
// 1. Security: headless Chrome opens every scene at every reading level, in French and in English, on a wide and on a
//    phone screen; any violation of the policy, uncaught JavaScript error or console error fails the run.
// 2. Story (#79): the level asked at the first visit, the voice refused by the browser, the play going on when the
//    visitor moves in the story, one voice at most.
// 3. Accessibility: tools/audit.mjs (copied from auto-web) runs axe-core on every scene at every level, in light and
//    dark mode, at 1366 and 320 px; any defect fails the run. Its sobriety measures are reported, not judged: the
//    thresholds of the landing pages are not those of a demonstrator. The scenes are opened without the voice, which
//    Chrome refuses there; the two questions asked before the story are audited too.
// Needs Node 22+, Chrome ($CHROME, or the usual places) and axe-core (devDependencies).
import { spawn } from "node:child_process";
import { createServer } from "node:http";
import { readFileSync, writeFileSync, existsSync, mkdtempSync, statSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, normalize, extname } from "node:path";

const args = process.argv.slice(2);
const only = (args.find(a => a.startsWith("--only=")) || "").slice(7);
const [publicDir, reportFile = join(mkdtempSync(join(tmpdir(), "mc-")), "audit-report.json")] = args.filter(a => !a.startsWith("--"));
if (!publicDir || !existsSync(join(publicDir, "demos/montecarlo/js/montecarlo.js"))) {
  console.error("No release bundle under", publicDir, "- run bb montecarlo-release first");
  process.exit(2);
}

// The policy of the landing, word for word: landing src/landing/handler.clj, `content-security-policy`. Change both.
const CSP = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; font-src 'self'; " +
  "connect-src 'self'; frame-src https://www.youtube-nocookie.com; object-src 'none'; base-uri 'self'; " +
  "form-action 'self'; frame-ancestors 'none'; report-uri /csp-report; report-to csp";

// Where the recorded voice lives before the webjar puts it under public/demos/montecarlo/voice.
const VOICE_ROOT = "env/montecarlo/resources";

const LANGS = ["fr", "en"];
const LEVELS = ["discovery", "school", "expert"];
const SCENES = 17;

// The host page: what an article of the landing gives the demonstrator, an element with an id and a language.
const host = lang => `<!DOCTYPE html>
<html lang="${lang}">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Monte-Carlo</title>
  </head>
  <body>
    <main>
      <h1>Monte-Carlo</h1>
      <div id="demo-montecarlo" data-lang="${lang}"></div>
    </main>
    <script src="/demos/montecarlo/js/montecarlo.js"></script>
  </body>
</html>
`;

const TYPES = { ".js": "text/javascript", ".mp3": "audio/mpeg", ".json": "application/json", ".css": "text/css",
  ".svg": "image/svg+xml", ".png": "image/png" };
const reports = [];
const server = createServer((req, res) => {
  const url = new URL(req.url, "http://localhost");
  const headers = { "Content-Security-Policy": CSP, "X-Content-Type-Options": "nosniff" };
  if (url.pathname === "/csp-report") {
    let body = "";
    req.on("data", c => (body += c));
    req.on("end", () => { reports.push(body); res.writeHead(204).end(); });
    return;
  }
  if (url.pathname === "/favicon.ico") return res.writeHead(204, headers).end();
  if (url.pathname === "/blank.html") return res.writeHead(200, { ...headers, "Content-Type": "text/html" }).end("<!DOCTYPE html><title>Blank</title>");
  const page = url.pathname.match(/^\/(fr|en)\.html$/);
  if (page) return res.writeHead(200, { ...headers, "Content-Type": "text/html; charset=utf-8" }).end(host(page[1]));
  // The bundle, then the voice the webjar adds beside it (env/montecarlo/build/webjar.clj): the voice is on by default.
  const file = [publicDir, VOICE_ROOT].map(root => [root, normalize(join(root, url.pathname))])
    .filter(([root, f]) => f.startsWith(normalize(root)) && existsSync(f) && statSync(f).isFile())
    .map(([, f]) => f)[0];
  if (!file) return res.writeHead(404, headers).end();
  res.writeHead(200, { ...headers, "Content-Type": TYPES[extname(file)] || "application/octet-stream" }).end(readFileSync(file));
});
await new Promise(r => server.listen(0, "127.0.0.1", r));
const baseUrl = `http://127.0.0.1:${server.address().port}`;

function chromePath() {
  return [process.env.CHROME, "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome", "/usr/bin/google-chrome",
    "/usr/bin/google-chrome-stable", "/usr/bin/chromium", "/usr/bin/chromium-browser"].find(p => p && existsSync(p));
}
const sleep = ms => new Promise(r => setTimeout(r, ms));
let problems = [];
let where = "";
// A headless Chrome, with its `autoplay` policy.
async function openChrome(autoplay) {
  const port = 9800 + Math.floor(Math.random() * 150);
  const chrome = spawn(chromePath(), ["--headless=new", `--remote-debugging-port=${port}`, "--no-sandbox", "--hide-scrollbars", "--mute-audio",
    `--autoplay-policy=${autoplay}`, `--user-data-dir=${mkdtempSync(join(tmpdir(), "mc-chrome-"))}`, "about:blank"],
    { stdio: "ignore" });
  let targets;
  for (let i = 0; i < 100 && !targets; i++) { try { targets = await (await fetch(`http://127.0.0.1:${port}/json`)).json(); } catch { await sleep(200); } }
  const ws = new WebSocket(targets.find(t => t.type === "page").webSocketDebuggerUrl);
  await new Promise(r => (ws.onopen = r));
  let id = 0;
  const pending = new Map();
  ws.onmessage = e => {
    const m = JSON.parse(e.data);
    if (m.id && pending.has(m.id)) { pending.get(m.id)(m.result ?? { error: m.error }); pending.delete(m.id); }
    if (m.method === "Runtime.exceptionThrown") {
      const d = m.params.exceptionDetails;
      problems.push(`${where}: uncaught ${d.exception?.description?.split("\n")[0] || d.text}`);
    }
    if (m.method === "Log.entryAdded" && m.params.entry.level === "error") problems.push(`${where}: ${m.params.entry.source}: ${m.params.entry.text}`);
    if (m.method === "Runtime.consoleAPICalled" && m.params.type === "error") {
      problems.push(`${where}: console.error ${m.params.args.map(a => a.value ?? a.description).join(" ")}`);
    }
  };
  const send = (method, params = {}) => new Promise(r => { const i = ++id; pending.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
  // Without a user gesture, unlike the default of the protocol for some methods: the autoplay policy is tested
  const evaluate = async expression => (await send("Runtime.evaluate", { expression, returnByValue: true, userGesture: false })).result?.value;
  await send("Runtime.enable");
  await send("Log.enable");
  await send("Page.enable");
  // Every violation, even one the console would not show (a style attribute, a blocked <style>), is kept by the page;
  // so are the recordings it plays.
  await send("Page.addScriptToEvaluateOnNewDocument", { source: `window.__csp = [];
    document.addEventListener("securitypolicyviolation", e =>
      window.__csp.push(e.effectiveDirective + " blocked " + (e.blockedURI || "inline") + (e.sample ? " « " + e.sample + " »" : "")));
    window.__voices = [];
    window.Audio = new Proxy(window.Audio, { construct(T, a) { const v = new T(...a); window.__voices.push(v); return v; } });` });
  return { send, evaluate, kill: () => chrome.kill() };
}

// 1. Security
let pages = 0;
const { send, evaluate, kill } = await openChrome("no-user-gesture-required");
for (const [width, height] of only && only !== "csp" ? [] : [[1366, 768], [360, 740]]) {
  await send("Emulation.setDeviceMetricsOverride", { width, height, deviceScaleFactor: 1, mobile: width < 600 });
  for (const lang of LANGS) {
    for (const level of LEVELS) {
      for (let scene = 1; scene <= SCENES; scene++) {
        where = `${lang} ${level} scene ${scene} ${width}px`;
        await send("Page.navigate", { url: `${baseUrl}/${lang}.html?scene=${scene}&level=${level}` });
        await sleep(700);
        const shown = await evaluate("document.querySelector('#demo-montecarlo')?.childElementCount || 0");
        if (!shown) problems.push(`${where}: the demonstrator shows nothing`);
        for (const v of (await evaluate("window.__csp")) || []) problems.push(`${where}: CSP ${v}`);
        pages++;
      }
    }
  }
}
where = "reports";
for (const r of reports) problems.push(`report sent to /csp-report: ${r.slice(0, 200)}`);
kill();
const unique = [...new Set(problems)];
console.log(`Security: ${pages} pages under the policy of the landing, ${unique.length} problems`);
for (const p of unique.slice(0, 40)) console.log("  " + p);
if (only === "csp") { server.close(); process.exit(unique.length ? 1 : 0); }

// 2. Story
const failures = [];
if (!only || only === "story") {
  problems = [];
  let chrome;
  const check = (what, expected, actual) => {
    if (JSON.stringify(expected) !== JSON.stringify(actual)) {
      failures.push(`${where}: ${what}: expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}`);
    }
  };
  const open = async (path, { fresh, width = 1366, height = 768 }) => {
    await chrome.send("Emulation.setDeviceMetricsOverride", { width, height, deviceScaleFactor: 1, mobile: width < 600 });
    // Emptied from a page without the demonstrator, which would write its state again
    await chrome.send("Page.navigate", { url: `${baseUrl}/blank.html` });
    for (let i = 0; i < 50 && (await chrome.evaluate("location.pathname + document.readyState")) !== "/blank.htmlcomplete"; i++) await sleep(50);
    if (fresh) await chrome.evaluate("localStorage.clear()");
    await chrome.send("Page.navigate", { url: `${baseUrl}/${path}` });
    await sleep(1200);
  };
  // What the visitor sees and hears: the question asked, whether the story plays, its scene (from 1), the voices heard
  const seen = () => chrome.evaluate(`(() => {
    const texts = [...document.querySelectorAll("#demo-montecarlo span")].map(s => s.textContent);
    return { question: document.querySelector("dialog[open] h2")?.textContent ?? null,
      dialogs: document.querySelectorAll("dialog").length,
      playing: !!document.querySelector('button[title="Pause"]'),
      scene: Number(texts.map(t => t.match(/(?:Scène|Scene) (\\d+) \\/ /)).find(Boolean)?.[1]),
      voices: window.__voices.filter(v => !v.paused && !v.ended).length,
      level: localStorage.getItem("auto-sim.demo.montecarlo").match(/:chosen-level :([a-z]+)/)?.[1] ?? null };
  })()`);
  const key = async (key, code, keyCode, text) => {
    await chrome.send("Input.dispatchKeyEvent", { type: "keyDown", key, code, windowsVirtualKeyCode: keyCode, text });
    await chrome.send("Input.dispatchKeyEvent", { type: "keyUp", key, code, windowsVirtualKeyCode: keyCode });
  };
  // A real click, which is a gesture of the visitor, on the element found by the expression
  const click = async (element, times = 1) => {
    const p = await chrome.evaluate(`(() => { const e = ${element}; if (!e) return null; e.scrollIntoView({ block: "nearest" });
      const b = e.getBoundingClientRect(); return { x: b.left + b.width / 2, y: b.top + b.height / 2 }; })()`);
    if (!p) return failures.push(`${where}: nothing to click: ${element}`);
    for (let i = 0; i < times; i++) {
      for (const type of ["mousePressed", "mouseReleased"]) await chrome.send("Input.dispatchMouseEvent", { type, ...p, button: "left", clickCount: 1 });
    }
  };
  // A double click, two clicks then the double click, as a mouse gives them
  const dblclick = async element => {
    const p = await chrome.evaluate(`(() => { const b = (${element}).getBoundingClientRect(); return { x: b.left + b.width / 2, y: b.top + b.height / 2 }; })()`);
    for (const clickCount of [1, 2])
      for (const type of ["mousePressed", "mouseReleased"]) await chrome.send("Input.dispatchMouseEvent", { type, ...p, button: "left", clickCount });
  };
  const clickAt = async (x, y) => {
    for (const type of ["mousePressed", "mouseReleased"]) await chrome.send("Input.dispatchMouseEvent", { type, x, y, button: "left", clickCount: 1 });
  };
  const button = text => `[...document.querySelectorAll("button")].find(b => b.title === "${text}" || b.textContent === "${text}")`;
  const pick = (o, ...keys) => Object.fromEntries(keys.map(k => [k, o[k]]));

  chrome = await openChrome("no-user-gesture-required");
  where = "first visit";
  await open("fr.html", { fresh: true });
  await sleep(1500);
  check("the level is asked, the story waits", { question: "Quel niveau de lecture ?", dialogs: 1, playing: true, scene: 1, voices: 0, level: null }, await seen());
  check("its length is told", true, await chrome.evaluate("document.querySelector('dialog p').textContent.startsWith('Le récit dure environ 5 minutes.')"));
  check("Découverte is chosen, and has the focus", "discovery", await chrome.evaluate("document.activeElement.checked && document.activeElement.value"));
  const winding = () => chrome.evaluate("document.querySelector('[data-mc-rope]').getAnimations().length");
  check("the rope does not wind before the story is read", 0, await winding());
  await key("Escape", "Escape", 27);
  await sleep(600);
  check("the rope winds as the story is read", 1, await winding());
  check("Escape keeps Découverte, the story plays aloud", { question: null, dialogs: 0, playing: true, scene: 1, voices: 1, level: "discovery" }, await seen());
  await open("fr.html", {});
  check("the level is not asked again", { question: null, level: "discovery" }, pick(await seen(), "question", "level"));

  where = "first visit, by the keyboard";
  await open("en.html", { fresh: true });
  check("asked in English", "Which reading level?", (await seen()).question);
  await key("ArrowDown", "ArrowDown", 40);
  await key("Enter", "Enter", 13, "\r");
  await sleep(600);
  check("the level chosen", { question: null, playing: true, voices: 1, level: "school" }, pick(await seen(), "question", "playing", "voices", "level"));

  where = "first visit, a double click on a level";
  await open("fr.html", { fresh: true });
  await dblclick(`document.querySelector('dialog input[value="expert"]').closest("label")`);
  await sleep(600);
  check("it answers", { question: null, dialogs: 0, level: "expert" }, pick(await seen(), "question", "dialogs", "level"));
  check("it selects no text", "", await chrome.evaluate("window.getSelection().toString()"));

  where = "first visit, a click around the question";
  await open("fr.html", { fresh: true });
  await click(`document.querySelector('dialog input[value="school"]').closest("label")`);
  await clickAt(5, 5);
  await sleep(600);
  check("it leaves the question, with the level chosen", { question: null, dialogs: 0, playing: true, level: "school" }, pick(await seen(), "question", "dialogs", "playing", "level"));

  where = "visitor from before the question";
  await open("fr.html", { fresh: true });
  await chrome.send("Page.navigate", { url: `${baseUrl}/blank.html` });
  await sleep(500);
  await chrome.evaluate(`localStorage.setItem("auto-sim.demo.montecarlo", "{:scene 0, :n 0, :voice? true, :pace 1, :level :school, :tutorial? true}")`);
  await open("fr.html", {});
  check("the level kept was the default one, not chosen: it is asked", { question: "Quel niveau de lecture ?", level: null }, pick(await seen(), "question", "level"));

  where = "moving while playing";
  await open("fr.html?level=school", { fresh: true });
  check("no question with the level in the address", { question: null, dialogs: 0, playing: true, scene: 1, voices: 1, level: "school" }, await seen());
  await click(button("Un pas en avant"), 3);
  await sleep(900);
  check("forward, 3 quick clicks", { playing: true, scene: 4, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));
  await click(button("Un pas en arrière"));
  await sleep(900);
  check("backward", { playing: true, scene: 3 }, pick(await seen(), "playing", "scene"));
  await click(`document.getElementById("sim-scene-8")`);
  await sleep(900);
  check("another paragraph", { playing: true, scene: 9, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));
  check("it is read", true, (await chrome.evaluate("window.__voices.at(-1).src")).endsWith("/fr/school/few-draws.mp3"));
  await click(`document.querySelector('input[type="range"]')`);
  await sleep(900);
  check("the slider", { playing: true, voices: 1 }, pick(await seen(), "playing", "voices"));
  await click(button("Retour au début"));
  await sleep(900);
  check("back to the start", { playing: true, scene: 1, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));

  where = "moving while paused";
  await click(button("Pause"));
  await click(button("Un pas en avant"), 2);
  await sleep(900);
  check("forward", { playing: false, scene: 3, voices: 0 }, pick(await seen(), "playing", "scene", "voices"));
  await click(`document.getElementById("sim-scene-8")`);
  await sleep(900);
  check("another paragraph", { playing: false, scene: 9, voices: 0 }, pick(await seen(), "playing", "scene", "voices"));
  await click(button("Lecture"));
  await sleep(900);
  check("played from there", { playing: true, scene: 9, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));
  chrome.kill();

  chrome = await openChrome("document-user-activation-required");
  where = "voice refused";
  await open("fr.html", { fresh: true });
  check("one question at a time, the level first", { question: "Quel niveau de lecture ?", dialogs: 1 }, pick(await seen(), "question", "dialogs"));
  await open("fr.html?level=school", { fresh: true });
  await sleep(1500);
  check("the voice is asked, the story waits", { question: "Écouter le récit ?", dialogs: 1, playing: true, scene: 1, voices: 0, level: "school" }, await seen());
  await click(button("Activer la voix"));
  await sleep(900);
  check("turned on", { question: null, playing: true, scene: 1, voices: 1 }, pick(await seen(), "question", "playing", "scene", "voices"));
  await open("fr.html?level=school", { fresh: true });
  await click(button("Continuer sans la voix"));
  await sleep(900);
  check("without it", { question: null, playing: true, scene: 1, voices: 0 }, pick(await seen(), "question", "playing", "scene", "voices"));
  await open("fr.html", {});
  await sleep(600);
  check("a voice turned off stays off", { question: null, dialogs: 0, playing: true, voices: 0 }, pick(await seen(), "question", "dialogs", "playing", "voices"));
  where = "voice refused, on a phone";
  await open("en.html?level=expert", { fresh: true, width: 360, height: 740 });
  check("asked in English", "Listen to the story?", (await seen()).question);
  chrome.kill();
  failures.push(...problems);
  console.log(`Story: ${failures.length} failures`);
  for (const f of failures) console.log("  " + f);
  if (only === "story") { server.close(); process.exit(failures.length ? 1 : 0); }
}

// 3. Accessibility
const config = join(mkdtempSync(join(tmpdir(), "mc-audit-")), "audit.json");
const a11yPages = LEVELS.flatMap(level => Array.from({ length: SCENES }, (_, i) => `/fr.html?scene=${i + 1}&level=${level}&voice=off`))
  .concat(LANGS.flatMap(lang => [`/${lang}.html`, `/${lang}.html?level=discovery`]));
writeFileSync(config, JSON.stringify({ baseUrl, pages: ["/fr.html"], a11yPages, a11yWidths: [1366, 320] }));
const audit = await new Promise(r => spawn("node", ["tools/audit.mjs", config, reportFile], { stdio: "inherit" }).on("exit", r));
server.close();
const report = existsSync(reportFile) ? JSON.parse(readFileSync(reportFile, "utf8")) : null;
const defects = report
  ? [...report.results, ...report.accessibility.results].filter(r => r.accessibility.defects)
    .map(r => `${r.page} ${r.mode}${r.width ? " " + r.width + "px" : ""}: ` +
      r.accessibility.rules.map(v => `${v.id} (${v.impact}, ${v.nodes})`).join(", "))
  : ["no audit report"];
console.log(`Accessibility: ${defects.length} pages with defects (report: ${reportFile})`);
for (const d of defects.slice(0, 40)) console.log("  " + d);

process.exit(unique.length || failures.length || defects.length || audit ? 1 : 0);
