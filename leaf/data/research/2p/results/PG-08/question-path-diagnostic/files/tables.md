# pg08-root-four-more-diagnostic

Root Four More (`Root_05_02`). Diagnostic of the question path. **No balance verdict.**

## Who plays

| Policy | Role | Plays | Seen in training | Source |
|---|---|---|---|---|
| targeted Buy search | discovers | Buy | yes | trained by this question, seeking the target |
| unrestricted Buy search | discovers | Buy | yes | trained by this question |
| HB-v39-02-C | companion | every decision area except Buy for both Buy searches; every area as the baseline opponent | yes | human-baseline |
| HB-v39-02-D | held out | every area, as an opponent | no | human-baseline |
| LB-v39-02-A | held out | every area, as an opponent | no | learned-buy |

Roster `frozen-v39-02`, SHA-256 `e8b10fd99196241a724f7a187c47ef0be7a2fbb0eaaca9ff2042625d255ca9ac`. Grove: Root Four More, Root Awakening, Root Loot, Vine Yield, Low & Behold, Vine's the Limit, Sapping Snapdragon, Bloom Backflip, Queen's Blossom.

Game seeds (first–last): mechanical training 23321939265–23321939268, held out 23322939265–23322939404; strategy training 23331939265–23331939268, held out 23332939265–23332939404.

## Did the change arrive?

The treated seat only. Games without the treated seat were identical row for row under every control.

| Control | Detection | Games bought (official → treated) | Activations | VP | Raise pips | Dice drawn |
|---|---|---:|---:|---:|---:|---:|
| `RESEARCH_NO_EFFECT` | DETECTED: 8 treated activations produced nothing | 80 → 80 of 80 | 787 → 8 | 0 → 0 | 2881 → 0 | 0 → 0 |
| `RESEARCH_GAIN_TWENTY_VP` | DETECTED: 1424 treated activations gave 28480 immediate_vp | 80 → 80 of 80 | 787 → 1424 | 0 → 28480 | 2881 → 0 | 0 → 0 |
| `RESEARCH_RAISE_DIE_PLUS_20` | DETECTED: 815 treated activations gave 3912 die_raise_pips | 80 → 80 of 80 | 787 → 815 | 0 → 0 | 2881 → 3912 | 0 → 0 |
| `RESEARCH_DRAW_FOUR_DICE` | DETECTED: 510 treated activations gave 1104 drawn_dice | 80 → 80 of 80 | 787 → 510 | 0 → 0 | 2881 → 0 | 0 → 1104 |

## Did it change results?

Mean paired change for the treated seat with an approximate 95% interval. Bold marks an interval that excludes zero. The intervals are not adjusted for how many there are, and describe one fixed pair of trained policies.

| Control | Matchup | Games changed | Win share | Final VP | Strike VP | Plant VP |
|---|---|---:|---:|---:|---:|---:|
| `RESEARCH_NO_EFFECT` | targeted_vs_unrestricted | 20 of 20 | -0.05 ± 0.32 | -2.55 ± 5.00 | +0.45 ± 3.12 | **-2.35 ± 2.21** |
| `RESEARCH_NO_EFFECT` | targeted_vs_baseline | 20 of 20 | +0.03 ± 0.16 | **-5.25 ± 3.32** | -1.50 ± 2.97 | **-3.80 ± 2.09** |
| `RESEARCH_NO_EFFECT` | targeted_vs_HB-v39-02-D | 20 of 20 | +0.00 ± 0.26 | -3.45 ± 5.97 | +0.95 ± 3.27 | **-4.25 ± 2.49** |
| `RESEARCH_NO_EFFECT` | targeted_vs_LB-v39-02-A | 20 of 20 | -0.15 ± 0.17 | **-4.75 ± 3.61** | -1.60 ± 2.95 | **-3.75 ± 1.98** |
| `RESEARCH_GAIN_TWENTY_VP` | targeted_vs_unrestricted | 20 of 20 | **+0.45 ± 0.24** | **+183.80 ± 29.94** | -2.00 ± 4.04 | **-5.00 ± 1.85** |
| `RESEARCH_GAIN_TWENTY_VP` | targeted_vs_baseline | 20 of 20 | **+0.95 ± 0.10** | **+388.20 ± 22.19** | **-6.55 ± 2.49** | **-8.05 ± 1.85** |
| `RESEARCH_GAIN_TWENTY_VP` | targeted_vs_HB-v39-02-D | 20 of 20 | **+0.85 ± 0.17** | **+387.25 ± 24.70** | **-4.80 ± 2.55** | **-8.95 ± 1.71** |
| `RESEARCH_GAIN_TWENTY_VP` | targeted_vs_LB-v39-02-A | 20 of 20 | **+0.85 ± 0.17** | **+414.25 ± 23.23** | **-4.65 ± 2.34** | **-7.95 ± 1.81** |
| `RESEARCH_RAISE_DIE_PLUS_20` | targeted_vs_unrestricted | 20 of 20 | +0.00 ± 0.21 | +2.60 ± 4.91 | +2.40 ± 3.37 | +0.30 ± 1.69 |
| `RESEARCH_RAISE_DIE_PLUS_20` | targeted_vs_baseline | 20 of 20 | +0.00 ± 0.15 | -0.05 ± 4.02 | +0.90 ± 3.25 | -0.70 ± 1.63 |
| `RESEARCH_RAISE_DIE_PLUS_20` | targeted_vs_HB-v39-02-D | 20 of 20 | +0.00 ± 0.26 | -0.40 ± 4.89 | -0.20 ± 3.00 | +0.05 ± 1.91 |
| `RESEARCH_RAISE_DIE_PLUS_20` | targeted_vs_LB-v39-02-A | 20 of 20 | +0.00 ± 0.26 | -1.10 ± 4.28 | -1.30 ± 3.21 | +0.25 ± 1.93 |
| `RESEARCH_DRAW_FOUR_DICE` | targeted_vs_unrestricted | 20 of 20 | +0.25 ± 0.30 | **+15.10 ± 7.82** | **+9.85 ± 4.71** | **+4.55 ± 3.14** |
| `RESEARCH_DRAW_FOUR_DICE` | targeted_vs_baseline | 20 of 20 | **+0.55 ± 0.28** | **+14.20 ± 5.81** | **+9.20 ± 3.50** | **+3.85 ± 2.31** |
| `RESEARCH_DRAW_FOUR_DICE` | targeted_vs_HB-v39-02-D | 20 of 20 | **+0.40 ± 0.28** | **+12.25 ± 4.50** | **+8.85 ± 3.36** | **+2.75 ± 2.62** |
| `RESEARCH_DRAW_FOUR_DICE` | targeted_vs_LB-v39-02-A | 20 of 20 | +0.30 ± 0.34 | **+13.70 ± 5.60** | **+8.30 ± 3.72** | **+4.20 ± 2.20** |

Declared controls not run: none.

A detected control with no shown change in results means this many games could not show one. It does not mean the effect is worthless.
