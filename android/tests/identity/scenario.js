// Load the real listeners before the synthetic form adapter.
import "./unanswered.js";
import "./opening.js";

const mode = location.search.slice(1);
const element = id => document.getElementById(id);
const recovered = () => element("opening").hidden && element("alternate").getClientRects().length > 0;
element("webauth").addEventListener("submit", event => event.preventDefault());
element("alternate").onclick = () => {
    if (document.title === "Refused" && recovered()) document.title = "Password available";
};
document.addEventListener("passkey-unanswered", () => {
    queueMicrotask(() => {
        if (mode === "silent" && recovered() && !element("noPasskey").hidden) document.title = "Retry available";
    });
});
element("authenticateWebAuthnButton").addEventListener("click", async () => {
    if (element("opening").hidden || !document.body.classList.contains("asking")) return;
    document.title = "Waiting";
    if (mode === "silent") return;
    // Stop before any credential call on an engine advertising WebAuthn.
    if (!window.isSecureContext || location.hostname !== "localhost" || window.PublicKeyCredential ||
        !["get", "create"].includes(mode)) return;
    const challenge = new Uint8Array(32);
    const publicKey = mode === "get" ? { challenge, rpId: "localhost" } : {
        challenge, rp: { id: "localhost", name: "Fixture" },
        user: { id: Uint8Array.of(1), name: "fixture", displayName: "Fixture" },
        pubKeyCredParams: [{ type: "public-key", alg: -7 }]
    };
    try {
        await navigator.credentials[mode]({ publicKey });
        document.title = "Unexpected credential result";
    } catch {
        element("error").value = "unavailable";
        element("webauth").requestSubmit();
        if (recovered() && element("noPasskey").hidden) document.title = "Refused";
    }
});
document.title = "Fixture ready";
