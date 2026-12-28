# Architecture

> Tested in [milestone 0](MILESTONE-0.md). Android goes first. Linux is paused after its engine proof.

## Engine decision

**Android: GeckoView, Firefox's engine. Linux: Qt WebEngine, Chromium's engine.** Both sit behind one small engine contract, so either can be replaced.

| Option | Android | Linux | Verdict |
| --- | --- | --- | --- |
| GeckoView | Yes. Separate sessions, saved page state | No supported version for other apps | **Use on Android** |
| Qt WebEngine 6.140.1 | No | Yes. Works with the required Qt Quick 6.12 | **Use on Linux** |
| Android System WebView | Yes | No | Lite Browser already covers this |
| Chromium fork | Yes | Yes | Rejected. Very large builds, and Cromite's users report one maintainer could not keep up with security updates |
| Firefox fork | Yes | Yes | Rejected on Linux. Its interface is not Qt Quick, Flutter or Slint |
| Servo 0.8 | Experimental | Experimental | Watch. It is the only option that could one day run on both |
| Ladybird | No | Alpha | Watch. Its team makes no security promises yet |

**The costs, stated plainly**

1. Two engines means some sites behave differently on phone and laptop; engine adapters must account for differences.
2. Qt WebEngine 6.140.1 is built on Chromium 140 with security fixes from Chromium 158. It gets the fixes but not the newest web features. The next version, 6.152, is not released yet.
3. On Linux, blocking must be built into Browser using qualified engine interfaces; external add-on compatibility is out of scope.
4. Some security researchers rate Gecko's protection on Android below Chromium's. I accept that for the established engine choice and independence, and I review the choice at every milestone.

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
| Native capability adapters | Browser-owned engine integration, shared policy and tests; no user-installable extension platform |
| Storage | On Android, small encrypted files written in the background. There are no searches that need a database yet. No server is needed |
| Engine builds | Official prebuilt engines only. On Linux these cannot play H.264 or AAC, so this choice is under review |
| Page sandbox | Browser checks it and opens no website without it. The Linux engine does not report when half of it is missing |
| Half-written text | Android uses the engine's saved state. Linux reads and refills the fields itself, never secret ones |

**Data model:** Space, Connection (DNS and proxy), Theme, Tab, Moment (one Rewind entry), Visit, Receipt entry, Site rule, Permission, Approved certificate, Bookmark, Download.

## The Android app

| Folder in `android/app/src/main/kotlin/com/goreecloud/browser/` | Job |
| --- | --- |
| `core` | Rules without Android: addresses, search engines, Rewind, the trail, bookmark files. All unit tested |
| `data` | The encrypted shelf, and the person's choices |
| `engine` | The only part that talks to GeckoView: tabs, saving, permissions, questions, downloads, problems |
| `ui` | Every screen, in Jetpack Compose |
| `widget` | The two home screen widgets |

**Saving:** the engine reports a page's history, place and typed text. Browser encrypts each version under a name made from its contents, so Rewind can keep many moments without copies. Unused ones are deleted.

**Signing:** GitHub builds the app and does not sign it. No signing key ever reaches GitHub.

## Connection: proxy and DNS

- **Linux:** the engine has one proxy setting and one DNS setting for the whole program. A Space with its own connection therefore runs as its own process. This also makes Sealed Spaces stronger, and it costs memory.
- **Android:** the engine has one DNS setting. A proxy for each Space has to go through Browser’s bundled, internal proxy adapter. Milestone 0 showed that this works without a leak, for web proxies and SOCKS, with a sign-in. Anything that cannot be placed in a Space is blocked.
- **Proxies that need a sign-in** work on Android. On Linux, web proxies work and SOCKS proxies do not. For those, a small local relay inside Browser signs in on its behalf and accepts connections only from Browser.
- **Default is the device's own DNS.** Encrypted DNS to an outside company would go around a home DNS filter and switch it off without anyone noticing. The DNS manager offers my own server first and warns before anything bypasses it.
- Browser changes only its own connection. It never edits network, DNS server or VPN settings.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.4 |
| External document version | 1.0.0 |
| Last edited | 2026-12-28T23:25:42+00:00 |

## Extension platform — controlling founder direction, December 28, 2026

I have no current plan to develop or implement an extension platform. Browser's essential capabilities (including advertisement blocking, privacy, URL cleaning, Local Copies, website customization, and native user-script/style management subject to its own security gates) must operate independently of an extension platform. I do not require or offer Firefox, Chrome or Chromium extension compatibility; Manifest V2 or V3 compatibility; Mozilla Add-ons, Chrome Web Store or any third-party extension marketplace integration. No public extension catalog, installer, developer API or extension configuration sync is in the active scope. A future extension platform is not a Browser release requirement.

If I decide to develop a platform in the future, it must be GoreeCloud's independent first-party platform, with GoreeCloud-owned APIs, specifications, package formats and permissions, compatible across Android and Linux. This is a conditional boundary, not an approved future implementation or milestone. It would require separate approval, threat modeling and compatibility/security qualification.

I retain GeckoView and Qt WebEngine. Browser-owned, bundled engine-internal components (such as the existing shield and proxy adapters using GeckoView's WebExtension mechanism) are implementation details of native capabilities, not a user-installable extension platform or compatibility promise. Retain their engine security protections and test their operation without any user extensions, third-party marketplace or future extension runtime. Do not remove them merely because upstream calls the interface an extension. Native user scripts and styles are separately scoped browser features, not a general extension API.
