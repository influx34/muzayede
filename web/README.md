# Müzayede on the web

Open [Play](https://influx34.github.io/muzayede/) to play on one screen with two people. On iPhone, open the page in Safari, tap Share, choose **Add to Home Screen**, enable **Open as Web App** if shown and tap **Add**. Launch the new icon once while online. Check **Settings → Ready to play offline** before disconnecting. Saved games belong to this browser or installed web app on this device. Clearing website data can remove them.

The web app uses the same Kotlin engine, trained model and catalogs as Android and desktop. The mobile interface runs as HTML, CSS and browser JavaScript. Custom games take a manual list. Nothing about bids, names, games or lineup preferences gets uploaded.

Updates download in the background while you are online. The game applies an update on the main menu, so a new release won't interrupt a bid, a transfer or a partially filled form. You can also use **Settings → Check for updates**. If a previous release lacks this button, [open the updater](https://influx34.github.io/muzayede/update.html) in the same browser. For an older Home Screen installation, reopen it online after the download. Keep your website data to preserve saved games.

Choose **New tournament** and set 2–99 rounds in the category panel. The default is five. Each win adds one point. A draw adds none. The final standings appear after the last round. If the scores are level, **Break the tie** starts one optional extra round. A second draw ends the tournament in a tie. The app saves progress locally and keeps completed rounds when you end a tournament early.

Music begins on the first interaction and pauses in the background. Use the speaker during a match to adjust music and sound effects independently. The volume button on the main menu mutes both and restores the previous mix. The offline cache includes all three audio tracks.

## Local preview

From the project root, with JDK 17 and Node.js 22 or later:

```sh
./gradlew :shared:compileProductionExecutableKotlinJs
node scripts/web.mjs
node scripts/web-test.mjs
```

Serve `build/site` through a loopback HTTP server for development or HTTPS for deployment. Opening individual files from disk cannot install the offline cache. The web test replays the same 420 lineup checks as the JVM suite and exercises auctions, free transfers and custom lists.

To test updates, use a checkout with the 1.3.0 release history, install `playwright-core` with Chromium and WebKit, then run `node scripts/web-update-test.mjs`. The test opens two tabs on a loopback server, upgrades a cached game, rejects a mismatched audio file and resumes an auction offline. Set `CHROME_PATH` to use an existing Chrome installation.
