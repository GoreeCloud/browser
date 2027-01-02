"use strict";
// Decides what happens to one request. No engine calls here, so it can be tested alone.
if (typeof module !== "undefined") globalThis.Lists = require("./lists.js").Lists;

const Links = {
  exact: new Set(["fbclid", "gclid", "gclsrc", "dclid", "gbraid", "wbraid", "msclkid", "twclid", "ttclid", "yclid", "igshid", "igsh",
    "mc_cid", "mc_eid", "mkt_tok", "_hsenc", "_hsmi", "vero_id", "oly_anon_id", "oly_enc_id", "rb_clickid", "s_cid", "wickedid"]),
  /** Addresses that only pass people on, and where they hide the real one. The same list is in core/CleanLinks.kt. */
  between: [
    ["www.google.com", "/url", ["q", "url"]], ["l.facebook.com", "/l.php", ["u"]], ["lm.facebook.com", "/l.php", ["u"]],
    ["l.instagram.com", "/", ["u"]], ["www.youtube.com", "/redirect", ["q"]], ["out.reddit.com", "", ["url"]],
    ["duckduckgo.com", "/l/", ["uddg"]], ["t.umblr.com", "/redirect", ["z"]], ["steamcommunity.com", "/linkfilter/", ["u", "url"]],
    ["slack-redir.net", "/link", ["url"]], ["vk.com", "/away.php", ["to"]], ["www.linkedin.com", "/redir/redirect", ["url"]],
  ],
  /** Removes known tracking parts and leaves every other byte of the address alone. */
  clean(url) {
    let hash = url.indexOf("#"); if (hash < 0) hash = url.length;
    const q = url.indexOf("?");
    if (q < 0 || q > hash) return url;
    const parts = url.slice(q + 1, hash).split("&");
    const kept = parts.filter(p => { const k = p.split("=")[0].toLowerCase(); return !Links.exact.has(k) && !k.startsWith("utm_"); });
    if (kept.length === parts.length) return url;
    return url.slice(0, q) + (kept.length ? "?" + kept.join("&") : "") + url.slice(hash);
  },
  /** The real address behind one that only passes people on. The same address when there is none. */
  direct(url) {
    let u; try { u = new URL(url); } catch { return url; }
    if (!/^https?:$/.test(u.protocol)) return url;
    for (const [host, path, names] of Links.between) {
      if (u.hostname !== host || (path && u.pathname !== path)) continue;
      for (const n of names) {
        const to = u.searchParams.get(n);
        if (to && /^https?:\/\/[^/]/i.test(to)) { try { return new URL(to).hostname === u.hostname ? url : to; } catch { return url; } }
      }
    }
    return url;
  },
};

class Shield {
  constructor() {
    this.on = false; this.lists = []; this.off = new Set();
    this.clean = false; this.skip = false;
    this.notices = null;
    this.local = false; this.strict = false; this.parts = {}; this.makers = new Set();
  }
  static host(url) {
    try { const u = new URL(url); return /^(https?|wss?):$/.test(u.protocol) ? u.hostname.replace(/\.$/, "") : ""; } catch { return ""; }
  }
  static site(host) { return host.replace(/^www\./, ""); }
  /** The page someone sees, also for a request from a frame inside it. */
  static page(d) { return Shield.host(d.frameAncestors?.length ? d.frameAncestors.at(-1).url : d.documentUrl || d.originUrl || ""); }

  /** What the part inside a page may take away there, or null for nothing. [host] is the page someone sees. */
  quiet(host) {
    const n = this.notices, site = Shield.site(host || "");
    if (!n || !site || !(n.hide || n.others) || n.off.includes(site) || this.off.has(site)) return null;
    return { hide: !!n.hide, refuse: !!n.refuse, others: !!n.others };
  }

  /** null lets it pass. Otherwise { stop: host }, { to: address } or { part: name }. */
  verdict(d) {
    if (d.type === "main_frame") {
      // Someone chose to go here, so it is never blocked. The address may still lose what follows them.
      if (d.method && d.method !== "GET") return null;
      let to = d.url;
      if (this.skip) to = Links.direct(to);
      if (this.clean) to = Links.clean(to);
      return to === d.url ? null : { to };
    }
    const host = Shield.host(d.url);
    if (!host) return null;
    const page = Shield.page(d);
    if (host === page) return null;
    const free = this.off.has(Shield.site(page));
    if (this.local && !free && this.makers.has(host)) {
      const u = new URL(d.url), part = !d.method || d.method === "GET" ? this.parts[u.hostname + u.pathname] : undefined;
      if (part) return { part };
      if (this.strict) return { stop: host };
    }
    if (!this.on || free) return null;
    return Lists.names(this.lists, host) ? { stop: host } : null;
  }
}
if (typeof module !== "undefined") module.exports = { Shield, Links };
