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
| Built-in products | Browser owns its planned local password manager. Online Vault is optional. Bookmarks and Open Sync have separate integrations |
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

## Android passkey experiments

The shipping engine keeps WebAuthn disabled. The JVM test model accepts a narrower set of sites than WebAuthn allows. It requires a canonical HTTPS origin with the same ASCII host as the relying party and excludes IDNs. A gesture starts one request in a focused, secure top-level document. Only the same document, session, operation, origin and protection connection can complete it within one minute. A stale reply cannot consume a newer request.

A real implementation still needs an engine-supplied, validated relying party and origin, lifecycle cancellation, explicit user verification, protected storage and independent review. Page scripts cannot supply trusted context. The model never handles keys.

The proof build has a separate, non-exported Compose activity. Its test entry point uses the existing shell controls. All names and sites are fixed examples. Losing focus ends the pending selection or locks the list. The simulation never receives an engine request and cannot verify a user. A real Android verification prompt will need separate lifecycle handling.

Each simulated action belongs to a particular screen instance. It can run only while that instance is current and the activity is resumed and focused. Leaving a verification screen invalidates its actions, even if an identical prompt opens later. JVM tests cover stale replies and cancellation. The emulator interrupts all three verification screens with Android Settings and checks the result on return.

On a disposable emulator with the proof package installed, run `python3 android/tests/screens.py --serial emulator-5582 --only passkeys --shots out` with the emulator’s serial. This suite changes emulator settings. Keep it off personal devices.

## Connection: proxy and DNS

- **Linux:** the engine has one proxy setting and one DNS setting for the whole program. A Space with its own connection therefore runs as its own process. This also makes Sealed Spaces stronger, and it costs memory.
- **Android:** the engine has one DNS setting. A proxy for each Space has to go through Browser’s bundled, internal proxy adapter. Milestone 0 showed that this works without a leak, for web proxies and SOCKS, with a sign-in. Anything that cannot be placed in a Space is blocked.
- **Android session assignment:** The bundled Spaces component echoes a fresh request ID for each assignment. Only the current port can answer. Browser consumes that reply once and checks the session and filtering readiness before restoring or loading the page. Losing the port fails pending requests. Already loaded pages and engine-owned traffic need separate interruption tests.
- **Transfer interruption:** Both filtering and routing loss notify the download manager. A writer checks cancellation before and after each read. A separate executor requests closure so a blocked writer does not hold up the UI. Stream closure is idempotent. A write already in progress can finish. Closing the response body does not prove when the engine stops sending or receiving packets.
- **Resume integrity:** For an identity-encoded download with a strong ETag, Browser sends Range and If-Range. Before appending it requires a single 206 tail starting at the saved offset, the same strong ETag, consistent known sizes and a matching local file length. It rejects partial replies with missing validators or unknown totals. A 200 response starts over. Encoded responses restart without reusing offsets. The writer checks known lengths before accepting completion. These checks do not authenticate the file contents. See [HTTP Semantics, sections 13.1.5 and 14.4](https://www.rfc-editor.org/rfc/rfc9110.html#section-14.4).
- **Process interruption on Android.** Before writing a non-private download, Browser saves its MediaStore URI in the encrypted Shelf and reads it back on the Shelf queue. The saved offset stays at zero while a writer is active. A closed writer can save an exact offset. If Android stops the active writer, Browser waits for manual Resume and requests the whole file again in the same pending row. It checks that the row is pending before writing. A published row is left alone. Private transfers skip the Shelf. A stop between row creation and saving the URI can still leave an empty row.
- **Unfinished files nobody knows.** A private download is never written to the Shelf, so a sudden stop leaves its hidden file behind. At the next start Browser deletes its own unfinished files that are older than this start and that no download on the list points to. Finished files and files of other apps are never touched. When the list exists but cannot be read, nothing is deleted.
- **Publication on Android.** Once all bytes have arrived, Browser syncs the file, compares its stored size with the count and saves a completed record before it clears the pending flag. After a process stop, a completed record with a pending file of the right size is published without another request. A file that is already published counts as done and is never written again. A pending file of another size starts over, and a missing one gets a new row. When the answer is uncertain nothing changes, and Resume checks again. Whenever a writer closes early, the offset is kept only if the sync succeeded and the stored size matches it. Android 10 hides pending rows from a normal query, so Browser asks for them there.
- **Android download ownership:** Each resume attempt belongs to one download and one filtering and routing connection. Pause and removal retire the pending attempt. Only its current response may start a writer. A quick retry waits for the writer to close and report the offset, then rechecks the connection before sending the range request. A blocked read can delay that handoff.
- **Protection start on Android. Ready before it is asked.** The engine starts built-in parts only once it has a window, so on Home protection is not running yet. At the first touch, and when a widget or shortcut opens the address field, Browser gives the engine one empty session that loads nothing and is never shown. It closes as soon as protection is ready. The twelve seconds after which Browser says that protection isn't ready count only while a page is waiting. No page opens earlier than before.
- **Android request admission:** Browser releases startup once both the current filtering connection and routing configuration are ready. A later loss revokes readiness. New requests cannot reuse the startup queue. A regular tab can remember that a manual retry is required in its encrypted record. Private tabs remain in memory. Download prompts and resumed responses check both connection identities again before starting a transfer. This does not stop an active stream or prove isolation of workers, subframes or requests already in flight.
- **Proxies that need a sign-in** work on Android. On Linux, web proxies work and SOCKS proxies do not. For those, a small local relay inside Browser signs in on its behalf and accepts connections only from Browser.
- **Default is the device's own DNS.** Encrypted DNS to an outside company would go around a home DNS filter and switch it off without anyone noticing. The DNS manager offers my own server first and warns before anything bypasses it.
- Browser changes only its own connection. It never edits network, DNS server or VPN settings.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.16 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T13:06:24+00:00 |

## Extension platform — controlling founder direction, December 28, 2026

I have no current plan to develop or implement an extension platform. Browser's essential capabilities (including advertisement blocking, privacy, URL cleaning, Local Copies, website customization, and native user-script/style management subject to its own security gates) must operate independently of an extension platform. I do not require or offer Firefox, Chrome or Chromium extension compatibility; Manifest V2 or V3 compatibility; Mozilla Add-ons, Chrome Web Store or any third-party extension marketplace integration. No public extension catalog, installer, developer API or extension configuration sync is in the active scope. A future extension platform is not a Browser release requirement.

If I decide to develop a platform in the future, it must be GoreeCloud's independent first-party platform, with GoreeCloud-owned APIs, specifications, package formats and permissions, compatible across Android and Linux. This is a conditional boundary, not an approved future implementation or milestone. It would require separate approval, threat modeling and compatibility/security qualification.

I retain GeckoView and Qt WebEngine. Browser-owned, bundled engine-internal components (such as the existing shield and proxy adapters using GeckoView's WebExtension mechanism) are implementation details of native capabilities, not a user-installable extension platform or compatibility promise. Retain their engine security protections and test their operation without any user extensions, third-party marketplace or future extension runtime. Do not remove them merely because upstream calls the interface an extension. Native user scripts and styles are separately scoped browser features, not a general extension API.

**Cookie notices, January 2, 2027.** One script of the bundled shield component runs inside each page and frame. It first asks the component what someone chose for the site on screen, and does nothing without an answer. It presses a button only when its words or its maker's own name say no, and the cross of a newsletter pop-up. Otherwise it hides what lies over the page. It leaves alone anything that asks for money, a subscription or a sign-in, and keeps the scroll lock of such a layer. It sends nothing off the phone, fetches nothing and keeps no record. GeckoView 162 has no setting of its own for this any more.
