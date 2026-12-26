# Security and privacy

> Android 0.1 is being tested. Each rule says whether it holds today.

## Rules

1. An upstream engine security fix reaches my users **within 72 hours**. An automated check runs every day and opens an issue when an update is out. If I cannot keep this promise, I do not give the browser to my family.
2. The page sandbox is never switched off, including to make packaging easier. A test checks every page process on Android.
3. Web pages can never call app functions directly. Android 0.1 gives them none.
4. Android 0.1 has no extensions. When they come, each one shows its permissions before it installs, and works only in the Spaces I tick. None can reach passwords, private tabs or browser pages.
5. Every release is signed, has checksums and can be rolled back without losing data.

## Privacy

- No account, analytics, advertising or tracking.
- Open tabs, Rewind, the trail, bookmarks and downloads are encrypted on the phone (AES-256-GCM) with a key that Android's Keystore protects. Settings are not encrypted and never say where you have been.
- They are left out of cloud backups and phone transfers.
- The engine fetches its tracker and security lists from Mozilla. Its other background checks are turned off, and a test records the network to prove it.
- Search words go only to the engine chosen for that search.
- Sync is off until you turn it on, and data is encrypted before it leaves the device.
- Rewind never records private tabs, passwords or payment fields.
- A certificate problem cannot be clicked away.

**Known gap:** Browser does not warn about reported scam sites yet.

## Report a problem

Use [private vulnerability reporting](https://github.com/GoreeCloud/browser/security/advisories/new). Please do not open a public issue for a security problem.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T04:57:01-06:00 |
