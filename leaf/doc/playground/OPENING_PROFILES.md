# Opening profiles (PG-07b.2)

**21 December 2026 · v39-02.** Three related buying profiles for the opening study ([TASKS.md](../../TASKS.md) PG-07b): Balanced, Dice First and Growth First. They differ only in how they buy before the first Battle. Roster: `data/players/rosters/opening-v39-02.properties` (experimental). Tests: `OpeningProfileTest` (src/simulationTest, package `playground.opening`).

## Profiles

| Profile | Name | Status | What it is |
|---|---|---|---|
| Balanced | `HB-v39-02-C` | published, unchanged | The reference player |
| Dice First | `DF-v39-02-A` | provisional, never promoted | C plus the Dice First preference |
| Growth First | `GF-v39-02-A` | provisional, never promoted | C plus the Growth First preference |

**Mechanism.** Each profile is C's own director with one `PurchaseScoreModifier`: the research hook C's Buy already exposes (`src/main/.../baseline/buy/PurchaseScoreModifier.kt`). The modifier adds a worth in pips beside C's own purchase worth. C's Buy then plans as always: up to two purchases, the same Close-call band (0.20), the same strategy randomness, and Done when nothing is worth more than 0. Every other decision, all information access and the rules are C's. Nothing in `src/main`, the build, card data or weights changed; every player's identity is unchanged (`scripts/check_pg06`: 484 inputs match).

**Timing.** The modifier acts only during Cultivation before the first Battle has been played (`progress.battleRoundsCompleted == 0`, public game progress), which means rounds 1–3 on the standard chart. From Battle 1 on it adds nothing, and the profile buys exactly as C does. That gives Dice First its catch-up in rounds 5–6 with C's ordinary buying, and makes recovery comparable.

**Dice First** (`data/players/opening/dice-first.properties`)
- **Dice bonus, +19 pips:** for a die whose average roll is above the average roll of the dice the player owns (Supply, Hand and Discard, as C's purchase worth counts them). Designer's definition of "useful": it raises my average. Within a two-purchase plan the second die is judged against the average after the first.
- **Fifth-Plant penalty, −19 pips:** for a Plant that would earn the first Growth Pop (the Creature's fifth Plant, Pops enabled, not yet earned).
- Smaller dice, other Plants and Critter spending are left as C values them.

**Growth First** (`data/players/opening/growth-first.properties`)
- **Plant bonus, +9 pips:** for a Plant bought while the Creature has fewer than five Plants. Within a plan, the second Plant is judged against the Creature after the first, so the bonus stops at the fifth Plant.

**Calibration** (designer, 21 Dec 2026). Each strength is the smallest whole-pip nudge that flips the designer's own Buy scenario (DesignerScenarioTest.ValueBasedBuy, 18 Dec), comparing worths as those scenarios do:
- Dice First, scenario E (round 2, starting dice, no Plants, 12 to spend): a D12 (54.0) against Root Awakening + Root Four More (72.8). 19 makes the D12 worth more; 18 does not.
- Growth First, scenario A (round 2, starting dice, Root Four More and Low & Behold, 12 to spend): Vine's the Limit (45.9) against a D12 (54.0). 9 flips it; 8 does not.
  - **Since 23 December:** a Vine's Root is scored after the Vine's own step, so Vine's the Limit is worth less there. The smallest nudge that flips the scenario is now 14 (designer), in `growth-first-14.properties`. It is not registered yet: it needs the new Human Baseline's name. `GF-v39-02-A` keeps 9.
- Both are codified as tests named "designer scenario E/A - …".

**Soft, with exceptions.** A preference is a worth beside C's own, so a purchase C values more than the nudge still wins. Nothing is forced, and no option is removed. If the preferred purchase is unavailable or unaffordable, the profile takes its next best legal plan by the same scoring. That plan can be a non-preferred purchase, or Done.

## Identity and roster

**Profile files.** A profile file (`# leaf-opening-profile-v1 rules=v39-02`) states its preference and nudge and binds, by SHA-256, the two source files that decide its play: `OpeningPreferenceModifier.kt` and `OpeningProfile.kt`. Loading refuses a missing header, an unknown or missing field, or a changed source. Its own SHA-256 is bound in the registry.

**Registry.** The new registry kind is `opening-profile`, with fields `opening` and `opening_sha256`, written by `bin/human_baseline_candidate.py register … --opening FILE`.
- Both names bind C's candidate record (`99f0e0c2…`), so `src/main` and every input are checked exactly as for C.
- Candidate, personality, weights and opening profile together identify one player. A changed preference, nudge or source requires a new file under a new name (`DF-v39-02-B`, …), never an edit.
- Profile file digests: Dice First `63187600f138…`, Growth First `b787c5698c56…`.
- The challenge run's member identity line appends `opening=<sha>` only for these members, so earlier runs still match on replay.

**Experimental roster status.** This is the one PG-08 prerequisite, isolated here: a roster status `experimental`.
- It is pinned by digest like a frozen roster, with every slot filled, but provisional members are allowed.
- The challenge runner accepts frozen and experimental rosters and still refuses exploratory ones.
- A frozen roster still refuses provisional members. `frozen-v39-02` (digest `e8b10fd99196…`) is unchanged.
- Results on an experimental roster describe its profiles, never the published reference roster.
- All three members are one family (`human-baseline`), with DF and GF relatives of C: never independent confirmation.

## Choices on identical legal positions

Close-call band 0, so each row shows the best plan.

| Position | C (Balanced) | Dice First | Growth First |
|---|---|---|---|
| Scenario A: 12 to spend, Root Four More and Low & Behold | Root Four More + Root Awakening (72.8; Vine's the Limit 45.9) | Two D6 (52.7 + 2×19 = 90.7). Each D6 raises a D4/D6 average of 3.0. A D12 gets 73.0 | The two Roots (+18 = 90.8). Vine's the Limit gets 54.9 |
| Round 3, four Plants, 9 to spend: a die or the first Pop | Root Awakening, the fifth Plant with its Pop (64.4 vs D8 36.0) | D8 (55.0) over Root Awakening (45.4 after −19) | Root Awakening (73.4) |
| Scenario E with every dice stack empty | Two Root Four More (57.3) | Identical plans and choice to C: nothing to prefer, no fifth Plant in reach | The same two Roots (+18) |
| Exception: strong dice (D6 D8 D8 D10 D10 D12), round 2 | Two Roots (72.5) | Still the two Roots. Its nudged D12 is worth only 37.0 | — |
| Exception: only three dice (D4 D6 D6), round 2 | D12 (103.0; C counts a die as urgent below five dice) | — | Still the D12. Two Roots with +18 reach 89.6 |
| The milestone position, D8 sold out | — | Root Awakening (48.1) over a D6 (46.0). Root Awakening upgrades a die by 2 steps, and C values it at 67.1 against the dice left in the Grove | — |
| The milestone position, Root Awakening not in the Grove | Next best Plant, the fifth | The same Plant as C | — |

**Also tested:**
- **Post-opening parity:** five positions in rounds 5–9 give identical plans and worths for all three profiles. The same round-2 position differs, so the parity comes from the timing, not an idle modifier.
- **Seat isolation:** C's registry seat buys what the plain Human Baseline buys, before and after the profiles' seats decide. Each seat's reasoning names only its own preference.
- **Repeatability:** a Dice First against Growth First game gives the identical summary when replayed, after another game in the same session, and in a fresh session.
- **Unchanged C:** PG-07 games 0 and 59 replay byte-identically: game 0 against the PG-07a published chronicle, game 59 against the PG-07 replay chronicle.

**Limitation, recorded for the designer.** Dice First's bonus is per die. From the starting dice it often prefers two D6 (two bonuses) to one D12, and in scenario A it takes two D6 over a D12. Under the agreed definition ("raises my average") a D6 is useful against a D4/D6 pool. If the designer wants fewer, larger dice, that would be a new profile (for example, a bonus scaled by how far the die lifts the average), under a new name.

## Development check: acceptance criteria (recorded before any development game)

**Development run.**
- `opening-v39-02`, round robin, no mirrors, 10 seed pairs × 2 seat orders × 3 matchups = 60 games.
- Mechanical seeds 280000–280009, strategy seeds 380000–380009. These are disjoint from PG-07 (270000/370000), from LB-v39-02-A's training (53000–73000 ranges) and from the evaluation seeds proposed for PG-07b.3 (290000/390000).
- Played with `bin/playground_challenge run`, then measured with `bin/playground_challenge observe` (opening-player-results.csv). Each profile has 40 player-games, and C's 40 player-games are the reference.

**Criteria.** The settings and roster digest are frozen as registered above; criteria A1–A4 gate behavior.

| # | Measure (before Battle 1 unless stated) | Pass when |
|---|---|---|
| A1 | Dice bought (`opening_die_buys`), mean per player-game | DF ≥ C + 0.75, and DF ≥ GF + 1.5 |
| A2 | Dice quality: average roll of the dice owned at Battle 1 | DF ≥ GF + 0.25, and DF ≥ C |
| A3 | Fifth-Plant timing: first Pop before Battle 1 (`first_pop_timing = early`) | GF ≥ 70% and ≥ C + 15 points; DF ≤ 15% |
| A4 | Exceptions: not forced | DF buys at least one Plant before Battle 1 in ≥ 50% of its player-games; GF buys at least one die before Battle 1 in at least one player-game |
| A5 | Catch-up after Battle 1 (reported, not a gate: C's buying decides it) | DF's first Pop between Battles 1 and 2, share; Plants bought in rounds 5–6 by profile |
| A6 | Integrity | 60/60 games complete, 0 errors; two development games replay identically |

Wins and VP from the development run are not criteria and are never used to choose settings. If A1–A4 fail, the profiles are diagnosed first: which decisions produced it and why. The result goes to the designer, and any change is a new profile file under a new name, checked again on these development seeds.

## Development check: results (21 Dec 2026)

**Commands and identity.**
- `bin/playground_challenge dry-run|run --roster data/players/rosters/opening-v39-02.properties --pairs 10 --seed 280000 --strategy-seed 380000 --out output/playground/pg07b2-dev`: all checks ok; roster digest `00c88bdc8e551389…`, schedule digest `1ef57d942a67…`. The run took 186 s.
- `bin/playground_challenge observe --out output/playground/pg07b2-dev --into output/playground/pg07b2-dev-observe`: 191 s.
- A6: 60/60 complete, 0 errors, 0 ties. All 60 games replay to the recorded result.

**Per player-game before Battle 1** (40 each):

| Measure | C (Balanced) | Dice First | Growth First |
|---|---:|---:|---:|
| Dice bought | 1.83 | 3.98 | 1.13 |
| Plants bought | 3.10 | 0.90 | 4.18 |
| Dice owned at Battle 1 | 7.8 | 10.0 | 7.1 |
| Average roll of dice owned | 3.87 | 4.08 | 3.52 |
| D8 or larger owned | 1.85 | 3.55 | 1.25 |
| Plants after round 3: 0 / 1 / 2 / 3 / 4 / 5 | 3 / 6 / 4 / 10 / 5 / 12 | 19 / 8 / 11 / 2 / 0 / 0 | 0 / 1 / 0 / 11 / 7 / 21 |
| First Pop: before Battle 1 / between 1 and 2 / later / never | 12 / 18 / 9 / 1 | 0 / 15 / 18 / 7 | 21 / 14 / 5 / 0 |
| At least one Plant / at least one die bought | 37 / 38 | 21 / 40 | 40 / 35 |

**Criteria.**

| # | Result | Verdict |
|---|---|---|
| A1 | DF − C +2.15, DF − GF +2.85 dice | pass |
| A2 | DF − GF +0.56, DF − C +0.21 pips | pass |
| A3 | GF 52.5% (needs ≥ 70%); GF − C +22.5 points (needs ≥ 15); DF 0% (needs ≤ 15%) | **fail: GF below 70%** |
| A4 | DF bought a Plant in 21/40; GF bought a die in 35/40 | pass |
| A5 (reported) | Plants bought in rounds 5–6: C 2.45, DF 2.60, GF 1.77. Dice bought or gained between Battles 1 and 2: C 1.38, DF 1.05, GF 1.60 | — |

**Diagnosis of A3** (the 19 Growth First player-games without an early Pop). The Creature starts empty, so five Plants before Battle 1 takes five of the at most six purchases in rounds 1–3.
- These games averaged 4.74 purchases (the 21 early games 5.81), and 24 of their 57 Buys bought fewer than two items.
- 18 of the 19 bought a die before Battle 1: 28 dice, 25 of them in rounds 1–2, including 12 D12s. From the starting dice C values a D12 at about 54 pips, above a Plant plus Growth First's 9.
- In the early games, dice came mostly in round 3, after the fifth Plant.

So the profiles behave distinctly. Growth First's shortfall comes from its strength against C's value for an early large die, combined with hands that pay for only one purchase. It is not an idle modifier.

**Also observed (not a criterion).** Dice First is far from C: it had no Plant at all before Battle 1 in 19 of 40 games, and its first Pop never came in 7. Two bonuses for two raising dice (see the limitation above) make dice nearly always win before Battle 1.

**Open, for the designer.** No setting was changed. Options:
1. Accept DF-v39-02-A and GF-v39-02-A as they are, recording the A3 miss.
2. Define a stronger Growth First, or a milder Dice First, from a new designer scenario, as a new profile under a new name. Check it again on these development seeds, never by wins.

The development evidence stays in `output/playground/pg07b2-dev*` (not yet published).

## Moderate Dice First (designer, 21 Dec 2026)

**Designer's decisions after the development check:**
- Dice First A is too extreme: no Plant at all before Battle 1 in 19 of 40 games. Add a moderate Dice First whose bonus scales with how far a die lifts the dice average, with no fifth-Plant penalty.
- Growth First A is already the moderate Plant profile: it bought a die before Battle 1 in 35 of 40 games. It stays as it is.
- The 70% target of A3 is withdrawn as too high for a soft preference. Dice First A remains registered as the extreme variant.

**Dice First B** (`DF-v39-02-B`, `data/players/opening/dice-first-moderate.properties`, second file format `leaf-opening-profile-v2`, sources `DiceLiftPreferenceModifier.kt` and `OpeningProfileV2.kt`)
- **Lift bonus, 6 pips per pip of lift.** Applies before Battle 1, to a die whose average roll is above the average of the dice owned: from the starting dice (average 3.0) that is D12 +21, D10 +15, D8 +9, D6 +3. A second die in a plan is judged against the new average.
- **Plants:** valued exactly as C values them.
- **Calibration:** 6 is the smallest whole number for which a D12 (54.0 + 3.5 × 6 = 75.0) beats Root Awakening + Root Four More (72.8) in designer scenario E. 5 gives 71.5.
- The first-format files and their sources are unchanged, so Dice First A and Growth First A keep their identities and their development evidence.

**Roster:** `opening-moderate-v39-02` (experimental): `HB-v39-02-C`, `DF-v39-02-B`, `GF-v39-02-A`. The same development seeds: 10 pairs, mechanical 280000, strategy 380000, 60 games.

**Acceptance criteria for Dice First B** (recorded before any of its games; 40 player-games per profile, before Battle 1 unless stated):

| # | Measure | Pass when |
|---|---|---|
| B1 | Dice bought | DF-B ≥ C + 0.5, and DF-B ≥ GF-A + 1.0 |
| B2 | Average roll of the dice owned at Battle 1 | DF-B ≥ C + 0.1, and DF-B ≥ GF-A + 0.25 |
| B3 | Moderation: Plants bought | DF-B buys at least one Plant in ≥ 36/40 player-games and averages ≥ 2.0 Plants |
| B4 | Fifth-Plant timing: first Pop before Battle 1 | DF-B ≤ C − 10 points; GF-A ≥ C + 15 points |
| B5 | Integrity | 60/60 complete, 0 errors, all games replay to their rows |
| B6 (reported) | First Pop never earned; Plants in rounds 5–6; dice between Battles 1 and 2 | — |

Wins are not criteria. A failure is diagnosed and taken to the designer; no setting is changed here.

**Development results for Dice First B (21 Dec 2026).**
- **Run:** `bin/playground_challenge run --roster data/players/rosters/opening-moderate-v39-02.properties --pairs 10 --seed 280000 --strategy-seed 380000 --out output/playground/pg07b2-moderate`. Roster digest `29ed6e5d18d3…`, schedule digest `72ac5ad27266…`. 60/60 complete, 0 errors (226 s).
- **Observe:** `observe --into output/playground/pg07b2-moderate-observe` replayed 60/60 matching (217 s).

| Before Battle 1, per player-game | C | Dice First B | Growth First A |
|---|---:|---:|---:|
| Dice bought | 1.83 | 2.83 | 1.18 |
| Plants bought | 3.13 | 1.35 | 4.15 |
| Purchases in rounds 1–3 | 4.95 | 4.17 | — |
| Average roll of dice owned | 3.89 | 4.31 | 3.54 |
| D12 / D20 bought | 13 / 12 in all | 35 / 27 in all | — |
| Plants after round 3: 0 / 1 / 2 / 3 / 4 / 5 | 3 / 5 / 5 / 10 / 5 / 12 | 14 / 9 / 10 / 5 / 0 / 2 | 0 / 1 / 1 / 11 / 5 / 22 |
| First Pop: before Battle 1 / between 1 and 2 / later / never | 12 / 20 / 6 / 2 | 2 / 19 / 16 / 3 | 22 / 12 / 6 / 0 |
| Plants in rounds 5–6; dice between Battles 1 and 2 (B6) | 2.43; 1.25 | 2.98; 0.90 | 1.78; 1.70 |

| # | Result | Verdict |
|---|---|---|
| B1 | DF-B − C +1.00, DF-B − GF-A +1.65 dice | pass |
| B2 | DF-B − C +0.42, DF-B − GF-A +0.77 pips | pass |
| B3 | A Plant bought in 26/40 (needs 36); 1.35 Plants (needs 2.0) | **fail** |
| B4 | DF-B 5% (C 30%); GF-A 55% | pass |
| B5 | 60/60, 0 errors, 60 replays match | pass |

**Diagnosis of B3.** Scaling by lift rewards the largest dice most.
- A D20 (average roll 10.5) lifts a pool averaging about 3.3 by about 7 pips, so it gets about +43 pips; a D12 gets about +19.
- Dice First B bought 27 D20 and 35 D12 before Battle 1; C bought 12 and 13.
- One large die takes most or all of a hand, so purchases fall from C's 4.95 to 4.17, and Plants are what go missing.
- The games without a Plant are sequences of D10, D12 and D20.

It is milder than Dice First A (14 games without a Plant after round 3, against 19), but not yet the moderate profile the designer asked for. No setting was changed; the next step is the designer's.

## Dice-development weight (designer direction, 21 Dec 2026)

Supersedes the capped Dice First proposal in [DICE_FIRST_DESIGN_NOTES.md](DICE_FIRST_DESIGN_NOTES.md), which stays as the record
of earlier attempts. A v3 profile is C with one number *m*. Before Battle 1, in Cultivation, C's Buy runs with
`buy.die_per_lift_pip` and `buy.die_per_pip_below_target` multiplied by *m*; Plants, costs, payment, upgrades and effects are C's.
A Buy started with fewer than 5 dice owned uses C unchanged, and so do Battle and every round from Battle 1 on. 1.00 is C.

- **Code:** `OpeningProfileV3.kt` (strict reader, factory) and `OpeningBuyRouter.kt` (picks C's Buy or the reweighted Buy once per
  Buy and keeps it for that Buy's second purchase and payments), both bound by SHA-256 in each profile file.
- **Make a weight:** `python3 bin/opening_profile.py create --weight 1.10 --out data/players/opening/<name>.properties`. No code change.
- **Validate it:** the registry loads it on use (`bin/playground_challenge dry-run ...` or the tests). Refused: repeated, missing or
  unknown fields, wrong rules or scope, a weight that is not finite and positive, changed or reordered sources.
- **Register it (provisional only):** `python3 bin/human_baseline_candidate.py register <NAME> doc/playground/evidence/pg05/99f0e0c2… --parent HB-v39-02-C --opening <file>`.
- **Sweep weights without touching `data/`:** `python3 bin/opening_profile.py sweep --weights ... --dir output/playground/<folder>`, then
  `bin/playground_challenge run --roster <folder>/rosters/<roster> --registry <folder>/development-registry.properties ...` and observe.
  Runs record the roster path, the development registry and its digest, and each v3 member's weight, coefficients and parent.
- **Tests:** `./gradlew simulationTest --tests '*OpeningProfileV3Test'` (14): parity at 1.00 in both seats, die values 27/54/90 →
  31.05/62.10/103.50 at 1.15, alternatives, scenario E, scope, isolation, Buy sequences, file identity.

### Sweep results (protocol v1, 21 Dec 2026)

Protocol: [OPENING_WEIGHT_PROTOCOL.md](OPENING_WEIGHT_PROTOCOL.md), written before any game. Weights 1.00–1.35, each against C and
GF-A on development seeds 280000–280009 / 380000–380009 in both seat orders: 8 × 40 games, 0 errors, 320/320 replays match.
1.00 reproduced the 20 reference C vs GF-A games in result and every purchase by both players. Evidence:
`data/research/2p/results/PG-07b/dice-weight-sweep/` (report `files/report/weights.md`).

| Before Battle 1 (40 openings) | 1.00 | 1.05 | 1.10 | 1.15 | 1.20 | 1.25 | 1.30 | 1.35 | GF-A |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| Dice bought | 1.77 | 2.27 | 2.65 | 2.75 | 2.88 | 3.17 | 3.27 | 3.15 | 1.20 |
| Average roll owned | 3.87 | 3.91 | 4.06 | 4.06 | 4.15 | 4.11 | 4.12 | 4.22 | 3.54 |
| Plants bought | 3.23 | 2.73 | 2.17 | 2.00 | 1.85 | 1.57 | 1.48 | 1.52 | 4.15 |
| A Plant bought (of 40) | 37 | 36 | 35 | 34 | 30 | 26 | 24 | 26 | 40 |
| D6 + D8 per opening | 0.45 | 0.70 | 0.71 | 0.80 | 0.73 | 0.97 | 1.02 | 0.90 | 0.55 |
| First Pop early (of 40) | 12 | 5 | 4 | 4 | 4 | 4 | 4 | 4 | 22 |
| Openings changed vs 1.00 | – | 22 | 28 | 32 | 33 | 36 | 36 | 35 | – |
| Goals met | B3 B5 | B1 B3 B4 B5 | B1 B2 B4 B5 | B1 B2 B4 B5 | B1 B2 B4 B5 | B1 B2 B4 B5 | B1 B2 B4 B5 | B1 B2 B4 B5 | |

**No weight meets B1–B5; PG-07b.2 stays open.** 1.05 adds the half die (B1) but barely raises quality (+0.04, B2 needs +0.10).
From 1.10 quality passes but B3 fails: 1.10 misses by one opening (35/40, mean 2.17 passes), 1.15 by two (34/40, mean exactly 2.00).
The effect is the same against both opponents (matched Δ dice within 0.15). Changes start with a better die in place of a Plant
(e.g. round 2, 9 to spend: Root Four More at 1.00, a D8 at 1.15). Cheaper dice grow with the weight (D6 + D8 0.45 → 0.80 at 1.15),
the expected cost of equal catch-up per improving die. Shortage fallback never fired. Plants recover partly in rounds 5–6
(2.27 → 2.70 at 1.15) but fewer are owned before Battle 2 (5.45 → 4.67). Challenge games record no plan reasoning, so the traces
show choices and payments without plan scores.

### Designer decision: weight 1.10 accepted (22 Dec 2026)

**`DF-v39-02-C` is the provisional Dice First personality:** weight 1.10, `data/players/opening/opening-dice-110.properties`
(`1920653f968c…`), byte-identical to the swept profile `ODW-v39-02-C`.

- **Designer-approved exception to B3.** B3 asked for a Plant bought in at least 36/40 openings; 1.10 measured 35/40. Its mean of
  2.17 Plants (goal 2.0) is satisfactory. B1, B2, B4 and B5 pass. The criteria, the protocol's decision rule ("none") and the
  measured results above stay as recorded: this is an exception, not a revised criterion.
- **Reason:** the objective is a meaningfully differentiated, competent dice-oriented buyer, and 1.10 sufficiently represents it.
- **Not tuned further.** Competitive results never change this personality. Every earlier profile and the whole sweep are kept.
- **Next:** the matched competition against C and GF-A on roster `opening-competition-v39-02`
  ([OPENING_COMPETITION_PROTOCOL.md](OPENING_COMPETITION_PROTOCOL.md)).

### Designer review of the competition: PG-07b accepted (22 Dec 2026)

- **PG-07b is complete.** The dice-oriented and Plant-oriented openings are encouraging evidence of competitive viability. No sign
  of a dominant opening is concerning enough to delay formal research.
- **Qualifications kept.** Equal strength is not established, and the causal effect of Growth Pops is open (RS-02 to RS-04).
- **`DF-v39-02-C` stays at 1.10,** without further calibration. All experimental profiles and published evidence are kept.
- **Battle 2 lead.** Dice First's lower Strike VP at Battle 2 is kept for PG-14a / RS-15a
  ([DICE_REFINEMENT.md](DICE_REFINEMENT.md#lead-from-pg-07b3-battle-2)). Not investigated now.
