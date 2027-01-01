# TV Remote (Android)

A Wi-Fi remote for Android TV and Google TV devices. It finds TVs on your network,
pairs once with the code shown on the TV, then controls it with a d-pad, volume,
media keys, and YouTube / Netflix shortcuts.

## Build the APK

Requirements: Android Studio (Ladybug or newer), or JDK 17 plus the Android SDK.

1. Open the `TVRemote` folder in Android Studio.
2. Let it sync Gradle. It creates the Gradle wrapper automatically.
3. Menu: **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.

From a terminal, with the SDK installed and `ANDROID_HOME` set:

    gradle wrapper        # once, if there is no gradlew yet
    ./gradlew assembleDebug

Install it on your phone, allow installs from unknown sources, and open **TV Remote**.

## First use

1. Put your phone and the TV on the same Wi-Fi network.
2. Tap your TV in the list. The first time, the TV shows a code. Type it into the app.
3. After that, the app reconnects without asking for a code.

## Features

- **TVs:** finds TVs on your Wi‑Fi, shows which are saved and which are reachable, and lets you connect, reconnect, disconnect, and forget a TV.
- **Pairing:** only through the code shown on the TV. Nothing connects to a TV you haven't paired with.
- **Remote:** touchpad (swipe to move, tap to select), optional keypad, d-pad with OK, Back, Home, transport keys, volume, channel, power, and mute.
- **Voice:** tap the microphone, speak a command such as "pause", "volume up", "open YouTube", or "search for documentaries". You see what was heard and confirm before anything is sent. The microphone permission is requested the first time you use voice.
- **Apps:** opens YouTube, Netflix, and Prime Video by link. The app can't check whether they are installed on the TV.
- **Cast:** opens Android's cast settings. The remote doesn't cast video itself.
- **Settings:** haptic feedback, button sounds, light/dark/system theme, saved TVs, and a microphone privacy note.

## Known limits

- Voice search opens the TV's own search. This connection can't type text, so the text has to be entered on the TV.

- Works only on Android TV / Google TV devices with the remote service enabled.
  Samsung (Tizen), LG (webOS), and Roku TVs are not supported.
- YouTube and Netflix shortcuts open the app on the TV by deep link. They only work
  when the app is installed on the TV.
- The protocol code in `app/src/main/java/com/example/tvremote/net/` has not been
  tested against a real TV. If pairing fails with "Wrong PIN" on the correct code,
  or keys do nothing, check `AndroidTvRemote.kt` first.
