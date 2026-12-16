# Drobe: Build Spec

## Name
App name: **Drobe**. Package: `io.github.linuxpilot.drobe`. Use "Drobe" for the launcher label, project name, theme and README.

## Goal
Drobe is a free, open-source Android app. The user photographs clothes. The app finds the color, stores the item, and suggests outfits. It works offline, with no account and no API key.

## Rules for the coding agent
- Write the minimum code that works. No unrequested abstractions.
- One Gradle module. No DI framework. No network permission.
- Mark each intentional shortcut with a `ponytail:` comment (limit and upgrade path).
- Build one phase at a time. Verify each phase, then continue (see `CLAUDE.md`).

## Stack
| Need | Use |
|---|---|
| Language, UI | Kotlin, Jetpack Compose, Material 3 |
| Min SDK | 28 |
| Database | Room |
| Take photo | `ActivityResultContracts.TakePicture` + `FileProvider` (no CameraX) |
| Pick photo | Android Photo Picker |
| Color | `androidx.palette`, `ColorUtils.colorToHSL` |
| Images in UI | Coil |
| Morning alert | `AlarmManager` (inexact) + notification |

Use the latest stable versions.

## Data
- `Item(id, photoPath, category: TOP|BOTTOM|SHOES, colorArgb, createdAt)`
- `Outfit(id, topId, bottomId, shoesId?, saved)`
- `WearLog(id, topId, bottomId, shoesId?, date)`

Photos: resize to 1280 px (long side), save as JPEG in `filesDir`. Store only the path in Room.

## Screens
1. **Today:** 3 suggestions, "Wear this", "Show others".
2. **Wardrobe:** grid, filter by category, add, edit, delete (ask to confirm).
3. **Add item:** photo, detected color, category chips, Save.
4. **Pair:** user selects top, bottom, shoes. Show score and reason. Save.
5. **History:** date and outfit.
6. **Settings:** alert time, alert on/off.

## Color detection
1. Decode with `ImageDecoder`, downsample, set software allocator.
2. Crop the center 50%.
3. Run Palette with **`clearFilters()`**. The default filter removes near-white and near-black.
4. Take the swatch with the largest population.
5. Show the color. The user can tap the photo to pick a different point (average a 9x9 area).

Tip to show in the app: take photos in daylight, on a plain background.

`ponytail:` center crop, no background removal. If results are bad, add on-device segmentation.

## Harmony rules
Pure Kotlin function with HSL input: `score(top, bottom): Pair<Int, String>` (score, reason).

**Neutral** if one is true:
- L < 0.18, or L > 0.85, or S < 0.15
- Navy: H 200–250 and L < 0.35
- Denim: H 200–230 and S < 0.55
- Beige/khaki: H 25–55, S < 0.50, L > 0.50

`d` = shortest hue distance (0–180). `dL` = absolute lightness difference. Use the first rule that matches.

| # | Condition | Score | Reason |
|---|---|---|---|
| 1 | Both neutral, dL ≥ 0.30 | 95 | Classic contrast |
| 2 | Both neutral | 70 | Soft neutral |
| 3 | One neutral, dL ≥ 0.30 | 90 | Neutral base, strong contrast |
| 4 | One neutral | 80 | Neutral base |
| 5 | d ≤ 15, dL ≥ 0.20 | 85 | One color, two shades |
| 6 | d ≤ 15 | 50 | Too similar |
| 7 | d ≤ 45 | 75 | Neighbor colors |
| 8 | d ≥ 150 | 70 | Opposite colors |
| 9 | d ≥ 105 | 60 | Bold mix |
| 10 | Other | 35 | Colors can clash |

## Suggestions
1. Score all TOP + BOTTOM pairs.
2. Remove pairs worn in the last 7 days. If none remain, ignore this filter.
3. Subtract 10 for each item worn yesterday.
4. Sort by score. Break ties with a random seed from the date (same list all day).
5. Show the top 3. For shoes, select the best score against the bottom.
6. If there is no top or no bottom, show "Add clothes".

## Wear history
"Wear this" writes one `WearLog` for today. A second tap on the same day replaces it.

## Morning notification
- Default 07:00. The user can change it.
- Ask for `POST_NOTIFICATIONS` (Android 13+). If denied, the app still works.
- Schedule the next alarm after each alarm, after reboot, and after a time change.
- Tap opens Today.

`ponytail:` inexact alarm, can be some minutes late. Use exact alarm only if necessary.

## Errors and safety
- Camera cancel or decode failure: show a message, save nothing.
- Delete item: delete the photo file and the outfits that use it. Keep history, show "Deleted item".
- No destructive Room migration.
- Add content descriptions. Show color names with color swatches.

`ponytail:` no backup in v1. Uninstall deletes the wardrobe. Add ZIP export in v2.

## Test
One file, `HarmonyTest.kt` (JUnit). Values are (H, S, L).

| Top | Bottom | Score |
|---|---|---|
| white (0, 0, 0.97) | navy (220, 0.6, 0.2) | 95 |
| white | red (0, 0.8, 0.5) | 90 |
| white | white | 70 |
| (350, 0.8, 0.5) | (20, 0.8, 0.5) | 75 |
| red | green (120, 0.8, 0.5) | 60 |
| red | (90, 0.8, 0.5) | 35 |

## Phases
| Phase | Work | Done when |
|---|---|---|
| 1 | Project, Room, Wardrobe, Add item | Item stays after restart |
| 2 | Color detection | White, black, navy, red shirts give correct color |
| 3 | Harmony + test, Pair | Test passes |
| 4 | Today, History | Worn pair does not come back next day |
| 5 | Notification | Alert shows after reboot |
| 6 | Release | Signed APK on GitHub Releases |

## Release
MIT license. README with screenshots. Do not commit the keystore or passwords.