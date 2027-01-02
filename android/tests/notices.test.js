"use strict";
const test = require("node:test"), assert = require("node:assert"), fs = require("fs"), path = require("path");
const inside = path.join(__dirname, "../app/src/main/assets/extensions/shield");
const { Notices: N } = require(path.join(inside, "notices.js")), { Shield } = require(path.join(inside, "rules.js"));
const no = s => N.no.test(N.tidy(s)), yes = s => N.yes.test(N.tidy(s));

test("a button that says no is known in many languages", () => {
  for (const s of ["Reject all", "Decline", "Only necessary", "Use necessary cookies only", "Accept only essential cookies", "Continue without accepting", "I do not accept", "Alle ablehnen", "Nur notwendige Cookies",
    "Tout refuser", "Continuer sans accepter", "Rechazar todo", "Rifiuta tutti", "Alles weigeren", "Recusar todos", "Odrzuć wszystkie", "Avvisa alla", "すべて拒否", " Reject  all. "]) assert.ok(no(s), s);
});

test("a button that agrees, or asks something else, is never taken for a no", () => {
  for (const s of ["Accept all", "Accept", "OK", "Got it", "I agree", "Save and accept", "Alle akzeptieren", "Tout accepter", "Aceptar todo", "Accetta tutti", "Allow all cookies", "Manage cookies", "Necessary information",
    "Reject this request", "Deny access to Bob", "No", "Cancel", "Delete", "Close account", "Decline the invitation"]) assert.ok(!no(s), s);
  for (const s of ["Reject all", "Alle ablehnen", "Tout refuser", "Settings"]) assert.ok(!yes(s), s);
});

test("nothing that asks for money, a subscription or a sign-in is touched", () => {
  for (const s of ["Subscribe to continue reading", "Already a subscriber? Sign in", "You have 1 free article left", "Accept cookies or pay 4,99 € per month", "Log in to read", "Unlock this story", "Become a member", "Jetzt Pur-Abo", "Abonnez-vous"]) assert.ok(N.paid.test(s), s);
  for (const s of ["We use cookies to improve your visit.", "We value your privacy", "Join our newsletter for 10% off"]) assert.ok(!N.paid.test(s), s);
});

test("the code has no way to agree", () => {
  const code = fs.readFileSync(path.join(inside, "notices.js"), "utf8");
  // Only buttons that matched the no-words or a maker's own no-button are ever pressed, and the cross of a pop-up.
  assert.deepEqual([...code.matchAll(/([\w?]+)\.click\(\)/g)].map(m => m[1]).sort(), ["button", "no", "no", "x?"]);
  for (const [, button] of N.known) assert.ok(!/accept(?!-only-essential|-necessary)|allow|agree(?!ing|ement)/i.test(button.replace(/disagree|without-agreeing/gi, "")), button);
});

test("someone's choice counts for the page on screen, also inside its frames", () => {
  const s = Object.assign(new Shield(), { notices: { hide: true, refuse: true, others: false, off: ["shown.test"] }, off: new Set(["free.test"]) });
  assert.deepEqual(s.quiet("www.site.test"), { hide: true, refuse: true, others: false });
  for (const h of ["shown.test", "www.shown.test", "free.test", "", undefined]) assert.equal(s.quiet(h), null, h);
  s.notices = { hide: false, refuse: true, others: false, off: [] };
  assert.equal(s.quiet("site.test"), null);
  s.notices = null;
  assert.equal(s.quiet("site.test"), null);
});
