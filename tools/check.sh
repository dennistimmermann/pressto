#!/bin/bash
# Presses the volume buttons on a phone or emulator (adb serial as the argument) with Skippy off and on and prints what the media
# volume and media keys did, about a minute. Needs a debug build with consent given; sets its accessibility service and the volume.
# The first press of each line only opens Android's volume panel, as it does without Skippy while nothing plays.
cd "$(dirname "$0")"
phone() { adb -s "$serial" "$@"; }
serial=$1
volume() { phone shell dumpsys audio | grep -A12 '^- STREAM_MUSIC' | grep -m1 -oE 'streamVolume:[0-9]+' | cut -d: -f2; }
try() {
    name=$1; shift
    phone shell cmd audio set-volume 3 8 >/dev/null; sleep 3.5; phone logcat -c
    python3 press.py up:60 700 "$@" | phone shell uinput - >/dev/null 2>&1
    keys=$(phone logcat -d | grep -oE 'dispatchMediaKeyEvent.*(KEYCODE_MEDIA_[A-Z_]+)|keyCode=KEYCODE_MEDIA_[A-Z_]+' | grep -oE 'KEYCODE_MEDIA_[A-Z_]+' | sort -u | tr '\n' ' ')
    echo "$name: volume 8 -> $(volume) $keys"
}
service=com.tmrmn.skippy.debug/com.tmrmn.skippy.ButtonService
for on in null $service; do
    phone shell settings put secure enabled_accessibility_services $on; sleep 1
    echo "== service: $on"
    try "single" up:60
    try "triple" up:60 100 up:60 100 up:60
    try "held 1 s" down:1000
    [ $on = null ] && continue
    try "double up" up:60 100 up:60
    try "double down" down:60 100 down:60
    try "two slow" up:60 400 up:60
done
