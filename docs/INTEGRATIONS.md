# Integrations

Android 0.1 uses GoreeCloud UI. Someone can also enter the address of their own GoreeCloud Search. Nothing else is connected yet.

| System | Role in Browser | State today |
| --- | --- | --- |
| GoreeCloud UI | Compose kit, Qt Quick parts, window controls | Usable. The Linux window adapter still needs proof |
| GoreeShield | Shared privacy choices and Receipt wording | Prototype. Browser ships its own local controls first |
| Wardveil | Engine patch alerts and release checks | To be agreed |
| Open Sync | Bookmarks, settings, themes, Spaces, extension choices and Hand over, encrypted, opt-in. Local credentials stay outside this integration | Tested with made-up people, not deployed |
| Identity | Sign-in for sync only. Browsing never needs an account | Only needed with sync |
| Mesh | List of my services for the Home space, and `browser open` for tools | Optional |

Also: optional online Vault, Bookmarks, Search, Dispatch, Lite Browser, and a command line for opening pages, exporting and checking engine age. Tools can never read pages or history without a clear yes from me.

## Outside technology

| Component | Use | Expected license, to be confirmed |
| --- | --- | --- |
| [GeckoView](https://mozilla.github.io/geckoview/) | Android web engine | MPL-2.0, confirmed |
| [Qt 6.12 and Qt WebEngine](https://doc.qt.io/qt-6/qtwebengine-index.html) | Linux interface and web engine | LGPL-3.0 or GPL, plus Chromium's licenses |
| Open filter lists | Blocking | Varies by list |

## Identity fallback fixture

The Android screen tests serve two unmodified [Identity scripts at 2a18348](https://github.com/GoreeCloud/identity/tree/2a18348ce9d98f26ce0ed6fcc044d072fdb2900d/deploy/theme/goreecloud/login/resources/js) on loopback. Their Apache-2.0 LICENSE and NOTICE accompany them in `android/tests/identity`. They stay outside the app. The form and its refusal response are synthetic. These checks cover the waiting screen, password option and retry, without contacting Identity or submitting credentials.

| File | SHA-256 |
| --- | --- |
| opening.js | `07c6de74b8b7062cb1f5de1c11c65079a3a0d9ba8251755553cbb895d7a5d14e` |
| unanswered.js | `734a01f18128f0b7090fe0ad8944716703c24c7c408e99e28124cceada606c7c` |

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-31T13:24:15+00:00 |
