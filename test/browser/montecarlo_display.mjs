// How the Monte-Carlo demonstrator looks and answers, beyond what axe-core reads: called by montecarlo_landing.mjs, in
// the page of the landing. Each check names its requirement of the socle.
import { openPage, sleep, until } from "./chrome.mjs";

// Spacings a visitor may ask (WCAG 1.4.12)
const SPACED = `* { line-height: 1.5 !important; letter-spacing: 0.12em !important; word-spacing: 0.16em !important; }
  p { margin-bottom: 2em !important; }`;
// Text twice as big (WCAG 1.4.4): the size of the text of the browser
const ENLARGED = "html { font-size: 200% !important; }";

const root = `document.querySelector("#demo-montecarlo")`;
// The elements displayed, out of what is hidden to everybody or kept for the screen readers
const VISIBLE = `const visible = e => { const b = e.getBoundingClientRect();
  return b.width > 1 && b.height > 1 && e.checkVisibility({ opacityProperty: true, visibilityProperty: true }) && !e.closest("[inert], [aria-hidden=true]"); };
  const told = e => (e.getAttribute("aria-label") || e.title || e.textContent || e.tagName).trim().slice(0, 40);`;

// What overflows the page, or is cut in its box
const OVERFLOWS = `(() => { ${VISIBLE}
  const found = [];
  if (document.documentElement.scrollWidth > innerWidth + 1) found.push("the page scrolls sideways, " + document.documentElement.scrollWidth + " px in " + innerWidth);
  for (const e of ${root}.querySelectorAll("p, h1, h2, h3, button, label, td, th, li, span")) {
    if (!visible(e)) continue;
    const s = getComputedStyle(e), b = e.getBoundingClientRect();
    if (/hidden|clip/.test(s.overflowX + s.overflowY) && (e.scrollWidth > e.clientWidth + 2 || e.scrollHeight > e.clientHeight + 2)) found.push("cut: " + told(e));
    if (b.right > innerWidth + 1 && !e.closest("[data-scrolls]")) found.push("out of the page: " + told(e));
  }
  return [...new Set(found)].slice(0, 5); })()`;

// Targets under 24 px (WCAG 2.5.8); a field in its label has the size of the label
const SMALL_TARGETS = `(() => { ${VISIBLE}
  return [...${root}.querySelectorAll("button, input, select, a[href], summary")].filter(visible).map(e => [e, (e.closest("label") || e).getBoundingClientRect()])
    .filter(([, b]) => b.width < 23.5 || b.height < 23.5).map(([e, b]) => told(e) + " " + Math.round(b.width) + "x" + Math.round(b.height)); })()`;

// Lines of more than 80 characters, counted where the browser breaks them
const LONG_LINES = `(() => { ${VISIBLE}
  return [...${root}.querySelectorAll("p, li")].filter(visible).map(e => {
    const lines = new Map(), r = document.createRange(), texts = document.createTreeWalker(e, NodeFilter.SHOW_TEXT);
    for (let node = texts.nextNode(); node; node = texts.nextNode())
      for (let i = 0; i < node.length; i++) { r.setStart(node, i); r.setEnd(node, i + 1);
        const line = Math.round(r.getBoundingClientRect().bottom / 8); lines.set(line, (lines.get(line) || 0) + 1); }
    return [told(e), Math.max(0, ...lines.values())]; })
    .filter(([, n]) => n > 80).map(([t, n]) => t + ": " + n + " characters"); })()`;

const SCREENS = [
  ["320 px", 320, 640],
  ["phone, portrait", 360, 740],
  ["phone, landscape", 740, 360],
  ["tablet", 820, 1180],
  ["computer", 1366, 768],
  ["computer, text enlarged to 200 %", 1366, 768, ENLARGED],
  ["phone, text enlarged to 200 %", 360, 740, ENLARGED],
  ["computer, text spaced out", 1366, 768, SPACED],
  ["phone, text spaced out", 360, 740, SPACED],
];

// The screens shared out between three pages, and what the demonstrator answers in a fourth, all at once
export async function checkDisplay({ baseUrl, scenes }) {
  const found = await Promise.all([
    ...[0, 1, 2].map(n => checkPage({ baseUrl, scenes, screens: SCREENS.filter((_, i) => i % 3 === n) })),
    checkPage({ baseUrl, scenes, screens: [], answers: true }),
  ]);
  return [...new Set(found.flat())];
}

async function checkPage({ baseUrl, scenes, screens, answers = false }) {
  const failures = [];
  let where = "";
  const page = await openPage({ onError: m => failures.push(`${where}: ${m}`) });
  const { send, evaluate, press } = page;
  const check = (what, ok, detail = "") => {
    if (!ok) failures.push(`${where}: ${what}${detail === "" ? "" : `: ${JSON.stringify(detail)}`}`);
  };
  const none = (what, found) => check(what, found?.length === 0, found);
  const screen = (width, height) =>
    send("Emulation.setDeviceMetricsOverride", { width, height, deviceScaleFactor: 1, mobile: width < 800 });
  const media = features =>
    send("Emulation.setEmulatedMedia", {
      features: Object.entries(features).map(([name, value]) => ({ name, value })),
    });
  const open = async (path, css) => {
    await send("Page.navigate", { url: `${baseUrl}/${path}` });
    await until(evaluate, "document.querySelector('#demo-montecarlo')?.childElementCount");
    await sleep(600);
    if (css) {
      // A sheet built by the script: the policy of the landing refuses a <style>
      await evaluate(`(() => { const s = new CSSStyleSheet(); s.replaceSync(${JSON.stringify(css)});
        document.adoptedStyleSheets = [s]; window.dispatchEvent(new Event("resize")); })()`);
      await sleep(300);
    }
  };
  const tab = (shift = false) =>
    send("Input.dispatchKeyEvent", {
      type: "keyDown",
      key: "Tab",
      code: "Tab",
      windowsVirtualKeyCode: 9,
      modifiers: shift ? 8 : 0,
    }).then(() => send("Input.dispatchKeyEvent", { type: "keyUp", key: "Tab", code: "Tab", windowsVirtualKeyCode: 9 }));

  // Every scene, on each screen: nothing overflows (socle:REQ-AFF-007, socle:REQ-AFF-008), with a text enlarged
  // (socle:REQ-AFF-012) or spaced out (socle:REQ-ACC-013) too, no small target (socle:REQ-AFF-011), no long line
  // (socle:REQ-ACC-019)
  // French, and Polish, whose words are the longest
  for (const [name, width, height, css, lang] of screens.flatMap(([n, w, h, c]) =>
    ["fr", "pl"].map(l => [`${n}, ${l}`, w, h, c, l]),
  )) {
    await screen(width, height);
    // 0, the page before the story
    for (let scene = 0; scene <= scenes; scene++) {
      where = `${name}, scene ${scene}`;
      await open(scene ? `${lang}.html?scene=${scene}&level=school&voice=off` : `${lang}.html`, css);
      none("overflow", await evaluate(OVERFLOWS));
      if (!css) none("targets under 24 px", await evaluate(SMALL_TARGETS));
      if (!css) none("long lines", await evaluate(LONG_LINES));
    }
  }

  if (!answers) {
    page.kill();
    return failures;
  }

  // Turned, the screen shows the same content (socle:REQ-AFF-008)
  where = "phone turned";
  await screen(360, 740);
  await open("fr.html?scene=9&level=school&voice=off");
  const text = `${root}.innerText.match(/Scène \\d+ . \\d+/)?.[0]`.replaceAll("\\\\", "\\");
  const before = await evaluate(text);
  await screen(740, 360);
  await sleep(500);
  check("the scene stays", before && before === (await evaluate(text)), [before, await evaluate(text)]);

  // The colors of the visitor (socle:REQ-WAC-004)
  where = "colors forced";
  await screen(1366, 768);
  for (const scheme of ["dark", "light"]) {
    await media({ "forced-colors": "active", "prefers-color-scheme": scheme });
    await open("fr.html?scene=14&level=school&voice=off");
    none(
      `texts of the drawings out of the colors of the visitor, ${scheme}`,
      await evaluate(`(() => { ${VISIBLE}
        const probe = document.createElement("span"); document.body.append(probe);
        const system = c => { probe.style.setProperty("color", c); return getComputedStyle(probe).color; };
        const allowed = new Set(["CanvasText", "Canvas", "Highlight", "HighlightText", "GrayText", "LinkText", "ButtonBorder"].map(system));
        const found = [...${root}.querySelectorAll("svg text, svg line, svg polyline, svg path")].filter(visible)
          .map(e => [e, getComputedStyle(e)]).flatMap(([e, s]) => (e.tagName === "text" ? [s.fill] : [s.stroke, s.fill])
            .filter(c => c !== "none" && c !== "rgba(0, 0, 0, 0)" && !allowed.has(c)).map(c => e.tagName + " " + c));
        probe.remove(); return [...new Set(found)]; })()`),
    );
  }

  // Less motion (socle:REQ-ACC-018)
  where = "less motion";
  await media({ "prefers-reduced-motion": "reduce" });
  await open("fr.html?scene=1&level=school&voice=off");
  for (const scene of [2, 3]) {
    await evaluate(`document.querySelector('button[aria-label^="${scene + 1}. "]').click()`);
    await sleep(150);
    none(
      `something moves going to scene ${scene + 1}`,
      // A color or an opacity which changes moves nothing
      await evaluate(`document.getAnimations().filter(a => a.playState === "running" && a.effect.getComputedTiming().duration > 1 && !/color|opacity|stroke$|filter/.test(a.transitionProperty))
        .map(a => (a.transitionProperty || a.animationName || "animation") + " on " + (a.effect.target?.textContent || a.effect.target?.tagName).slice(0, 30))`),
    );
  }
  await media({});

  // Everything by the keyboard, nothing for the pointer only (socle:REQ-AFF-009, socle:REQ-AFF-010)
  where = "keyboard";
  await open("fr.html?scene=14&level=school&voice=off");
  // Paused: the draws stay where they are
  await evaluate(`[...document.querySelectorAll("button")].find(b => /Pause$/.test(b.textContent))?.click()`);
  await sleep(300);
  await evaluate("document.activeElement.blur(); window.scrollTo(0, 0)");
  const focused = `(() => { ${VISIBLE} const e = document.activeElement; if (!e || e === document.body) return null;
    const s = getComputedStyle(e), b = e.getBoundingClientRect();
    const at = document.elementFromPoint(Math.min(innerWidth - 1, Math.max(0, b.left + b.width / 2)), Math.min(innerHeight - 1, Math.max(0, b.top + b.height / 2)));
    return { name: told(e), type: e.type, value: e.getAttribute("aria-valuetext"), expanded: e.getAttribute("aria-expanded"),
      ring: s.outlineStyle !== "none" && parseFloat(s.outlineWidth) > 0,
      inPage: b.bottom > 0 && b.top < innerHeight,
      hidden: !!at && at !== e && !e.contains(at) && !at.contains(e) && !e.closest("label")?.contains(at),
      over: at && told(at) }; })()`;
  const stops = [];
  for (let i = 0; i < 120; i++) {
    await tab();
    await sleep(40);
    const now = await evaluate(focused);
    if (!now) break;
    stops.push(now);
  }
  check("the focus goes through the page", stops.length > 10 && stops.length < 120, stops.length);
  none(
    "focus without a ring",
    stops.filter(s => !s.ring).map(s => s.name),
  );
  none(
    "focus out of sight",
    stops.filter(s => !s.inPage || s.hidden).map(s => `${s.name} under ${s.over}`),
  );
  const interactive = await evaluate(
    `(() => { ${VISIBLE} return [...${root}.querySelectorAll("button, input, select")].filter(e => visible(e) && !e.disabled).map(told); })()`,
  );
  const reached = new Set(stops.map(s => s.name));
  none(
    "never reached",
    interactive.filter(name => !reached.has(name)),
  );

  const focusOn = async (what, expression) => {
    const ok = await evaluate(
      `(() => { const e = ${expression}; e?.focus(); return !!e && document.activeElement === e; })()`,
    );
    check(`${what} takes the focus`, ok);
  };
  await focusOn("the slider of the drawing", `document.querySelector('#sim-view-drawing input[type="range"]')`);
  const shown = (await evaluate(focused))?.value;
  await press("ArrowLeft", "ArrowLeft", 37);
  await sleep(150);
  const other = (await evaluate(focused))?.value;
  check("the arrows choose another draw", shown && other && shown !== other, [shown, other]);
  await focusOn("the first draw of the table", "document.querySelector('#sim-view-table tbody button')");
  await sleep(150);
  check("its details are told", (await evaluate(focused))?.expanded === "true");
  check(
    "in words",
    await evaluate(
      `[...document.querySelectorAll('#sim-view-table [role="status"]')].some(e => e.textContent.length > 10)`,
    ),
  );
  await press("Escape", "Escape", 27);
  await sleep(150);
  check("Escape sends them away", (await evaluate(focused))?.expanded === "false");
  const estimate = `document.querySelector('#sim-view-counter button[aria-expanded]')`;
  await focusOn("the estimate", estimate);
  await press("Enter", "Enter", 13, "\r");
  await sleep(150);
  check("Enter opens the formula", (await evaluate(focused))?.expanded === "true");
  await press("Escape", "Escape", 27);
  await sleep(150);
  check("Escape closes it", (await evaluate(focused))?.expanded === "false");
  page.kill();
  return failures;
}
