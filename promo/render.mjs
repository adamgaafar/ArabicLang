// يحوّل ad.html إلى إطارات PNG عبر Chrome بلا واجهة، ثم ffmpeg يصنع الفيديو
// node render.mjs <chrome.exe> <outDir> [fps] [t1,t2,... للمعاينة فقط]
// يكتب أيضاً events.json (توقيت المؤثرات الصوتية) لأداة sound.py
import { spawn } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import { pathToFileURL } from "node:url";
import path from "node:path";

const [chrome, outDir, fpsArg, previewArg] = process.argv.slice(2);
const fps = Number(fpsArg || 30);
mkdirSync(outDir, { recursive: true });
const port = 9333;
const proc = spawn(chrome, ["--headless=new", `--remote-debugging-port=${port}`, "--window-size=1080,1080",
  "--force-device-scale-factor=1", "--hide-scrollbars", "--disable-gpu", "--font-render-hinting=none",
  `--user-data-dir=${path.join(outDir, "_profile")}`, "about:blank"], { stdio: "ignore" });

const sleep = ms => new Promise(r => setTimeout(r, ms));
let target;
for (let i = 0; i < 50 && !target; i++) {
  try { target = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(t => t.type === "page"); }
  catch { await sleep(200); }
}
const ws = new WebSocket(target.webSocketDebuggerUrl);
await new Promise(r => ws.addEventListener("open", r, { once: true }));
let id = 0; const pending = new Map();
ws.addEventListener("message", e => { const m = JSON.parse(e.data); if (m.id && pending.has(m.id)) { pending.get(m.id)(m); pending.delete(m.id); } });
const send = (method, params = {}) => new Promise(r => { const i = ++id; pending.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });

await send("Emulation.setDeviceMetricsOverride", { width: 1080, height: 1080, deviceScaleFactor: 1, mobile: false });
await send("Page.enable");
const url = pathToFileURL(path.resolve("ad.html")).href + "?frames";
await send("Page.navigate", { url });
await sleep(2500);
const dur = (await send("Runtime.evaluate", { expression: "DURATION", returnByValue: true })).result.result.value;
const evs = (await send("Runtime.evaluate", { expression: "JSON.stringify(events())", returnByValue: true })).result.result.value;
writeFileSync(path.join(outDir, "events.json"), evs);
if (previewArg) {
  for (const t of previewArg.split(",").map(Number)) {
    await send("Runtime.evaluate", { expression: `render(${t})` });
    const shot = await send("Page.captureScreenshot", { format: "png" });
    writeFileSync(path.join(outDir, `p_${t}.png`), Buffer.from(shot.result.data, "base64"));
  }
  ws.close(); proc.kill(); console.log("preview done"); process.exit(0);
}
const n = Math.round(dur * fps);
for (let f = 0; f < n; f++) {
  await send("Runtime.evaluate", { expression: `render(${f / fps})` });
  const shot = await send("Page.captureScreenshot", { format: "png" });
  writeFileSync(path.join(outDir, `f${String(f).padStart(4, "0")}.png`), Buffer.from(shot.result.data, "base64"));
  if (f % 60 === 0) console.log(`frame ${f}/${n}`);
}
ws.close(); proc.kill();
console.log("done", n);
