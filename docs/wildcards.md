# Can one unusual pick decide the auction?

In the frozen training schedule, a team with Kokoreç won 39 of 145 simulated breakfast matches, drew five and lost 101. When Kokoreç was that team's only wildcard, it won 35 of 58, drew four and lost 19. The other side could have one or two wildcards. The players never saw future picks or judge scores. The live sampler can produce a different set of lineups, and actual players can make different choices.

For a concrete example, the following lineups use ten distinct items from the same breakfast catalog. The first team wins 85–80. Replacing Lahmacun with Kelle paça çorbası narrows the gap to 85–84.

| Team A | Team B |
| --- | --- |
| Menemen | Sucuklu yumurta |
| Sıcak simit | Mıhlama |
| Beyaz peynir | Siyah zeytin |
| Vişne reçeli | Avokado ezmesi |
| Kokoreç | Lahmacun |

## What changed in the judge

The catalog uses four groups to sample a mix of familiar and surprising options. Here, “wildcard” refers to the fourth group. In version 1.2.0, the proportions of the groups also entered the model's calibration. This let group membership outweigh the actual ratings.

We checked all 6,720 items across 210 categories. For each pair within one category we looked for a specific inconsistency. If one item has four ratings at least as high as the other and at least one rating strictly higher, does it nevertheless receive a lower score in a one-slot lineup? A tie does not count as a reversal. Single-item comparisons isolate the ratings from team composition.

| Reversals in the deployed weights | 1.2.0 | Current |
| --- | ---: | ---: |
| All pairs | 3,112 | 7 |
| Pairs with the same role | 425 | 0 |
| Categories with at least one same-role reversal | 168 | 0 |
| Largest score gap in a reversal | 22 | 1 |

For example, in the offline activities category, drawing your own comic scored 81 and drawing a picture scored 99, despite ratings of 8/9/8/9 and 8/8/8/9 for the same role. The revised scores are 96 and 92. All seven remaining one-point reversals involve different roles. Per-item ratings and the fitted lineup model use different scales, interactions and rounding.

We removed group labels from calibration and refitted the judge. No individual picks, roles or review labels were edited. No team receives points for the number of wildcards it owns. With a fixed set of training lineups, rearranging groups has no effect on the fitted scores. Groups still affect sampling.

## Category review

The [210-row report](../training/categories.csv) links two separate checks by category ID.

* **One direct review per category.** Columns `review_a/b` are the AI reviewers' scores. Columns `previous_a/b` and `current_a/b` are model predictions on held-out lineups. The outcome matched the direct review in 175 of 210 cases, up from 174. Mean absolute error rose from 5.58 to 6.10 points. Each category has just one direct comparison. More examples would be needed to measure agreement in an individual category.
* **Frozen simulation.** Each row includes 476 or 477 five-slot auctions rescored with the shipped model. Across 100,000 matches the first seat won 47,610, the second won 47,761 and 4,629 ended in a draw. The report includes mean score, mean absolute margin, rounds within three points including draws, and the single-item checks above. The schedule preserves the training examples and is separate from the [live draw tests](balance.md).

In four disagreements the reviewers' margin was at least ten points. The fitted scores were close in all four. We kept them visible in the report and did not tune those individual cases.

| Category | Review | Held-out prediction |
| --- | ---: | ---: |
| Süper kahraman üssünün odaları | 77–65 | 76–78 |
| Hot chocolate toppings | 71–83 | 78–76 |
| Camping essentials | 77–87 | 78–77 |
| Plants for a balcony garden | 91–78 | 84–87 |

## Stress tests

We also enumerated hands before any live pool checks, using cumulative score histograms to count every opposing lineup exactly once. These are conditional tests of the judge. They do not estimate how often players will win.

* With one wildcard per team, we compared three first-group picks, a second-group pick and one wildcard against two second-group picks, two third-group picks and another wildcard. Every wildcard has winning combinations in this setup. With Kokoreç as the first team's wildcard, it won 1,598,594 of the 1,843,968 matchups.
* Holding both wildcards is riskier. On the frozen simulation, the side with two wildcards against none won 2,866 of 22,181 games and drew 715. Among all 5,880 two-wildcard pairs, 437 had no wins in a separate test using three first-group teammates against a mix of second- and third-group opponents.
* A deliberately artificial test put four first-group picks and one wildcard against five second-group picks. The regular ten-item sampler does not produce this distribution. Of 1,680 wildcard choices, 121 had no wins under that constraint. Catalog groups are imperfect proxies for quality.

An optional experiment compressed the lowest item coefficients of the old model toward their category's 13th-ranked pick. In the two-wildcard stress test this brought the number of winless pairs from 229 to zero. This adjustment is excluded from the game because it systematically softened weak selections and retained draw-group influence.

## Reproduce

Run the [trainer and evaluation](../training/README.md#reproduce) for the full report. The standalone command `node training/wildcards.mjs` needs only Node.js 22+ and the checked-in assets. Add `--replay` after generating the simulation. To verify the old model as well, give both audit scripts `--previous path/to/judge.bin` with the 1.2.0 asset from commit `f8a038c`. The wildcard script accepts `--experiment` alongside `--previous` to reproduce the discarded adjustment in memory.

After running the simulation with `MUZAYEDE_SIMULATION=live`, use `node training/wildcards.mjs --live --replay` to report current draws and frozen draws separately.
