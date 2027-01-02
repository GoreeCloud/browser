"use strict";
const DAY = 24 * 60 * 60 * 1000, MOST = 24 * 1024 * 1024;
const everything = { urls: ["<all_urls>"] }, mine = browser.runtime.getURL("");
const shield = new Shield();
const shelf = new Map(); // list id -> { list, count, tag, checked, changed, problem, tried }
let wanted = [], ready = false, connected = true;
const app = browser.runtime.connectNative("shield");
// This connection owns readiness. A disconnected instance stays closed until replaced.
app.onDisconnect.addListener(() => { connected = false; ready = false; });
const tell = message => { try { app.postMessage(message); } catch { /* Browser is leaving */ } };

// ---- What was stopped, sent on in small bundles

let stopped = new Map(), counts = { clean: 0, kept: 0 }, soon = 0;
function later() {
  soon ||= setTimeout(() => {
    soon = 0;
    for (const [key, hosts] of stopped) { const [page, hidden] = key.split(" "); tell({ type: "stopped", page, private: hidden === "1", hosts: Object.fromEntries(hosts) }); }
    if (counts.clean || counts.kept) tell({ type: "counted", ...counts });
    stopped = new Map(); counts = { clean: 0, kept: 0 };
  }, 300);
}

browser.webRequest.onBeforeRequest.addListener(d => {
  // Browser's own requests, such as fetching a list, belong to no page.
  if ((d.originUrl || "").startsWith(mine)) return {};
  // Do not let a website run ahead of the first acknowledged rules, including after an engine process restart.
  if (!ready && Shield.host(d.url)) return { cancel: true };
  const v = shield.verdict(d);
  if (!v) return {};
  if (v.stop) {
    const key = `${Shield.page(d)} ${d.incognito ? 1 : 0}`;
    if (!stopped.has(key)) stopped.set(key, new Map());
    const hosts = stopped.get(key); hosts.set(v.stop, (hosts.get(v.stop) || 0) + 1);
    later();
    return { cancel: true };
  }
  // Private tabs leave no trace, not even in a number.
  if (!d.incognito) { counts[v.part ? "kept" : "clean"]++; later(); }
  return { redirectUrl: v.part ? mine + "parts/" + v.part : v.to };
}, everything, ["blocking"]);

// ---- Cookie notices: each page asks what it may take away, and a frame asks for the page around it

const tops = new Map(); // tab -> the page someone sees there
browser.runtime.onMessage.addListener((m, who) => {
  const tab = who.tab?.id;
  if (who.id !== browser.runtime.id || tab === undefined) return undefined;
  if (who.frameId === 0) tops.set(tab, Shield.host(who.url || ""));
  if (m?.type === "notices") return Promise.resolve(connected ? shield.quiet(tops.get(tab)) : null);
  // Only a frame that found a notice says this. The page around it then hides the box it came in.
  if (m?.type === "framed") browser.tabs.sendMessage(tab, { type: "hideFramed" }, { frameId: 0 }).catch(() => {});
  return undefined;
});
browser.tabs.onRemoved.addListener(tab => tops.delete(tab));

// ---- Lists

function use() {
  shield.lists = wanted.filter(w => w.on && shelf.get(w.id)?.list).map(w => shelf.get(w.id).list);
  tell({ type: "lists", lists: wanted.map(w => { const s = shelf.get(w.id) || {}; return { id: w.id, count: s.count || 0, checked: s.checked || 0, changed: s.changed || 0, problem: s.problem || "" }; }) });
}
async function load(w) {
  if (shelf.has(w.id)) return;
  const saved = (await browser.storage.local.get("list:" + w.id).catch(() => ({})))["list:" + w.id];
  if (saved?.data) { shelf.set(w.id, { ...saved, data: undefined, list: new Float64Array(saved.data) }); return; }
  if (!w.inside) { shelf.set(w.id, { count: 0, checked: 0, changed: 0 }); return; }
  // The copy that came with Browser, so a new phone is protected before its first download.
  const list = new Float64Array(await (await fetch(`${mine}lists/${w.id}.bin`)).arrayBuffer());
  shelf.set(w.id, { list, count: list.length, checked: 0, changed: 0 });
}
async function text(answer) {
  const reader = answer.body.getReader(), words = new TextDecoder(); let out = "", size = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) return out + words.decode();
    if ((size += value.length) > MOST) { reader.cancel(); throw new Error("too long"); }
    out += words.decode(value, { stream: true });
  }
}
async function refresh(w) {
  const now = shelf.get(w.id) || { count: 0 };
  try {
    const answer = await fetch(w.url, { credentials: "omit", referrerPolicy: "no-referrer", cache: "no-store", signal: AbortSignal.timeout(90000), headers: now.tag && now.list ? { "If-None-Match": now.tag } : {} });
    if (answer.status === 304) { now.checked = Date.now(); now.problem = ""; }
    // An own list may live on the home network. The built-in ones only ever come over a secure connection.
    else if (!answer.ok || (w.inside && !answer.url.startsWith("https://"))) throw new Error("no answer");
    else {
      const got = Lists.accept(await text(answer), w.inside ? now.count : 0, !w.inside);
      if (got.problem) throw new Error(got.problem);
      Object.assign(now, { list: got.list, count: got.count, tag: answer.headers.get("etag") || "", checked: Date.now(), changed: Date.now(), problem: "" });
    }
    shelf.set(w.id, now);
    await browser.storage.local.set({ ["list:" + w.id]: { data: now.list.buffer, count: now.count, tag: now.tag || "", checked: now.checked, changed: now.changed } });
  } catch (e) {
    // The old copy stays in use. A damaged or missing answer never opens the gate.
    now.problem = /^(empty|unreadable|too long|too short|blocks too much)$/.test(e.message) ? e.message : "no answer";
    now.tried = Date.now(); shelf.set(w.id, now);
  }
}
/** Once a day. After a failure it waits two hours. */
const due = w => { const s = shelf.get(w.id) || {}; return Date.now() - (s.checked || 0) > DAY && Date.now() - (s.tried || 0) > DAY / 12; };

let line = Promise.resolve();
const queue = job => { line = line.then(job).catch(e => tell({ type: "trouble", words: String(e) })); };

app.onMessage.addListener(m => {
  if (m.type === "rules") queue(async () => {
    if (!connected) return;
    wanted = m.lists; shield.on = m.on; shield.off = new Set(m.off); shield.clean = m.clean; shield.skip = m.skip;
    shield.local = m.local; shield.strict = m.strict; shield.notices = m.notices || null;
    if (m.local && !shield.makers.size) {
      const all = await (await fetch(mine + "parts/parts.json")).json();
      const parts = {}; for (const p of all.parts) for (const a of p.at) parts[a] = p.file;
      shield.parts = parts; shield.makers = new Set(all.makers);
    }
    // A list that is off takes no memory. It is read again when it is needed.
    for (const w of wanted) if (!w.on || !m.on) shelf.delete(w.id);
    await Promise.all(wanted.filter(w => w.on && m.on).map(load));
    if (!connected) return;
    use(); ready = true; tell({ type: "ready", generation: m.generation });
    // A list that someone removed leaves nothing behind.
    for (const id of [...shelf.keys()]) if (!wanted.some(w => w.id === id)) { shelf.delete(id); await browser.storage.local.remove("list:" + id); }
  });
  if (m.type === "refresh") queue(async () => {
    if (!connected) return;
    for (const w of wanted) if (w.on && shield.on && (m.now === true || m.now === w.id || due(w))) await refresh(w);
    use();
  });
});
