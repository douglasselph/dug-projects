# Playground challenge report

Plumbing check only: no balance verdict.

- Directory: `output/playground/pg07-a`
- Roster: `frozen-v39-02` `e8b10fd99196241a724f7a187c47ef0be7a2fbb0eaaca9ff2042625d255ca9ac`
- Schedule: round-robin, 10 seed pairs, mirrors=false, `eb2471e8cc02bd74c0ec1f5f916532eb9672c118a611c69de0dd31bcd5dc0e4b`
- Seeds: mechanical from 270000, strategy from 370000; pairing unit: one seed pair in both seat orders
- revision: f1bcd8eeb109f282a42493e37ed03983a27fd180+uncommitted

## Reconciliation

| Scheduled | Completed | OK | Ties | Errors | Missing | Disagree with schedule |
|---:|---:|---:|---:|---:|---:|---:|
| 60 | 60 | 60 | 0 | 0 | 0 | 0 |

## Matchups

Win share of the first-named player over complete seed pairs; ± is a 95% interval with the seed pair as the unit.

| Matchup | Games | Pairs | First's win share | ± | VP first / second | First in seat 1 / seat 2 | Ties | Errors |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `HB-v39-02-C` vs `HB-v39-02-D` | 20/20 | 10 | 50.0% | 14.6% | 38.05 / 33.45 | 40.0% / 60.0% | 0 | 0 |
| `HB-v39-02-C` vs `LB-v39-02-A` | 20/20 | 10 | 90.0% | 13.1% | 44.45 / 29.80 | 90.0% / 90.0% | 0 | 0 |
| `HB-v39-02-D` vs `LB-v39-02-A` | 20/20 | 10 | 85.0% | 15.0% | 43.00 / 30.50 | 90.0% / 80.0% | 0 | 0 |

## Families

Equal weight per matchup against other families. Matchups within a family are relatives and are not counted as independent confirmation.

| Family | Members | Win share vs other families | From matchups |
|---|---|---:|---|
| human-baseline | `HB-v39-02-D`, `HB-v39-02-C` | 87.5% | HB-v39-02-C-vs-LB-v39-02-A, HB-v39-02-D-vs-LB-v39-02-A |
| learned-buy | `LB-v39-02-A` | 12.5% | HB-v39-02-C-vs-LB-v39-02-A, HB-v39-02-D-vs-LB-v39-02-A |

Within-family matchups: `HB-v39-02-C-vs-HB-v39-02-D`

## Identical-roster comparison

Identical-roster comparison with output/playground/pg07-b: roster frozen-v39-02 (e8b10fd99196), schedules identical
  games in both: 60; identical results: 60; different: 0
