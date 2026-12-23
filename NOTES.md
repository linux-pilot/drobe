# Drobe — notes

Spec: `drobe.md` (CLAUDE.md calls it `OUTFIT_APP.md`; that file does not exist, `drobe.md` is the spec).

## Implementation plan

One Gradle module `app`, package `io.github.linuxpilot.drobe`. No DI, no ViewModels, no navigation library.

| File | Holds |
|---|---|
| `Data.kt` | Room entities (`Item`, `Outfit`, `WearLog`), one DAO, `DrobeDb` singleton |
| `Photos.kt` | Resize + save (1280 px), background removal (ML Kit), color detection, 9x9 point sampling |
| `Harmony.kt` | Pure Kotlin: `isNeutral`, `score`, `suggest` |
| `Colors.kt` | Named clothing colors, `colorName`, `dominantColor`, online name lookup |
| `MainActivity.kt` | Bottom bar with 5 tabs (Today, Wardrobe, Pair, History, Settings) |
| `TodayScreen.kt` | Today suggestions, Wear this / Show others; History list |
| `WardrobeScreen.kt` | Grid + filter + delete confirm; Add/Edit item screen |
| `PairScreen.kt` | Pick top/bottom/shoes, score + reason, Save |
| `Alarm.kt` | Prefs, schedule inexact alarm, receiver (alarm, boot, time change), notification |
| `SettingsScreen.kt` | Alert time (TimePicker), on/off |
| `test/HarmonyTest.kt` | Spec table + suggestion rules |

Phases follow `drobe.md`: 1 project+Room+Wardrobe+Add, 2 color, 3 harmony+Pair, 4 Today+History, 5 notification, 6 release prep.
Device checks run on the connected phone via `adb` (uiautomator dump + input tap).

## Decisions (not in spec)
- Versions: AGP 9.5.3 (built-in Kotlin), Kotlin 2.4.21, KSP 2.3.15, Compose BOM 2026.12.00, Room 2.8.5, Coil 3.7.0, Palette 1.1.0, Gradle 9.9.2. compileSdk/targetSdk 37.
- Navigation: a `rememberSaveable` tab state instead of navigation-compose (fewer deps).
- Data access: screens collect Room `Flow`s directly from the DB singleton; writes on `rememberCoroutineScope`.
- WearLog `date` = epoch day (Long), unique index → "Wear this" uses REPLACE, one log per day.
- "Worn in the last 7 days" = days today-7 .. today-1. Today's own log is not filtered, so the worn pair stays visible as "Worn today".
- "Show others" pages to the next 3 suggestions (wraps around).
- Shoes are optional everywhere; with no shoes the suggestion has none.
- Edit item = change category and color (re-tap photo). Replacing the photo = delete + add.
- POST_NOTIFICATIONS is asked on launch when alerts are on and on toggling alerts on.
- Room schema exported to `app/schemas` for future non-destructive migrations.
- GitHub repo `drobe` created **private** (safe default). Make it public when you release.

## Phase status
| Phase | Build+test | Device check |
|---|---|---|
| 1 | pass | pass (emulator API 37: item stays after force-stop + restart; camera cancel shows message) |
| 2 | pass (code landed with phase 1) | pass (emulator: white→White, black→Black, navy→Navy, red→Red, khaki→Beige, green→Green; tap on background→Gray) |
| 3 | pass (HarmonyTest: spec table + hue wrap) | pass (emulator: white+navy → 95 Classic contrast, outfit saved and listed) |
| 4 | pass (suggestion tests: 7-day filter, fallback, yesterday penalty, shoes, stable order) | pass (emulator: wore white+navy, clock +1 day → pair gone, white+beige 95→85; Show others pages; History shows the day) |
| 5 | pass | pass (emulator: alert at 20:30 → reboot → receiver re-planned it → notification at 20:32; next alarm set for next day; tap opens Today; denied permission shows a note, app works) |
| 6 | pass (signing from env vars, README + screenshots, MIT, release steps) | release APK (R8, signed with SDK debug key for the test only) installed and smoke-tested on emulator. Real signing + GitHub Release: user (see README) |

## Device
- Connected phone (OnePlus CPH2487, Android 14) has a secure lock screen. I do not enter PINs, so checks run on the emulator `Medium_Phone_API_37.0` instead. Test photos are synthetic shirts (`white/black/navy/red/khaki/green.jpg`) pushed to the emulator's `Pictures/DrobeTest`.
- Phase 5 test note: right after a fresh `adb install`, Android had not yet written the app's usage history to disk, so after a reboot it put Drobe in the "never used" standby bucket and deferred the inexact alarm. Real installs that were opened before a reboot are not affected. For the test I flushed usage stats (`dumpsys usagestats flush`) before rebooting.

## Audit after phase 5 (fixed)
1. Today cached the date; after a night in the background "Wear this" overwrote yesterday's log. Now redraws on resume and reads the date at tap time. Checked on emulator.
2. Notification text no longer promises "3 ideas".
3. Added the spec's `ponytail:` backup note in the manifest (Auto Backup left on as free protection).
4. Best shoes computed once per bottom instead of per pair.

## Redesign "fit check" (2026-12-16)
Approved design canvas: https://claude.ai/artifact/H6htVackLb1FEz6pmLbAsM (private to the owner).
- `Theme.kt`: brand light/dark color schemes (lilac surfaces, lime accent, ink main action), Bricolage Grotesque + Inter as downloadable Google Fonts, rounded shapes, cookie score badge, line icons drawn from SVG paths.
- Decisions: brand colors are the default; Settings has "Match my wallpaper" (Android 12+, stored in prefs `look`). Wardrobe tab label is "Closet". History adds a "this week" strip and month headers for past months. Tapping a smaller pick on Today makes it the main pick, so every pick can still be worn. "Turn on" in the notifications note opens the app's notification settings.
- Accessibility kept: color names next to every dot, radio/switch roles, headings, score read as text. Buttons use minimum heights so text grows at large font sizes.
- Build+test: pass. Device check: pass (emulator API 37, light, dark, wallpaper colors, 200% font, edit + tap-to-pick, Pair score). README screenshots updated.

## Auto-update (2026-12-17, v1.1.0)
User asked for in-app updates from GitHub Releases. This overrides the spec's "no network permission".
- `Update.kt`: GET `api.github.com/repos/linux-pilot/drobe/releases/latest` (HttpURLConnection + org.json, no new deps), compare tag with `versionName`, download the first `.apk` asset to `cache/updates/`, check SHA-256 against GitHub's `digest`, open the system installer (ACTION_VIEW + FileProvider). Android checks the signing key.
- Settings: "Check for updates" switch (on by default) + "Check now". Auto check at most once a day after a successful check; errors stay silent.
- Permissions added: INTERNET, REQUEST_INSTALL_PACKAGES. First update asks the user to allow installs from Drobe; Play Protect may ask to scan once.
- Device check: pass (emulator API 37: release-signed build labelled 0.9.0 found v1.0.0, downloaded, checksum ok, installer → updated to 1.0.0; Settings "Check now" works). 1.0.0 users have no updater, so they install 1.1.0 by hand once.

## Background removal and color names (2026-12-23, v1.2.0)
User asked for automatic background removal, finer color names, and typing a color name that is looked up online.
- Background: ML Kit subject segmentation (`play-services-mlkit-subject-segmentation` 16.0.0-beta1, the only version). On device, small APK cost. The model comes from Play services; the app requests it itself because it is not installed from the Play Store. If it fails or the phone is offline before the first download, the original photo is kept with a message.
- Cut-outs are trimmed, saved as WebP with transparency, and shown on a fixed light backdrop so black and white clothes both show in either theme. "Show background" swaps to the original until Save; Save deletes the other file.
- Color: Palette removed. Main color = the shade with the most look-alikes in OKLab, garment pixels only. Name = nearest of about 65 clothing colors in OKLab. Existing pieces get the new names automatically.
- Typed names: built-in list, then `api.color.pizza/v1/names/?name=`. It matches loosely, so only an exact name is applied; otherwise the user picks from 4 look-alikes or keeps the current color under that name. The typed name is stored in `Item.customName` (Room 1 to 2, auto migration).
- `proguard-rules.pro`: needed, or background removal fails in release builds only (R8 strips ML Kit's registrar constructors).
- Unsaved photos older than a day are deleted on start.
- Build+test: pass. Device check: pass on emulator API 37, debug and R8 release: update from the old version keeps its piece, olive on wood, gray on checked blanket, black on wood, dark theme, typo, unknown name, offline lookup.
- Not checked: photos of real clothes, the physical phone, a phone without Play services.

## Shortcut ledger (`/ponytail-debt`)
- `app/src/main/AndroidManifest.xml:12`, no backup/export. ceiling: uninstall deletes the wardrobe (Auto Backup only up to 25 MB). upgrade: add ZIP export in v2.
- `Alarm.kt:45`, inexact alarm. ceiling: can be some minutes late. upgrade: setExactAndAllowWhileIdle if users need the minute.

3 markers (the third, `Theme.kt` fonts, is at the end of this file), 0 with no trigger.

## Left for the user
- Repo made public on 2026-12-16 (user request).
- v1.0.0 released 2026-12-16. v1.1.0 (auto-update) released 2026-12-17, same key. At the user's request Claude made the signing key: `~/drobe-release.jks` (alias `drobe`), password in `~/drobe-release.pass` (both outside the repo, mode 600). Back up both: losing them means no updates to installed copies. Cert SHA-256 `6cb14a4969deaf838f7834a858181767765acb113cd08e8f511beec8d147a68e`.
- v1.2.0 released 2026-12-23, same key, signed on the Mac: the repo has no `DROBE_*` secrets yet, so the release workflow cannot sign. The version commit has `[skip ci]` to keep it from failing. To use the workflow, add the four secrets (README). Checked on emulator: public 1.1.0 with a piece, updated to 1.2.0.
- v1.2.1 released 2026-12-23, by hand like 1.2.0: the Settings text now lists everything Drobe goes online for.
- Not checked on the physical phone (PIN lock). 2026-12-17: at the user's request the debug copy (1 item) was uninstalled and signed 1.1.0 installed; it starts without a crash, flows not driven there.
- Not checked: a real camera photo (emulator camera only tested for cancel) and HEIC photos.
- `Theme.kt`, downloadable fonts. ceiling: without Google Play services (or before the first download) text uses the system font. upgrade: bundle the TTFs in `res/font`.
