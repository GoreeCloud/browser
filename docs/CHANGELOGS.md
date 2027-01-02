# Changelogs

## Unreleased

**2027-01-02 — A new bar, Tabs with pictures, and no more cookie notices**

- The bar at the bottom holds Back, Forward, Home, Tabs and Menu. Home left its place beside the address, which now takes the whole width.
- Tabs shows a picture of every page. Its own toolbar has New tab, New private tab, Close all and Group tabs, and takes the place of the bar there. New Tab is also first in the menu.
- Tabs can be put together in a group with a name and a color. A group opens by itself, and a new tab or a link opened there joins it. Names stay on the phone, encrypted. Groups of private tabs are never written down.
- Holding a tab chooses several, to bookmark or close them.
- Cookie notices go away from the start. Browser presses the button that says no, and hides a notice that has none. It never agrees. Newsletter pop-ups and “open in our app” bars go too. Each part can be turned off, also for one site.
- What a website asks money, a subscription or a sign-in for stays as it is. Browser does not get around a paywall.

**2027-01-01 — Android protection start and private leftovers**

- Twelve seconds on Home without opening a page no longer count as a failure. Before, the next page briefly said “Protection isn't ready” although nothing was wrong. There is no alarm on Home now.
- Protection gets ready at the first touch instead of at the first page, so the first page waits less.
- “Report a security flaw” opens the private form of GoreeCloud Support, like in every GoreeCloud product.
- A private download that was cut off by a sudden stop no longer leaves a hidden file on the phone. The next start removes it. Older leftovers of this kind go too.

**2027-01-01 — Notices for the built-in protection**

- The license notices of both ad lists and all 25 shared website libraries now travel with Browser, and the licenses page opens them. Eight of the 96 files carried none of their own. A test fails when a library or version is missing.

**2027-01-01 — Android download publication after a process stop**

- A download whose bytes had all arrived is finished after a restart without downloading it again. Before, a stop just after publication left it refusing every Resume.
- Resume no longer fails forever when the partial file was removed or has a different size than its record. The first Resume notices and drops the offset, the second requests the whole file.
- A pause at the last byte no longer leads to a range request that servers refuse.
- Android 10 is asked for pending files explicitly. Without this the check added for interrupted transfers would have refused every download there. This is based on the platform documentation and was not run on Android 10.

**2027-01-01 — Android download recovery after a process stop**

- Manual Resume reuses the original pending file after an interrupted write. This costs a full transfer when the writer could not save a final count. Settled pauses still support validated range requests. This change does not locate or remove old orphaned files.

**2027-01-01 — Android download recovery tests**

- Each emulator run uses a unique filename. The test compares the paused file with the expected prefix, then checks every byte after a delayed response and a mismatched range before retrying. It still compares all 6,000,000 bytes after completion.

**2026-12-31 — Passkey screens in the Android proof build**

- The passkey tests now interrupt the account chooser and the unlocked list. They reject screens containing nodes from other apps and check both text and accessibility labels for account details.
- Ignore delayed actions after a passkey prompt closes, loses focus or is replaced. The emulator checks the foreground activity and reads a fresh screen before each tap.
- Added six simulated scenarios and emulator checks for account selection, saving, missing credentials, interruption, site mismatch and manager locking. The preview app has no simulation or credential provider.

**2026-12-31 — Android sign-in tests**

- Added a test model for matching a passkey reply to the site and tab that asked. Added emulator scenarios for Identity when a passkey request fails or goes unanswered. Live passkey support remains off.

**2026-12-31 — Download integrity on Android**

- A resume response must describe the requested bytes and match the saved file version before Browser appends it. When the original response lacks a strong ETag, Resume requests the whole file again. A full replacement updates its size and ETag.
- The emulator fixture now returns a range that starts one byte late before a correct retry. The Android emulator passed the offset and final file checks in PR #15.

**2026-12-31 — Interrupted Android downloads**

- When Browser observes a lost or replaced filtering or routing connection, it marks running downloads stopped, cancels pending retries and asks the active input streams to close. Reconnecting alone does not resume a transfer.
- The emulator scenario starts a download, pauses and resumes it, then interrupts protection. It checks the request count, the resume offset and every byte of the completed file. The Android emulator passed this scenario in PR #14.

**2026-12-31 — Android download retries**

- Pausing or removing a pending download invalidates its resume attempt. Late responses are closed and stale errors cannot stop a newer attempt. A retry waits until the previous writer reports its final byte count.
- The emulator test holds response headers until a second pause, then checks the paused byte count and compares every byte after the final resume. The Android emulator passed this scenario in PR #13.

**2026-12-30 — Android navigation during a filtering interruption**

- Browser checks both filtering and routing readiness when starting navigation or resuming a download. Only initial startup may queue pages. After an observed disconnect, a new address waits for a manual retry. An interrupted address entered over a loaded page opens in a separate tab in the same Space and privacy mode, keeping the original page intact.
- The emulator test withholds replacement rules during the existing helper interruption. It counts requests for two pages and their assets, checks for automatic replay and retries both pages explicitly. Run 52890204084 passed all ten interruption checks on 464f1758.

**2026-12-30 — Android Space assignments**

- Each attempt to assign a tab to a Space has its own ID. A delayed reply for an old session can no longer authorize its replacement. Losing the Spaces connection cancels pending assignments and leaves the tab available for a manual retry.
- Hosted run 52733484091 tested the preceding revision a50f49f9. All six jobs passed, including 100 sudden stops with no lost tab, typed text or scroll position. The new assignment checks still need Android runtime testing.

**2026-12-30: Filtering connection lifetime (development, not released)**

- The filtering component closes its request gate on native port loss and cannot be reopened by pending or stale rules. A regression failed before the fix and passed afterward, including ordinary/private requests and late rule completion. Continuous interruption protection outside the retained component is still unverified.
- Previous exact revisions 07d432e4 and 38454f30 passed hosted runs 52682406124 and 52683896237 respectively. The latter passed 243/243 Android screen checks and 30/30 engine checks, including the ten negative-startup and retry checks. The optional 100-stop job was skipped. See the later run above for the disconnect patch.

**2026-12-29: Android protection hardening (development, not released)**

- Pending startup navigation now waits for a matching rules acknowledgement rather than proceeding on a timeout or initialization error. A failed startup offers a retry without dropping the tabs.
- Browser's bundled filtering component refuses website requests before its first rules load. A simulated engine test reproduced the previous permissive default and now passes, including failure and recovery; the Android unit tests, Kotlin compilation and proof lint pass. Full runtime startup and interruption coverage, visual acceptance and device installation remain outstanding.
- Added a proof-only startup fault fixture: a loopback HTTP server counts the exact pending page and its asset before timeout, through an unsuccessful retry, and after a successful retry. Production and preview build configuration disable the injection. First-use tips and reconnect messages no longer overlay the startup error screen. The fixture server and source checks passed locally; the complete Android UI/network scenario remains pending hosted execution.

**2026-12-27: Android 0.1.0-dev.4**

- A built-in **ad blocker** with Steven Black and OISD, on from the first page. New lists come once a day and are refused when they are damaged. You can add lists of your own and leave single sites out.
- **Clean links:** the parts that follow you are gone when a page opens, and when you copy or share a link. Links that only pass you on are skipped.
- **Protection** in Settings brings these together, with a way to fix a site that doesn't work.
- **GoreeCloud Labs** in Settings, for things that aren't finished. Everything there starts off.
- **Local copies**, the first experiment: 96 shared parts of websites come from the phone, so the companies that hand them out don't see where you go.

**2026-12-27: Android 0.1.0-dev.3**

- A page now follows your whole finger while the bars step aside. Before, the first swipe on a page could stop short or jump back to the top.
- **Close all** on All Tabs closes every open tab after one question. Rewind can bring each one back.
- GoreeCloud Search is the default as soon as you enter your server. Without one, Startpage searches by itself.
- “Continue with a passkey” no longer leaves a website waiting forever. Browser can't use passkeys yet, and now says so at once, so the website offers another way to sign in.
- The tests notice when the emulator's own System UI has frozen, say so, and start it again.

**2026-12-26: Android 0.1.0-dev.2**

- The address stays at the top, on Home, New Tab and websites. A bar at the bottom holds Back, Forward, New Tab, All Tabs and Menu. Both step aside while you read, and come back with a small move up.
- Home shows today's trail. New Tab is now a page of its own: a signpost with up to six places you choose.
- Settings has pictures, sliders and switches instead of sentences. Keeping pages for fewer days asks before anything is deleted.
- A Home button sits left of the search bar.
- Rewind is first in the menu.
- Three animations of its own: opening a page, going back with Rewind, and coming back online. They stay still when the phone is set to remove animations.
- After a break of more than four hours, Browser opens on Home, with "Pick up here" on the last page.

**2026-12-26: Android 0.1.0-dev.1**

- The first real Browser for Android: setup, New Tab with today's trail, tabs that sleep, Rewind, private tabs, bookmarks, downloads, find in page, permissions, clear problem pages, Settings in sentences, Help, reports, About and two widgets.
- Everything saved on the phone is encrypted. Passwords are never saved.
- Startpage is the first search engine, with Brave Search next. Anyone can enter their own GoreeCloud Search.
- The engine's own connection, location and push checks are off. Its tracker and security lists still come from Mozilla.
- Android 10 or later is needed.
- Fixed while testing: screen readers looked for page items slightly too high, removing the last proxied Space left every page blocked, and pages that never opened appeared on the trail.

**2026-12-25**

- Engine proofs for Android and Linux, with a recorded network and control checks.
- Browser opens no website on Linux unless the full page sandbox is on.
- Memory, proxies and half-written text tested on a real phone.

**2026-12-23**

- Repository created with the plan. No code, build or release.
- Tagline chosen: "Browse anywhere, lose nothing."
- Google developer registration will come later, not with the first builds.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.26 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T13:06:24+00:00 |
