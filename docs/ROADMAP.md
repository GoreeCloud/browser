# Roadmap

Milestone 0 is done for Android, and **0.1 for Android is being tested**. Linux is paused after its [engine proof](MILESTONE-0.md) until Android is ready.

Milestones finish when their proof exists. I set no dates. Android goes first in each one.

| Milestone | Result | Passes when |
| --- | --- | --- |
| **0. Engine proof** | A bare window with a real page on each platform | The page sandbox is confirmed on. Ten tabs are measured on a phone with less than 4 GB of memory. A proxy for each Space and DNS are tested for leaks. I decide go or no-go from the results |
| **0.1 It browses** | Tab manager, Rewind, address bar, New Tab, Settings, downloads, permissions, certificate errors, private tabs, themes, simple bookmarks | Killing the app 100 times loses no tab. A half-written form comes back |
| **0.2 It protects** | Sealed Spaces, Page Receipt, blocking, home network guard, proxy and DNS managers | The isolation proof passes on both. The Receipt matches a recorded network log on 20 test pages. No name lookup escapes a proxied Space |
| **0.3 It is mine** | Home, full Bookmarks, Search, import, reader view, hand-off with Lite Browser, tablets | I use it as my only browser for two weeks |
| **0.4 It remembers** | Password manager and passkeys | The local manager passes independent security review and a real phone can create and use a passkey. It refuses to fill on 50 look-alike addresses |
| **0.5 It travels** | Browser sync and Hand over | Open Sync is live. A device that was offline for a week merges without losing anything |
| **0.6 It grows** | Native themes, website customization, user scripts and styles | Native customization operates without extensions; hostile scripts cannot reach browser secrets or other Spaces |
| **1.0 Family** | Stable on both | Three months of daily family use with no lost data and every engine update on time |

Online Vault is optional. Bookmarks and Open Sync have their own readiness checks. Until each is ready, Browser stays useful without it: Android's autofill service covers passwords on the phone, and bookmarks stay on the device.

Later: Windows, a TV version, and a Servo experiment.

## Risks

| Risk | Response |
| --- | --- |
| GeckoView is heavy on phones with little memory | Measured: ten websites fit in about 900 MB, but only some stay awake. Rewind must save every tab before it sleeps and bring it back exactly. The fallback is Lite Browser |
| The scope is now as large as a commercial browser's | Each milestone is useful by itself. No extension platform is planned or required for release |
| Vault, Bookmarks and Open Sync are not ready | Passwords and bookmarks have local managers in Browser. The online choices and sync wait for each product's own checks |
| A password manager is the most attractive target in the browser | It opens only with a fingerprint or passphrase, runs apart from web pages, and gets its own security review |
| Keeping up with engine updates is a permanent job | A daily check compares the engine with Mozilla's newest release and opens an issue when it falls behind |
| Google's Android developer verification starts expanding in January 2027 | Registration is planned, but not for the first builds. Until then, builds install over ADB, or after Android's one-time setup with a 24-hour wait |
| The official Linux engine cannot play H.264 or AAC | Choose another engine package or build before 0.1 |
| Paid video services may not play on Linux | Qt leaves that part out. Browser says so |
| Linux can lose half its page sandbox silently | Browser checks it and opens no website without it |
| Zen, Vivaldi and Firefox move faster | Compete on Receipt, Rewind and Sealed Spaces, not on feature count |

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.7 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T22:08:39+00:00 |

**Controlling scope correction — December 28, 2026:** I have no extension-platform development plans. The eleven-stage order is preserved; stage 7 is native scripts/styles and website customization only. No external extension support, package catalog, API, marketplace, extension sync, compatibility or first-party extension platform is a release gate. Any future independent GoreeCloud platform requires a separate decision. Built-in engine mechanisms and their security/regression tests remain in scope.
