# On-device judge

Müzayede ships a compact regression model for the 210 built-in categories. It computes four scores from the completed lineup. The game rounds the total once and assigns outstanding points to the largest fractional remainders to determine the result. The scorecard highlights the highest and lowest fractions of available points. Saved games use their original scores.

## How the labels were made

The engine played 10,000 five-round tournaments per catalog. This produced 100,000 pairs of five-item lineups. The [simulation](../app/src/test/java/tr/muzayede/analysis/BalanceSimulation.kt) uses a frozen draw schedule for training to preserve the identities of the reviewed lineups. It exports only the catalog, a tournament index, a category index and two sorted lists of item indices. Separate [balance checks](../docs/balance.md) cover gameplay.

AI reviewers received shuffled item names, category titles and criterion names. They rated every item against four criteria on a 0–9 scale and assigned a role within its category. Reviewers rated the items without seeing old scores, draw tiers or tournament results. The [annotations](ratings.json) cover 6,720 entries. Each five-character code contains the four marks and one category-local role. Within a category the codes follow the item names sorted in UTF-16 order.

A separate scoring rule combines those annotations into synthetic lineup targets. It uses average ratings with adjustments for the strongest and weakest picks. Variety criteria also reward distinct roles. Balance criteria put extra weight on the weakest pick and how well the team covers different roles. The [trainer](fit.mjs) gives the exact coefficients for standard (`s`), variety (`v`) and balance (`b`) criteria. This produces 200,000 training examples without individually prompting a language model on each lineup.

## Learning from full lineups

The second training stage uses [630 direct comparisons](calibration.csv). AI reviewers saw each lineup as a set of five items. They rated the two lineups out of 100. In total, 1,260 direct scores inform calibration. The calibrated model learns from both individual scores and the difference between paired scores.

Calibration uses the first stage's four predictions, role coverage and repetition. Version 1.2.0 also used draw group proportions. The [category audit](../docs/wildcards.md) found that group membership could overpower the item ratings, even for two items with the same role. The current trainer omits these features. The draw still affects which lineups occur in the simulation. The trainer uses no past judge scores or game outcomes as targets. It folds the adjustment into each category’s coefficients.

## Evaluation

We reserved the last 1,000 tournaments in each catalog. Any match with an identical lineup in the same category on both sides of the split was excluded from fitting. This removed 97 training matches and one of the 630 calibration pairs from the evaluation fit. All 210 [evaluation matches](evaluation.csv) came from the reserved tournaments, one per category. Their 420 scores were assigned directly by AI reviewers who received the lineups, category title and criteria without access to model predictions. Every method was compared on those same examples.

| Compared to direct reviews | Original rules | First stage | 1.2.0 | Current |
| --- | ---: | ---: | ---: | ---: |
| Mean absolute error out of 100 | 11.43 | 6.04 | 5.58 | 6.10 |
| Same outcome, catalog A | 77 / 105 | 84 / 105 | 88 / 105 | 85 / 105 |
| Same outcome, catalog B | 79 / 105 | 83 / 105 | 86 / 105 | 90 / 105 |
| Same outcome, both catalogs | 156 / 210 | 167 / 210 | 174 / 210 | 175 / 210 |

The current model matched 111 of 115 decisions where the review margin was at least ten points and 64 of 95 when the margin was smaller. Version 1.2.0 matched 113 and 61 respectively. A draw counts as agreement only if both methods give a draw. The same AI review set was consulted while comparing candidate changes. A one-match difference on this small, reused sample provides little evidence about human preferences. The larger point error is a trade-off for much better consistency with the individual ratings.

After evaluation, the final model was refitted using all 200,000 synthetic examples and all 630 calibration pairs. The independent evaluation ratings remain excluded. The game supports one to ten slots per player. Five slots were used for training and evaluation. Other lineup sizes use normalized features and are covered by software tests only.

## Runtime

A multi-output ridge regression for each category uses 32 normalized item counts and two role features. Each of the four outputs has 34 coefficients, quantized to signed 16-bit integers at a scale of 8,192. The [Kotlin evaluator](../shared/src/commonMain/kotlin/tr/muzayede/judge/LineupModel.kt) uses the same feature order and rounding as the trainer.

The 67,238-byte asset contains a format version, category fingerprints, role indices, fitted weights and a digest. No training matches ship in the APK. A mismatch in the item names, language or criteria makes the game use the local rules for both sides. Custom lists use a local fallback because their items have no learned IDs. An optional online service can generate a custom pool. It cannot judge a round. Player names, position, bid amounts, points left and prior wins are excluded from the input.

## Reproduce

Run with Node.js 22+, JDK 17 and the Android SDK from the repository root.

```powershell
$env:MUZAYEDE_SIMULATION = "1"
.\gradlew.bat testDebugUnitTest --tests tr.muzayede.analysis.BalanceSimulation --rerun-tasks
node training/fit.mjs
node training/compare.mjs
node training/audit.mjs
node training/wildcards.mjs --replay
Remove-Item Env:MUZAYEDE_SIMULATION
```

On macOS and Linux, prefix the Gradle command with `MUZAYEDE_SIMULATION=1` and use `./gradlew`. The simulation writes to `app/build/reports/simulation/`. The trainer writes the candidate model, criterion targets, evaluation report, direct comparisons and Kotlin parity cases to `app/build/reports/training/`. Use `node training/fit.mjs --install` to replace the embedded asset and its parity cases, then run the full test suite. The training process uses only repository files and local computation.

The audit checks the [category report](categories.csv) against the deployed model and the held-out fit. Use `node training/audit.mjs --write` to update the report after installing a new model. [Historical comparisons](comparisons-1.2.0.csv) preserve the category, series and two held-out model scores from the original trainer at commit `f8a038c`. No audit results feed into training.
