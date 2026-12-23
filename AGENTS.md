# Working on GoreeCloud Browser

- Every installable package carries the official Browser icon from GoreeCloud/brand-assets.
- No sidebar on Linux. The only side panel is hidden by default and opens only from the keyboard.
- Never turn off the page sandbox, for any reason, in any build.
- Use official prebuilt engines, pinned to an exact version. Do not fork an engine.
- Safety decisions live in shared rules, with a test for the refusal as well as the success.
- Passwords belong to GoreeCloud Vault, bookmarks to GoreeCloud Bookmarks and sync to GoreeCloud Open Sync. Do not build a second store.
- Extensions never reach passwords, private tabs or browser pages.
- No telemetry, trackers, ads, paywalls or built-in AI.
- Consent never comes from a page, link or file.
- Describe a feature as working only when a test drives it.
- Keep private addresses, device names and credentials out of this repository.
- `main` is protected. Every change needs a pull request with the `docs` check passing.
- Update the affected files in `docs/` in the same pull request.

Verify: `python3 scripts/check_docs.py`

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-23T15:27:18-06:00 |
