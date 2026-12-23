# Security and privacy

> Planned. Nothing here is implemented or tested yet.

## Rules

1. An upstream engine security fix reaches my users **within 72 hours**. An automated check opens the update. If I cannot keep this promise, I do not give the browser to my family.
2. The page sandbox is never switched off, including to make packaging easier.
3. Web pages can never call app functions directly.
4. Each extension shows its permissions before it installs, and works only in the Spaces I tick. None can reach passwords, private tabs or browser pages.
5. Every release is signed, has checksums and can be rolled back without losing data.

## Privacy

- No account, analytics, advertising or tracking.
- Search words go only to the engine chosen for that search.
- Sync is off until you turn it on, and data is encrypted before it leaves the device.
- Rewind never records private tabs, passwords or payment fields.

## Report a problem

Use [private vulnerability reporting](https://github.com/GoreeCloud/browser/security/advisories/new). Please do not open a public issue for a security problem.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-23T15:27:18-06:00 |
