# GoreeCloud Browser

**Browse anywhere, lose nothing.**

A real, everyday web browser for Android and Linux. It shows what each page does, never loses your tabs, and keeps the parts of your life apart.

It is free and open source. There are no ads, trackers, paid features or built-in AI, and browsing never needs an account.

> **Milestone 0: proving both web engines.** The code here is a test that shows a page and nothing else. There is no app to install and no release. [Results so far](docs/MILESTONE-0.md).

## What will set it apart

| | |
| --- | --- |
| **Page Receipt** | One tap lists what a page contacted, saved and asked for, and what was blocked |
| **Rewind** | Go back to any moment, with your tabs, your place on each page and what you typed |
| **Sealed Spaces** | Separate sign-ins, cookies and extensions, with a test you can run yourself |
| **Engine Age** | The browser tells you when its web engine is getting old |
| **Extensions you can check** | One open platform for Android and Linux that shows what each extension did |

Also built in: bookmarks, passwords, sync, search, tab manager, proxy manager, DNS manager and themes. Each is first-party and open source.

## How it is built

| | Android | Linux |
| --- | --- | --- |
| Interface | Kotlin, Jetpack Compose | C++, Qt Quick 6.12. One line at the top, no sidebar |
| Web engine | GeckoView | Qt WebEngine |

The reasons, and what they cost, are in [Architecture](docs/ARCHITECTURE.md).

## Find your way around

- [Roadmap](docs/ROADMAP.md)
- [Planned features](docs/PLANNED%20FEATURES.md) and [implemented features](docs/IMPLEMENTED%20FEATURES.md)
- [Architecture](docs/ARCHITECTURE.md) and [milestone 0 results](docs/MILESTONE-0.md)
- [Integrations](docs/INTEGRATIONS.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Security and privacy](SECURITY.md)
- [Changelogs](docs/CHANGELOGS.md)

Looking for one website as its own app? That is [Lite Browser](https://github.com/GoreeCloud/lite-browser).

## Running your own

Browser needs no server. If you use sync, search or other services with it, they are your own. No GoreeCloud address, account or key is a default.

## License

[GPL-3.0-or-later](LICENSE).

| Document control | Value |
| --- | --- |
| Status | Engine proof |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-25T21:45:24-06:00 |
