// A page in a headless Chrome of its own, driven by the DevTools protocol, for the checks of test/browser. Needs Node
// 22+ and Chrome ($CHROME, or the usual places).
import { spawn } from "node:child_process";
import { existsSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

// Interrupted, a program of node is over without an "exit" event, and leaves what it started: it is told to exit instead
for (const [signal, number] of Object.entries({ SIGHUP: 1, SIGINT: 2, SIGTERM: 15 }))
  process.on(signal, () => process.exit(128 + number));

export const sleep = ms => new Promise(r => setTimeout(r, ms));

// Waits until the expression is true in the page, at most 15 s: a busy machine takes long to run the script of a page just
// opened. The check which follows tells what is missing.
export async function until(evaluate, expression) {
  for (let i = 0; i < 150 && !(await evaluate(`Boolean(${expression})`)); i++) await sleep(100);
}

function chromePath() {
  return [
    process.env.CHROME,
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    "/usr/bin/google-chrome",
    "/usr/bin/google-chrome-stable",
    "/usr/bin/chromium",
    "/usr/bin/chromium-browser",
  ].find(p => p && existsSync(p));
}

// Opens a page. `onError` is called with each uncaught error, error of the console and failed request; `source` is run
// at the start of each document; `autoplay` is the policy for the sounds.
export async function openPage({ onError, source = "", autoplay = "no-user-gesture-required" }) {
  // The port is chosen by Chrome, which writes it in its profile: several open at once
  const profile = mkdtempSync(join(tmpdir(), "sim-chrome-"));
  const chrome = spawn(
    chromePath(),
    [
      "--headless=new",
      "--remote-debugging-port=0",
      "--no-sandbox",
      "--hide-scrollbars",
      "--mute-audio",
      `--autoplay-policy=${autoplay}`,
      `--user-data-dir=${profile}`,
      "about:blank",
    ],
    { stdio: "ignore" },
  );
  process.on("exit", () => chrome.kill());
  let targets;
  for (let i = 0; i < 100 && !targets; i++) {
    try {
      const port = readFileSync(join(profile, "DevToolsActivePort"), "utf8").split("\n")[0];
      targets = await (await fetch(`http://127.0.0.1:${port}/json`)).json();
    } catch {
      await sleep(200);
    }
  }
  const ws = new WebSocket(targets.find(t => t.type === "page").webSocketDebuggerUrl);
  await new Promise(r => (ws.onopen = r));
  let id = 0;
  const pending = new Map();
  ws.onmessage = e => {
    const m = JSON.parse(e.data);
    if (m.id && pending.has(m.id)) {
      pending.get(m.id)(m.result ?? { error: m.error });
      pending.delete(m.id);
    }
    if (m.method === "Runtime.exceptionThrown") {
      const d = m.params.exceptionDetails;
      onError(`uncaught ${d.exception?.description?.split("\n")[0] || d.text}`);
    }
    if (m.method === "Log.entryAdded" && m.params.entry.level === "error")
      onError(`${m.params.entry.source}: ${m.params.entry.text}`);
    if (m.method === "Runtime.consoleAPICalled" && m.params.type === "error")
      onError(`console.error ${m.params.args.map(a => a.value ?? a.description).join(" ")}`);
  };
  // A command not answered in 60 s fails the check, rather than leaving it waiting until the job times out
  const send = (method, params = {}) =>
    new Promise((r, reject) => {
      const i = ++id;
      const timer = setTimeout(() => {
        chrome.kill();
        reject(new Error(`No answer from Chrome to ${method} ${params.expression ?? params.url ?? ""} in 60 s`));
      }, 60000);
      pending.set(i, v => {
        clearTimeout(timer);
        r(v);
      });
      ws.send(JSON.stringify({ id: i, method, params }));
    });
  // Without a user gesture, unlike the default of the protocol for some methods: the autoplay policy is tested
  const evaluate = async expression => {
    const { result, exceptionDetails } = await send("Runtime.evaluate", {
      expression,
      returnByValue: true,
      userGesture: false,
    });
    if (exceptionDetails) onError(`the check failed: ${exceptionDetails.exception?.description || expression}`);
    return result?.value;
  };
  await send("Runtime.enable");
  await send("Log.enable");
  await send("Page.enable");
  if (source) await send("Page.addScriptToEvaluateOnNewDocument", { source });
  const press = async (key, code, keyCode, text) => {
    await send("Input.dispatchKeyEvent", { type: "keyDown", key, code, windowsVirtualKeyCode: keyCode, text });
    await send("Input.dispatchKeyEvent", { type: "keyUp", key, code, windowsVirtualKeyCode: keyCode });
  };
  return { send, evaluate, press, kill: () => chrome.kill() };
}

// Runs `work` on each of `jobs`, on a page of its own for each of `n` workers: `openWorker` opens one, and gives what `work`
// receives before the job.
export async function onPages(n, jobs, openWorker, work) {
  let next = 0;
  await Promise.all(
    Array.from({ length: n }, async () => {
      const worker = await openWorker();
      while (next < jobs.length) await work(worker, jobs[next++]);
      worker.kill();
    }),
  );
}

// The pages of the `config` of tools/audit.mjs with an accessibility defect, told; the report goes in `reportFile`.
export async function auditDefects(config, reportFile) {
  const file = join(mkdtempSync(join(tmpdir(), "sim-audit-")), "audit.json");
  writeFileSync(file, JSON.stringify(config));
  const audit = spawn("node", ["tools/audit.mjs", file, reportFile], { stdio: "inherit" });
  process.on("exit", () => audit.kill());
  const exit = await new Promise(r => audit.on("exit", r));
  if (exit || !existsSync(reportFile)) return ["the audit failed"];
  const report = JSON.parse(readFileSync(reportFile, "utf8"));
  return [...report.results, ...report.accessibility.results]
    .filter(r => r.accessibility.defects)
    .map(
      r =>
        `${r.page} ${r.mode}${r.width ? ` ${r.width}px` : ""}: ` +
        r.accessibility.rules.map(v => `${v.id} (${v.impact}, ${v.nodes})`).join(", "),
    );
}
