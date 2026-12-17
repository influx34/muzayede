# Auction balance check

**10,000 tournaments · 50,000 rounds · 500,000 items**

Does opening the first auction give a player an edge when both players use the same strategy? In this run, the opener won six more rounds than the other bidder. Their mean scores were within 0.014 points of each other on a 100-point scale.

| Round result | Catalog A | Catalog B | Total |
| --- | ---: | ---: | ---: |
| Opening player wins | 12,223 | 12,284 | 24,507 |
| Other player wins | 12,292 | 12,209 | 24,501 |
| Draws | 485 | 507 | 992 |
| Margin of 1–3 points | 4,075 | 4,231 | 8,306 |

Each tournament used five different categories. Player 1 won 4,825 tournaments, Player 2 won 4,839, and 336 ended level without a tiebreaker. The opener was drawn separately for each round.

## Method

The [simulation](../app/src/test/java/tr/muzayede/analysis/BalanceSimulation.kt) uses the same pool selection, auction engine, offline judge and tournament rules as the Android app. It schedules 5,000 tournaments for each catalog, so each category appears 238 or 239 times. The seed is `712367`. Both players start with 20 points and five slots.

Each bidder draws a private preference for the current item. Their spending limit depends on that preference, the remaining budget and the number of empty slots. Both have the same chance of spending everything on a favorite. Neither player sees future items or the judge’s item profiles.

| How the items changed hands | Items |
| --- | ---: |
| Sold at auction | 361,848 |
| Transferred automatically after a lineup filled | 134,533 |
| Allocated by the player with points left | 3,619 |
| Allocated by joint decision | 0 |

The simulation checked budgets, slot counts, alternating openers, unique items, free transfers, score bounds and series totals. These bidding policies never exhausted both budgets while both lineups still had room. Separate engine and device tests exercise that rule directly.

## Interpretation

This run shows little effect from opening order under the tested strategy. Results can differ with other bidding strategies. The scores come from the built-in rules. To evaluate whether players agree with the judge, use independent comparisons of anonymous lineups, with sides shuffled and a separate evaluation set.

## Reproduce

Run from the project root with JDK 17 and the Android SDK installed.

```powershell
$env:MUZAYEDE_SIMULATION = "1"
.\gradlew.bat testDebugUnitTest --tests tr.muzayede.analysis.BalanceSimulation --rerun-tasks
Remove-Item Env:MUZAYEDE_SIMULATION
```

On macOS or Linux, run `MUZAYEDE_SIMULATION=1 ./gradlew testDebugUnitTest --tests tr.muzayede.analysis.BalanceSimulation --rerun-tasks`.

The report directory is `app/build/reports/simulation/`. It contains `aggregate.csv` with catalog A (`tr`), catalog B (`en`) and overall results, and `categories.csv` with a row for each of the 210 categories.
