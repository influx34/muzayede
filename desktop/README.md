# Müzayede for desktop

Windows and macOS use the JVM target of the same Kotlin Multiplatform engine as Android. The desktop app compiles the shared Compose screens, state controller and session models directly. Each build generates typed labels and plural forms from the two Android string catalogs. A desktop-specific host supplies the window, keyboard handling, clipboard, audio output and save file.

## Controls

| Key | Action |
| --- | --- |
| ↑ or ↓ | Adjust the bid by one point |
| Enter | Place the selected bid |
| S | Sell to the highest bidder, once a bid exists |
| Esc | Leave full screen or go back |
| F11 | Toggle full screen |

Click the scorecard's share icon to copy both lineups and scores to the clipboard. Wide windows place the two players on opposite sides of the auction stage. Smaller windows switch to a stacked layout.

## Play and build

Use JDK 17 and the Gradle wrapper at the repository root. The desktop build bundles the game catalogs, judge, gavel sound and a private Java runtime in its installable packages.

```sh
./gradlew :desktop:test :desktop:run
```

- On Windows use `gradlew.bat :desktop:packageMsi` or `gradlew.bat :desktop:packageExe`.
- On macOS use `./gradlew :desktop:packageDmg`. Build on the target architecture.
- Find the packages in `desktop/build/compose/binaries/main/` under the relevant format.

The desktop tests verify save and resume, history, tournament completion, settings, both languages and offscreen rendering at two window widths. The rendering checks write PNG previews to `desktop/build/reports/ui/`.

## Local data

Windows uses `%LOCALAPPDATA%\Muzayede\game-v1.json`. macOS uses `~/Library/Application Support/Muzayede/game-v1.json`. This private game file includes the hidden draw and transfer progress. Keep it off screen during a game. The active session and results update together. A stale second window cannot overwrite a newer save. Close the older window and reopen the app to load the latest state.
