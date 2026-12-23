#!/bin/bash
# Presses the volume buttons on a phone or emulator (adb serial as the argument) with Skippy off and on and prints what the media
# volume did, in about 90 s: both must match, and a double tap leaves it alone. Needs a debug build with consent given. Puts the
# accessibility services back at the end, but not the volume.
# Keep media playing on it: in silence the first presses only open Android's volume panel, with and without Skippy. Each line waits
# until the panel is gone, as Skippy leaves the buttons alone while it shows.
cd "$(dirname "$0")"
serial=$1
phone() { adb -s "$serial" "$@"; }
services() { phone shell settings put secure enabled_accessibility_services "$1"; }
volume() { phone shell dumpsys audio | grep -A12 '^- STREAM_MUSIC' | grep -m1 -oE 'streamVolume:[0-9]+' | cut -d: -f2; }
try() {
    name=$1; shift
    sleep 3.8; from=$(volume)
    python3 press.py "$@" | phone shell uinput - >/dev/null 2>&1; sleep .7
    echo "$name: volume $from -> $(volume)"
}
before=$(phone shell settings get secure enabled_accessibility_services) || exit 1
trap 'services "$before"' EXIT
service=com.tmrmn.skippy.debug/com.tmrmn.skippy.ButtonService
for on in null $service; do
    services $on; sleep 1
    echo "== service: $on"
    try "held 1.5 s" down:1500
    try "single" up:60
    try "triple" up:60 100 up:60 100 up:60
    [ $on = null ] && continue
    try "two slow" up:60 400 up:60
    try "double up" up:60 100 up:60
    try "double down" down:60 100 down:60
done
