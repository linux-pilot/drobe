# Drobe

Drobe is a free, open-source Android app for your wardrobe. Photograph your clothes, and Drobe finds each item's color, stores it, and suggests outfits that go together.

It works offline, with no account and no API key. Your photos never leave your phone. The only network use is a daily check for a new version on GitHub Releases, which you can turn off in Settings.

| Today | Wardrobe | Add item | Pair |
|---|---|---|---|
| ![Today](docs/today.jpg) | ![Wardrobe](docs/wardrobe.jpg) | ![Add item](docs/add.jpg) | ![Pair](docs/pair.jpg) |

## Features
- **Today:** 3 outfit ideas a day. "Wear this" logs the outfit; "Show others" gives more. Pairs worn in the last 7 days are skipped.
- **Wardrobe:** grid of your tops, bottoms and shoes, with a category filter. Edit or delete items.
- **Add item:** take a photo or pick one. Drobe detects the main color; tap the photo to pick another point.
- **Pair:** choose a top, a bottom and shoes, and see a match score and the reason.
- **History:** what you wore, day by day.
- **Morning alert:** an optional daily reminder at a time you choose (default 07:00).

Tip: take photos in daylight, on a plain background.

## Build
Requirements: JDK 17+ and the Android SDK (compileSdk 37.2). Minimum Android version: 9 (API 28).

```bash
./gradlew assembleDebug test
```

The debug APK is in `app/build/outputs/apk/debug/`.

## Release
Signing values are read from environment variables. The keystore and passwords are never committed (`*.jks` and `*.keystore` are in `.gitignore`).

1. Create a keystore once and keep it safe (you need it for every future update):
   ```bash
   keytool -genkeypair -v -keystore ~/drobe-release.jks -alias drobe -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Set the variables and build:
   ```bash
   export DROBE_KEYSTORE=~/drobe-release.jks
   export DROBE_KEYSTORE_PASSWORD='…'
   export DROBE_KEY_ALIAS=drobe
   export DROBE_KEY_PASSWORD='…'
   ./gradlew clean assembleRelease
   ```
   Without these variables, `assembleRelease` builds an unsigned APK.
3. Check the signature:
   ```bash
   $ANDROID_HOME/build-tools/36.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   ```
4. Publish on GitHub Releases by hand:
   ```bash
   git tag v1.1.0 && git push origin v1.1.0
   gh release create v1.1.0 app/build/outputs/apk/release/app-release.apk#drobe-1.1.0.apk --title "Drobe 1.1.0" --notes "What changed."
   ```

### Release from GitHub Actions
`.github/workflows/release.yml` runs on every pushed `v*` tag. It checks that the tag matches `versionName`, runs the tests, builds and signs the APK, checks it carries the Drobe release certificate, and publishes `drobe-<version>.apk` as the release. The tag message becomes the release notes.

One-time setup, the four repository secrets:
```bash
base64 -i ~/drobe-release.jks | gh secret set DROBE_KEYSTORE_BASE64 -R linux-pilot/drobe
gh secret set DROBE_KEYSTORE_PASSWORD -R linux-pilot/drobe < ~/drobe-release.pass
gh secret set DROBE_KEY_PASSWORD -R linux-pilot/drobe < ~/drobe-release.pass
gh secret set DROBE_KEY_ALIAS -R linux-pilot/drobe --body drobe
```

Each release: raise `versionCode` and `versionName`, commit, then:
```bash
git tag -a v1.2.0 -m "What changed in 1.2.0" && git push origin main v1.2.0
```

For later releases, raise `versionCode` and `versionName` in `app/build.gradle.kts`.

The in-app updater (from 1.1.0) reads the latest published release of this repo. It installs only if the tag (`v1.2.0`) is higher than the installed `versionName`, the release has one `.apk` asset, and the APK is signed with the same key. Drafts and pre-releases are ignored.

## Known limits (v1)
- Color detection uses the center of the photo. There is no background removal.
- The morning alert is inexact and can be a few minutes late.
- There is no export. Uninstalling deletes the wardrobe.

## License
[MIT](LICENSE)
