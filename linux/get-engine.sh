#!/bin/bash
# Downloads the official Qt and Qt WebEngine builds, pinned. Usage: get-engine.sh FOLDER
set -euo pipefail
qt=6.12.1 engine=61401 build=6.12.1-0-202612090532
sha256=0e9981edd191e58285e050f82e38ed781f3e2bc3405891899b4ea536e31e31df
pip install --quiet --break-system-packages aqtinstall==3.3.0
aqt install-qt linux desktop $qt linux_gcc_64 -m qtwebchannel qtpositioning -O "$1"
name="extensions.qtwebengine.${qt//./}.$engine.linux_gcc_64"
curl -fsSL -o "$1/engine.7z" "https://download.qt.io/online/qtsdkrepository/linux_x64/extensions/qtwebengine/${qt//./}/$engine/x86_64/$name/${build}qtwebengine-Linux-RHEL_9_6-GCC-Linux-RHEL_9_6-X86_64.7z"
echo "$sha256  $1/engine.7z" | sha256sum -c
top=$(7z l -ba "$1/engine.7z" | awk '{print $NF}' | head -1 | cut -d/ -f1)
case "$top" in
  $qt) 7z x -y -bd "$1/engine.7z" -o"$1" >/dev/null ;;
  gcc_64) 7z x -y -bd "$1/engine.7z" -o"$1/$qt" >/dev/null ;;
  *) 7z x -y -bd "$1/engine.7z" -o"$1/$qt/gcc_64" >/dev/null ;;
esac
rm "$1/engine.7z"
