// The release bundle of the Monte-Carlo demonstrator, opened as the landing serves it (#47; PRD constraint « Règles web
// du socle pour un démonstrateur intégré à la landing »): the exact Content-Security-Policy of the landing, a host page
// with nothing inline, the bundle under /demos/montecarlo/.
//
//   node test/browser/montecarlo_landing.mjs <public-dir> [report.json] [--only=csp|a11y]
//
// <public-dir> holds demos/montecarlo/js/montecarlo.js, as `bb montecarlo-release` builds it.
// 1. Security: headless Chrome opens every scene at every reading level, in French and in English, on a wide and on a
//    phone screen; any violation of the policy, uncaught JavaScript error or console error fails the run.
// 2. Accessibility: tools/audit.mjs (copied from auto-web) runs axe-core on every scene at every level, in light and
//    dark mode, at 1366 and 320 px; any defect fails the run. Its sobriety measures are reported, not judged: the
//    thresholds of the landing pages are not those of a demonstrator.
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
const port = 9800 + Math.floor(Math.random() * 150);
const chrome = spawn(chromePath(), ["--headless=new", `--remote-debugging-port=${port}`, "--no-sandbox", "--hide-scrollbars", "--mute-audio",
  "--autoplay-policy=no-user-gesture-required", `--user-data-dir=${mkdtempSync(join(tmpdir(), "mc-chrome-"))}`, "about:blank"],
  { stdio: "ignore" });
let targets;
for (let i = 0; i < 100 && !targets; i++) { try { targets = await (await fetch(`http://127.0.0.1:${port}/json`)).json(); } catch { await sleep(200); } }
const ws = new WebSocket(targets.find(t => t.type === "page").webSocketDebuggerUrl);
await new Promise(r => (ws.onopen = r));
let id = 0;
const pending = new Map();
let problems = [];
let where = "";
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
const evaluate = async expression => (await send("Runtime.evaluate", { expression, returnByValue: true })).result?.value;

await send("Runtime.enable");
await send("Log.enable");
await send("Page.enable");
// Every violation, even one the console would not show (a style attribute, a blocked <style>), is kept by the page.
await send("Page.addScriptToEvaluateOnNewDocument", { source: `window.__csp = [];
  document.addEventListener("securitypolicyviolation", e =>
    window.__csp.push(e.effectiveDirective + " blocked " + (e.blockedURI || "inline") + (e.sample ? " « " + e.sample + " »" : "")));` });

// 1. Security
let pages = 0;
for (const [width, height] of only === "a11y" ? [] : [[1366, 768], [360, 740]]) {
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
chrome.kill();
const unique = [...new Set(problems)];
console.log(`Security: ${pages} pages under the policy of the landing, ${unique.length} problems`);
for (const p of unique.slice(0, 40)) console.log("  " + p);
if (only === "csp") { server.close(); process.exit(unique.length ? 1 : 0); }

// 2. Accessibility
const config = join(mkdtempSync(join(tmpdir(), "mc-audit-")), "audit.json");
const a11yPages = LEVELS.flatMap(level => Array.from({ length: SCENES }, (_, i) => `/fr.html?scene=${i + 1}&level=${level}`));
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

process.exit(unique.length || defects.length || audit ? 1 : 0);
