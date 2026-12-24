"use strict";
// Decides where a request goes. No engine calls here, so it can be tested alone.
// The safe answer is always "blocked": the engine sends a request directly when a proxy rule fails.
class SpaceRules {
  constructor() {
    this.spaces = null; // name -> proxy settings, or null for a direct connection
    this.tabs = new Map(); // engine tab number -> Space
    this.sites = new Map(); // site -> the Spaces that have opened it
    this.asked = new Set(); // requests that have already been given a sign-in
  }
  setSpaces(spaces) { this.spaces = spaces; }
  bind(tab, space) {
    // A tab belongs to one Space for life. A second claim is refused.
    if (!this.spaces || !Object.hasOwn(this.spaces, space)) return false;
    if (this.tabs.has(tab)) return this.tabs.get(tab) === space;
    this.tabs.set(tab, space);
    return true;
  }
  spaceFor(details) {
    if (!this.spaces) return null;
    const bound = this.tabs.get(details.tabId);
    const site = SpaceRules.site(details.documentUrl || details.originUrl || details.url);
    if (bound !== undefined) {
      for (const s of [site, SpaceRules.site(details.url)]) {
        if (!s) continue;
        if (!this.sites.has(s)) this.sites.set(s, new Set());
        this.sites.get(s).add(bound);
      }
      return bound;
    }
    if (details.tabId !== -1) return null;
    // Background workers have no tab. Place them only when one Space alone has opened the site.
    const seen = this.sites.get(SpaceRules.site(details.originUrl || details.documentUrl));
    return seen && seen.size === 1 ? [...seen][0] : null;
  }
  connection(details) {
    const space = this.spaceFor(details);
    if (space === null) return { blocked: true };
    const proxy = this.spaces[space];
    if (!proxy) return { space, type: "direct" };
    const out = { space, type: proxy.type, host: proxy.host, port: proxy.port };
    if (proxy.type === "socks") {
      out.proxyDNS = true;
      if (proxy.username) { out.username = proxy.username; out.password = proxy.password; }
    } else if (proxy.username) {
      const bytes = new TextEncoder().encode(`${proxy.username}:${proxy.password}`);
      out.proxyAuthorizationHeader = "Basic " + btoa(String.fromCharCode(...bytes));
    }
    return out;
  }
  signIn(details) {
    // A sign-in goes only to the Space's own proxy, and once per request: a second question means it was wrong.
    const space = this.spaceFor(details);
    const proxy = space === null ? null : this.spaces[space];
    if (!details.isProxy || !proxy || !proxy.username || this.asked.has(details.requestId)) return null;
    if (details.challenger.host !== proxy.host || details.challenger.port !== proxy.port) return null;
    this.asked.add(details.requestId);
    return { username: proxy.username, password: proxy.password };
  }
  finished(details) { this.asked.delete(details.requestId); }
  static site(url) {
    try { const u = new URL(url); return /^(https?|wss?):$/.test(u.protocol) ? u.host : null; } catch { return null; }
  }
}
if (typeof module !== "undefined") module.exports = { SpaceRules };
