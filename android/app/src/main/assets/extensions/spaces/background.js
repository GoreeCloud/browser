"use strict";
const rules = new SpaceRules();
const everything = { urls: ["<all_urls>"] };
const app = browser.runtime.connectNative("browser");

app.onMessage.addListener(message => {
  if (message.type === "spaces") {
    rules.setSpaces(message.spaces);
    app.postMessage({ type: "ready" });
  }
});

browser.runtime.onMessage.addListener((message, sender) => {
  // Only this extension's own page can say which Space a tab belongs to.
  if (!sender.url || !sender.url.startsWith(browser.runtime.getURL("bind.html"))) return;
  const [space, key] = message.bind.split("/");
  app.postMessage({ type: "bound", key, ok: rules.bind(sender.tab.id, space) });
});

browser.webRequest.onBeforeRequest.addListener(
  details => (rules.spaceFor(details) === null ? { cancel: true } : {}), everything, ["blocking"]);

browser.proxy.onRequest.addListener(details => {
  const c = rules.connection(details);
  if (c.blocked) return { type: "socks", host: "127.0.0.1", port: 1, proxyDNS: true };
  delete c.space;
  return c;
}, everything);
