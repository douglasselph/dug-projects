# Initial roster (PG-06)

**Current roster: [`frozen-v39-02`](../../data/players/rosters/frozen-v39-02.properties)** (SHA-256 `e8b10fd9…`, **frozen** 21 Dec 2026 on the designer's approval):
- `HB-v39-02-C` and `HB-v39-02-D` (family human-baseline, relatives);
- `LB-v39-02-A` (family learned-buy);
- Mechanical Control as a diagnostic.

Every member is published and no slot is empty. Studies cite this roster by its digest.

Two earlier rosters stay unchanged as records:
- [`learned-buy-v39-02`](../../data/players/rosters/learned-buy-v39-02.properties) (`58c50273…`): the same members, exploratory while `LB-v39-02-A` was provisional;
- `initial-v39-02` (below): the roster before the learned buyer.

**Experimental roster: [`opening-v39-02`](../../data/players/rosters/opening-v39-02.properties)** (SHA-256 `00c88bdc…`, PG-07b.2): `HB-v39-02-C` (Balanced) with the provisional opening profiles `DF-v39-02-A` (Dice First) and `GF-v39-02-A` (Growth First), one family. The `experimental` status pins the file by digest like a frozen roster but allows provisional members, which are never promoted by playing in it; its results describe these profiles, not this reference roster. See [OPENING_PROFILES.md](OPENING_PROFILES.md).

**Opening competition roster: [`opening-competition-v39-02`](../../data/players/rosters/opening-competition-v39-02.properties)** (SHA-256 `f7743fa0…`, PG-07b.3, experimental): `HB-v39-02-C`, `DF-v39-02-C` (Dice First, weight 1.10) and `GF-v39-02-A`, one family. See [OPENING_COMPETITION_PROTOCOL.md](OPENING_COMPETITION_PROTOCOL.md).

## The learned buyer `LB-v39-02-A`

- **What it is.** `HB-v39-02-C`'s record (`99f0e0c2…`) in every area except Buy. Buy is decided by the trained weights `data/ai/2p/buy-trained-against-HB-v39-02-C.weights`, copied from the bounded run below.
- **Binding.** The registry binds the weights file by SHA-256 (`0df9a31d…`), and the roster pins the same digest. A changed or missing weights file is refused like any other changed input.
- **Construction.** Built the same way as the held-out evaluator's learned seat. A test checks that the registered player plays the evaluated seat line for line.
- **Inherited decisions.** All 12 non-Buy areas, and Buy's payment choices, are C's own. Its weights lineage is the pip file `e360c7a2…` for those areas plus the learned Buy weights.
- **Not marked a relative of C.** It shares C's companions, but its Buy, the decision under study, is independent. Results for it must still be read knowing that everything else is C.

**Matched opportunities** ([learned-buy-matched.txt](evidence/pg06/learned-buy-matched.txt), seeds 20261261–20261266, both seats):
- every one of the 12 games departs from C/C at the learned seat's first Buy;
- usually it takes a cheap Root Plant (`Root_07_xx`) where C buys a die or a pricier Plant.

This matches its held-out profile: fewer dice and more Plant VP.

## Original exploratory roster `initial-v39-02`

**21 December 2026 · v39-02 · exploratory.** Roster file: [`data/players/rosters/initial-v39-02.properties`](../../data/players/rosters/initial-v39-02.properties) (SHA-256 `bed45955…`). Loaded by `ReferenceRoster` (`src/simulation`), which checks every member against the [registry](../../data/players/reference-players.properties) and resolves it. Contract: [DESIGN.md § Roster and study contract](DESIGN.md#roster-and-study-contract).

The roster is **exploratory**, not frozen, because the learned Buy slot is empty. When the file was written `HB-v39-02-D` was also provisional, as its note says; the designer approved publishing it the same day. The note is left as written, because editing a roster file would change its digest.

## Members

| Name | Role | Status | Family | Candidate | Settings | Relative of |
|---|---|---|---|---|---|---|
| `HB-v39-02-C` | competitive | published | human-baseline | `99f0e0c2…` (revision `23d64c87`) | weights file, default policy, neutral personality | — |
| `HB-v39-02-D` | competitive | published (21 Dec 2026) | human-baseline | `99f0e0c2…` (same record) | weights file, default policy, personality `water-mulch-no-sunlight` | `HB-v39-02-C` |
| Mechanical Control | **diagnostic** | built in (`StrategyProfile.mechanicalControl()`) | mechanical-control | not a registered player | — | — |

- **Relatives.** C and D are one family. Their results must be reported as one family and never counted as independent confirmation of each other.
- **Diagnostic.** Mechanical Control is the engine's deterministic control. It is kept outside competitive aggregates, and the roster loader refuses it as a competitive member.
- **Identity.** A personality makes a separate player of the same record. The registry treats candidate plus personality as the player, so the same code and personality cannot carry two names. A changed member, candidate, personality or role makes a new roster file, never an edit of this one.

## Inherited decisions and weight lineage

| | `HB-v39-02-C` | `HB-v39-02-D` |
|---|---|---|
| Decision areas | All 13 are Human Baseline's own; no inherited companions. Battle timing and Support continuation are the engine's per-seat helper, run under the seat's settings. | Same as C |
| Pip weights | `data/ai/human-baseline-pip-equivalents.properties` (`e360c7a2…`): 42 weights in pips, set from the designer's choice scenarios since 17 Dec | Same file |
| Policy | `HumanBaselinePolicy` defaults: reserves 2 Bee, 1 Worm, 1 Water, 1 Mulch; Done score 35; Battle thresholds; close-call band from the weights file | Same, except the personality |
| Personality | neutral, which changes nothing | `water-mulch-no-sunlight`: likes Water and Mulch with a soft aim of 2 each; tends to avoid Sunlight |
| Lineage | `HB-v39-02-A` (December original) → `HB-v39-02-B` (designer-approved corrections, 19–20 Dec) → `HB-v39-02-C` (same play, per-seat settings) | `HB-v39-02-C` plus personality |

**How the personality acts.** It applies only when HB scores taking Water, Sunlight or Mulch from a Cultivation round card (`ResourceAcquisitionPreference`). The adjustment is applied after the contextual score:
- **Liked resource below its aim:** +8, plus 2 for each further unit missing, at most +12;
- **Liked resource at its aim:** −4;
- **Avoided resource:** −12.

These are older constants in Cultivation points (4 points = 1 pip). They are **not** stated in pips or set by designer scenarios as the pip weights are. Treat D as a research personality, not a calibrated player.

## Behavior on matched opportunities

Evidence: [matched-opportunities.txt](evidence/pg06/matched-opportunities.txt), from `InitialRosterTest`. Two players, Full, seeds 20261241–20261252, with D in each seat.

- **Control:** explicit neutral settings in either seat replayed C/C exactly in all 24 games. So every departure comes from the personality, not from the per-seat settings path.
- **D games:** all 24 departed from C/C at a decision where the personality is printed, taken from an identical position.

| First departure | Games |
|---|---:|
| Personality changed the choice | 3 |
| Personality changed the score, same choice | 21 |
| After an earlier resource opportunity, with no printed difference | 0 |

The three changed choices:
- taking Water instead of upgrading a D4 to a D6;
- taking Water instead of activating Vine and Again;
- taking Mulch instead of drawing.

The usual score-only case is Water already chosen: 63 becomes 73 ("+10 Personality likes Water").

Across the whole D games the personality printed 66 times for Water below its aim, 26 for Water at its aim, 19 for Mulch below its aim, 1 for Mulch at its aim, and 4 for avoiding Sunlight. These counts are descriptive: the games differ after the first departure.

**Hidden departures.** A personality can also change the score of an option D did not take. That changes whether a tie has to be broken, and so the seat's strategy random draws, without a printed difference. Every later random choice in that seat shifts.

During development, seed 20261256 showed this. The first printed difference was a Buy close call (431 vs 461, inside the close-call band), with no personality in the line. That's why the test classes such departures separately.

**What this shows.** D is a distinct player that departs from C only through its stated preference, and mostly in degree rather than choice. These games make no strength claim.

## Gap: learned Buy challenger

**No v39-compatible learned Buy player has been evaluated against `HB-v39-02-C`.** The slot stays empty, with no silent legacy fallback. The pre-v39 files in `data/ai/legacy` are rejected by every loader.

Two trained v39 Buy files exist. Both come from the trainer defaults: 5 generations × 8 candidates × 20 games, from zero weights. Both faced older Human Baselines:

| File | Trained against | Held-out result (400 games, seeds 161000–161199) |
|---|---|---|
| `output/r20-pipeline/buy.weights` (18 Dec) | HB before the value-based Buy rework | learned 83.0% vs HB 52.5% |
| `output/r20b-buy/buy.weights` (18 Dec) | HB with value-based Buy, before the 19–20 Dec corrections | learned 18.75% vs HB 54.0% |

Neither has been evaluated against C. Either would also need a registry entry that binds its weights file before it could join a roster.

### Probe result (21 Dec 2026, designer-approved)

Trainer defaults against the current Human Baseline (C), from zero weights: 800 games in 3m52s. Best training fitness rose from 45% to 50%, and the population mean from 10% to 32%.

The held-out evaluation used the evaluator's default of 1,000 matched samples: 2,000 games, seeds 161000–161999, 12m20s.

| | Learned Buy probe | Human Baseline (C) |
|---|---:|---:|
| Win share | **31.85%** | 51.70% |
| Seat 1 / seat 2 | 29.5% / 34.2% | 49.6% / 53.8% |
| Average VP | 36.8 | 43.3 |
| Final Plants / dice | 13.0 / 2.3 | 11.7 / 3.9 |

At this budget the learned buyer loses to C by about 20 points in both seats. It buys more Plants and keeps fewer dice. The output (`output/pg06-buy/probe.weights`) is not registered and not a roster member.

### Bounded run result (21 Dec 2026, designer-approved)

20 generations × 16 candidates × 40 games from zero weights against C: 12,800 games in 57m31s. It used fresh training seeds 63000+ and 73000+. The best training fitness reached 70% by generation 10 and didn't move after. That figure is the best of 16 candidates on the same 40 games, so it overstates strength.

The held-out evaluation used 1,000 matched samples: 2,000 games, seeds 161000–161999.

| | Learned Buy (bounded) | Human Baseline (C) |
|---|---:|---:|
| Win share | **53.40%** | 51.70% |
| Seat 1 / seat 2 | 53.3% / 53.5% | 49.6% / 53.8% |
| Average VP | 45.2 | 43.3 |
| Plant VP / Battle VP | 30.0 / 13.8 | 25.3 / 16.9 |
| Final Plants (printed cost) / dice | 11.8 (109.9) / 2.2 | 11.7 (101.9) / 3.9 |

The +1.7-point difference is within a rough standard error of 1.5–2.2 points, so the learned buyer plays at parity with C, not demonstrably better. It gets there by a different build:
- about the same number of Plants, but pricier ones;
- far fewer dice;
- more Plant VP and less Battle VP.

This makes it a genuinely contrasting member, unlike D, which is C's relative.

The weights are `output/pg06-buy/bounded.weights` (`0df9a31d…`, gitignored). They are not yet registered.

### Proposed bounded training run (approved and run, above)

Costs are timed from the 18 Dec runs: about 0.6 s per training game and 0.8 s per evaluation game, single-threaded.

1. **Probe, about 15 minutes.** Train with the defaults against the current Human Baseline, which is C in this checkout:

   `bin/train_buy_policy --output output/pg06-buy/probe.weights`

   That's 800 games. Then evaluate on held-out seeds:

   `bin/evaluate_buy_policy --weights output/pg06-buy/probe.weights`

   That's 200 matched samples, 400 games, seeds 161000–161199. Training uses seeds from 61000, so the sets don't overlap. This shows whether a learning signal exists against C at all.
2. **Bounded run, about 1 hour 15 minutes** at the probe's measured 0.29 s per training game (12,800 games), plus about 12 minutes for the 2,000-game evaluation. Only if the probe is worth extending:

   `--generations 20 --population 16 --games 40`

   That's 12,800 training games, with fresh training seeds and the same held-out evaluation.

**After training, before the player joins a roster:**
- record a registry entry binding C's record and the weights file's digest (a new learned-Buy implementation in the registry);
- show its behavior on matched Buy opportunities;
- add it to a new roster file.

The weights would be one trained player, family `learned-buy`, and never a replacement for C.

## Limits

- Two players, Full only; D's evidence is 24 matched games.
- D's personality constants are not pip-stated (above).
- The roster loader checks registration and loading; schedules, pair counts, seat rotation and the roster digest in a run manifest are PG-07.
