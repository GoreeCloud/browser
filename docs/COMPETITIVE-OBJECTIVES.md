# Competitive objectives

Checked December 23, 2026, from public pages. No rival has been tested side by side.

| What people complain about | Where | Requirement |
| --- | --- | --- |
| Tabs reload and forms are lost when switching apps | Firefox on Android | Rewind restores page, place and typed text after 100 forced stops |
| Workspaces do not sync, or tabs unpin themselves | Zen, Vivaldi | Spaces are saved as one record and merged, never overwritten |
| Tabs are not restored after an unclean exit | Brave on Linux | Every tab change is written as it happens |
| Security updates arrive late | Cromite | Engine fixes within 72 hours, with Engine Age visible |
| AI features arrive unasked | Firefox | No AI in the browser |

## Evidence

- Qt: [WebEngine versions](https://wiki.qt.io/QtWebEngine/ChromiumVersions), [new release schedule](https://www.qt.io/blog/new-release-cadence-for-qt-webengine-and-qt-pdf), [add-on support](https://doc.qt.io/qt-6/qwebengineextensionmanager.html)
- GeckoView: [architecture](https://firefox-source-docs.mozilla.org/mobile/android/geckoview/contributor/geckoview-architecture.html)
- Other engines: [Servo](https://en.wikipedia.org/wiki/Servo_(software)), [Ladybird alpha](https://www.omgubuntu.co.uk/2026/11/ladybird-browser-enters-alpha/amp)
- Connection: [Qt WebEngine proxies](https://wiki.qt.io/QtWebEngine/Proxies), [Qt WebEngine DNS](https://doc.qt.io/qt-6/qwebengineglobalsettings.html), [proxy sign-in failing in Qt 6.8](https://forum.qt.io/post/819933), [GeckoView DNS setting](https://bugzilla.mozilla.org/show_bug.cgi?id=1591533), [GeckoView proxy request](https://bugzilla.mozilla.org/show_bug.cgi?id=1525486)
- Engine-internal implementation references (not a public compatibility target): [GeckoView add-on signing](https://mozilla.github.io/geckoview/javadoc/mozilla-central/org/mozilla/geckoview/WebExtensionController.html), [bundled extensions](https://firefox-source-docs.mozilla.org/mobile/android/geckoview/consumer/web-extensions.html)
- Complaints: [Firefox on Android reloading tabs](https://support.mozilla.org/en-US/questions/1565116), [Zen workspaces not syncing](https://github.com/zen-browser/desktop/issues/12339), [Vivaldi pinned tabs](https://forum.vivaldi.net/post/883971), [Brave on Linux](https://forum.zorin.com/t/brave-does-not-work-smoothly-with-zorin/47369), [Cromite update delays](https://discuss.privacyguides.net/t/cromite-add-a-note-about-update-lag/37604/10.md), [Firefox AI backlash](https://www.theregister.com/2026/02/03/firefox_ai_kill_switch/)
- Android: [developer verification](https://appmama.app/blog/android-developer-verification)

**Not verified:** I have not run either engine, measured memory, tested paid video, proven a proxy for each Space, or compared rivals side by side. Complaints come from public forums and show patterns, not how common a problem is.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-28T23:25:42+00:00 |

**December 28, 2026:** Extension ecosystem comparisons are background evidence only. I compete through built-in capabilities, not extension compatibility or a marketplace. No extension platform is planned.
