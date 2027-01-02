# Implemented features

A feature is listed here only when a test drives it in the real app.

**Tested in:** 0.1.0-dev.4 on Android 16, on an emulator, by `android/tests/screens.py`, `android/tests/engine_proof.py`, `android/tests/shield.test.js` and the unit tests. Not released.

| Feature | What the test does |
| --- | --- |
| Setup | Goes through all three steps, changes the search engine and back, and checks that setup is not shown again |
| Address bar | Opens a typed address. Suggests open tabs, bookmarks and earlier pages from the phone. Nothing typed is sent before Search is pressed |
| Home | Shows today's pages as stops on a trail. Opens from the button beside the address, and from the menu |
| New Tab | Adds a place to the signpost, opens it, changes one, removes one, and brings back what was just closed |
| Tabs and groups | A picture of each page. Groups tabs, names them, opens the group, adds a tab, survives a restart, renames and takes apart |
| Two bars that step aside | Both leave while scrolling down and return with a small move up, on websites and in a long list. A website starts under the top bar, and what it pins to the bottom stays above the lower one |
| Own animations | Plays all three, slowed down, by day and by night, and checks that the page is there at the end. They do not play when animations are off |
| Tips | Walks through all four, once |
| Tabs | Opens, closes, selects and sleeps tabs, and says which are asleep. Closes all after one question, and leaves private tabs alone |
| GoreeCloud Search | Becomes the search engine when someone enters a server. Without one, Startpage searches |
| Rewind | Closes a tab and brings it back |
| Everything comes back | Stops the app without warning 100 times, two seconds after typing, and finds the tab, the place on the page and the typed words again |
| Private tabs | Leave no trail, never reach Rewind, disappear when closed, and stay out of screenshots |
| Encrypted storage | Looks for typed words in every saved file and finds none. Passwords are never saved |
| Bookmarks | Adds one from the menu. Folders, search, and import and export files. The file format has its own unit tests |
| Downloads | Asks first, pauses, resumes where it stopped, and checks that the saved file is complete and right |
| Find in page, desktop site | Counts matches, and turns the desktop site on |
| Permissions | A site asks for the location, and no means no |
| Page questions and lists | Shown as sheets, and the page gets the answer |
| Clear problem pages | A bad certificate is refused with no way around it. A missing site and no internet are explained. The page opens by itself when the internet returns |
| Ad blocker | Both lists are bundled; ordinary startup and restart fixtures passed. A page asks for a script that a list names: it never arrives, the page and the week count it, and its name is shown. Private tabs are protected and not counted. The lists are compared with their makers', survive a restart, and damaged ones are refused |
| Lists of your own | One is added by its address, read, used and removed again |
| Sites left out | One tap from the page turns protection off there, and it can be turned on again |
| Protection that comes back | Hosted run 52683896237 passed 243/243 screen checks (all ten withheld-rules startup/retry checks) and 30/30 engine checks at 38454f30. Native port loss now closes the retained component gate in the simulated-engine regression; late rules cannot reopen it. Run 52733484091 at a50f49f9 repeated all 243 screen and 30 engine checks and passed the 100-stop test. These tests do not establish continuous network protection during a live disconnect. |
| Clean links | The tracking parts are gone before the page sees the address. The same test cases run in the app and inside the engine |
| Cookie notices | Test pages with a known notice, an unknown one, one without a no, one in a frame and a newsletter pop-up. Each hears no or is hidden. A paywall and “pay or accept” stay. Off, and off for one site |
| GoreeCloud Labs | Shows that something is new, starts with everything off, and turns all of it off in one step |
| Local copies, in Labs | With the internet turned off, a page still gets jQuery from the phone, also when the page checks its fingerprint. Every kept part is compared with its own fingerprint |
| Frosted glass | The bars are frosted over Browser's own pages, and a switch in Settings turns it off |
| Settings | Searches for a setting, moves both sliders, flips switches, and checks that fewer days in Rewind asks first. Opens every page behind it, in light and dark, and at twice the text size |
| Help, reports, About | Open in light and dark. A report shows exactly what will be sent |
| Two widgets | Offered to the home screen, drawn by day and by night |
| Quiet engine | The recorded network shows no statistics and no location, push or connection checks |
| Accessibility | On every page tested, each button has a name and is big enough for a finger |

**Development checks**

Four JVM tests cover the proposed passkey request rules, including 50 misleading addresses. The Identity screen fixture checks recovery after refusal or silence. Successful sign-in and passkey creation remain unverified.

The Android proof build lets testers step through six passkey scenarios with invented accounts. Verification is simulated. Nothing is enrolled or sent to a website.

On a disposable Android 16 Proof emulator, [the active download test](../android/tests/active_download.py) stopped the process during a write. After restart, Browser waited for manual Resume, requested the full file and published the original MediaStore row. All 6,000,000 bytes matched. The same test caught a second row on the previous build. Run `python3 android/tests/active_download.py --serial EMULATOR_SERIAL` after Proof setup with the screen suite’s loopback mapping in place and its server stopped. The test uses synthetic data and force-stops Proof. Private transfers are covered by the recovery test below.

[The download recovery test](../android/tests/download_recovery.py) runs eight cases on the same kind of emulator: a stop just before and just after publication, a file shortened or missing after its completed record, a stop inside a resumed range, a paused file that was shortened or removed, and a private download cut off by a stop, next to a paused ordinary one and another app's unfinished file that must stay. It compares the MediaStore row, the requests the server received and all 6,000,000 bytes. Proof builds can hold a writer beside publication for this. Other builds cannot. Run it like the active download test. Power loss is not simulated.

Five unit tests check range offsets, sizes, validators, full replacements and oversized bodies. A loopback test generated an incorrect partial response and then reconstructed the original 6,000,000 bytes with a correct response. The [PR #15 emulator run](https://github.com/GoreeCloud/browser/actions/runs/52970957651) confirmed the saved offset after refusal and verified the completed file. The expanded test also reads the pending file before retry to detect changes that preserve its length.

Four stream tests cover cancellation before reading, cancellation during a read, a blocked read released by close, and exact manual recovery of a partial file. The [PR #14 emulator run](https://github.com/GoreeCloud/browser/actions/runs/52969011404) verified interruption and explicit recovery of a resumed transfer.

Three native unit tests exercise startup ordering, filtering loss and replacement, and routing loss and replacement. Hosted run 52890204084 at 464f1758 passed 253 screen checks and 30 engine checks. During observed protection loss the regular and private probe pages and their assets stayed idle through reconnect and selection. Explicit retry loaded both pages and assets. Active streams and worker traffic remain unverified.

Five download unit tests cover cancellation, stale callbacks, retry ordering, cancellation while waiting and successful completion. The [PR #13 emulator run](https://github.com/GoreeCloud/browser/actions/runs/52968214659) verified that a late response did not restart a paused transfer.

**Not there yet**

- Warnings about reported scam sites. The engine has no list for that by itself.
- Notifications from websites, and passkeys. A website hears at once that there are none.
- Reader view, and saved copies of pages for reading offline.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.20 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T13:06:24+00:00 |
