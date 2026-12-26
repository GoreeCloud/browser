# Implemented features

A feature is listed here only when a test drives it in the real app.

**Tested in:** 0.1.0-dev.2 on Android 16, on an emulator, by `android/tests/screens.py`, `android/tests/engine_proof.py` and the unit tests. Not released.

| Feature | What the test does |
| --- | --- |
| Setup | Goes through all three steps, changes the search engine and back, and checks that setup is not shown again |
| Address bar | Opens a typed address. Suggests open tabs, bookmarks and earlier pages from the phone. Nothing typed is sent before Search is pressed |
| Home | Shows today's pages as stops on a trail. Opens from the button beside the address, and from the menu |
| New Tab | Adds a place to the signpost, opens it, changes one, removes one, and brings back what was just closed |
| Two bars that step aside | Both leave while scrolling down and return with a small move up, on websites and in a long list. A website starts under the top bar, and what it pins to the bottom stays above the lower one |
| Own animations | Plays all three, slowed down, by day and by night, and checks that the page is there at the end. They do not play when animations are off |
| Tips | Walks through all four, once |
| Tabs | Opens, closes, selects and sleeps tabs, and says which are asleep |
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
| Tracker blocking | Counts what was blocked and names it |
| Frosted glass | The bars are frosted over Browser's own pages, and a switch in Settings turns it off |
| Settings | Searches for a setting, moves both sliders, flips switches, and checks that fewer days in Rewind asks first. Opens every page behind it, in light and dark, and at twice the text size |
| Help, reports, About | Open in light and dark. A report shows exactly what will be sent |
| Two widgets | Offered to the home screen, drawn by day and by night |
| Quiet engine | The recorded network shows no statistics and no location, push or connection checks |
| Accessibility | On every page tested, each button has a name and is big enough for a finger |

**Not there yet**

- Warnings about reported scam sites. The engine has no list for that by itself.
- Notifications from websites. They stay off in 0.1.
- Reader view, and saved copies of pages for reading offline.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.4 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T17:12:58-06:00 |
