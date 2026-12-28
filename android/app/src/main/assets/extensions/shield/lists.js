"use strict";
// Lists of addresses that only serve ads or follow people. No engine calls here, so it can be tested alone.
// A list is kept as sorted 53-bit fingerprints of its names: small, and quick to search. The chance that a name
// nobody listed shares a fingerprint with one of 300,000 names is about one in thirty billion.
const Lists = {
  /** Names that must never end up blocked. A list that holds one of them is damaged or has been tampered with. */
  keep: ["www.wikipedia.org", "en.wikipedia.org", "github.com", "www.youtube.com", "www.startpage.com", "search.brave.com", "duckduckgo.com", "www.mozilla.org", "goreecloud.com"],

  print(text) {
    let a = 0xdeadbeef, b = 0x41c6ce57;
    for (let i = 0; i < text.length; i++) {
      const c = text.charCodeAt(i);
      a = Math.imul(a ^ c, 2654435761); b = Math.imul(b ^ c, 1597334677);
    }
    a = Math.imul(a ^ (a >>> 16), 2246822507) ^ Math.imul(b ^ (b >>> 13), 3266489909);
    b = Math.imul(b ^ (b >>> 16), 2246822507) ^ Math.imul(a ^ (a >>> 13), 3266489909);
    return 4294967296 * (2097151 & b) + (a >>> 0);
  },

  /**
   * Reads the usual kinds of list: "0.0.0.0 name" (that name only), and "*.name", "||name^" or a bare "name"
   * (the name and everything under it). Rules that a browser would need more for are skipped, not guessed at.
   */
  read(text) {
    const names = new Set(); let lines = 0, odd = 0;
    const good = n => n.length <= 253 && /^(?:[a-z0-9_](?:[a-z0-9_-]{0,61}[a-z0-9_])?\.)+[a-z][a-z0-9-]*[a-z0-9]$/.test(n);
    for (const raw of text.split("\n")) {
      let line = raw.trim().toLowerCase();
      if (!line || /^[!#[]/.test(line) || line.startsWith("@@")) continue;
      line = line.split(" #")[0].trim(); lines++;
      const hosts = line.match(/^(?:0\.0\.0\.0|127\.0\.0\.1|::1?|0)\s+(.+)$/);
      if (hosts) {
        for (const n of hosts[1].split(/\s+/)) {
          if (good(n) && !n.endsWith(".localdomain")) names.add("=" + n);
          else if (!/^(localhost.*|local|broadcasthost|ip6-.*|0\.0\.0\.0|.*\.localdomain)$/.test(n)) odd++;
        }
        continue;
      }
      const wide = line.match(/^\|\|([^^/$*]+)\^$/)?.[1] ?? (line.startsWith("*.") ? line.slice(2) : line);
      if (good(wide)) names.add(wide); else odd++;
    }
    return { names, lines, odd };
  },

  pack(names) {
    const out = new Float64Array(names.size); let i = 0;
    for (const n of names) out[i++] = Lists.print(n);
    return out.sort();
  },

  has(list, print) {
    let low = 0, high = list.length - 1;
    while (low <= high) {
      const mid = (low + high) >>> 1, now = list[mid];
      if (now === print) return true;
      if (now < print) low = mid + 1; else high = mid - 1;
    }
    return false;
  },

  /** Whether one of the lists names this host, or something above it. */
  names(lists, host) {
    if (!lists.length || !host.includes(".")) return false;
    const only = Lists.print("=" + host);
    if (lists.some(l => Lists.has(l, only))) return true;
    for (let part = host; part.includes("."); part = part.slice(part.indexOf(".") + 1)) {
      const wide = Lists.print(part);
      if (lists.some(l => Lists.has(l, wide))) return true;
    }
    return false;
  },

  /** Turns a downloaded text into a list, or says why it can't be trusted. [before] is how many names it had. */
  accept(text, before, own = false) {
    const { names, lines, odd } = Lists.read(text);
    if (!names.size) return { problem: "empty" };
    if (odd > Math.max(20, lines * (own ? .5 : .02))) return { problem: "unreadable" };
    if (names.size > 1500000) return { problem: "too long" };
    if (!own && names.size < before / 2) return { problem: "too short" };
    const list = Lists.pack(names);
    if (Lists.keep.some(n => Lists.names([list], n))) return { problem: "blocks too much" };
    return { list, count: names.size };
  },
};
if (typeof module !== "undefined") module.exports = { Lists };
