# Auction balance check

**20,000 tournaments · 100,000 rounds · 1,000,000 items**

Does opening the first auction give a player an edge when both players use the same strategy? In this run, the opener won 75 more rounds than the other bidder. The mean scores were 80.48 and 80.51 out of 100. The results below use the deployed [on-device judge](../training/README.md).

| Round result | Catalog A | Catalog B | Total |
| --- | ---: | ---: | ---: |
| Opening player wins | 24,064 | 24,271 | 48,335 |
| Other player wins | 24,165 | 24,095 | 48,260 |
| Draws | 1,771 | 1,634 | 3,405 |
| Margin of 1–3 points | 10,466 | 9,868 | 20,334 |

Each tournament used five different categories. Player 1 won 9,461 tournaments, Player 2 won 9,408, and 1,131 ended level without a tiebreaker. The opener was drawn separately for each round.

## Method

The [simulation](../app/src/test/java/tr/muzayede/analysis/BalanceSimulation.kt) uses the same pool selection, auction engine, offline judge and tournament rules as the Android app. It schedules 10,000 tournaments for each catalog, so each category appears 476 or 477 times. The seed is `712367`. Both players start with 20 points and five slots.

Each bidder draws a private preference for the current item. Their spending limit depends on that preference, the remaining budget and the number of empty slots. Both have the same chance of spending everything on a favorite. Neither player sees future items or the judge’s item profiles.

| How the items changed hands | Items |
| --- | ---: |
| Sold at auction | 724,070 |
| Transferred automatically after a lineup filled | 268,640 |
| Allocated by the player with points left | 7,290 |
| Allocated by joint decision | 0 |

The simulation checked budgets, slot counts, alternating openers, unique items, free transfers, score bounds and series totals. These bidding policies never exhausted both budgets while both lineups still had room. Separate engine and device tests exercise that rule directly.

## Interpretation

This run shows little effect from opening order under the tested strategy. Results can differ with other bidding strategies. The simulation uses the same lineups used to train the deployed model. This run checks starting position and game mechanics. See the [separate held-out evaluation](../training/README.md) for prediction error. To evaluate whether players agree with the judge, use independent comparisons of anonymous lineups, with sides shuffled and a separate evaluation set.

## Reproduce

Run from the project root with JDK 17 and the Android SDK installed.

```powershell
$env:MUZAYEDE_SIMULATION = "1"
.\gradlew.bat testDebugUnitTest --tests tr.muzayede.analysis.BalanceSimulation --rerun-tasks
Remove-Item Env:MUZAYEDE_SIMULATION
```

On macOS or Linux, run `MUZAYEDE_SIMULATION=1 ./gradlew testDebugUnitTest --tests tr.muzayede.analysis.BalanceSimulation --rerun-tasks`.

The report directory is `app/build/reports/simulation/`. It contains `aggregate.csv` with catalog A (`tr`), catalog B (`en`) and overall results, and `categories.csv` with a row for each of the 210 categories.
