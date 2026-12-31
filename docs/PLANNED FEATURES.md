# Planned features

Nothing here is implemented.

## Signature features

| Feature | What it does | Problem it answers |
| --- | --- | --- |
| **Page Receipt** | One tap lists what the page contacted, what was blocked, what it saved and what it asked for. "Leave no trace here" erases it | Other browsers show a number, not an explanation |
| **Rewind** | Every tab change is saved as it happens. I can return to any moment with my place on the page and what I typed | Firefox on Android reloads tabs and loses forms. Vivaldi, Brave and Zen users report lost tabs or workspaces |
| **Sealed Spaces** | Personal, Family and Home each have their own sign-ins, cookies and add-ons. "Prove it's sealed" tests it on my own device | Containers elsewhere are hard to understand and impossible to check |
| **Engine Age** | About shows the engine, its patch level and its age. If it gets old, the browser says so | Forks fall behind on security without telling anyone |
| **Home network guard** | A public site cannot reach addresses on my home network. My own servers open with certificates I approved | Reused from Lite Browser |
| **Hand over** | Sends a page to my other device, opened at the same place | Sync that loses tabs |

A Receipt lists only what the browser saw happen. It cannot know what a company does with data afterward, and it will say so.

Rewind never records private tabs, passwords or payment fields. Typed text is encrypted, stays on the device and expires after 30 days by default.

## Built in

I want each of these to be my own, built into the browser and working offline. For shared products other than the local password manager, Browser contains that product's engine and shows its own screens. That way there is one set of passwords and one set of bookmarks everywhere, not two.

| Feature | Runs on | State of that product today | What makes mine better |
| --- | --- | --- | --- |
| **Bookmarks** | GoreeCloud Bookmarks | Planning. It has a repository | Keeps a full copy of each page, so a dead link still opens. Searches the text inside pages. Read later and highlights |
| **Password manager** | Local Browser manager with optional online Vault | No real credentials until security review | Fills only when the address truly matches. Passkeys and codes. Extensions can never see it |
| **Browser sync** | GoreeCloud Open Sync | Working in tests with made-up people. Not deployed | Encrypted before it leaves the device. Each kind of data has its own switch. Nothing is overwritten silently |
| **Web search** | GoreeCloud Search | In development. Its programming interface answers only on its own computer | My search and other engines side by side, chosen by the person, never sold |
| **Tab manager** | Browser itself, with Rewind | New | Groups, search inside open pages, sleep, duplicates, memory use, split view |
| **Extensions platform** | Browser itself | New | One extension runs on Android and Linux. Plain-word permissions, one Space at a time, and a weekly record of what it did |
| **Proxy manager** | Browser itself | New | A proxy for each Space. If it drops, pages stop loading instead of leaking |
| **DNS manager** | Browser itself | New | A resolver for each Space where the engine allows it, with a leak test |
| **Themes** | GoreeCloud UI tokens | Usable | Themes are data, not code, so they cannot spy. Every one is checked for readable text |

My standing rules already require this shape: Open Sync names browser bookmarks and settings as its first examples, and the local manager must keep credential ownership clear when online Vault is connected.

**More built-in features:** reader view, saved web pages, downloads that resume, offline translation, page notes and highlights, screenshots of whole pages, PDF viewing, media controls, a site task manager, user scripts, link cleaning shared with Dispatch, and a "this site is broken" report.

**Moving in:** import bookmarks, history and passwords from Firefox and Chrome. Export everything in open formats.

**Every GoreeCloud app has:** setup wizard, searchable settings, support center with FAQ and troubleshooting, bug reports and feature requests, screenshot setting, About page with license and credits, changelog and known issues, version, build, channel, date and revision.

**AI:** none in the browser. A separate, optional add-on for GoreeCloud AI may come after 1.0. **Analytics:** none at launch, and off until someone agrees if I ever add any.

## The extensions platform

This is the largest single piece of work, so I am plain about how it can be done.

- **The obstacle:** GeckoView installs an add-on only if Mozilla has signed it. Qt WebEngine loads only Manifest V3 packages. A store of my own cannot sit directly on either.
- **My answer:** one small, trusted extension host ships inside Browser on each platform. GoreeCloud extensions run inside that host, through my own open interface. They never touch the engine directly, so the same package works on both.
- **Package:** a signed file with a readable manifest, written in JavaScript, TypeScript or anything that compiles to WebAssembly, including Codi.
- **Permissions:** no network by default, no access to Passwords, private tabs or browser pages, and one Space at a time. New permissions wait for a yes.
- **Existing add-ons:** Mozilla-signed add-ons also work on Android, and Manifest V3 packages on Linux. They are labeled as coming from outside.
- **Proof before release:** I build three of my own features as extensions first: recipe view, dark pages and price notes. If the interface cannot support them, it is not ready for anyone else.

## The browser's own pages

| Page | Idea |
| --- | --- |
| **New Tab: Today's trail** | A search box above a landscape. The day's pages are stops along a path, and one tap picks up the last one. It loads instantly, works offline and clears each night |
| **Home: Lights on** | My home services are windows in a house. A lit window is up and a dark one is down, always with words too. Beside it: carry on, and read later. Away from home, the house shows what can still be reached |
| **Settings: In sentences** | Settings read as sentences with choices inside them. Search understands ordinary words, on the device. Every change can be undone |
| **Extensions** | A table of extensions and Spaces. Each one shows what it did this week and what it may do |

All four are drawn by Browser itself, not by websites, so no page or extension can copy or change them. Each has a plain list view for screen readers and for anyone who prefers it.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-31T13:24:15+00:00 |
