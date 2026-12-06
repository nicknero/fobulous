# Fobulous

Fobulous keeps your loyalty and membership barcodes on your phone, so you can show one at the register in two taps.

It is not a wallet: no payment cards, no store accounts, and **no internet permission**. Your cards never leave your phone unless you save a backup file yourself.

## What it does

- **Add a card** by scanning it with the camera, picking a screenshot, or typing the number.
- Cards sit on a 3D wheel. Drag to turn it, flick to spin it.
- Give any card your own logo picture (for example one saved from the store's website). It's stored on the phone and included in backups.
- Known stores get their logo and color automatically (Kroger, Target, Wegmans, AMC Theatres, Crunch Fitness). Logos are built into the app, never fetched.
- Shows the barcode at full brightness with the screen kept on.
- Code 128, QR, EAN-13, UPC-A, EAN-8, UPC-E, Code 39, Code 93, Codabar, ITF, PDF417, Aztec and Data Matrix.
- Sort by most used, A to Z or recently used. Pin favorites with the star.
- Long-press the app icon for your four most used cards, or add any card to your home screen.
- Deleted cards wait 90 days in **Recently deleted**, with Undo.
- **Back up and restore** to a JSON file you control.

Barcode reading and drawing use [ZXing](https://github.com/zxing/zxing) and [zxing-android-embedded](https://github.com/journeyapps/zxing-android-embedded). No Google Play services needed.

## Install

Download the APK from [Releases](../../releases) and open it on your phone. Android asks you to allow installs from your browser or file manager the first time.

Needs Android 7.0 or newer.

## Build it yourself

Needs JDK 17 and the Android SDK (platform 35).

```
./gradlew testDebugUnitTest assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`.

### Signed release builds

Create a keystore once and keep it safe; every update must be signed with the same key.

```
keytool -genkeypair -v -keystore fobulous-release.jks -alias fobulous -keyalg RSA -keysize 4096 -validity 10000
```

Then put a `keystore.properties` file next to `settings.gradle.kts` (it is git-ignored):

```
storeFile=fobulous-release.jks
storePassword=...
keyAlias=fobulous
keyPassword=...
```

and run `./gradlew assembleRelease`.

On GitHub, the **Release APK** workflow builds and attaches a signed APK when you push a tag like `v1.0`. Add these repository secrets first: `FOB_KEYSTORE_BASE64` (the .jks file, base64 encoded), `FOB_STORE_PASSWORD`, `FOB_KEY_ALIAS`, `FOB_KEY_PASSWORD`.

## Releases

Each release gets an entry in `app/src/main/assets/releases.json` (shown in the app under **What's new**) and a matching `versionName` in `app/build.gradle.kts`. Numbering is major.minor.

## Store logos

Store logos are in `app/src/main/assets/brands/` and listed in `Brands.kt`. To add a store, add a line to `Brands.kt` and, if you have a logo you're allowed to share, a PNG with a transparent background named `<key>.png`.

Current logos come from Wikimedia Commons, where they are marked public domain because they are simple text or shapes:
[Kroger](https://commons.wikimedia.org/wiki/File:Kroger_logo_(1961-2019).svg),
[Target](https://commons.wikimedia.org/wiki/File:Target_Corporation_logo.svg),
[Wegmans](https://commons.wikimedia.org/wiki/File:WegmansLogo.svg),
[AMC Theatres](https://commons.wikimedia.org/wiki/File:AMC_Theatres_logo.svg).

All store names and logos are trademarks of their owners. They are used only to help you recognize your own cards. Fobulous isn't affiliated with or endorsed by any of these companies.

## License

The code is MIT. See [LICENSE](LICENSE). Store logos are not covered by the MIT license; see Store logos above.
