<img align="right" src="docs/muzayede.svg" width="104" alt="Müzayede gavel">

# Müzayede

**Two players. One screen. Ten hidden items.**

Would you spend your last point on pancakes? If you do, your opponent gets to decide whether barbecue ribs belong on your breakfast menu.

<a href="https://influx34.github.io/muzayede/"><img src="docs/play.svg" width="132" height="34" align="middle" alt="Play"></a> &nbsp; [Download](https://github.com/influx34/muzayede/releases/latest) &nbsp; · &nbsp; [Balance report](docs/balance.md) · [Judge audit](docs/wildcards.md)

<br clear="right">

<p align="center">
  <img src="docs/home.png" width="31%" alt="Home screen with game and tournament modes">
  <img src="docs/auction.png" width="31%" alt="A breakfast auction with a live bid and two lineups">
  <img src="docs/results.png" width="31%" alt="The on-device judge compares two breakfast menus across four criteria">
</p>

## Choose your screen

| Platform | Get the game |
| --- | --- |
| iPhone and modern browsers | [Play](https://influx34.github.io/muzayede/) · [Add to Home Screen](web/README.md) |
| Windows x64 | [Installer](https://github.com/influx34/muzayede/releases/latest/download/Muzayede-Windows-x64.exe) · [Controls](desktop/README.md) |
| macOS | [Apple silicon](https://github.com/influx34/muzayede/releases/latest/download/Muzayede-macOS-arm64.dmg) · [Intel](https://github.com/influx34/muzayede/releases/latest/download/Muzayede-macOS-x64.dmg) |
| Android 8.0+ | [Signed release APK](https://github.com/influx34/muzayede/releases/latest/download/Muzayede-Android-release.apk) · [Update an existing debug install](https://github.com/influx34/muzayede/releases/latest/download/Muzayede-Android-debug.apk) |

Desktop builds bundle their Java runtime. These builds have no publisher certificate or Apple notarization. The [release page](https://github.com/influx34/muzayede/releases/latest) has checksums for all packages.

On iPhone, open the game in Safari, select **Share → Add to Home Screen** and open it once from the new icon while online. Check **Settings** for offline readiness and updates. Saves stay on the device and in the app or browser you used. If you still see an older interface, [update the web game](https://influx34.github.io/muzayede/update.html) without clearing your saves.

![The desktop auction with keyboard controls and side-by-side player cards](docs/desktop.png)

## Play a round

1. **Pick a category.** Draft a soccer squad, pack for a road trip or choose a crew for a starship. Each player starts with 20 points and five slots by default. Both settings are adjustable.
2. **Take turns bidding.** The first bidder is drawn at random. The opener alternates with each item. Bids start at one point and must beat the current offer by at least one.
3. **Close the sale.** Tap **SELL** after any valid bid. Only the winner pays. The item moves into the winner’s lineup, then the next item appears.
4. **Watch your budget.** When one player runs out of points, the other can take each item for one point or give it away for free. If both run out, decide together.
5. **Fill both lineups.** As soon as one lineup is full, all remaining items automatically go to the other player for free, one at a time. This takes priority over the budget rule.
6. **Compare scores.** Each lineup earns up to 100 points across four category-specific criteria. Share the scorecard or start another round.

In **New tournament**, choose 2–99 rounds (default 5). Each win adds one point to the series. Draws award no points. You can stop early and count completed rounds. If the series is tied after the scheduled rounds, play one optional tiebreaker or finish tied. If the extra round ends in a draw, the series ends in a tie.

Use the **speaker** at the top right during a match to switch the music or effects on and off without leaving the auction. An automatic transfer already in flight can land, then the next item waits for the panel to close. The home speaker mutes and restores your mix. Each paid sale gets one gavel strike, and a short fanfare announces the winner. The original 140 BPM track loops every 48 seconds. In a browser, music starts after the first interaction. To regenerate the audio, run `node scripts/audio.mjs`.

## Catalogs and judging

**Settings → Game language** switches the interface and the active catalog together. Each of the two catalogs contains 105 categories with 32 entries each, for a total of 6,720 entries. Search, browse or roll for a random category. You can also write a custom list.

The game checks multi-slot preset pools for individual picks that would force a defeat, then shuffles the entire pool. Every position is open to every kind of pick. See [how small rounds work](docs/balance.md#small-pools). Each draw favors items that did not appear the last time you played that category. Once the first item appears, the entire pool is fixed. Changing languages keeps saved rounds intact.

The **on-device judge** scores all 210 built-in categories without an internet connection. Its [66 KiB scoring model](training/README.md) learned from 200,000 simulated lineups. It predicts points for each criterion from the picks and the mix of roles they fill. Bids, budgets, player names and prior wins never enter the model.

Everyone plays with the same built-in judge. Each scorecard lists the strongest and weakest criteria based on the fraction of available points earned. Custom lists use a separate word game based on shared sounds, vocabulary and initials. Saved results retain their original scores.

On Android and desktop, the [optional generator](moderator/README.md) can fill an empty custom list through a server you configure. It receives only the category title, language and requested item count. All judging stays on your device. No provider key ships in the app.

## Install and save

For a new Android installation, download the signed release APK. For an existing debug installation, use the debug update to retain your saves. Android blocks in-place updates between these two signatures. Uninstalling the old build erases its local saves. The release page includes SHA-256 checksums.

[Privacy](https://influx34.github.io/muzayede/privacy.html) · [Windows MSIX packaging](desktop/store/README.md) · [Support](https://github.com/influx34/muzayede/issues)

The game requires no account. On Android, SQLite stores the active match, hidden pool, bids, transfer progress and history on the device. Android DataStore saves language, sound and the optional server address. Leaving that address empty keeps gameplay offline. Clearing app data removes local saves.

## Build and test

The Kotlin Multiplatform module shares the auction engine, pool checks, catalogs and scoring logic between the JVM and JavaScript clients. The mobile web app uses a lightweight HTML interface. Android and desktop compile the same Compose screens.

Open the repository root in Android Studio, or use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` or configure `sdk.dir` in a local `local.properties`.

```sh
./gradlew :shared:jvmTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
./gradlew :desktop:test :desktop:run
./gradlew :shared:compileProductionExecutableKotlinJs
node scripts/web.mjs
node scripts/web-test.mjs
./gradlew connectedDebugAndroidTest
node moderator/server.test.mjs
```

On Windows use `.\gradlew.bat`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Run device tests on a dedicated emulator because they create games and tournament records. The server tests run on Node.js 22+ with a local mock provider.

The [balance check](docs/balance.md) runs 20,000 five-round tournaments using the production engine and offline judge. It reports win rates, ties, margins and how each item changed hands.

### Project layout

| Module | Responsibility |
| --- | --- |
| [engine](shared/src/commonMain/kotlin/tr/muzayede/engine) | Pure Kotlin auction rules, immutable game state and tournaments |
| [desktop](desktop) | Desktop host, storage, audio and packaging |
| [web](web) | Installable offline web client |
| [ui](app/src/main/java/tr/muzayede/ui) | Jetpack Compose, Material 3, animation and a ViewModel exposing StateFlow |
| [data](app/src/main/java/tr/muzayede/data) | SQLite transactions and DataStore preferences |
| [judge](shared/src/commonMain/kotlin/tr/muzayede/judge) | Pool generation, offline judge and model reader |
| [assets](app/src/main/assets) | Built-in catalogs and weighted criteria |

### Release signing

Use **Build → Generate Signed Bundle / APK** in Android Studio to create a private keystore. For a command-line release, create a local `keystore.properties` in the project root. Git ignores this file.

```properties
storeFile=/absolute/path/to/muzayede.jks
storePassword=REPLACE_LOCALLY
keyAlias=muzayede
keyPassword=REPLACE_LOCALLY
```

Run `./gradlew assembleRelease`. Without signing properties, the output is `app/build/outputs/apk/release/app-release-unsigned.apk`. Keep signing keys and passwords private. Android updates require a compatible signing key. Uninstalling the existing app to switch signatures removes its local data.
