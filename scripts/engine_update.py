#!/usr/bin/env python3
"""Prints the newest official GeckoView release when it is newer than the one Browser uses."""
# SPDX-License-Identifier: GPL-3.0-or-later
import pathlib
import re
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parent.parent
used = re.search(r'engineVersion = "([\d.]+)"', (ROOT / "android/app/build.gradle.kts").read_text())[1]
page = urllib.request.urlopen("https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/maven-metadata.xml", timeout=60).read().decode()
order = lambda version: [int(part) for part in version.split(".")]
newest = max(re.findall(r"<version>(\d+\.\d+\.\d+)</version>", page), key=order)
if order(newest) > order(used):
    print(newest)
