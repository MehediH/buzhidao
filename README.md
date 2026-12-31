# Buzhidao

A dedicated **Colour iPod Classic** launcher and media controller for Android (built for a de-bloated clean AOSP 12.1 mini device, `396×880 @ 180 dpi`), controlling Spotify in the background with an authentic circular touch Click Wheel.

## Features

- **Colour iPod Classic UI**: Split-screen home menu with live album art & device preview pane, full-screen Now Playing with tilted album art + reflection, glossy blue progress/volume/scrub bars, and **9 anodized metallic finishes** (Classic Silver, Cosmic Orange, Hot Pink, Lime Green, Electric Blue, Product Red, Lavender, Champagne Gold, Space Black).
- **Real Physical Y2K Stickers**: 18 photographed & flatbed-scanned physical Y2K stickers and charms with 3 curated packs + interactive Sticker Editor (drag anywhere, rotate with Click Wheel, resize, delete).
- **Full Spotify Browsing & Search**: Browse your Spotify **Playlists**, **Liked Songs**, **Albums**, **Artists**, and **Recently Played** with live artwork thumbnails, plus authentic iPod **Click-Wheel rotary Search** (and tap-to-type keyboard) across songs, albums, artists, and playlists.
- **Interactive Circular Click Wheel**: Smooth rotary scrolling with configurable sensitivity, hardware haptic ticks, synthesized piezo clicker audio, cardinal buttons (`MENU`, `◀◀`, `▶▶`, `▶⏸`), center select, and long-press `MENU` to return home.
- **Spotify Background Control**: Uses Spotify Web API (`PUT /v1/me/player/play`) + Android `MediaSessionManager` (`NotificationListenerService`) for instant playback, scrubbing, volume, and live metadata.
- **Dedicated Device Mode**: Android Device Owner Lock Task mode (`HOME` + `DEFAULT`) hiding Android's status bar, bottom navigation bar, and swipe-up gestures, with 62 dp pill-notch clearance and an optional black notch mask.

## Spotify Web API Setup

Add your own Spotify Developer credentials to `local.properties` (gitignored, never committed):

```properties
sdk.dir=/path/to/Android/sdk
spotify.clientId=YOUR_CLIENT_ID
spotify.clientSecret=YOUR_CLIENT_SECRET
spotify.redirectUri=http://127.0.0.1:7768/callback
```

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
