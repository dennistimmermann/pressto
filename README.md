<p align="center">
  <img src="docs/favicon.svg" width="128" alt="Pressto icon">
</p>

<h1 align="center">Pressto</h1>

<p align="center">
  <b>Press to…</b><br>
  Shortcuts for the volume buttons of your Android phone.
</p>

<p align="center">
  <a href="https://dennistimmermann.github.io/pressto/">Website</a> ·
  <a href="https://github.com/dennistimmermann/pressto/releases/latest">Download</a> ·
  <a href="https://github.com/dennistimmermann/pressto/issues">Issues</a>
</p>

Pressto runs an action on a long press, double tap or triple tap of volume up or volume down. Single presses still
change the volume. It is coming to Google Play; until then, install it from here.

## Features

- **Long press, double tap, triple tap**: each on or off, with its own action for volume up and volume down
- **Actions**: play, pause, next and previous track, mute, ring or vibrate, flashlight, lock screen, screenshot,
  notifications, Quick Settings, the previous app or any app you pick
- **Vibration**: a pattern for each action
- **Preferred app**: media controls go to the music app you actually use when nothing is playing
- **Side Note**: shows the action or the song at the edge of the screen, right where you pressed
- **Off in selected apps**: cameras and clocks by default, where the buttons are the shutter or snooze an alarm
- **No internet permission**: Pressto can't send anything anywhere

## Install

Download the APK from the [latest release](https://github.com/dennistimmermann/pressto/releases/latest) and open it on a phone with Android 14 or later. Android asks you to allow
installs from your browser or Files app first.

For updates, add Pressto to [Obtainium](https://github.com/ImranR98/Obtainium), an app that installs new versions straight from
GitHub: [open this link](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/dennistimmermann/pressto) on your phone, or paste `https://github.com/dennistimmermann/pressto` there.

## Permissions

Pressto needs its **accessibility service**, the only way an app can notice taps and long presses
on the volume buttons. Android hands it the keys of connected keyboards too; Pressto ignores them. It also sees which app is
in front, so it can stay off in the apps you pick. It can't read what apps show.

Optional: **Media access** shows the title, artist, cover and playback time in Side Note and resumes a paused player. Android
grants this only as access to notifications; Pressto turns off every kind of notification for it.

## Automation

Automation apps can switch Pressto on and off with broadcasts to package `com.tmrmn.pressto`: actions
`com.tmrmn.pressto.action.ON`, `com.tmrmn.pressto.action.OFF` and `com.tmrmn.pressto.action.TOGGLE`.

## Building

Requires JDK 17 or later and the Android SDK with platform 37.2.

```sh
git clone https://github.com/dennistimmermann/pressto.git
cd pressto
./gradlew assembleDebug
```

`tools/build.sh` runs the unit tests and the build on a remote machine over ssh. The website is in `docs/`;
`sand/` is another version of its start page. `node tools/site-check.mjs` tries both.

## Credits

Icons are [Material Symbols](https://fonts.google.com/icons) by Google (Apache 2.0). The fonts and libraries are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

[MIT](LICENSE) © 2026 Dennis Timmermann
