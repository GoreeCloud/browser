# Integrations

Android 0.1 uses GoreeCloud UI. Someone can also enter the address of their own GoreeCloud Search. Nothing else is connected yet.

| System | Role in Browser | State today |
| --- | --- | --- |
| GoreeCloud UI | Compose kit, Qt Quick parts, window controls | Usable. The Linux window adapter still needs proof |
| GoreeShield | Shared privacy choices and Receipt wording | Prototype. Browser ships its own local controls first |
| Wardveil | Engine patch alerts and release checks | To be agreed |
| Open Sync | Bookmarks, settings, themes, Spaces, extension choices and Hand over, encrypted, opt-in. Passwords follow Vault's own rules | Tested with made-up people, not deployed |
| Identity | Sign-in for sync only. Browsing never needs an account | Only needed with sync |
| Mesh | List of my services for the Home space, and `browser open` for tools | Optional |

Also: Vault, Bookmarks, Search, Dispatch, Lite Browser, and a command line for opening pages, exporting and checking engine age. Tools can never read pages or history without a clear yes from me.

## Outside technology

| Component | Use | Expected license, to be confirmed |
| --- | --- | --- |
| [GeckoView](https://mozilla.github.io/geckoview/) | Android web engine | MPL-2.0, confirmed |
| [Qt 6.12 and Qt WebEngine](https://doc.qt.io/qt-6/qtwebengine-index.html) | Linux interface and web engine | LGPL-3.0 or GPL, plus Chromium's licenses |
| Open filter lists | Blocking | Varies by list |

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T04:57:01-06:00 |
