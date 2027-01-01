# Working on GoreeCloud Browser

- Every installable package carries the official Browser icon from GoreeCloud/brand-assets.
- No sidebar on Linux. The only side panel is hidden by default and opens only from the keyboard.
- Never turn off the page sandbox, for any reason, in any build. On Linux, check it before a website opens: the engine does not say when half of it is missing.
- A request that cannot be placed in a Space is blocked, never sent directly.
- Screens are drawn and approved first, then compared with the drawings. Nothing that looks like a prototype goes on a personal device.
- `third_party/gc-ui` is a pinned submodule. Never edit it here.
- Everything saved about browsing goes through the encrypted `Shelf`. Private tabs never reach it.
- The engine makes no checks of its own that Browser does not need. `engine_proof.py` fails if a new one appears.
- Use official prebuilt engines, pinned to an exact version. Do not fork an engine.
- Safety decisions live in shared rules, with a test for the refusal as well as the success.
- Browser has its own local password and bookmark managers. GoreeCloud Vault and GoreeCloud Bookmarks are the optional online choice, and sync belongs to GoreeCloud Open Sync. Keep one clear owner for each saved item.
- No user-installable extension platform, Firefox/Chrome/Chromium compatibility, MV2/MV3 compatibility or marketplace integration is planned. Built-in protections and customization never depend on a future extension platform. Preserve bundled engine-internal adapters and their sandbox tests. Any separately approved future platform must have GoreeCloud-owned APIs, specifications, packages and permissions across Android and Linux; it is never a release dependency. Native scripts cannot access credentials, private-tab data or other Spaces.
- No telemetry, trackers, ads, paywalls or built-in AI.
- Consent never comes from a page, link or file.
- Describe a feature as working only when a test drives it.
- Keep private addresses, device names and credentials out of this repository.
- `main` is protected. Every change needs a pull request with the `docs` check passing.
- Update the affected files in `docs/` in the same pull request.

Verify: `python3 scripts/check_docs.py`, `node --test android/tests/rules.test.js`, `gradle :app:testDebugUnitTest :app:lintProof` in `android/`, `android/tests/screens.py` on an emulator, and the two engine proofs in [milestone 0](docs/MILESTONE-0.md). The label `long-test` on a pull request also runs 100 sudden stops.

A leak test counts only when its control check passes too.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.5 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T22:08:58+00:00 |
