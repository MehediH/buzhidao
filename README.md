# Buzhidao

A dedicated **Colour iPod Classic** launcher and media controller for Android (built for a de-bloated clean AOSP 12.1 mini device, `396×880 @ 180 dpi`), controlling Spotify in the background with an authentic circular touch Click Wheel.

## Features

- **Colour iPod Classic UI**: Split-screen home menu with live album art & device preview pane, full-screen Now Playing with tilted album art + reflection, glossy blue progress/volume/scrub bars, and brushed Classic Silver / Space Black chassis themes.
- **Interactive Circular Click Wheel**: Smooth rotary scrolling with configurable sensitivity, hardware haptic ticks, synthesized piezo clicker audio, cardinal buttons (`MENU`, `◀◀`, `▶▶`, `▶⏸`), center select, and long-press `MENU` to return home.
- **Spotify Background Control (No API Keys Required)**: Uses Android's `MediaSessionManager` via `NotificationListenerService` for live track title, artist, album, artwork, playback position, play/pause, skip, seek/scrub, and custom actions.
- **Built-in Device Controls**: Wi-Fi status & toggle, Bluetooth status & paired devices, Click Wheel brightness adjustment, battery gauge, and a clean escape path to Android Settings.
- **Dedicated Home Launcher**: Immersive fullscreen (`HOME` + `DEFAULT`), booting straight into the iPod interface with no Android navigation or status bar chrome.

## Build & Install

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Grant Spotify MediaSession bridge & system control permissions
adb shell cmd notification allow_listener dev.mehedi.buzhidao/dev.mehedi.buzhidao.media.BuzhidaoNotificationListener
adb shell appops set dev.mehedi.buzhidao WRITE_SETTINGS allow
adb shell pm grant dev.mehedi.buzhidao android.permission.ACCESS_FINE_LOCATION
adb shell pm grant dev.mehedi.buzhidao android.permission.BLUETOOTH_CONNECT
adb shell pm grant dev.mehedi.buzhidao android.permission.BLUETOOTH_SCAN
adb shell settings put secure immersive_mode_confirmations confirmed

# Set as default Home launcher
adb shell cmd package set-home-activity dev.mehedi.buzhidao/.MainActivity
```
