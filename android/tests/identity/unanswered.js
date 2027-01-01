// SPDX-License-Identifier: Apache-2.0
// Some browsers ask for a passkey, are refused by the device, and never tell the page. The engine would wait in
// silence. While somebody uses the device's own passkey window, this page has no focus, and the time starts again.
const button = document.getElementById("authenticateWebAuthnButton"), words = document.getElementById("noPasskey"), SECONDS = 6;
let asked = false, quiet = 0, timer;

button.addEventListener("click", event => {
    if (asked) {
        // The engine asks once for each page. For another try, the same sign-in starts again.
        event.stopImmediatePropagation();
        return location.assign(words.dataset.again);
    }
    asked = true;
    timer = setInterval(() => {
        quiet = document.hasFocus() ? quiet + 1 : 0;
        if (quiet < SECONDS) return;
        clearInterval(timer);
        document.dispatchEvent(new Event("passkey-unanswered"));
        words.hidden = false; // An answer that still comes is used all the same.
    }, 1000);
});
document.getElementById("webauth").addEventListener("submit", () => clearInterval(timer));
