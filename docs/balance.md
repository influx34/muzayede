# What decides a round?

## Reveal order

The game samples a set before the first bid, checks that set without using either player's identity, then shuffles the entire pool. The starter is drawn separately. A saved match keeps its original order, including any pending free transfers. A repeat position is possible by chance.

The [draw test](../shared/src/jvmTest/kotlin/tr/muzayede/judge/DrawTest.kt) generated 1,000 five-slot pools for each of the 210 categories. Every one of the 6,720 catalog entries appeared at each of the ten positions at least once. All ten-item pools contained two or three fourth-group items. “Wildcard” refers to this group for analysis only.

| Position | Wildcards in 210,000 pools | Share |
| ---: | ---: | ---: |
| 1 | 52,867 | 25.17% |
| 2 | 52,494 | 25.00% |
| 3 | 52,471 | 24.99% |
| 4 | 52,426 | 24.96% |
| 5 | 52,906 | 25.19% |
| 6 | 52,513 | 25.01% |
| 7 | 52,612 | 25.05% |
| 8 | 52,614 | 25.05% |
| 9 | 52,872 | 25.18% |
| 10 | 52,679 | 25.09% |

The [position counts](positions.csv) include each category and position. For the breakfast category, wildcards appeared fifth in 254 out of 1,000 draws.

## Small pools

The [pool check](../shared/src/commonMain/kotlin/tr/muzayede/judge/FairDraw.kt) uses the same model and rounding as the final scorecard. It runs before a game starts, for built-in categories with a compatible bundled model.

- **One slot** gives each player a single item. There is no other slot to offset its impact.
- **Two slots** give three possible splits of four items. If all three splits have a winner, one item always wins or always loses. The sampler accepts pools with one tied split and two decisive ones. Every item can avoid defeat. Some can only draw or lose. The sampler can also draw pairs from two groups.
- **Three to ten slots** require a winning and losing example for every individual pick. The game checks plausible splits with single swaps and redraws if it cannot prove both outcomes. It never assigns a lineup to either player. Bidding, forced transfers, other picks and budget constraints can still limit what a player can achieve.

This check makes no promises about combinations of two or more picks. The [category review](wildcards.md) examines that distinction. Avoiding repeats takes priority among ordinary draws. After 96 failed attempts, a tested backup set can reuse items. The reveal order is still shuffled. Custom lists and old saves keep their own pools.

## Auction simulation

The [simulation](../app/src/test/java/tr/muzayede/analysis/BalanceSimulation.kt) ran 10,000 five-round tournaments per catalog using the production sampler, auction engine and judge. A round used 20 points, five slots, a randomly chosen opener and a unique category in that tournament. A shuffled schedule covered each category 476 or 477 times. The two bidding policies were identical and had no knowledge of future picks, grouping or model weights.

| Round result | Catalog A | Catalog B | Total |
| --- | ---: | ---: | ---: |
| Opening player wins | 23,737 | 23,865 | 47,602 |
| Other player wins | 23,875 | 23,883 | 47,758 |
| Draws | 2,388 | 2,252 | 4,640 |
| Margin of 1–3 points | 13,874 | 12,835 | 26,709 |

The mean opener score was 80.45 and the other player averaged 80.47. Seat one won 9,389 tournaments and seat two won 9,188. Another 1,423 ended level. Of one million items, 724,070 were sold, 268,640 moved automatically after a lineup filled, and 7,290 were assigned by the player with points left. These bidders did not both exhaust their budgets with open slots. Engine and device tests cover that branch.

[Round totals by category](rounds.csv) reflect these specific policies. They cannot establish human preferences. The [training report](../training/README.md) separately uses a frozen schedule to compare models on identical lineups.

## Reproduce

Run from the root with JDK 17 and the Android SDK. Set the same environment variables on other shells and use `./gradlew`.

```powershell
$env:MUZAYEDE_DRAW_AUDIT = "1"
$env:MUZAYEDE_SIMULATION = "live"
.\gradlew.bat :shared:jvmTest :app:testDebugUnitTest
node training/wildcards.mjs --live --replay
Remove-Item Env:MUZAYEDE_DRAW_AUDIT
Remove-Item Env:MUZAYEDE_SIMULATION
```

Outputs appear in `shared/build/reports/positions.csv` and `app/build/reports/live/`. For historical training inputs, use `MUZAYEDE_SIMULATION=1` instead. The live and historical reports use separate directories.
