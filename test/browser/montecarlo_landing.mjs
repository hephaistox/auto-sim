// The release bundle of the Monte-Carlo demonstrator, opened as the landing serves it (#47; PRD constraint « Règles web
// du socle pour un démonstrateur intégré à la landing »): the exact Content-Security-Policy of the landing, a host page
// with nothing inline, the bundle under /demos/montecarlo/.
//
//   node test/browser/montecarlo_landing.mjs <public-dir> [report.json] [--only=csp,story,display,a11y-wide,a11y-phone]
//
// <public-dir> holds demos/montecarlo/js/montecarlo.js, as `bb montecarlo-release` builds it.
// 1. Security: headless Chrome opens every scene at every reading level, in French and in English, on a wide and on a
//    phone screen; any violation of the policy, uncaught JavaScript error or console error fails the run.
// 2. Story (#79): the page before it, where the level and the mode are chosen, the voice refused by the browser, the
//    play going on when the visitor moves in the story, one voice at most.
// 3. Display (montecarlo_display.mjs): widths, orientations, text enlarged or spaced out, sizes of the targets, colors
//    forced by the visitor, less motion, and everything by the keyboard.
// 4. Accessibility: tools/audit.mjs (copied from auto-core) runs axe-core on every scene at every level, in light and
//    dark mode, at 1366 (a11y-wide) and 320 px (a11y-phone), two checks the chain runs side by side; any defect fails the run. Its sobriety measures are reported, not judged: the
//    thresholds of the landing pages are not those of a demonstrator. The scenes are opened without the voice, which
//    Chrome refuses there; the page before the story is audited too.
// Needs Node 22+, Chrome ($CHROME, or the usual places) and axe-core (devDependencies).
import { existsSync, mkdtempSync, readFileSync, statSync } from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { extname, join, normalize } from "node:path";
import { auditDefects, onPages, openPage, sleep, until } from "./chrome.mjs";
import { checkDisplay } from "./montecarlo_display.mjs";

const args = process.argv.slice(2);
const CHECKS = ["csp", "story", "display", "a11y-wide", "a11y-phone"];
const only = (args.find(a => a.startsWith("--only=")) || `--only=${CHECKS}`).slice(7).split(",");
if (only.some(c => !CHECKS.includes(c))) {
  console.error("Unknown check among", only.join(", "), "- known:", CHECKS.join(", "));
  process.exit(2);
}
const [publicDir, reportFile = join(mkdtempSync(join(tmpdir(), "mc-")), "audit-report.json")] = args.filter(
  a => !a.startsWith("--"),
);
if (!publicDir || !existsSync(join(publicDir, "demos/montecarlo/js/montecarlo.js"))) {
  console.error("No release bundle under", publicDir, "- run bb montecarlo-release first");
  process.exit(2);
}

// The policy of the landing, word for word: landing src/landing/handler.clj, `content-security-policy`. Change both.
const CSP =
  "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; font-src 'self'; " +
  "connect-src 'self'; frame-src https://www.youtube-nocookie.com; object-src 'none'; base-uri 'self'; " +
  "form-action 'self'; frame-ancestors 'none'; report-uri /csp-report; report-to csp";

// Where the recorded voice lives before the webjar puts it under public/demos/montecarlo/voice.
const VOICE_ROOT = "env/montecarlo/resources";

const LANGS = ["fr", "en", "pl"];
const LEVELS = ["discovery", "school", "expert"];
const SCENES = 17;

// The host page: what an article of the landing gives the demonstrator, an element with an id and a language.
const host = lang => `<!DOCTYPE html>
<html lang="${lang}">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Monte-Carlo</title>
    <link rel="stylesheet" href="/host.css">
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

// What the landing sets around the demonstrator: its page, and the palette of its dark mode, word for word: landing
// resources/public/css/components.css and custom.css. Change both.
const HOST_CSS = `body { margin: 0; background: #ffffff; color: #2c3e50; }
main { padding: 0 16px; }
@media (prefers-color-scheme: dark) {
  body { background: #111111; color: #e8eaed; }
  html {
    --mc-text: #e8eaed;
    --mc-muted: #a0a7b1;
    --mc-accent: #ff9f43;
    --mc-on-accent: #111111;
    --mc-accent-soft: #3a2a17;
    --mc-green: #66bb6a;
    --mc-red: #f06a6a;
    --mc-faded-green: #2f5d33;
    --mc-faded-red: #6e3535;
    --mc-line: #3a3f47;
    --mc-card: #1b1d22;
    --mc-soft: #22252b;
    --mc-band: #5a3d1a;
    --mc-curve: #e8eaed;
  }
}
`;

const TYPES = {
  ".js": "text/javascript",
  ".mp3": "audio/mpeg",
  ".json": "application/json",
  ".css": "text/css",
  ".svg": "image/svg+xml",
  ".png": "image/png",
};
const reports = [];
const server = createServer((req, res) => {
  const url = new URL(req.url, "http://localhost");
  const headers = { "Content-Security-Policy": CSP, "X-Content-Type-Options": "nosniff" };
  if (url.pathname === "/csp-report") {
    let body = "";
    req.on("data", c => (body += c));
    req.on("end", () => {
      reports.push(body);
      res.writeHead(204).end();
    });
    return;
  }
  if (url.pathname === "/favicon.ico") return res.writeHead(204, headers).end();
  if (url.pathname === "/blank.html")
    return res.writeHead(200, { ...headers, "Content-Type": "text/html" }).end("<!DOCTYPE html><title>Blank</title>");
  if (url.pathname === "/host.css") return res.writeHead(200, { ...headers, "Content-Type": "text/css" }).end(HOST_CSS);
  const page = url.pathname.match(/^\/(fr|en|pl)\.html$/);
  if (page) return res.writeHead(200, { ...headers, "Content-Type": "text/html; charset=utf-8" }).end(host(page[1]));
  // The bundle, then the voice the webjar adds beside it (env/montecarlo/build/webjar.clj): the voice is on by default.
  const file = [publicDir, VOICE_ROOT]
    .map(root => [root, normalize(join(root, url.pathname))])
    .filter(([root, f]) => f.startsWith(normalize(root)) && existsSync(f) && statSync(f).isFile())
    .map(([, f]) => f)[0];
  if (!file) return res.writeHead(404, headers).end();
  res
    .writeHead(200, { ...headers, "Content-Type": TYPES[extname(file)] || "application/octet-stream" })
    .end(readFileSync(file));
});
await new Promise(r => server.listen(0, "127.0.0.1", r));
const baseUrl = `http://127.0.0.1:${server.address().port}`;

let problems = [];
let where = "";
// Every violation, even one the console would not show (a style attribute, a blocked <style>), is kept by the page; so
// are the recordings it plays.
const KEPT = `window.__csp = [];
    document.addEventListener("securitypolicyviolation", e =>
      window.__csp.push(e.effectiveDirective + " blocked " + (e.blockedURI || "inline") + (e.sample ? " « " + e.sample + " »" : "")));
    window.__voices = [];
    window.Audio = new Proxy(window.Audio, { construct(T, a) { const v = new T(...a); window.__voices.push(v); return v; } });`;
const openChrome = (autoplay, onError = message => problems.push(`${where}: ${message}`)) =>
  openPage({ autoplay, source: KEPT, onError });

// 1. Security, on four pages at once
const visits = [
  [1366, 768],
  [360, 740],
].flatMap(size =>
  LANGS.flatMap(lang =>
    LEVELS.flatMap(level => Array.from({ length: SCENES + 1 }, (_, i) => ({ size, lang, level, scene: i }))),
  ),
);
let pages = 0;
if (only.includes("csp"))
  await onPages(
    4,
    visits,
    async () => {
      const worker = { at: "opening" };
      return Object.assign(
        worker,
        await openChrome("no-user-gesture-required", message => problems.push(`${worker.at}: ${message}`)),
      );
    },
    async (worker, { size: [width, height], lang, level, scene }) => {
      worker.at = `${lang} ${level} scene ${scene} ${width}px`;
      await worker.send("Emulation.setDeviceMetricsOverride", {
        width,
        height,
        deviceScaleFactor: 1,
        mobile: width < 600,
      });
      await worker.send("Page.navigate", {
        url: `${baseUrl}/${lang}.html${scene ? `?scene=${scene}&level=${level}` : ""}`,
      });
      await until(worker.evaluate, "document.querySelector('#demo-montecarlo')?.childElementCount");
      await sleep(700);
      const shown = await worker.evaluate("document.querySelector('#demo-montecarlo')?.childElementCount || 0");
      if (!shown) problems.push(`${worker.at}: the demonstrator shows nothing`);
      for (const v of (await worker.evaluate("window.__csp")) || []) problems.push(`${worker.at}: CSP ${v}`);
      pages++;
    },
  );
where = "reports";
for (const r of reports) problems.push(`report sent to /csp-report: ${r.slice(0, 200)}`);
const unique = [...new Set(problems)];
if (only.includes("csp"))
  console.log(`Security: ${pages} pages under the policy of the landing, ${unique.length} problems`);
for (const p of unique.slice(0, 40)) console.log("  " + p);

// 2. Story
const failures = [];
if (only.includes("story")) {
  problems = [];
  let chrome;
  const check = (what, expected, actual) => {
    if (JSON.stringify(expected) !== JSON.stringify(actual)) {
      failures.push(`${where}: ${what}: expected ${JSON.stringify(expected)}, got ${JSON.stringify(actual)}`);
    }
  };
  const open = async (path, { fresh, width = 1366, height = 768 }) => {
    await chrome.send("Emulation.setDeviceMetricsOverride", {
      width,
      height,
      deviceScaleFactor: 1,
      mobile: width < 600,
    });
    // Emptied from a page without the demonstrator, which would write its state again
    await chrome.send("Page.navigate", { url: `${baseUrl}/blank.html` });
    for (
      let i = 0;
      i < 50 && (await chrome.evaluate("location.pathname + document.readyState")) !== "/blank.htmlcomplete";
      i++
    )
      await sleep(50);
    if (fresh) await chrome.evaluate("localStorage.clear()");
    await chrome.send("Page.navigate", { url: `${baseUrl}/${path}` });
    await until(chrome.evaluate, "document.querySelector('#demo-montecarlo')?.childElementCount");
    await sleep(1200);
  };
  // What the visitor sees and hears: the page before the story, or whether it plays, its scene (from 1), the voices heard
  const seen = () =>
    chrome.evaluate(`(() => {
    const told = [...document.querySelectorAll("#demo-montecarlo [role=status]")].map(s => s.textContent);
    return { start: !!document.querySelector("#sim-start"),
      playing: [...document.querySelectorAll("button")].some(b => /Pause$/.test(b.textContent)),
      scene: Number(told.map(t => t.match(/^(?:Scène|Scene) (\\d+) /)).find(Boolean)?.[1]) || null,
      voices: window.__voices.filter(v => !v.paused && !v.ended).length,
      level: localStorage.getItem("auto-sim.demo.montecarlo")?.match(/:chosen-level :([a-z]+)/)?.[1] ?? null };
  })()`);
  const key = async (key, code, keyCode, text) => {
    await chrome.send("Input.dispatchKeyEvent", { type: "keyDown", key, code, windowsVirtualKeyCode: keyCode, text });
    await chrome.send("Input.dispatchKeyEvent", { type: "keyUp", key, code, windowsVirtualKeyCode: keyCode });
  };
  // A real click, which is a gesture of the visitor, on the element found by the expression
  const click = async (element, times = 1) => {
    const p =
      await chrome.evaluate(`(() => { const e = ${element}; if (!e) return null; e.scrollIntoView({ block: "nearest" });
      const b = e.getBoundingClientRect(); return { x: b.left + b.width / 2, y: b.top + b.height / 2 }; })()`);
    if (!p) return failures.push(`${where}: nothing to click: ${element}`);
    for (let i = 0; i < times; i++) {
      for (const type of ["mousePressed", "mouseReleased"])
        await chrome.send("Input.dispatchMouseEvent", { type, ...p, button: "left", clickCount: 1 });
    }
  };
  const button = text =>
    `[...document.querySelectorAll("button")].find(b => b.title === "${text}" || b.textContent === "${text}")`;
  // The buttons of the guide, by their text, which goes with an icon or the title of the next step
  const guide = text => `[...document.querySelectorAll("button")].find(b => b.textContent.includes("${text}"))`;
  // The slider of the story, not the one of a view
  const slider = `[...document.querySelectorAll('input[type="range"]')].find(e => !e.closest('[id^="sim-view-"]'))`;
  const step = n => `document.querySelector('button[aria-label^="${n}. "]')`;
  const pick = (o, ...keys) => Object.fromEntries(keys.map(k => [k, o[k]]));

  chrome = await openChrome("no-user-gesture-required");
  where = "first visit";
  const level = l => `document.querySelector('#sim-start input[value="${l}"]')`;
  await open("fr.html", { fresh: true });
  await sleep(1500);
  check(
    "the page before the story, silent, waits for the visitor",
    { start: true, playing: false, scene: null, voices: 0, level: null },
    await seen(),
  );
  check(
    "it says what the story is about, and its length",
    [true, true],
    await chrome.evaluate(
      `["La simulation, expliquée avec des fléchettes", "environ\u00a05\u00a0minutes"].map(t => document.querySelector("#sim-start").innerText.includes(t))`,
    ),
  );
  check("Découverte is chosen", true, await chrome.evaluate(`${level("discovery")}.checked`));
  check("the page takes no focus", "BODY", await chrome.evaluate("document.activeElement.tagName"));
  check("nothing is written before the visitor acts", 0, await chrome.evaluate("localStorage.length"));
  await click(guide("Démarrer en audio"));
  await sleep(600);
  check(
    "started, the story plays aloud from its first step",
    { start: false, playing: true, scene: 1, voices: 1, level: "discovery" },
    await seen(),
  );
  const winding = () => chrome.evaluate("document.querySelector('[data-mc-rope]').getAnimations().length");
  check("the rope winds as the story is read", 1, await winding());
  await open("fr.html", {});
  check(
    "at the next visit, straight to the story",
    { start: false, level: "discovery" },
    pick(await seen(), "start", "level"),
  );

  where = "first visit, by the keyboard";
  await open("en.html", { fresh: true });
  check("in English", true, await chrome.evaluate(`!!${guide("Start with audio")}`));
  await chrome.evaluate(`${level("discovery")}.focus()`);
  await key("ArrowDown", "ArrowDown", 40);
  await chrome.evaluate(`${guide("Start with audio")}.focus()`);
  await key("Enter", "Enter", 13, "\r");
  await sleep(600);
  check(
    "the level chosen",
    { start: false, playing: true, voices: 1, level: "school" },
    pick(await seen(), "start", "playing", "voices", "level"),
  );

  where = "back to the page before the story";
  await click(step(2));
  await sleep(900);
  await click(button("Introduction and settings"));
  await sleep(300);
  check(
    "the story is paused",
    { start: true, playing: false, voices: 0 },
    pick(await seen(), "start", "playing", "voices"),
  );
  await open("en.html", {});
  check("the page reloaded, still there", { start: true, playing: false }, pick(await seen(), "start", "playing"));
  check("the step left is kept", true, await chrome.evaluate(`!!${guide("Resume reading")}`));
  await click(level("expert"));
  await click(guide("Resume reading"));
  await sleep(1500);
  check(
    "it goes on from the step left, at the new level, in the other mode",
    { start: false, playing: true, scene: 2, voices: 0, level: "expert" },
    await seen(),
  );
  await click(button("Introduction and settings"));
  await sleep(300);
  await click(guide("Go back to the beginning"));
  await sleep(300);
  await click(guide("Start reading"));
  await sleep(900);
  check("or from the beginning", { start: false, scene: 1 }, pick(await seen(), "start", "scene"));

  where = "visitor from before the level was asked";
  await open("fr.html", { fresh: true });
  await chrome.send("Page.navigate", { url: `${baseUrl}/blank.html` });
  await sleep(500);
  await chrome.evaluate(
    `localStorage.setItem("auto-sim.demo.montecarlo", "{:scene 0, :n 0, :voice? true, :pace 1, :level :school, :tutorial? true}")`,
  );
  await open("fr.html", {});
  check(
    "the level kept was the default one, not chosen: it is asked",
    { start: true, level: null },
    pick(await seen(), "start", "level"),
  );

  where = "listening";
  await open("fr.html?level=school", { fresh: true });
  check(
    "with the level in the address, straight to the story",
    { start: false, playing: true, scene: 1, voices: 1, level: null },
    await seen(),
  );
  check("nothing is written by the story playing", 0, await chrome.evaluate("localStorage.length"));
  const shown = () =>
    chrome.evaluate(
      `["Suivant", "Précédent", "Revoir", "Pause", "Reprendre", "Recommencer"].filter(t => [...document.querySelectorAll("#sim-story button")].some(b => b.textContent.includes(t)))`,
    );
  check("the voice goes on by itself: no button to move", ["Pause", "Recommencer"], await shown());
  await key("ArrowRight", "ArrowRight", 39);
  // The square is looked at for 1 s before it is read
  await sleep(2000);
  check("the right arrow", { playing: true, scene: 2, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));
  check("the browser keeps the level, once the visitor acted", "school", (await seen()).level);
  await key("ArrowLeft", "ArrowLeft", 37);
  await sleep(900);
  check("the left arrow", { playing: true, scene: 1 }, pick(await seen(), "playing", "scene"));
  await click(step(9));
  await sleep(900);
  check("another step", { playing: true, scene: 9, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));
  check("it is read", true, (await chrome.evaluate("window.__voices.at(-1).src")).endsWith("/fr/school/few-draws.mp3"));
  await click(button("Commandes détaillées"));
  await sleep(300);
  await click(slider);
  await sleep(900);
  check("the slider", { playing: true, voices: 1 }, pick(await seen(), "playing", "voices"));
  await click(button("Retour au début"));
  await sleep(900);
  check("back to the start", { playing: true, scene: 1, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));
  await click(guide("Pause"));
  await click(button("Un pas en avant"), 2);
  await sleep(900);
  check(
    "the detailed controls leave it paused",
    { playing: false, scene: 3, voices: 0 },
    pick(await seen(), "playing", "scene", "voices"),
  );
  await click(guide("Reprendre"));
  // The circle is looked at for 1 s before it is read
  await sleep(2000);
  check("played from there", { playing: true, scene: 3, voices: 1 }, pick(await seen(), "playing", "scene", "voices"));
  // The square, the shortest scene of the level: 1 s to look at it, 5 s of voice, and the next one follows
  await click(step(2));
  await sleep(9000);
  check("the steps follow one another", { playing: true, scene: 3 }, pick(await seen(), "playing", "scene"));

  where = "from a mode to the other";
  const loudspeaker = `[...document.querySelectorAll("button")].find(b => /^Passer en /.test(b.title))`;
  await click(loudspeaker);
  await sleep(900);
  check("reading, no voice", { scene: 3, voices: 0 }, pick(await seen(), "scene", "voices"));
  check("the visitor moves", ["Suivant", "Précédent", "Pause", "Recommencer"], await shown());
  await click(guide("Suivant"), 3);
  await sleep(900);
  check(
    "next, 3 quick clicks",
    { playing: true, scene: 6, voices: 0 },
    pick(await seen(), "playing", "scene", "voices"),
  );
  await click(guide("Précédent"));
  await sleep(900);
  check("previous", { playing: true, scene: 5 }, pick(await seen(), "playing", "scene"));
  await click(loudspeaker);
  await sleep(2500);
  check(
    "listening again, the step is read",
    { playing: true, scene: 5, voices: 1 },
    pick(await seen(), "playing", "scene", "voices"),
  );

  where = "reading";
  // The square, the shortest scene of the level: 1 s to look at it, then the time to read it
  await open("fr.html?scene=2&level=school&voice=off", { fresh: true });
  await sleep(10000);
  check("told, the story waits", { playing: false, scene: 2 }, pick(await seen(), "playing", "scene"));
  check("its scene may be told again", true, await chrome.evaluate(`!!${guide("Revoir")}`));

  where = "bar of the detailed controls";
  const bar = () =>
    chrome.evaluate(`(() => { const e = ${slider}; if (!e) return "none";
    const b = e.getBoundingClientRect(); return b.top > innerHeight / 2 && b.bottom <= innerHeight ? "bottom" : "elsewhere"; })()`);
  await open("fr.html?scene=7&level=school&voice=off", { fresh: true });
  check("not there before the scene telling about it", "none", await bar());
  check("nor its tab", false, await chrome.evaluate(`!!${button("Commandes détaillées")}`));
  await click(guide("Suivant"));
  await sleep(900);
  check("there with its scene", "bottom", await bar());
  await click(guide("Suivant"));
  await sleep(900);
  check("gone after it", "none", await bar());
  await click(button("Commandes détaillées"));
  await sleep(300);
  check("asked for", "bottom", await bar());
  await click(guide("Suivant"));
  await sleep(900);
  check("asked for, it stays", "bottom", await bar());
  await click(guide("Précédent"), 2);
  await sleep(900);
  await click(button("Commandes détaillées"));
  await sleep(300);
  check("closed, even during its scene", "none", await bar());
  const tab = () => chrome.evaluate(`!!${button("Commandes détaillées")}`);
  await click(guide("Précédent"), 3);
  await sleep(900);
  check("back before its scene, its tab stays", true, await tab());
  await open("fr.html?scene=2&level=school&voice=off", {});
  check("at the next visit too", true, await tab());
  // A visitor who left the bar open, before its tab was kept
  await open("fr.html?scene=2&level=school&voice=off", { fresh: true });
  await chrome.send("Page.navigate", { url: `${baseUrl}/blank.html` });
  await sleep(500);
  await chrome.evaluate(`localStorage.setItem("auto-sim.demo.montecarlo", "{:scene 1, :n 0, :settings? true}")`);
  await open("fr.html?scene=2&level=school&voice=off", {});
  check("left open, it is open", "bottom", await bar());
  await click(button("Commandes détaillées"));
  await sleep(300);
  check("closed", "none", await bar());
  await click(button("Commandes détaillées"));
  await sleep(300);
  check("and opened again", "bottom", await bar());

  where = "hover";
  await open("fr.html?scene=17&level=discovery&voice=off", { height: 1100 });
  // High enough for the table to show 7 rows; the hover is checked once the half million of draws is computed
  for (
    let i = 0;
    i < 150 && (await chrome.evaluate("document.querySelector('#demo-montecarlo tbody td')?.textContent")) !== "500000";
    i++
  )
    await sleep(200);
  await click(guide("Pause"));
  await sleep(500);
  // The mouse moved over the element found by the expression, or out of the demonstrator when there is none
  const move = async element => {
    const p =
      await chrome.evaluate(`(() => { const e = ${element}; if (!e) return { x: 2, y: 2 }; e.scrollIntoView({ block: "nearest" });
      const b = e.getBoundingClientRect(); return { x: b.left + b.width / 2, y: b.top + b.height / 2 }; })()`);
    await chrome.send("Input.dispatchMouseEvent", { type: "mouseMoved", ...p });
    await sleep(300);
  };
  // The points ringed on the drawing, the rows highlighted in the table (from 0, the newest), whether a draw is told
  const hovered = () =>
    chrome.evaluate(`(() => ({
    ringed: [...document.querySelectorAll("#demo-montecarlo svg circle")].filter(c => c.getAttribute("r") === "0.06").length,
    rows: [...document.querySelectorAll("#demo-montecarlo tbody tr")].flatMap((r, i) => /accent-soft/.test(r.style.background) ? [i] : []),
    told: [...document.querySelectorAll("#demo-montecarlo div")].some(d => /^Fléchette n° \\d+À /.test(d.textContent)) }))()`);
  await move(`document.querySelectorAll("#demo-montecarlo tbody tr")[2]`);
  check(
    "a row hovered: its point ringed, the row highlighted, its draw told",
    { ringed: 1, rows: [2], told: true },
    await hovered(),
  );
  await move("null");
  check("left: nothing hovered", { ringed: 0, rows: [], told: false }, await hovered());
  // The recent points but the last one, bigger, from the oldest: the 4th is the 7th newest
  await move(
    `[...document.querySelectorAll("#demo-montecarlo svg circle")].filter(c => c.getAttribute("r") === "0.03")[3]`,
  );
  check(
    "a recent point hovered: ringed, its row highlighted",
    { ringed: 1, rows: [6] },
    pick(await hovered(), "ringed", "rows"),
  );
  chrome.kill();

  chrome = await openChrome("document-user-activation-required");
  where = "voice refused";
  await open("fr.html", { fresh: true });
  await click(guide("Démarrer en audio"));
  await sleep(900);
  check(
    "never at a first visit: the button gives the consent",
    { start: false, playing: true, scene: 1, voices: 1 },
    pick(await seen(), "start", "playing", "scene", "voices"),
  );
  await open("fr.html?scene=2&level=school", { fresh: true });
  await sleep(1500);
  check(
    "straight to the story, back to the page before it, which tells why",
    { start: true, playing: false, voices: 0, level: null, told: true },
    {
      ...pick(await seen(), "start", "playing", "voices", "level"),
      told: await chrome.evaluate(`document.querySelector("#sim-start").innerText.includes("attend votre accord")`),
    },
  );
  await click(guide("Reprendre en audio"));
  await sleep(1500);
  check(
    "turned on, from the step left",
    { start: false, playing: true, scene: 2, voices: 1 },
    pick(await seen(), "start", "playing", "scene", "voices"),
  );
  await open("fr.html?level=school", { fresh: true });
  await sleep(1500);
  await click(guide("Démarrer en lecture"));
  await sleep(900);
  check(
    "without it",
    { start: false, playing: true, scene: 1, voices: 0 },
    pick(await seen(), "start", "playing", "scene", "voices"),
  );
  await open("fr.html", {});
  await sleep(600);
  check(
    "the mode is kept",
    { start: false, playing: true, voices: 0 },
    pick(await seen(), "start", "playing", "voices"),
  );
  chrome.kill();
  failures.push(...problems);
  console.log(`Story: ${failures.length} failures`);
  for (const f of failures) console.log("  " + f);
}

// 3. Display
const displayed = only.includes("display") ? await checkDisplay({ baseUrl, scenes: SCENES }) : [];
if (only.includes("display")) console.log(`Display: ${displayed.length} failures`);
for (const f of displayed.slice(0, 40)) console.log("  " + f);

// 4. Accessibility
const a11yPages = LEVELS.flatMap(level =>
  Array.from({ length: SCENES }, (_, i) => `/fr.html?scene=${i + 1}&level=${level}&voice=off`),
).concat(LANGS.flatMap(lang => [`/${lang}.html`, `/${lang}.html?level=discovery`]));
const a11yWidths = [only.includes("a11y-wide") && 1366, only.includes("a11y-phone") && 320].filter(Boolean);
const defects = a11yWidths.length
  ? await auditDefects({ baseUrl, pages: ["/fr.html"], a11yPages, a11yWidths }, reportFile)
  : [];
server.close();
if (a11yWidths.length)
  console.log(
    `Accessibility at ${a11yWidths.join(" and ")} px: ${defects.length} pages with defects (report: ${reportFile})`,
  );
for (const d of defects.slice(0, 40)) console.log("  " + d);

process.exit(unique.length || failures.length || displayed.length || defects.length ? 1 : 0);
