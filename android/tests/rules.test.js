"use strict";
const test = require("node:test");
const assert = require("node:assert");
const { SpaceRules } = require("../app/src/main/assets/extensions/spaces/rules.js");

// Not a real sign-in. The accent checks that the header is encoded correctly.
const word = "é".repeat(3);
const spaces = {
  personal: null,
  work: { type: "http", host: "proxy.test", port: 8101, username: "me", password: word },
  travel: { type: "socks", host: "proxy.test", port: 8102, username: "me", password: word },
};
const ready = () => { const r = new SpaceRules(); r.setSpaces(spaces); r.bind(1, "personal"); r.bind(2, "work"); r.bind(3, "travel"); return r; };
const blocked = { blocked: true };

test("each Space uses its own connection", () => {
  const r = ready();
  assert.deepEqual(r.connection({ tabId: 1, url: "https://a.test/" }), { space: "personal", type: "direct" });
  const work = r.connection({ tabId: 2, url: "https://a.test/" });
  assert.equal(work.port, 8101);
  assert.equal(work.proxyAuthorizationHeader, "Basic " + Buffer.from("me:" + word).toString("base64"));
  const travel = r.connection({ tabId: 3, url: "wss://a.test/" });
  assert.deepEqual([travel.port, travel.proxyDNS, travel.username], [8102, true, "me"]);
});

test("nothing leaves before the Spaces are known", () => {
  assert.deepEqual(new SpaceRules().connection({ tabId: 1, url: "https://a.test/" }), blocked);
});

test("an unknown tab is blocked", () => {
  assert.deepEqual(ready().connection({ tabId: 9, url: "https://a.test/" }), blocked);
});

test("a tab cannot change its Space, and an unknown Space is refused", () => {
  const r = ready();
  assert.equal(r.bind(2, "personal"), false);
  assert.equal(r.bind(2, "work"), true);
  assert.equal(r.bind(8, "nope"), false);
  assert.equal(r.bind(8, "constructor"), false);
  assert.equal(r.connection({ tabId: 2, url: "https://a.test/" }).space, "work");
});

test("a background worker follows the only Space that opened its site", () => {
  const r = ready();
  r.connection({ tabId: 2, url: "https://mail.test/" });
  const worker = { tabId: -1, url: "https://api.test/", originUrl: "https://mail.test/sw.js" };
  assert.equal(r.connection(worker).space, "work");
});

test("a background worker is blocked when two Spaces opened its site, or none did", () => {
  const r = ready();
  const worker = { tabId: -1, url: "https://api.test/", originUrl: "https://mail.test/sw.js" };
  assert.deepEqual(r.connection(worker), blocked);
  r.connection({ tabId: 2, url: "https://mail.test/" });
  r.connection({ tabId: 1, url: "https://mail.test/" });
  assert.deepEqual(r.connection(worker), blocked);
  assert.deepEqual(r.connection({ tabId: -1, url: "https://api.test/" }), blocked);
});

test("a proxy sign-in goes only to the Space's own proxy, and only once", () => {
  const r = ready();
  const ask = { isProxy: true, requestId: "7", tabId: 2, url: "http://a.test/", challenger: { host: "proxy.test", port: 8101 } };
  assert.equal(r.signIn({ ...ask, isProxy: false }), null);
  assert.equal(r.signIn({ ...ask, challenger: { host: "evil.test", port: 8101 } }), null);
  assert.equal(r.signIn({ ...ask, tabId: 1 }), null);
  assert.equal(r.signIn({ ...ask, tabId: 9 }), null);
  assert.deepEqual(r.signIn(ask), { username: "me", password: word });
  assert.equal(r.signIn(ask), null);
  r.finished(ask);
  assert.deepEqual(r.signIn(ask), { username: "me", password: word });
});
