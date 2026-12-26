.pragma library
// Keeps half-written text. The engine can save a tab but crashes when it restores one into this kind of view,
// so Browser does it with public features only. Both scripts run apart from the page's own scripts.
// Anything secret is never read: passwords, one-time codes, card details, hidden fields and files.
const fields = `
  const secret = e => ["password", "hidden", "file", "submit", "button", "reset", "image"].includes(e.type)
    || /password|one-time-code|\\bcc-/i.test(e.getAttribute("autocomplete") || "");
  const fields = [...document.querySelectorAll("input, textarea, select")]
    .map((e, i) => ({ e, key: [i, e.tagName, e.type, e.name, e.id].join("|") })).filter(f => !secret(f.e));
  const ticks = e => e.type === "checkbox" || e.type === "radio";`

const collect = `(() => {${fields}
  return JSON.stringify(fields.filter(f => ticks(f.e) ? f.e.checked !== f.e.defaultChecked
      : f.e.tagName === "SELECT" ? f.e.selectedIndex > 0 : f.e.value && f.e.value !== f.e.defaultValue)
    .slice(0, 500).map(f => [f.key, ticks(f.e) ? f.e.checked : String(f.e.value).slice(0, 200000)]));
})()`

function refill(saved) {
    return `(() => {${fields}
      const saved = new Map(${JSON.stringify(saved)});
      for (const f of fields) if (saved.has(f.key)) {
        if (ticks(f.e)) f.e.checked = saved.get(f.key); else f.e.value = saved.get(f.key);
        for (const n of ["input", "change"]) f.e.dispatchEvent(new Event(n, { bubbles: true }));
      }
    })()`
}
