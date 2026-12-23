# Architecture

> Proposed. Milestone 0 tests it before anything is built on top.

## Engine decision

**Android: GeckoView, Firefox's engine. Linux: Qt WebEngine, Chromium's engine.** Both sit behind one small engine contract, so either can be replaced.

| Option | Android | Linux | Verdict |
| --- | --- | --- | --- |
| GeckoView | Yes. Add-ons, separate sessions, saved page state | No supported version for other apps | **Use on Android** |
| Qt WebEngine 6.140.1 | No | Yes. Works with the required Qt Quick 6.12 | **Use on Linux** |
| Android System WebView | Yes, but no add-ons | No | Lite Browser already covers this |
| Chromium fork | Yes | Yes | Rejected. Very large builds, and Cromite's users report one maintainer could not keep up with security updates |
| Firefox fork | Yes | Yes | Rejected on Linux. Its interface is not Qt Quick, Flutter or Slint |
| Servo 0.8 | Experimental | Experimental | Watch. It is the only option that could one day run on both |
| Ladybird | No | Alpha | Watch. Its team makes no security promises yet |

**The costs, stated plainly**

1. Two engines means some sites behave differently on phone and laptop, and add-ons are not the same on both.
2. Qt WebEngine 6.140.1 is built on Chromium 140 with security fixes from Chromium 158. It gets the fixes but not the newest web features. The next version, 6.152, is not released yet.
3. On Linux only Manifest V3 add-ons load, so the full uBlock Origin will not run there. Blocking has to be built in.
4. Some security researchers rate Gecko's protection on Android below Chromium's. I accept that in exchange for add-ons and independence, and I review the choice at every milestone.

## Structure

```text
Android: Kotlin + Jetpack Compose         Linux: Qt Quick 6.12 + C++
        |                                         |
   Engine contract                          Engine contract
        |                                         |
     GeckoView                              Qt WebEngine
        \________________ shared _________________/
          site rules, link cleaning, Receipt wording,
          file formats, one set of test cases
```

| Part | Choice |
| --- | --- |
| Repository | `GoreeCloud/browser`, public, one repository for both apps |
| Android package | `com.goreecloud.browser` |
| License | GPL-3.0-or-later, matching Lite Browser so code can move between them. I check every engine license before the first release |
| Shared rules | Written in **Codi**, starting with link cleaning. Codi already runs on Linux and Android, but it is version 0.0.17 and unreleased. Certificate and permission decisions stay in Kotlin and C++ until Codi passes its own gates |
| Reuse | Lite Browser's `core`: link routing, certificate pins, private-address rules, blocklists and the isolation proof |
| Built-in products | Vault, Bookmarks and Open Sync are used as libraries inside Browser, with fixed versions. If a separate Vault app is installed, both open the same vault |
| Extension host | One per platform, with one shared interface and one shared set of tests |
| Storage | SQLite on each device. No server is needed |
| Engine builds | Official prebuilt engines only. |

**Data model:** Space, Connection (DNS and proxy), Theme, Extension, Extension record, Tab, Moment (one Rewind entry), Visit, Receipt entry, Site rule, Permission, Approved certificate, Bookmark, Download.

## Connection: proxy and DNS

- **Linux:** the engine has one proxy setting and one DNS setting for the whole program. A Space with its own connection therefore runs as its own process. This also makes Sealed Spaces stronger, and it costs memory.
- **Android:** the engine has one DNS setting. A proxy for each Space has to go through my extension host. Milestone 0 tests whether that is reliable. If not, Android gets one proxy for the whole browser and the screen says so.
- **Proxies that need a sign-in** have a history of failing in Qt WebEngine. If milestone 0 confirms that, a small local relay inside Browser signs in on its behalf and accepts connections only from Browser.
- **Default is the device's own DNS.** Encrypted DNS to an outside company would go around a home DNS filter and switch it off without anyone noticing. The DNS manager offers my own server first and warns before anything bypasses it.
- Browser changes only its own connection. It never edits network, DNS server or VPN settings.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-23T15:27:18-06:00 |
