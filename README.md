# GoreeCloud Browser

**Browse anywhere, lose nothing.**

A real, everyday web browser for Android and Linux. It shows what each page does, never loses your tabs, and keeps the parts of your life apart.

It is free and open source. There are no ads, trackers, paid features or built-in AI, and browsing never needs an account.

> **Android 0.1 is being tested.** It is the first version with a real interface. There is no release to download yet. The Linux app waits until Android is ready. See [what works](docs/IMPLEMENTED%20FEATURES.md) and [the changelog](docs/CHANGELOGS.md).

## What will set it apart

| | |
| --- | --- |
| **Page Receipt** | One tap lists what a page contacted, saved and asked for, and what was blocked |
| **Rewind** | Go back to any moment, with your tabs, your place on each page and what you typed |
| **Sealed Spaces** | Separate sign-ins, cookies and website storage, with a test you can run yourself |
| **Engine Age** | The browser tells you when its web engine is getting old |

See [implemented features](docs/IMPLEMENTED%20FEATURES.md) for current support and [planned features](docs/PLANNED%20FEATURES.md) for upcoming work.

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

Android passkeys are still in development. Use another sign-in method. The [passkey simulation](docs/ARCHITECTURE.md) runs only in the Android proof build.

Browser needs no server. If you use sync, search or other services with it, they are your own. No GoreeCloud address, account or key is a default. In Settings you can enter the address of your own GoreeCloud Search.

## License

[GPL-3.0-or-later](LICENSE). Address reading and link cleaning come from [Lite Browser](https://github.com/GoreeCloud/lite-browser), under the same license. The theme, AI page and screenshot setting come from [GoreeCloud UI](https://github.com/GoreeCloud/gc-ui), MIT.

| Document control | Value |
| --- | --- |
| Status | Android 0.1 in testing |
| Internal document revision | rev.6 |
| External document version | 1.0.0 |
| Last edited | 2027-01-01T22:08:39+00:00 |

**Native capabilities, not extensions:** No extension platform or third-party extension compatibility is planned or required for release. See [planned features](docs/PLANNED%20FEATURES.md).
