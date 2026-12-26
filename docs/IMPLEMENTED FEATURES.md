# Implemented features

A feature is listed here only when a test drives it in the real app.

**Tested in:** 0.1.0-dev.1 on Android 16, on an emulator, by `android/tests/screens.py`, `android/tests/engine_proof.py` and the unit tests. It was also installed and opened on a phone with Android 17. Not released.

| Feature | What the test does |
| --- | --- |
| Setup | Goes through all three steps, changes the search engine and back, and checks that setup is not shown again |
| Address bar | Opens a typed address. Suggests open tabs, bookmarks and earlier pages from the phone. Nothing typed is sent before Search is pressed |
| New Tab | Shows today's pages as stops on a trail |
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
| Frosted glass | The bar is frosted over New Tab, and one word in Settings turns it off |
| Settings in sentences | Opens and searches every page, in light and dark, and at twice the text size |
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
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-26T04:57:01-06:00 |
