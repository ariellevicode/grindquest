# grindquest

Healthy habits as a quest, on your phone, your watch and your PC.

**What it does:** water and supplements in one tap, reminders to drink that spread a day's water evenly, steps and sleep from Samsung Health, and three looks to switch between: Trail, Scoreboard and Day line.

**Workouts:** make routines, log sets on the phone, the watch or the PC, and see what you lifted last time for each set. A rest timer starts after every set and tells you when it's over. A finished workout counts toward the week's exercise goal. It all works offline, and phone and watch show the same workout. The two routines that come with it are examples to start from.

**Food:** log what you eat against your own goals for calories, protein, carbs and fat. On the phone, scan a barcode; on the phone and the PC, search about 4,600 foods in Hebrew and English. When a product isn't found, type its label in once and it's kept with its barcode. Save foods you eat together as a meal and log it in one tap, on the watch too. The goals that come with it are examples: set your own in Settings.

On the watch, swipe up: water first, then the workout, then food, then steps, sleep and supplements.

## 1. Your own signing key, once

Do this before the first install. Android only installs an update over an app that was signed with the same key. The key is made on your own PC and stored as a GitHub secret, never in this repository. Paste this in PowerShell and follow what it says:

```powershell
irm https://raw.githubusercontent.com/ariellevicode/grindquest/main/tools/make-signing-key.ps1 | iex
```

Then make a build that uses it: open [Build](https://github.com/ariellevicode/grindquest/actions/workflows/build.yml), press **Run workflow** twice, and wait for the green tick.

Without your key every build gets a throwaway one, and a newer version can only be installed after removing the old one, which removes its data too.

## 2. Install

Open the newest green run of [Build on main](https://github.com/ariellevicode/grindquest/actions/workflows/build.yml?query=branch%3Amain) while signed in to GitHub. The files are at the bottom of its page, under Artifacts.

| File | For | How |
| --- | --- | --- |
| `grindquest-phone.apk` | Android phone, Android 9 or newer | Open the page on the phone, download it, tap it, and allow installing from the browser when asked. |
| `grindquest-watch.apk` | Watch with Wear OS 3 or newer (Galaxy Watch 4 and later) | Download it on the PC and run the line below. |
| `grindquest-pc.msi` | Windows 10 or 11 | Double-click it. Windows warns about an unknown publisher: More info, Run anyway. |

For the watch, paste this in PowerShell on the PC and follow what it says:

```powershell
irm https://raw.githubusercontent.com/ariellevicode/grindquest/main/tools/install-watch.ps1 | iex
```

**Steps and sleep:** in Samsung Health on the phone, open Settings, Health Connect, and allow steps and sleep. Then press Connect in grindquest's Settings.

**Barcodes:** the camera is used only while you scan, and its picture never leaves the phone.

## Where the food data comes from

| What | Source | What is sent |
| --- | --- | --- |
| Foods by name | The nutrition database of Israel's Ministry of Health, from [data.gov.il](https://data.gov.il) | Nothing about you. The whole list is fetched once and searched on the device. |
| Products by barcode | [Open Food Facts](https://world.openfoodfacts.org), under the [Open Database License](https://opendatacommons.org/licenses/odbl/1-0/) | Only the barcode's number. |

Open Food Facts is filled in by volunteers and knows only part of what Israeli shops sell, so expect to type in some labels. Neither list is part of this repository.

## How it's built

| Module | What it is |
| --- | --- |
| `core` | Everything the app knows and decides, without a screen: logging, the water plan, workouts, food, sleep, sync. Tested. |
| `ui` | All screens in all three looks, shared by the phone, the watch and the PC. |
| `android-common` | What phone and watch share: storage, their direct sync and the rest alarm. |
| `phone`, `watch`, `desktop` | One small app each. |

Everything is stored on the device itself. Phone and watch keep each other up to date directly. The PC keeps its own data for now: an online store plugs in as another `SyncPeer`.

Look and colours are described in [docs/design/themes.md](docs/design/themes.md).

```
./gradlew :core:test            tests, no Android needed
./gradlew :ui:desktopTest       whole workouts and a day of food, on every screen in every look
./gradlew :desktop:run          the PC app
./gradlew :phone:assembleRelease :watch:assembleRelease
```
