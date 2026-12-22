# Opening dice-development weight sweep (PG-07b.2)

Protocol: doc/playground/OPENING_WEIGHT_PROTOCOL.md (version 1). Development seeds 280000-280009 / 380000-380009; each weight plays C and GF-A in both seat orders (40 candidate openings). Reference C vs GF-A block: GF-v39-02-A-vs-HB-v39-02-C in output/playground/pg07b2-moderate-observe (20/20 replays match), counted once.

Values per opening (player-game) before Battle 1 unless stated. VP and wins are not used.

## Per weight (candidate's 40 openings; C and GF-A at weight 1.00's three-way pool)

| Before Battle 1 | 1.00 | 1.05 | 1.10 | 1.15 | 1.20 | 1.25 | 1.30 | 1.35 | C (40) | GF-A (40) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dice bought | 1.77 | 2.27 | 2.65 | 2.75 | 2.88 | 3.17 | 3.27 | 3.15 | 1.77 | 1.20 |
| D4/D6/D8 | 0.00/0.25/0.20 | 0.00/0.35/0.35 | 0.00/0.33/0.38 | 0.00/0.40/0.40 | 0.00/0.35/0.38 | 0.00/0.35/0.62 | 0.00/0.40/0.62 | 0.00/0.35/0.55 | 0.00/0.25/0.20 | 0.00/0.25/0.30 |
| D10/D12/D20 | 0.78/0.30/0.25 | 0.90/0.45/0.23 | 1.05/0.57/0.33 | 1.02/0.57/0.35 | 1.15/0.65/0.35 | 1.18/0.72/0.30 | 1.23/0.72/0.30 | 1.05/0.80/0.40 | 0.78/0.30/0.25 | 0.25/0.40/0.00 |
| Average roll | 3.87 | 3.91 | 4.06 | 4.06 | 4.15 | 4.11 | 4.12 | 4.22 | 3.87 | 3.54 |
| Dice owned | 7.78 | 8.28 | 8.65 | 8.75 | 8.88 | 9.18 | 9.28 | 9.15 | 7.78 | 7.20 |
| Upgrades | 0.55 | 0.50 | 0.50 | 0.45 | 0.55 | 0.45 | 0.45 | 0.55 | 0.55 | 0.50 |
| Plants bought | 3.23 | 2.73 | 2.17 | 2.00 | 1.85 | 1.57 | 1.48 | 1.52 | 3.23 | 4.15 |
| Plants 0/1/2/3/4/5+ | 3/4/5/9/7/12 | 4/3/11/9/8/5 | 5/7/14/8/2/4 | 6/7/16/7/0/4 | 10/6/14/4/2/4 | 14/7/9/6/0/4 | 16/7/7/6/0/4 | 14/8/9/5/0/4 | 3/4/5/9/7/12 | 0/2/0/10/6/22 |
| A Plant bought | 37 | 36 | 35 | 34 | 30 | 26 | 24 | 26 | 37 | 40 |
| Mixed Buys | 0.78 | 0.88 | 0.88 | 0.80 | 0.70 | 0.72 | 0.78 | 0.72 | 0.78 | 0.85 |
| B1 draw expected / actual | 10.8 / 11.8 | 10.5 / 11.9 | 10.9 / 12.3 | 11.0 / 12.7 | 11.2 / 12.6 | 11.2 / 12.7 | 11.2 / 12.7 | 11.1 / 12.4 | 10.8 / 11.8 | 9.9 / 9.9 |
| First Pop early/between/later/never | 12/18/7/3 | 5/24/7/4 | 4/23/10/3 | 4/21/13/2 | 4/16/19/1 | 4/14/19/3 | 4/12/19/5 | 4/16/18/2 | 12/18/7/3 | 22/14/4/0 |
| Plants before Battle 2 | 5.45 | 5.03 | 4.85 | 4.67 | 4.42 | 4.28 | 3.95 | 4.33 | 5.45 | 6.15 |
| Dice Battle 1→2 | 1.30 | 1.25 | 0.95 | 1.07 | 0.93 | 1.02 | 1.23 | 0.97 | 1.30 | 1.55 |
| Plants bought rounds 5–6 | 2.27 | 2.35 | 2.70 | 2.70 | 2.60 | 2.73 | 2.50 | 2.83 | 2.27 | 2.00 |
| Shortage fallbacks | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

C and GF-A columns are their 40 openings in the 1.00 run's three-way pool (20 against the 1.00 candidate, which plays as C, plus the 20-game reference block); each weight's own pool is used for its B tests.

## Matched against 1.00 (same seeds, seat and opponent)

| Weight | Openings changed | Δ dice bought | Δ Plants bought | Δ average roll | Δ dice vs C | Δ dice vs GF-A |
|---:|---:|---:|---:|---:|---:|---:|
| 1.00 | 0/40 | +0.00 | +0.00 | +0.00 | +0.00 | +0.00 |
| 1.05 | 22/40 | +0.50 | -0.50 | +0.03 | +0.50 | +0.50 |
| 1.10 | 28/40 | +0.88 | -1.05 | +0.19 | +0.95 | +0.80 |
| 1.15 | 32/40 | +0.97 | -1.23 | +0.19 | +1.05 | +0.90 |
| 1.20 | 33/40 | +1.10 | -1.38 | +0.28 | +1.10 | +1.10 |
| 1.25 | 36/40 | +1.40 | -1.65 | +0.24 | +1.45 | +1.35 |
| 1.30 | 36/40 | +1.50 | -1.75 | +0.25 | +1.55 | +1.45 |
| 1.35 | 35/40 | +1.38 | -1.70 | +0.35 | +1.45 | +1.30 |

## Three-way goals B1–B5 (candidate 40 / C 40 / GF-A 40)

| Weight | B1 dice (cand, C, GF-A) | B2 roll | B3 Plant in / mean | B4 early Pop (cand, C, GF-A) | B5 games, replays | Passes |
|---:|---|---|---|---|---|---|
| 1.00 | 1.77, 1.77, 1.20 ✗ | 3.87, 3.87, 3.54 ✗ | 37/40, 3.23 ✓ | 12, 12, 22 /40 ✗ | 40, 40 ✓ | B3,B5 |
| 1.05 | 2.27, 1.77, 1.18 ✓ | 3.91, 3.87, 3.54 ✗ | 36/40, 2.73 ✓ | 5, 12, 22 /40 ✓ | 40, 40 ✓ | B1,B3,B4,B5 |
| 1.10 | 2.65, 1.77, 1.18 ✓ | 4.06, 3.87, 3.54 ✓ | 35/40, 2.17 ✗ | 4, 12, 22 /40 ✓ | 40, 40 ✓ | B1,B2,B4,B5 |
| 1.15 | 2.75, 1.75, 1.20 ✓ | 4.06, 3.87, 3.54 ✓ | 34/40, 2.00 ✗ | 4, 12, 22 /40 ✓ | 40, 40 ✓ | B1,B2,B4,B5 |
| 1.20 | 2.88, 1.82, 1.15 ✓ | 4.15, 3.87, 3.53 ✓ | 30/40, 1.85 ✗ | 4, 12, 22 /40 ✓ | 40, 40 ✓ | B1,B2,B4,B5 |
| 1.25 | 3.17, 1.80, 1.18 ✓ | 4.11, 3.87, 3.54 ✓ | 26/40, 1.57 ✗ | 4, 12, 22 /40 ✓ | 40, 40 ✓ | B1,B2,B4,B5 |
| 1.30 | 3.27, 1.80, 1.18 ✓ | 4.12, 3.87, 3.54 ✓ | 24/40, 1.48 ✗ | 4, 12, 22 /40 ✓ | 40, 40 ✓ | B1,B2,B4,B5 |
| 1.35 | 3.15, 1.85, 1.15 ✓ | 4.22, 3.89, 3.53 ✓ | 26/40, 1.52 ✗ | 4, 12, 22 /40 ✓ | 40, 40 ✓ | B1,B2,B4,B5 |

Decision rule (protocol v1): the smallest weight above 1.00 meeting B1–B5: **none**; PG-07b.2 stays open.

## First differing purchase against 1.00 (up to 3 per weight)

| Weight | Opponent | Pair/order | Game, seat | This weight | At 1.00 |
|---:|---|---|---|---|---|
| 1.05 | GF-v39-02-A | 0/1 | 1, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.05 | HB-v39-02-C | 0/1 | 3, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.05 | GF-v39-02-A | 1/0 | 4, 1 | r1 D10 (10) | r1 Rise and Vine (11) |
| 1.10 | GF-v39-02-A | 0/0 | 0, 1 | r3 D12 (12) | r3 Reap What You Roll (11) |
| 1.10 | GF-v39-02-A | 0/1 | 1, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.10 | HB-v39-02-C | 0/0 | 2, 1 | r3 D12 (12) | r3 Reap What You Roll (11) |
| 1.15 | GF-v39-02-A | 0/0 | 0, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.15 | GF-v39-02-A | 0/1 | 1, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.15 | HB-v39-02-C | 0/0 | 2, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.20 | GF-v39-02-A | 0/0 | 0, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.20 | GF-v39-02-A | 0/1 | 1, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.20 | HB-v39-02-C | 0/0 | 2, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.25 | GF-v39-02-A | 0/0 | 0, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.25 | GF-v39-02-A | 0/1 | 1, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.25 | HB-v39-02-C | 0/0 | 2, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.30 | GF-v39-02-A | 0/0 | 0, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.30 | GF-v39-02-A | 0/1 | 1, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.30 | HB-v39-02-C | 0/0 | 2, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.35 | GF-v39-02-A | 0/0 | 0, 1 | r2 D8 (8) | r2 Root Four More (6) |
| 1.35 | GF-v39-02-A | 0/1 | 1, 2 | r2 D12 (12) | r2 Reap What You Roll (12) |
| 1.35 | HB-v39-02-C | 0/0 | 2, 1 | r2 D8 (8) | r2 Root Four More (6) |
