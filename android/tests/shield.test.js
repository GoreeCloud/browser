"use strict";
const test = require("node:test"), assert = require("node:assert"), fs = require("fs"), path = require("path"), { createHash } = require("crypto");
const inside = path.join(__dirname, "../app/src/main/assets/extensions/shield");
const { Lists } = require(path.join(inside, "lists.js")), { Shield, Links } = require(path.join(inside, "rules.js"));
const cases = require("./link_cases.json");
const sample = "# ads\n127.0.0.1 localhost\n0.0.0.0 only.ads.test\n*.wide.test\n||abp.test^\nplain.test # why\n@@||good.test^\n! note\n";
const made = text => Lists.pack(Lists.read(text).names);
const shield = (o = {}) => Object.assign(new Shield(), { on: true, lists: [made(sample)] }, o);
const ask = (s, url, page = "https://www.site.test/", more = {}) => s.verdict({ type: "script", method: "GET", url, documentUrl: page, ...more });

test("every usual kind of list is read, and each name reaches as far as its kind says", () => {
  const s = shield();
  assert.deepEqual(ask(s, "https://only.ads.test/a.js"), { stop: "only.ads.test" });
  assert.equal(ask(s, "https://x.only.ads.test/a.js"), null, "a hosts line names one address only");
  for (const h of ["wide.test", "a.b.wide.test", "abp.test", "x.abp.test", "plain.test"]) assert.deepEqual(ask(s, `https://${h}/`), { stop: h });
  for (const h of ["good.test", "notwide.test", "wide.test.example", "site.test", "localhost"]) assert.equal(ask(s, `https://${h}/`), null, h);
  assert.deepEqual(ask(s, "wss://abp.test/live"), { stop: "abp.test" }, "live connections count too");
});

test("someone's own choice is never blocked, and neither is a page's own address", () => {
  const s = shield();
  assert.equal(s.verdict({ type: "main_frame", method: "GET", url: "https://plain.test/" }), null);
  assert.equal(ask(s, "https://plain.test/a.js", "https://plain.test/"), null);
  assert.deepEqual(ask(s, "https://plain.test/a.js", "https://ad.frame/", { frameAncestors: [{ url: "https://ad.frame/" }, { url: "https://www.site.test/" }] }), { stop: "plain.test" });
});

test("a site can be left out, with everything inside it, and off means off", () => {
  const s = shield({ off: new Set(["site.test"]) });
  assert.equal(ask(s, "https://plain.test/a.js"), null);
  assert.equal(ask(s, "https://plain.test/a.js", "https://frame.test/", { frameAncestors: [{ url: "https://www.site.test/" }] }), null);
  assert.deepEqual(ask(s, "https://plain.test/a.js", "https://other.test/"), { stop: "plain.test" });
  assert.equal(ask(shield({ on: false }), "https://plain.test/a.js"), null);
});

test("a damaged or dishonest list is refused", () => {
  assert.equal(Lists.accept("", 10).problem, "empty");
  assert.equal(Lists.accept("<html><body>Please sign in</body></html>", 10).problem, "empty");
  assert.equal(Lists.accept(sample, 5000).problem, "too short");
  assert.equal(Lists.accept(sample + "<p>oops here\n".repeat(40), 0).problem, "unreadable");
  for (const line of ["*.org", "||github.com^", "0.0.0.0 www.startpage.com", "goreecloud.com"]) assert.equal(Lists.accept(sample + line, 0).problem, line === "*.org" ? undefined : "blocks too much", line);
  assert.equal(Lists.accept(sample, 6).count, 4);
});

test("links lose what follows people, and nothing else", () => {
  for (const [from, to] of cases.clean) assert.equal(Links.clean(from), to);
  for (const [from, to] of cases.direct) assert.equal(Links.direct(from), to);
  const s = shield({ clean: true, skip: true }), go = (url, method = "GET") => s.verdict({ type: "main_frame", method, url });
  assert.deepEqual(go("https://www.google.com/url?q=https%3A%2F%2Fa.example%2F%3Futm_source%3Dx%26id%3D3"), { to: "https://a.example/?id=3" });
  assert.equal(go("https://a.example/?id=3"), null, "a clean address is left alone, so nothing goes round in circles");
  assert.equal(go("https://a.example/?utm_source=x", "POST"), null);
});

test("shared parts come from the phone, and only at their exact address", () => {
  const all = JSON.parse(fs.readFileSync(path.join(inside, "parts/parts.json"))), parts = {};
  for (const p of all.parts) for (const a of p.at) { assert.ok(!parts[a], `${a} twice`); parts[a] = p.file; assert.ok(all.makers.includes(a.split("/")[0]), a); }
  const s = shield({ local: true, parts, makers: new Set(all.makers) }), jq = "https://code.jquery.com/jquery-3.7.1.min.js";
  assert.ok(ask(s, jq).part); assert.ok(ask(s, jq + "?v=2").part);
  assert.equal(ask(s, jq.replace("3.7.1", "3.7.9")), null);
  assert.equal(ask(s, jq, undefined, { method: "POST" }), null);
  assert.equal(ask(s, jq, "https://code.jquery.com/"), null);
  assert.equal(ask(s, "https://code.jquery.com.evil.test/jquery-3.7.1.min.js"), null);
  assert.deepEqual(ask(Object.assign(s, { strict: true }), jq.replace("3.7.1", "3.7.9")), { stop: "code.jquery.com" });
  s.off.add("site.test"); assert.equal(ask(s, jq), null);
});

test("every part inside is the one its maker published", () => {
  const dir = path.join(inside, "parts"), all = JSON.parse(fs.readFileSync(path.join(dir, "parts.json"))).parts;
  for (const p of all) { const b = fs.readFileSync(path.join(dir, p.file)); assert.equal(createHash("sha256").update(b).digest("hex"), p.sha256, p.name); assert.equal(b.length, p.size); assert.ok(p.license); }
  assert.deepEqual(fs.readdirSync(dir).sort(), [...all.map(p => p.file), "parts.json"].sort());
});

test("the lists inside are whole, in order, and stop the best known names", () => {
  const lists = ["stevenblack", "oisd"].map(id => { const b = fs.readFileSync(path.join(inside, "lists", id + ".bin")); return new Float64Array(b.buffer.slice(b.byteOffset, b.byteOffset + b.length)); });
  assert.ok(lists[0].length > 50000 && lists[1].length > 100000);
  for (const l of lists) for (let i = 1; i < l.length; i++) assert.ok(l[i - 1] < l[i]);
  for (const h of ["ad.doubleclick.net", "www.google-analytics.com", "pagead2.googlesyndication.com"]) assert.ok(Lists.names(lists, h), h);
  for (const h of [...Lists.keep, "code.jquery.com", "cdnjs.cloudflare.com", "fonts.googleapis.com", "www.paypal.com"]) assert.ok(!Lists.names(lists, h), h);
});

test("engine requests require startup rules and a live native connection", async () => {
  const vm = require("node:vm"), messages = [];
  let request, receive, finish, fail, disconnect, asked, sent = [];
  const app = { postMessage: m => messages.push(m), onMessage: { addListener: fn => { receive = fn; } }, onDisconnect: { addListener: fn => { disconnect = fn; } } };
  const mine = "moz-extension://fixture/";
  vm.runInNewContext(fs.readFileSync(path.join(inside, "background.js"), "utf8"), {
    Shield, Lists, Float64Array, Set, Map, Promise, URL,
    browser: {
      runtime: { id: "shield", getURL: () => mine, connectNative: () => app, onMessage: { addListener: fn => { asked = fn; } } },
      tabs: { sendMessage: async (...m) => { sent.push(m); }, onRemoved: { addListener: () => {} } },
      webRequest: { onBeforeRequest: { addListener: fn => { request = fn; } } },
      storage: { local: { get: async () => ({}), remove: async () => {} } }
    },
    fetch: () => new Promise((resolve, reject) => { finish = resolve; fail = reject; }),
    setTimeout: () => 1
  });
  const page = { type: "main_frame", method: "GET", url: "https://site.test/" };
  const ad = { type: "script", method: "GET", url: "https://plain.test/a.js", documentUrl: page.url };
  const rules = { type: "rules", generation: 1, on: true, off: [], lists: [{ id: "fixture", on: true, inside: true }] };
  const flush = () => new Promise(resolve => setImmediate(resolve));
  assert.equal(request(page).cancel, true, "no first-page request before rules");
  assert.equal(request(ad).cancel, true, "no subresource before rules");
  assert.equal(request({ ...ad, originUrl: mine }).cancel, undefined, "engine-owned list fetch remains possible");
  receive(rules); await flush();
  assert.equal(request(page).cancel, true, "pending list load");
  fail(new Error("fixture failure")); await flush();
  assert.equal(request(page).cancel, true, "failed list load never opens the gate");
  assert.ok(!messages.some(m => m.type === "ready"));
  receive({ ...rules, generation: 2 }); await flush();
  finish({ arrayBuffer: async () => made(sample).buffer }); await flush();
  assert.ok(messages.some(m => m.type === "ready" && m.generation === 2));
  assert.equal(request(page).cancel, undefined, "control page opens after acknowledgement");
  assert.equal(request(ad).cancel, true, "blocked address stays blocked");
  assert.equal(request({ ...ad, url: "https://assets.test/control.js" }).cancel, undefined, "control asset is allowed before disconnect");
  assert.equal(request({ ...page, incognito: true }).cancel, undefined, "private control page is allowed before disconnect");
  const top = { id: "shield", tab: { id: 7 }, frameId: 0, url: page.url }, frame = { ...top, frameId: 3, url: "https://notice.test/" };
  receive({ ...rules, generation: 2, notices: { hide: true, refuse: true, others: true, off: ["shown.test"] } }); await flush(); finish({ arrayBuffer: async () => made(sample).buffer }); await flush();
  assert.equal((await asked({ type: "notices" }, top)).refuse, true, "a page hears what it may take away");
  assert.equal((await asked({ type: "notices" }, frame)).hide, true, "and so does a frame inside it");
  assert.equal(await asked({ type: "notices" }, { ...top, url: "https://www.shown.test/" }), null, "a site that shows its notices");
  assert.equal(await asked({ type: "notices" }, frame), null, "a frame follows the page around it");
  assert.equal(asked({ type: "notices" }, { ...top, id: "someone else" }), undefined, "strangers hear nothing");
  asked({ type: "framed" }, frame); assert.deepEqual(JSON.parse(JSON.stringify(sent)), [[7, { type: "hideFramed" }, { frameId: 0 }]]);
  assert.equal(typeof disconnect, "function", "native port lifetime is observed");
  receive({ ...rules, generation: 3, lists: [{ id: "pending", on: true, inside: true }] }); await flush();
  disconnect();
  assert.equal(await asked({ type: "notices" }, top), null, "nothing is taken away while protection is gone");
  assert.equal(request(page).cancel, true, "formerly allowed main page denied after disconnect");
  assert.equal(request({ ...ad, url: "https://assets.test/control.js" }).cancel, true, "formerly allowed asset denied after disconnect");
  assert.equal(request({ ...page, incognito: true }).cancel, true, "private page denied after disconnect");
  finish({ arrayBuffer: async () => made(sample).buffer }); await flush();
  assert.equal(request(page).cancel, true, "late rules completion cannot reopen a disconnected component");
  receive({ ...rules, generation: 4 }); await flush();
  assert.equal(request(page).cancel, true, "queued rules cannot revive a disconnected component");
  assert.ok(!messages.some(m => m.type === "ready" && m.generation >= 3));
});

test("everything carried inside has its maker's notice", () => {
  const notices = fs.readFileSync(path.join(inside, "NOTICES.txt"), "utf8");
  const { parts } = JSON.parse(fs.readFileSync(path.join(inside, "parts/parts.json"), "utf8"));
  const blocks = new Map(notices.split(/^={72}\n(?=[^\n]+\nLicense: )/m).slice(1).map(b => [b.split("\n")[0], b]));
  for (const id of ["Steven Black's hosts", "OISD"]) assert.ok(blocks.has(id), id);
  for (const p of parts) {
    const [, lib, version] = p.name.match(/^(.+?) (\d[\w.-]*)/), block = blocks.get(lib);
    assert.ok(block, `${lib} has a notice`);
    assert.ok(block.includes(`License: ${p.license}\n`), `${lib} names its license`);
    assert.ok(block.match(/^Versions: (.*)$/m)[1].split(", ").includes(version), `${lib} ${version} is listed`);
    assert.match(block, p.license === "Apache-2.0" ? /Apache License/ : /copyright/i);
  }
});
