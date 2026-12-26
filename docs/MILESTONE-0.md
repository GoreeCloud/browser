# Milestone 0: engine proof

What the two engines really did, tested on December 24 and 25, 2026. The proof apps show a page and nothing else. They are not releases.

**Android: GeckoView 162.0.20261218144139. Linux: Qt WebEngine 6.140.1 on Qt 6.12.1.** Both are the official prebuilt files, pinned.

## The six questions

| Question | Android | Linux |
| --- | --- | --- |
| 1. Does the page sandbox stay on? | Yes, for every page process | Yes, but not by itself. See below. Flatpak is **not tested yet** |
| 2. Memory for ten tabs | 863 and 929 MB with ten real websites, on a phone with 3.4 GB of memory. Android put four or five of the ten to sleep | 1,349 MB with ten real websites on a laptop, or 867 MB with nine of them asleep |
| 3. A proxy for each Space without a leak? | **Yes** | Yes. Each Space is its own process |
| 4. Proxies with a sign-in | Web proxy and SOCKS both work | Web proxy works. **SOCKS with a sign-in does not.** It fails closed |
| 5. Half-written text comes back, passwords do not? | Yes, through the engine | Yes, but Browser has to do it. The engine's own restore crashes |
| 6. Paid video on Linux | Not asked | Qt does not include the part that plays it. The engine found that part where Google Chrome was installed. **No paid service was played** |

## What I learned

**Linux can lose half its sandbox without saying so.** Ubuntu 24.04 and similar systems restrict what the engine needs. It then runs pages with one of its two protections and shows no error. Browser now inspects a blank page first and opens no website unless both protections are on. A package needs [this permission file](../linux/packaging/apparmor) to work on those systems.

**The official Linux engine cannot play H.264 video or AAC sound.** VP9, AV1 and Opus work. Many sites offer only H.264, so this has to be solved before anyone uses Browser every day.

**Android sends a request directly when a proxy rule fails.** The proof app turns that around: the default route is a dead address, and each Space opens only its own. A request that cannot be placed goes nowhere.

**A background worker does not say which Space it belongs to on Android.** It follows the only Space that opened its site. If two Spaces have the same site open, it is blocked. The cost: some notifications or offline features can fail there.

**Two Android settings calls are marked experimental by Mozilla.** If an update changes them, no page opens until I fix it.

**On Linux, addresses on the computer itself go around the proxy.** The setting that should prevent it had no effect. The home network guard must block them in a proxied Space.

**A phone with little memory cannot keep ten websites awake.** The app never closed, but going back to an older tab often meant loading it again, which took 2 to 7 seconds. Letting websites share processes changed that:

| Ten real websites, 3.4 GB phone | Each site apart, first run | Each site apart, second run | Sites share processes |
| --- | --- | --- | --- |
| Memory | 863 MB | 929 MB | 1,009 MB |
| Tabs awake with ten open | 5 | 6 | 10 |
| Tabs awake after going back to three of them | 3 | 3 | 10 |

The page sandbox is on in both. Keeping each site apart also protects one website from another, so it stays the default. The engine has a middle setting that separates only sensitive sites. It is not tested yet. The sharing column is one run.

**The Android package is 201 MB.** Almost all of it is the engine.

## How it was tested

A pretend web, two proxies with sign-ins made up for each run, and a page that tries every way out: images, frames, workers, sockets, beacons, link previews and video calls. The Android tests ran on an emulator and then on the phone, where the proxies, the sandbox and half-written text passed too. A phone cannot record its own network, so the leak evidence comes from the emulator. On both platforms the network is recorded, and control checks prove that the recorder sees a leak when there is one.

Not covered: background workers on Linux, web pages that change their address after opening, and any claim about a particular proxy company.

```text
node --test android/tests/rules.test.js
python3 android/tests/engine_proof.py --serial SERIAL --apk FILE --capture net.pcap
python3 linux/tests/linux_proof.py --app build/browser-proof --capture
```

| Document control | Value |
| --- | --- |
| Status | Flatpak and the decision are open |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-25T22:15:26-06:00 |
