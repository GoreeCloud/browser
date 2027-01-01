// Builds what Browser carries inside for its protection. Run it by hand, look at the result, then commit it:
//   node android/tools/inside.mjs lists     the first copy of both ad lists
//   node android/tools/inside.mjs parts     the shared website parts for Local copies
// After either one, bring shield/NOTICES.txt up to date with the makers' own license texts. A test compares it with parts.json.
// Every part is checked against the fingerprint that cdnjs publishes. An address is added only when it serves the very same bytes.
import fs from "node:fs"; import path from "node:path"; import { createHash } from "node:crypto"; import { createRequire } from "node:module"; import net from "node:net";
net.setDefaultAutoSelectFamilyAttemptTimeout(5000);
const here = path.dirname(new URL(import.meta.url).pathname), out = path.join(here, "../app/src/main/assets/extensions/shield");
const { Lists } = createRequire(import.meta.url)(path.join(out, "lists.js"));
const get = async (url, more = 3) => {
  let r;
  try { r = await fetch(url, { signal: AbortSignal.timeout(60000) }); if (r.ok) return Buffer.from(await r.arrayBuffer()); } catch (e) { if (more > 1) return get(url, more - 1); throw e; }
  throw new Error(`${r.status} ${url}`);
};

if (process.argv[2] === "lists") {
  fs.mkdirSync(path.join(out, "lists"), { recursive: true });
  for (const [id, url, least] of [["stevenblack", "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts", 100000], ["oisd", "https://big.oisd.nl/domainswild2", 200000]]) {
    const got = Lists.accept((await get(url)).toString("utf8"), least);
    if (got.problem) throw new Error(`${id}: ${got.problem}`);
    fs.writeFileSync(path.join(out, "lists", id + ".bin"), Buffer.from(got.list.buffer));
    console.log(id, got.count, "names,", got.list.byteLength, "bytes");
  }
}

// cdnjs name, npm name, license, file on cdnjs, file on npm, versions
const wanted = [
  ["jquery", "jquery", "MIT", "jquery.min.js", "dist/jquery.min.js", "1.8.3 1.9.1 1.10.2 1.11.1 1.11.3 1.12.4 2.1.1 2.1.4 2.2.4 3.1.1 3.2.1 3.3.1 3.4.1 3.5.0 3.5.1 3.6.0 3.6.1 3.6.3 3.6.4 3.7.0 3.7.1"],
  ["jquery", "jquery", "MIT", "jquery.slim.min.js", "dist/jquery.slim.min.js", "3.2.1 3.3.1 3.5.1 3.6.0 3.7.1"],
  ["jquery-migrate", "jquery-migrate", "MIT", "jquery-migrate.min.js", "dist/jquery-migrate.min.js", "3.3.2 3.4.1"],
  ["twitter-bootstrap", "bootstrap", "MIT", "js/bootstrap.min.js", "dist/js/bootstrap.min.js", "3.3.7 3.4.1 4.0.0 4.1.3 4.3.1 4.4.1 4.5.2 4.6.2 5.3.3"],
  ["twitter-bootstrap", "bootstrap", "MIT", "js/bootstrap.bundle.min.js", "dist/js/bootstrap.bundle.min.js", "4.3.1 4.5.2 4.6.2 5.0.2 5.1.3 5.2.3 5.3.0 5.3.2 5.3.3"],
  ["popper.js", "popper.js", "MIT", "umd/popper.min.js", "dist/umd/popper.min.js", "1.14.7 1.16.0 1.16.1"],
  ["popper.js", "@popperjs/core", "MIT", "umd/popper.min.js", "dist/umd/popper.min.js", "2.11.6 2.11.8"],
  ["lodash.js", "lodash", "MIT", "lodash.min.js", "lodash.min.js", "4.17.15 4.17.20 4.17.21"],
  ["underscore.js", "underscore", "MIT", "underscore-min.js", "underscore-min.js", "1.8.3 1.13.6"],
  ["moment.js", "moment", "MIT", "moment.min.js", "min/moment.min.js", "2.24.0 2.29.1 2.29.4 2.30.1"],
  ["vue", "vue", "MIT", "vue.min.js", "dist/vue.min.js", "2.6.14 2.7.16"],
  ["vue", "vue", "MIT", "vue.global.prod.min.js", "", "3.4.21"],
  ["react", "react", "MIT", "umd/react.production.min.js", "umd/react.production.min.js", "16.14.0 17.0.2 18.2.0 18.3.1"],
  ["react-dom", "react-dom", "MIT", "umd/react-dom.production.min.js", "umd/react-dom.production.min.js", "16.14.0 17.0.2 18.2.0 18.3.1"],
  ["angular.js", "angular", "MIT", "angular.min.js", "angular.min.js", "1.7.9 1.8.2 1.8.3"],
  ["axios", "axios", "MIT", "axios.min.js", "dist/axios.min.js", "0.21.1 0.27.2 1.6.8"],
  ["Chart.js", "chart.js", "MIT", "chart.umd.js", "dist/chart.umd.js", "4.4.1"],
  ["d3", "d3", "ISC", "d3.min.js", "dist/d3.min.js", "5.16.0 7.8.5 7.9.0"],
  ["slick-carousel", "slick-carousel", "MIT", "slick.min.js", "slick/slick.min.js", "1.8.1 1.9.0"],
  ["OwlCarousel2", "owl.carousel", "MIT", "owl.carousel.min.js", "dist/owl.carousel.min.js", "2.3.4"],
  ["magnific-popup.js", "magnific-popup", "MIT", "jquery.magnific-popup.min.js", "dist/jquery.magnific-popup.min.js", "1.1.0"],
  ["select2", "select2", "MIT", "js/select2.min.js", "dist/js/select2.min.js", "4.0.13"],
  ["jquery-validate", "jquery-validation", "MIT", "jquery.validate.min.js", "dist/jquery.validate.min.js", "1.19.5"],
  ["lazysizes", "lazysizes", "MIT", "lazysizes.min.js", "lazysizes.min.js", "5.3.2"],
  ["modernizr", "", "MIT", "modernizr.min.js", "", "2.8.3"],
  ["webfont", "webfontloader", "Apache-2.0", "webfontloader.js", "webfontloader.js", "1.6.28"],
  ["crypto-js", "crypto-js", "MIT", "crypto-js.min.js", "", "4.1.1 4.2.0"],
  ["html5shiv", "html5shiv", "MIT", "html5shiv.min.js", "dist/html5shiv.min.js", "3.7.3"],
  ["highlight.js", "", "BSD-3-Clause", "highlight.min.js", "", "11.9.0"],
];
if (process.argv[2] === "parts") {
  const dir = path.join(out, "parts"); fs.rmSync(dir, { recursive: true, force: true }); fs.mkdirSync(dir, { recursive: true });
  const parts = new Map(), makers = ["cdnjs.cloudflare.com", "cdn.jsdelivr.net", "unpkg.com", "ajax.googleapis.com", "code.jquery.com", "maxcdn.bootstrapcdn.com", "stackpath.bootstrapcdn.com", "netdna.bootstrapcdn.com", "ajax.aspnetcdn.com"];
  const jobs = wanted.flatMap(([lib, npm, license, file, dist, versions]) => versions.split(" ").filter(Boolean).map(v => ({ lib, npm, license, file, dist, v })));
  const one = async ({ lib, npm, license, file, dist, v }) => {
    let sri; try { sri = JSON.parse(await get(`https://api.cdnjs.com/libraries/${lib}/${v}?fields=sri`)).sri?.[file]; } catch (e) { return console.log("left out", lib, v, file, e.message); }
    if (!sri) return console.log("left out", lib, v, file, "no published fingerprint");
    const bytes = await get(`https://cdnjs.cloudflare.com/ajax/libs/${lib}/${v}/${file}`), [kind, sum] = sri.split(/-(.*)/s);
    if (createHash(kind).update(bytes).digest("base64") !== sum) return console.log("LEFT OUT", lib, v, file, "does not match its published fingerprint");
    const at = [`cdnjs.cloudflare.com/ajax/libs/${lib}/${v}/${file}`], base = path.basename(file);
    const more = [];
    if (npm && dist) more.push(`cdn.jsdelivr.net/npm/${npm}@${v}/${dist}`, `unpkg.com/${npm}@${v}/${dist}`);
    if (lib === "jquery") more.push(`ajax.googleapis.com/ajax/libs/jquery/${v}/${base}`, `code.jquery.com/${base.replace("jquery.", `jquery-${v}.`)}`, `ajax.aspnetcdn.com/ajax/jQuery/${base.replace("jquery.", `jquery-${v}.`)}`);
    if (lib === "jquery-migrate") more.push(`code.jquery.com/jquery-migrate-${v}.min.js`);
    if (lib === "angular.js") more.push(`ajax.googleapis.com/ajax/libs/angularjs/${v}/angular.min.js`);
    if (lib === "twitter-bootstrap") for (const h of ["maxcdn", "stackpath", "netdna"]) more.push(`${h}.bootstrapcdn.com/bootstrap/${v}/${file}`);
    const others = new Map();
    for (const a of more) { try { const b = await get("https://" + a); if (b.equals(bytes)) at.push(a); else { const k = createHash("sha256").update(b).digest("hex"); if (!others.has(k)) others.set(k, { b, at: [] }); others.get(k).at.push(a); } } catch { /* not served there */ } }
    // Another maker may serve the same version with other bytes, often one line end. It is a part of its own then,
    // but only when at least two of them agree, so that one of them alone can't slip something in.
    for (const o of others.values()) if (o.at.length > 1 && new Set(o.at.map(a => a.split("/")[0])).size > 1) add(o.b, o.at);
    add(bytes, at);
    function add(b, where) {
      const print = createHash("sha256").update(b).digest("hex"), name = `${print.slice(0, 16)}.js`;
      if (parts.has(print)) { parts.get(print).at.push(...where); return; }
      fs.writeFileSync(path.join(dir, name), b);
      parts.set(print, { name: `${lib.replace(/\.js$/, "")} ${v}${/slim|bundle/.test(file) ? " " + file.match(/slim|bundle/)[0] : ""}`, license, file: name, sha256: print, size: b.length, at: where });
    }
  };
  const all = [...jobs]; await Promise.all(Array.from({ length: 6 }, async () => { while (all.length) await one(all.shift()); }));
  const list = [...parts.values()].sort((a, b) => a.name.localeCompare(b.name, "en", { numeric: true }) || a.file.localeCompare(b.file)); list.forEach(p => { p.at = [...new Set(p.at)].sort(); });
  fs.writeFileSync(path.join(dir, "parts.json"), JSON.stringify({ makers, parts: list }, null, 1) + "\n");
  console.log(list.length, "parts,", list.reduce((n, p) => n + p.size, 0), "bytes,", list.reduce((n, p) => n + p.at.length, 0), "addresses");
}
