<img align="right" src="docs/muzayede.svg" width="104" alt="Müzayede gavel">

# Müzayede

**Two players. One phone. Ten hidden items.**

Would you spend your last point on pancakes? If you do, your opponent gets to decide whether barbecue ribs belong on your breakfast menu.

<a href="https://github.com/influx34/muzayede/releases/latest/download/Muzayede-Android-debug.apk"><img src="docs/download.svg" width="132" height="34" align="middle" alt="Download"></a> &nbsp; Android 8.0+ &nbsp; · &nbsp; [Release notes](https://github.com/influx34/muzayede/releases/latest) &nbsp; · &nbsp; [Balance report](docs/balance.md)

<br clear="right">

<p align="center">
  <img src="docs/home.png" width="31%" alt="Home screen with game and tournament modes">
  <img src="docs/auction.png" width="31%" alt="A breakfast auction with a live bid and two lineups">
  <img src="docs/results.png" width="31%" alt="The on-device judge compares two breakfast menus across four criteria">
</p>

## Play a round

1. **Pick a category.** Draft a soccer squad, pack for a road trip or choose a crew for a starship. Each player starts with 20 points and five slots by default. Both settings are adjustable.
2. **Take turns bidding.** The first bidder is drawn at random. The opener alternates with each item. Bids start at one point and must beat the current offer by at least one.
3. **Close the sale.** Tap **SELL** after any valid bid. Only the winner pays. The item moves into the winner’s lineup, then the next item appears.
4. **Watch your budget.** When one player runs out of points, the other can take each item for one point or give it away for free. If both run out, decide together.
5. **Fill both lineups.** As soon as one lineup is full, all remaining items automatically go to the other player for free, one at a time. This takes priority over the budget rule.
6. **Compare scores.** Each lineup earns up to 100 points across four category-specific criteria. Share the scorecard or start another round.

In **New tournament**, each round win adds one point to the series. Draws award no points. End the series at any time to count completed rounds, or play a tiebreaker if the score is level.

## Catalogs and judging

**Settings → Game language** switches the interface and the active catalog together. Each of the two catalogs contains 105 categories with 32 entries each, for a total of 6,720 entries. Search, browse or roll for a random category. You can also write a custom list.

Each draw favors items that did not appear the last time you played that category. Once the first item appears, the entire pool is fixed. Changing languages keeps saved rounds intact.

The **on-device judge** scores all 210 built-in categories without an internet connection. Its [66 KiB scoring model](training/README.md) learned from 200,000 simulated lineups. It predicts points for each criterion from the picks and the mix of roles they fill. Bids, budgets, player names and prior wins never enter the model.

Everyone plays with the same built-in judge. Feedback uses local phrases tied to the category and strongest pick. Custom lists use a separate word game based on shared sounds, vocabulary and initials. Saved results retain their original scores.

The [optional generator](moderator/README.md) can fill an empty custom list through a server you configure. It receives only the category title, language and requested item count. All judging stays on your device. No provider key ships in the app.

## Install and save

Download the signed debug APK above and open it on Android 8.0 or later. If Android requests permission to install from the downloading app, you can turn that permission off again after installation. The release page includes the SHA-256 digest.

The game requires no account. SQLite stores the active match, hidden pool, bids, transfer progress and history on the device. DataStore saves language, sound and the optional server address. Leaving that address empty keeps gameplay offline. Clearing app data removes local saves.

## Build and test

Open the repository root in Android Studio, or use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` or configure `sdk.dir` in a local `local.properties`.

```sh
./gradlew testDebugUnitTest assembleDebug lintDebug
./gradlew connectedDebugAndroidTest
node moderator/server.test.mjs
```

On Windows use `.\gradlew.bat`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Run device tests on a dedicated emulator because they create games and tournament records. The server tests run on Node.js 22+ with a local mock provider.

The [balance check](docs/balance.md) runs 20,000 five-round tournaments using the production engine and offline judge. It reports win rates, ties, margins and how each item changed hands.

### Project layout

| Directory under `app/src/main` | Responsibility |
| --- | --- |
| [engine](app/src/main/java/tr/muzayede/engine) | Pure Kotlin auction rules, immutable game state and tournaments |
| [ui](app/src/main/java/tr/muzayede/ui) | Jetpack Compose, Material 3, animation and a ViewModel exposing StateFlow |
| [data](app/src/main/java/tr/muzayede/data) | SQLite transactions and DataStore preferences |
| [judge](app/src/main/java/tr/muzayede/judge) | Draw logic, offline scoring and the HTTPS client |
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
