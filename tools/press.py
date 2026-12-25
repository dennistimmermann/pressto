#!/usr/bin/env python3
"""Prints uinput commands that press volume buttons like a real keyboard, for `adb shell uinput -`.

`adb shell input keyevent` skips Android's accessibility key filter, so it can't test Pressto; a virtual keyboard goes through it.
Arguments in order: up, down or power, held for the ms after the colon, or a pause in ms.
Two quick presses: tools/press.py up:60 100 up:60 | adb shell uinput -
"""
import json
import sys

KEYS = {"up": 115, "down": 114, "power": 116}


def emit(command, **fields):
    print(json.dumps({"id": 1, "command": command, **fields}))


def key(code, value):
    emit("inject", events=[1, code, value, 0, 0, 0])


emit("register", name="Pressto test keys", vid=0x18D1, pid=0x5C1B, bus="usb",
     configuration=[{"type": 100, "data": [1]}, {"type": 101, "data": list(KEYS.values())}])
# Android needs a moment to pick up a new keyboard.
emit("delay", duration=1500)
for step in sys.argv[1:]:
    name, _, held = step.partition(":")
    if held:
        key(KEYS[name], 1)
        emit("delay", duration=int(held))
        key(KEYS[name], 0)
    else:
        emit("delay", duration=int(name))
# The keyboard goes away with the command, so the last press gets time to arrive.
emit("delay", duration=1000)
