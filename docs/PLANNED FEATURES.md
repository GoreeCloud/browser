# Planned features

Nothing here is implemented.

## Signature features

| Feature | What it does | Problem it answers |
| --- | --- | --- |
| **Page Receipt** | One tap lists what the page contacted, what was blocked, what it saved and what it asked for. "Leave no trace here" erases it | Other browsers show a number, not an explanation |
| **Rewind** | Every tab change is saved as it happens. I can return to any moment with my place on the page and what I typed | Firefox on Android reloads tabs and loses forms. Vivaldi, Brave and Zen users report lost tabs or workspaces |
| **Sealed Spaces** | Personal, Family and Home each have their own sign-ins, cookies and website storage. "Prove it's sealed" tests it on my own device | Containers elsewhere are hard to understand and impossible to check |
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
| **Password manager** | Local Browser manager with optional online Vault | No real credentials until security review | Fills only when the address truly matches. Passkeys and codes. Websites and user scripts can never see it |
| **Browser sync** | GoreeCloud Open Sync | Working in tests with made-up people. Not deployed | Encrypted before it leaves the device. Each kind of data has its own switch. Nothing is overwritten silently |
| **Web search** | GoreeCloud Search | In development. Its programming interface answers only on its own computer | My search and other engines side by side, chosen by the person, never sold |
| **Tab manager** | Browser itself, with Rewind | New | Groups, search inside open pages, sleep, duplicates, memory use, split view |
| **Proxy manager** | Browser itself | New | A proxy for each Space. If it drops, pages stop loading instead of leaking |
| **DNS manager** | Browser itself | New | A resolver for each Space where the engine allows it, with a leak test |
| **Themes** | GoreeCloud UI tokens | Usable | Themes are data, not code, so they cannot spy. Every one is checked for readable text |

My standing rules already require this shape: Open Sync names browser bookmarks and settings as its first examples, and the local manager must keep credential ownership clear when online Vault is connected.

**More built-in features:** reader view, saved web pages, downloads that resume, offline translation, page notes and highlights, screenshots of whole pages, PDF viewing, media controls, a site task manager, user scripts, link cleaning shared with Dispatch, and a "this site is broken" report.

**Moving in:** import bookmarks, history and passwords from Firefox and Chrome. Export everything in open formats.

**Every GoreeCloud app has:** setup wizard, searchable settings, support center with FAQ and troubleshooting, bug reports and feature requests, screenshot setting, About page with license and credits, changelog and known issues, version, build, channel, date and revision.

**AI:** none in the browser. No add-on is planned. **Analytics:** none at launch, and off until someone agrees if I ever add any.

## Extension platform — controlling founder direction, December 28, 2026

I have no current plan to develop or implement an extension platform. Browser's essential capabilities (including advertisement blocking, privacy, URL cleaning, Local Copies, website customization, and native user-script/style management subject to its own security gates) must operate independently of an extension platform. I do not require or offer Firefox, Chrome or Chromium extension compatibility; Manifest V2 or V3 compatibility; Mozilla Add-ons, Chrome Web Store or any third-party extension marketplace integration. No public extension catalog, installer, developer API or extension configuration sync is in the active scope. A future extension platform is not a Browser release requirement.

If I decide to develop a platform in the future, it must be GoreeCloud's independent first-party platform, with GoreeCloud-owned APIs, specifications, package formats and permissions, compatible across Android and Linux. This is a conditional boundary, not an approved future implementation or milestone. It would require separate approval, threat modeling and compatibility/security qualification.

I retain GeckoView and Qt WebEngine. Browser-owned, bundled engine-internal components (such as the existing shield and proxy adapters using GeckoView's WebExtension mechanism) are implementation details of native capabilities, not a user-installable extension platform or compatibility promise. Retain their engine security protections and test their operation without any user extensions, third-party marketplace or future extension runtime. Do not remove them merely because upstream calls the interface an extension. Native user scripts and styles are separately scoped browser features, not a general extension API.

## The browser's own pages

| Page | Idea |
| --- | --- |
| **New Tab: Today's trail** | A search box above a landscape. The day's pages are stops along a path, and one tap picks up the last one. It loads instantly, works offline and clears each night |
| **Home: Lights on** | My home services are windows in a house. A lit window is up and a dark one is down, always with words too. Beside it: carry on, and read later. Away from home, the house shows what can still be reached |
| **Settings: In sentences** | Settings read as sentences with choices inside them. Search understands ordinary words, on the device. Every change can be undone |

All three are drawn by Browser itself, not by websites, so no website can change them. Each has a plain list view for screen readers and for anyone who prefers it.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T22:08:39+00:00 |
