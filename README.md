# Passport Photo Studio (Android)

A native Android app for producing print-ready passport / ID photos:

- **20 document presets** (India passport, visa, PAN, exam forms, USA, UK, Schengen and more) with size, head height and background
- **Automatic fit**: levels the head and sizes it from chin to crown to the document's own rule; drag, pinch and turn to adjust
- **Photo check**: head size, position, eyes, expression, lighting, sharpness and background, in plain words
- **Background removal** with a hand brush for the edges
- Light, retouching, makeup, clothes, and a name or date strip, with undo and redo
- **Print sheets** on 4 x 6 in, 5 x 7 in, A4, A5 and Letter as PDF or JPG, or printed at true size
- **Files for online forms** at exact pixels, between the least and most KB the form allows
- **Signature files**: a photo of a signature on paper becomes clean ink on white, at the size a form asks for
- **Picks up where you left off** if Android closes the app in the background

Photos never leave the phone. The face finder is built in. The background model (26 MB) is downloaded once, checked
against a fixed SHA-256, and then works offline.

## Build

Requires JDK 17 or newer and the Android SDK with `platforms;android-36` and
`build-tools;36.0.0` (the app targets Android 16 / API 36, which Google Play
requires for new apps since 31 August 2026).

```bash
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew bundleRelease      # app/build/outputs/bundle/release/app-release.aab
```

## Signing the Play upload

The upload key never lives in this repo. Put a `keystore.properties` in the repo
root (it is gitignored), or set the same values as environment variables:

```properties
storeFile=/absolute/path/upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Environment equivalents: `PASSPORT_KEYSTORE_FILE`, `PASSPORT_KEYSTORE_PASSWORD`,
`PASSPORT_KEY_ALIAS`, `PASSPORT_KEY_PASSWORD`. Without them `bundleRelease`
still builds, it just comes out unsigned.

## Install the debug build on a phone

Download `app-debug.apk` from the Actions artifact (or build it locally), copy it to the
phone and install it. Android will ask you to allow "Install unknown apps" for the file
manager, which is expected for a debug build.

## Build in Android Studio

Open this folder in Android Studio (Koala or newer), let it sync, then **Run** on a
device or emulator (Android 10 / API 29 or newer).

## Notes

- Requires Android 10 (API 29) or newer.
- The internet permission is used only to fetch the background model once.
- Debug builds install next to the released app as `com.aps.passportphoto.debug`.
- Saved files: JPG goes to **Pictures/PassportPhoto**, PDF to **Download/PassportPhoto**.
