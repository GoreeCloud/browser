// SPDX-License-Identifier: Apache-2.0
// The movement of opening.ftl. It begins when somebody presses the passkey button, and fills the time in which the
// device waits for a finger. It never stops, delays or reads what is sent. If the page stays, everything comes back.
const { body } = document, scene = document.getElementById("opening"), said = document.getElementById("opening-said");
const button = document.getElementById("authenticateWebAuthnButton");
const LIT = 2630; // By then, in milliseconds, every line is lit. There it waits.
let end, began;

const is = kind => body.classList.contains(kind);
function close() {
    clearTimeout(end);
    body.classList.remove("opening", "asking", "known");
    scene.hidden = true;
    said.textContent = "";
}
// asking: the device waits for a finger. known: it has accepted the passkey. Neither: a password was sent, which can still be wrong.
function open(kind) {
    close();
    scene.hidden = false;
    const print = scene.querySelector("svg").getBoundingClientRect(), small = button?.querySelector("svg").getBoundingClientRect();
    if (kind && small) {
        // From the small print in the button. Both are drawn around the point 64,64.
        scene.style.setProperty("--x", `${small.left + small.width / 2 - print.left - print.width / 2}px`);
        scene.style.setProperty("--y", `${small.top + small.height / 2 - print.top - print.height * 56 / 104}px`);
        scene.style.setProperty("--s", small.width / 100 / (print.width / 104));
    }
    scene.style.setProperty("--from", ".65s");
    body.classList.add("opening", ...(kind ? [kind] : []));
    began = performance.now();
    said.textContent = kind ? scene.dataset.passkey : scene.dataset.password;
    end = setTimeout(close, 20000);
}
function accepted() {
    if (is("asking")) {
        // It goes on from where it is.
        scene.style.setProperty("--from", `${650 - Math.min(performance.now() - began, LIT)}ms`);
        body.classList.replace("asking", "known");
    } else open("known");
    // The page leaves in a moment, so the rest runs faster.
    for (const one of scene.getAnimations({ subtree: true })) one.playbackRate = 2;
    said.textContent = scene.dataset.app;
}

button?.addEventListener("click", () => open("asking")); // A second press never arrives here, see unanswered.js.
document.addEventListener("passkey-unanswered", () => { if (is("asking")) close(); });
document.getElementById("webauth")?.addEventListener("submit", () => document.getElementById("error").value ? close() : accepted());
document.getElementById("kc-form-login")?.addEventListener("submit", () => { if (["username", "password"].every(id => document.getElementById(id)?.value !== "")) open(); });
// Somebody changes their mind, or the device never answers: one tap or Escape brings the page back.
document.addEventListener("click", event => { if (is("asking") && !button.contains(event.target)) close(); });
document.addEventListener("keydown", event => { if (is("asking") && event.key === "Escape") close(); });
addEventListener("pageshow", event => { if (event.persisted) close(); });
document.addEventListener("visibilitychange", () => {
    if (document.visibilityState !== "visible" || scene.hidden) return;
    // Some devices ask on a screen of their own, and answer right after it. Otherwise an app has opened beside this page.
    if (!is("asking")) return close();
    clearTimeout(end);
    end = setTimeout(close, 4000);
});
