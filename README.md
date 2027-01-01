# Veil — private Android browser

Veil is a single-page-at-a-time Android browser with a home-screen search widget and an optional encrypted password vault.

## Privacy design
- No browsing-history UI, analytics SDK, advertising SDK, or third-party tracking SDK.
- WebView third-party cookies are disabled and common ad/analytics hosts are blocked.
- Form autofill is disabled.
- WebView cookies, web storage, cache, and browsing history are cleared when the activity is fully closed; a startup cleanup also removes leftovers from a prior process.
- Passwords are the one intentional persistent data type. They are encrypted with AES-GCM using an Android Keystore key requiring device authentication.
- Android backup is disabled.

This is not a guarantee of anonymity. Websites and network providers can still observe requests, and the browser must retain temporary state while it is open. The app cannot erase DNS, router, ISP, or website-side records. Android may also keep a process alive after it leaves the foreground; use the system's close/force-stop action to end the session. Startup cleanup removes residual WebView data from a previous process.

## Build

Open this folder in Android Studio and build the `app` debug variant, or run:

```sh
gradle assembleDebug
```

The APK is written to `build/outputs/apk/debug/`. The GitHub Actions workflow also builds and uploads the debug APK as the `veil-apk` artifact on push or manual workflow dispatch.

Requires Android 11 or newer. The home-screen widget can be added from the Android launcher's Widgets picker.
