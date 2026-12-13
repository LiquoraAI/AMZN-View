#!/bin/bash
set -eu
cd "$(dirname "$0")"
d=/sdcard/Android/data/org.xbmc.kodi/files/.kodi
adb shell am force-stop org.xbmc.kodi
adb push service.usview "$d/addons/"
adb push local/key "$d/addons/service.usview/key"
adb push enable.py "$d/userdata/usview_enable.py"
adb push enable.xml "$d/userdata/keymaps/usview_enable.xml"
adb shell am start -n org.xbmc.kodi/.Splash
sleep 9
adb shell input keyevent 140
sleep 2
adb shell "rm $d/userdata/keymaps/usview_enable.xml $d/userdata/usview_enable.py"
