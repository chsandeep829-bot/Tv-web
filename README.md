# Sandeep TV Browser

A Chrome-style browser for Android TV, built with Android System WebView (the Chromium-based browser component supplied by the device). No login page and no Play Store section or shortcut.

## Features
- TV remote / D-pad friendly interface
- Google search and website address bar
- Chromium-based Android System WebView rendering
- Back, forward, reload, home and bookmarks
- Web downloads through Android DownloadManager
- Optional AdGuard Private DNS settings shortcut
- Safer WebView defaults: local file/content access disabled, mixed content blocked, Safe Browsing enabled where supported

## Chrome clarification
This is a Chrome-style browser app using Android System WebView. Google Chrome itself is a separate proprietary app and cannot be embedded inside another app. WebView is Chromium-based but does not include every Chrome feature, Chrome account sync, or Chrome's proprietary UI.

## DNS
The app does not silently change system DNS. The shortcut opens Android Private DNS settings where available and shows `dns.adguard-dns.com`; the user must configure it. Some TV firmware does not expose Private DNS. WebView follows the DNS configured by Android or the network.

## Build
Requires JDK 17 and Android SDK Platform 35 / Build Tools 35.0.0.

```bash
gradle --no-daemon :app:assembleDebug
```

GitHub Actions builds a debug APK on pushes to `main` and manual runs. A version tag builds a release APK. Release signing is not configured. This project has not yet been verified by a successful CI build.

## Compatibility
Android TV / Google TV on Android 6.0 (API 23) or newer, with Android System WebView or a compatible provider.


## Native Kotlin build

The Android TV app is implemented in Kotlin (`MainActivity.kt`) and built with Android Gradle Plugin 8.7.3, Kotlin 2.0.21, and Java 17. GitHub Actions installs the Android 35 SDK packages and uploads a debug APK artifact after a successful build.


## Startup recovery (v1.3.1)
The app now catches Android System WebView initialization failures and shows an on-screen recovery message instead of closing unexpectedly. Update or enable Android System WebView or Chrome in the TV's system apps, then use Retry.
