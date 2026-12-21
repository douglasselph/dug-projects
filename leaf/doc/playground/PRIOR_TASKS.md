# Archived development record through December 19, 2026

Historical copy of the previous root backlog. Only link destinations have been rebased. All priorities, commands, statuses and instructions below describe their original period. Use [the active plan](../../TASKS.md) for current work. Paths in prose and commands remain relative to the repository root.

---

# Leaf & Let Die - Active Research and Engineering Tasks

## Road to research (set 16 Dec 2026)

**Goal.** Before the real research starts, the simulator must reliably answer three questions about each card and each new game feature:
- Does it work as written?
- Does it create an easy win or exploit?
- Does it dominate once present?

That is goal A (and B, D) in [`doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md`](../LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md). The tasks below are in order, and each is sized for one reviewable change. Finish each with exact commands and results, an entry in [`V39_01_MIGRATION.md`](../rules/V39_01_MIGRATION.md), and a ✅ here.

**Where research starts.** Research begins after R-21. Do not start broad balance runs, personality tuning beyond R-08–R-19b, or all-36-card screens before then.

**Renumbered 17 Dec 2026.** A new R-09 (shared Human Baseline settings) was inserted, so the former R-09–R-19 became R-10–R-20, and R-21 was added as a later idea. Migration-record entries written before this date keep the old numbers.

**Renumbered again 17 Dec 2026.** A new R-12 (one value scale) was inserted after R-11, so the former R-12–R-21 are now R-13–R-22. Migration-record entries keep the numbers they were written with.

### Phase 1 · Foundations

- [x] **R-01 · Adopt the v39-02 rulebook.** ✅ 16 Dec 2026. No engine change; edition `v39-02`. One removed `bin/` script was restored (see the [record](../rules/V39_01_MIGRATION.md)).
  - **Source:** `doc/rules/Leaf_and_Let_Die_v39-02small.pdf`, SHA-256 `61b6b882c9f4a7a43b3282395ae8c1917b30e20a653a8eaad1584dc63fc48e25`. Rulebook PDFs in `doc/rules` are gitignored, so record the hash and keep the file local.
  - **Changes from v39-01 (text and word diff):** five, and the engine already matches all of them.
    - the general resolution principle;
    - Root & Scoot withdrawal from an empty square;
    - Reap What You Roll's required discard;
    - Vine Yield: 1 VP for a 1, +1 with a Flower and a second 1, at most 2 VP;
    - a Growth Pop in Battle costs 1 Support Action.
  - **Verify:** run the focused tests that cover these five (V39RootsTest, V39VinesTest, V39GrowthPopTest, V39EngagementAccountingTest).
  - **Edition label:** set `ResearchIdentity.EDITION` and the `bin/human_baseline_resync_card_balance` labels to `v39-02`, and update any tests that pin the string. No v39 evidence exists yet, so nothing is invalidated. Leave `StrikeScoring.VERSION` alone; the rule it names did not change.
  - **Docs:** repoint README, CLAUDE.md, `doc/README.md` and the migration record from the v39-01 PDF (now deleted locally) to v39-02. Note that the 16 Dec designer decisions are now printed rules. The no-effect activation ruling remains a designer decision.
  - **Cleanup:**
    - Commit the trailing-newline fix to the two example question specs.
    - Several November Human Baseline items below say "awaiting Ubuntu tests". Mark them passed where their tests are in the green local suite.
- [x] **R-02 · Clear the Python failures.** ✅ 16 Dec 2026. 81 Python tests pass. Note: the empty resync layer *is* official data; see the [record](../rules/V39_01_MIGRATION.md).
  - **Problem:** the plant-question tools still identify current-rules runs as `game_revision v38-01` with the archived v38 rulebook.
  - **Provenance:** move `bin/lib/research_ruleset_provenance.py` to v39-02 identity: edition, rulebook hash and catalog digest from `bin/audit_v39_research.py`.
  - **Questions:**
    - Add v39 copies of the two `-v38` example questions, with Three Engagements and official data, not the empty resync CSVs.
    - Point the tests at them, and keep the `-v38` files as history.
  - **Gate:** `python3 -m unittest discover -s bin/tests -p 'test_*.py'` passes with 0 failures and 0 errors.
- [x] **R-03 · Bring the card-question runner to v39.** ✅ 16 Dec 2026. Three Engagements and Full by default; each output folder records and enforces its run identity; 9-game smoke run passed and resumed.
  - **Defaults:** `R3APlantScreenMain` (and the `bin/r3a_plant_screen` launcher) default to the pre-v38 battle structure. Make Three Engagements, `GameMode.FULL` and v39 identity the defaults. A current question must not run the old structure.
  - **Tests:** add Kotlin and Python tests for the defaults and for the identity written into results.
  - **Smoke:** one tiny run (a few games), with its result recorded. Ask before running anything longer.
- [x] **R-04 · Close the acceptance gaps.** ✅ 16 Dec 2026. Dice conservation added and shown to catch a planted leak; packaged gate PASS; A03 guard retired (designer decision).
  - **Dice count:** add a dice-conservation check to `V39AcceptanceGameReplayTest`. No die may be created or lost across Supply, Hand, Discard, Mulch, Strike squares and the Graft Bed. Critters, tokens, Plants and Wisps are already checked.
  - **Packaged gate:** run `bin/verify_current_card_mechanics` once (ask first; it is long).
  - **Decision for the designer:** the `bin/a03_verify_boundaries.py` guard fails against its pre-v39 protected baseline. Either rebaseline it after review, or retire it.
- [x] **R-05 · Prove the tests can catch a broken card (controls).** ✅ 16 Dec 2026. All four controls detected on Root Four More, Vine Yield and Sapping Snapdragon in full games and through the pair tool; two pair-tool bugs fixed.
  - **Controls:** under v39 Full rules, confirm that each research control routes, executes and is detected:
    - `RESEARCH_NO_EFFECT` (negative control);
    - `RESEARCH_GAIN_TWENTY_VP` (obvious positive control);
    - `RESEARCH_RAISE_DIE_PLUS_20` and `RESEARCH_DRAW_FOUR_DICE` (non-VP positive controls).
  - **What "detected" means:**
    - the treated seat receives the effect and the control seat does not;
    - the effect's real output is measured;
    - the untreated matched games stay identical.
  - **Representative cards:** one Root, one Vine and one Flower. A control that is not detected means *Investigate*, never a pass.
- [x] **R-06 · Add a switch for each new feature.** ✅ 16 Dec 2026. `GameFeatures` switches for Wisps, Butterflies, Growth Pops and Wispquake (designer's list; Mulch and the Wisp transfer cards are never switched off). Defaults follow the mode; run identity names any switch that differs.
  - **Open for R-21:** the study runner (`R3APlantScreenMain` / `bin/r3a_plant_screen`) does not yet take switches; add them when the feature studies are planned.
  - **Design note for R-21:** Butterflies are gained only from Pollinating Wisps and Alluring Nectar, so a Wisps-off game nearly removes Butterflies too.

### Phase 2 · Simulated players use every card well

The simulated players must use each card the way a sensible human would, or the simulations cannot judge the card.
- **Human Baseline gaps today:**
  - most new or reworded v39 effects carry flat placeholder scores (for example, Root Transplant is 45 in either round);
  - Root Transplant's replacement choice and Queen's Blossom's draw-or-Vine choice simply take the first legal option;
  - the "activate only to spend it" option is not offered to any player.
- **Card-by-card process.** For each card, Claude proposes in a few lines how a human would buy, activate and target it. Claude then asks the designer only what does not simply make sense, one question at a time with a recommended default, and usually no more than three questions per card. "Makes sense" accepts the defaults. Each card then gets:
  - **Unit tests:** given a set-up position, Human Baseline buys, activates or targets as agreed, and avoids the agreed mistakes. The effect mechanics are already covered by the `V39*Test` classes.
  - **One integration test:** in a fixed-seed Full game with a forced Grove containing the card, it is offered, bought, activated and resolves with real output, with no illegal or wasted use.
- **Batches.** Each batch below is one task of about four cards. Start each batch from the guide.
- **One value scale (designer, 17 Dec 2026).** Every choice is driven by the expected gain it measures, on the same scale as drawing a die (worth that die's average roll). A weight is used only where an effect has no direct pip value, and it must state its pip equivalent so it stays in step with that scale. From R-11 on, each batch scores its cards this way; R-12 moves everything else onto it.
- **Designer scenarios (mandate, 17 Dec 2026).** A weight's value comes from the designer's answers to concrete choices (the effect against an option of known pip value), asked about three at a time. Each answer becomes a test named "designer scenario: ..." in `DesignerScenarioTest` that sets up the position and confirms the choice. Going forward only, not retroactive.

- [x] **R-07 · Card-play framework.** ✅ 16 Dec 2026. Guide (60 sections), generated inventory with a staleness test, `CardPlayTable` and `CardPlayGame` helpers. The inventory confirms the batch order: R-08 holds four of the eight flat-score cards and Root Transplant's first-legal choice.
  - **Guide:** create `doc/policies/human-baseline/CARD_PLAY_GUIDE.md`, with one section per card: current text, agreed human use (buy / activate / target / avoid), status.
  - **Inventory:** list how each of the 36 Plants, 11 playable Wisps and 12 Round cards is handled today (purpose-built logic, placeholder score, first legal option). Use the inventory to confirm the batch order below.
  - **Test pattern:** establish a shared per-card unit-test helper and a forced-Grove integration helper, reusing the `V39AcceptanceGameReplayTest` machinery.
  - **History:** `doc/rules/CARD_EFFECT_SCENARIOS.md` and `CARD_EFFECT_INTERPRETATIONS.md` are v38-era; reuse their still-valid scenarios.
- [x] **R-08 · Roots A:** Root Transplant (replacement choice), Root Loot, Root Recall, Root & Scoot. ✅ 16 Dec 2026. Agreed play in the guide; Human Baseline follows it; Vine and Again + Transplant ruling and engine fix.
- [x] **R-09 · Shared Human Baseline settings: hold or use a Ready Plant, and Growth Pop buys.** ✅ 17 Dec 2026. Extended the existing hold-for-Battle value (Battle capacity, two rounds out, Water) and added the Growth Pop Plant preference, all as `HumanBaselinePolicy` settings. Defaults are best guesses for the designer to review.
  - **Why:** found while agreeing Root Four More. A spent Plant stays spent until the all-Spent Refresh or Water readies it again, so using a Root in Cultivation gives up its use in the next Battle, and a sensible human plans so that a run of good cards is Ready for Battle. Nothing in the Human Baseline weighs this. Separately, the buy logic gives no credit for a purchase that reaches a Growth Pop threshold (5 and 8); it only uses a Pop once earned.
  - **Hold or use:** a holding value on activating a Ready Plant in Cultivation. It rises as Battle nears and with the number of Ready cards that could chain there. Using the Plant now must beat it: a clearly better buy this turn, or a step toward a Refresh that can actually be reached (all-Spent, Water). Each card's own score then states only how good this particular use is. Detailed planning of a particular Battle sequence across turns is left to the trained players.
  - **Growth Pops:** a strong buy adjustment for a purchase that brings the Plant to 5 or 8 cards, stronger while that Pop is still in the Grove supply. Confirm from the rulebook exactly what counts toward the threshold.
  - **Form:** named settings in `HumanBaselinePolicy` with best-guess defaults agreed with the designer, listed in `doc/policies/human-baseline/HUMAN_BASELINE_POLICY.md`. These are the settings R-22 would later tune.
  - **Tests:** unit tests for each setting in set-up positions; existing suites still pass. Human Baseline behavior changes, so record an evidence note as in R-08.
- [x] **R-10 · Roots B:** Root Double Down, Root Four More, Root Well, Root Kindred. ✅ 17 Dec 2026. Agreed play in the guide; Human Baseline follows it in both rounds; Root Well same-round Water switch (on, the rule); temporary probe deleted.
- [x] **R-11 · Roots C:** Root on a Roll, Root Awakening, Root Appreciation, Root Cause. ✅ 17 Dec 2026. Agreed play in the guide; the first cards on the one value scale (Draw origin, 4 points per expected pip); Battle projections for Awakening and Appreciation.
- [x] **R-12 · One value scale: expected pips, measured against Draw.** ✅ 17 Dec 2026. Designer scoped it as the shared scale now: 4 points per pip everywhere, the weights file `data/ai/human-baseline-pip-equivalents.properties` set from designer scenarios (`DesignerScenarioTest`), Supports and Done on the scale, Draw given the same new-cost bonus, the twelve Roots on the Draw origin, and the generated `CARD_CALIBRATION.md`. Each later batch moves its own cards (and their Battle fallbacks) onto the scale; the calibration table lists the cards still to move.
  - **Why (designer, 17 Dec):** the Human Baseline must be driven by the measured expected gain, not by fixed numbers. Found in R-11: a Cultivation Plant activation starts from a hand-set number per card (30–85), adds 3 points per pip gained where Draw adds 4, and can beat Draw while gaining nothing (Root Cause with no useful flip scores 69 against a D6 Draw's 49). In Battle, cards with a Strike projection are already on one scale; the rest fall back to fixed numbers.
  - **Cultivation:** Draw (35 + 4 per expected pip) is the reference. Score every Plant activation, Round effect, Wisp and Support action (Bee, Worm, Water, Mulch, Sunlight, Butterfly) as expected pips gained on that scale, and remove the fixed per-card numbers. Settle in the same terms the Buy-tier bonus (cards get it, Draw does not), the Done benchmark (55, a 5-pip Draw), and the R-09 hold-for-Battle and Refresh values.
  - **Battle:** every Main and Support candidate on the Strike projection (the change in each Strike Square's total and what it does to the Strike's outcome). Add projections for the cards still on a fallback score.
  - **Effects with no direct pip value** (VP, Critters, Wisps, Water, Refresh, card swaps, Growth Pops): one table of pip equivalents in `HUMAN_BASELINE_POLICY.md`; each weight cites its row.
  - **Out of scope:** long-term value such as keeping a bigger die after an upgrade (designer, 17 Dec, on Root Awakening). That is advanced play for the trained players.
  - **Re-check:** the R-08 and R-10 cards and the R-09 settings on the new scale.
  - **Tests:** a generated calibration table, like the inventory and with a staleness test, listing each card's score in a reference position next to Draw's; unit tests that an activation gaining nothing never beats Draw. Human Baseline behavior changes, so record an evidence note.
  - **Size:** may split into Cultivation and Battle tasks.
- [x] **R-13 · Vines A:** Shift Happens, Vine and Again, Vine and Punishment, Vine Yield. Done 17 Dec: on the one value scale; Vine Yield's research pins removed; new weight `shift.ready_later_share`; Battle VP now the weights file's `vp` ([migration](../rules/V39_01_MIGRATION.md)).
  - **From R-05 and R-12:** Human Baseline never bought Vine Yield at official strength in R-05; since R-12 it is bought (2 of 6 games) but never activated. `V39ResearchControlTest.KNOWN_UNRESOLVED` pins this and fails once it resolves; then remove the entry.
  - **From R-12:** the treated seat no longer grafts Vine Yield in the 3 control games, so its +20 VP, +20 raise and draw-four controls are pinned in `KNOWN_UNDETECTED`. Each R-13 to R-19 batch also moves its cards onto the one value scale (`CardCalibration.ON_SCALE`, `CARD_CALIBRATION.md`), with Battle fallbacks replaced by Strike projections.
  - **From R-09:** the treated seat stopped resolving Vine Yield's +20 raise control. Detected again after R-10 and unpinned, but it still rests on few activations; Vine Yield's own play is this batch's job.
- [x] **R-14 · Vines B:** Low & Behold, Parting Thorn, Saplink Trellis, Vine and Dine. Done 17 Dec: on the one value scale; new weights `wound.snip_battle` and `deny.share` ([migration](../rules/V39_01_MIGRATION.md)).
  - **Decided 17 Dec:** every on-scale card costs the full `hold_for_battle.max` to spend before Battle. Later batches: a card's own measured Battle worth would be better, if a reasonable guess at the next Battle hand appears.
- [x] **R-15 · Vines C:** Reap What You Roll, Berry Tasty, Rise and Vine, Vine's the Limit. Done 17 Dec: on the one value scale; the chained Root carries its own hold cost; no hold cost two rounds before Battle ([migration](../rules/V39_01_MIGRATION.md)).
- [x] **R-16 · Flowers A:** Alluring Nectar, Bloom Backbone, Sapping Snapdragon, Someday Sunflower. Done 17 Dec: on the one value scale; Nectar steals whenever it can; no new weight ([migration](../rules/V39_01_MIGRATION.md)).
- [x] **R-17 · Flowers B:** Bee-loved Bloom, Bloom Backflip, Gust of Petals, Petal To Die 4. Done 17 Dec: on the one value scale; the Bee boost counts only when it reaches a new Buy cost; no new weight ([migration](../rules/V39_01_MIGRATION.md)).
- [x] **R-18 · Flowers C:** Bursting Blossom, Forget-Me-Not, O Edelweiss, Queen's Blossom (draw-or-Vine choice). Done 17 Dec: on the one value scale, so every Plant is now; the chained Vine carries its hold cost; Human Baseline makes the Queen's choice; no new weight ([migration](../rules/V39_01_MIGRATION.md)).
- [x] **R-19 · Wisps:** the 11 playable Wisps (when to play or hold; transfer targets). Done 17 Dec: on the one value scale, so every card is; a played Wisp gives up its VP; owned-Butterfly and held-critter weights; Overgrowth and Pocketed Spark random gates removed; Berry Patient 2-player card fix left open for the designer ([migration](../rules/V39_01_MIGRATION.md)).
- [x] **R-19b · Round cards and spending a Plant** (split from R-19 on 17 Dec). Done 17 Dec: Round effects on the one value scale; new weight `die.gained_per_cultivation_round`; Sunlight and Mulch random gates removed; Human Baseline opts in to no-effect activation as the last Ready Plant; Refresh credit corrected; Swish left unmeasured ([migration](../rules/V39_01_MIGRATION.md)).
  - **Gap:** Swish needs per-Strike paid-Support counts in the Battle view to be measured.
  - **Watch (R-21):** Water is now taken about ten times as often and Mulch rarely (20-game check in the migration entry). Review with the designer if the pilot shows Water crowding out Draws.

### Phase 3 · Trained players and first pilot

- [x] **R-20 · Trained-player pipeline on v39.** Done 18 Dec: all eight families train from zero weights and evaluate on v39; trainers default to zero weights and 2 players; pre-v39 weights moved to `data/ai/legacy` ([migration](../rules/V39_01_MIGRATION.md)).
  - **Watch (R-21):** at trainer defaults a learned Buy policy beat the Human Baseline 83% to 17% on 200 held-out samples, buying cheap 2-VP Roots and no Flowers. Review with the designer before relying on the Human Baseline as the reference opponent.
  - **Open:** market-confirmation template still points at a legacy file; `pythonTest` smoke tests need the never-committed `bin/research_python` launcher.
- [x] **R-20b · Value-based Buy** (inserted 18 Dec, before the pilot, at the designer's request). **Closed 20 Dec by PG-02:** disposition in [BASELINE_REVIEW.md](BASELINE_REVIEW.md#r-20b-disposition-closed).
  - **Why:** the Human Baseline still chose Plant-or-die by a weighted coin and a Plant's price by a random draw, so a card's effect hardly mattered; a learned Buy beat it 83% to 17%.
  - **Agreed (designer, 18 Dec):** a Plant is worth its VP (`vp`) plus its measured gain per use (the card's play evaluator, on the current hand) × 0.4 uses per round left, Battle rounds counted 1.25×; plus a reached Growth Pop: the Plants' typical gain × rounds left × 0.5. A die is worth (its average − your dice's average) × 0.25 per round left, so dice that lower your rolls are not bought. Spent Bees and Worms cost `bee.held` / `worm.held`. Unspent pips are lost. The random coin, price draw, willingness rolls and the diversify rule go.
  - **Close calls (designer):** options within a band of the best may be chosen, the chance tapering to zero at the band's edge (20% default in the weights file, overridable per personality). Buying only for now; R-23 extends it.
  - **Dice (designer, 18 Dec):** scenario-driven. The first die rule bought no dice and pools ran out; twelve answered Buy scenarios (A–L) are now tests and the die math is fitted to pass them all (5-dice minimum, flat until one Battle is left).
  - **Then:** re-run the learned-vs-Human Baseline Buy check (done: learned 18.75% vs 54.0%). Card-play seeds re-pinned. Still open: the Vine's the Limit vs two Roots toss-up.
- [ ] **R-21 · First card-question pilot.**
  - **Run:** the generalized question path on two or three representative cards, with the R-05 controls, to produce full per-card reports (research document §4).
  - **Agreed (designer, 18 Dec):** the Grove is the rulebook's first-game list (p. 5: Root Four More, Root Awakening, Root Loot; Vine Yield, Low & Behold, Vine's the Limit; Sapping Snapdragon, Bloom Backflip, Queen's Blossom), the default for the question tools too (they used Root Kindred and Shift Happens in two slots). Cards: Root Four More, Vine Yield, Sapping Snapdragon. About 400 held-out games per matchup. Root Well check: Human Baseline in both seats, 1000 games rule on and 1000 off, same seeds; flag an owner gain of 5 points or more.
  - **From R-05:** at the 8-game smoke budget only the +20 VP control moved win share; the +20 raise (640 pips) and draw-four (199 dice) controls were measured but showed no outcome change. Size the pilot so the non-VP controls show an outcome difference, or report that they don't.
  - **Root Well exploit check (designer, 17 Dec):** compare games with Root Well's same-round Water on (the rule) and off, to confirm the Root Well → Water → Refresh combo is not an unfair exploit.
  - **Then:** review the results with the designer and plan the all-card study and the feature (R-06) studies. **Real research starts here.**

### Later · ideas, not yet scheduled

- [ ] **R-22 · Tuned Baseline: a second kind of trained player.**
  - **Three kinds of player, named to keep them apart:**
    - *Human Baseline:* hand-set scores and settings, the designer's best guess at how a sensible human plays. It stays a human reference and is never tuned for strength.
    - *Learned players* (`player/decision/learned/`): the existing trained players, linear weights over game features, trained from play (R-20).
    - *Tuned Baseline:* the Human Baseline's own decision logic, with its settings (the `HumanBaselinePolicy` values and the R-12 pip equivalents) searched by a *Baseline Tuner* for the values that play best. Not a human reference; another trained opponent, coded differently from the Learned players.
  - **Needs:** the settings gathered into one readable and writable file (a *Baseline settings file*), with the Human Baseline defaults as its starting point; a Baseline Tuner that varies them, plays games and keeps the best; and Tuned Baseline settings stamped with rules identity, seeds and budget, like Learned weights.
  - **Use:** a second, independently built strong opponent for exploit searches. A card that both trained kinds abuse is stronger evidence than one found by either alone. Comparing tuned with hand-set values also shows which of the designer's guesses matter.
  - **When:** after R-21, once the designer schedules it. Ask before any long run.
- [ ] **R-23 · Uncertainty: a random choice between close options.**
  - **Why (designer, 17 Dec):** where a human is genuinely unsure, such as Shift Happens readying a Root Four More versus Drawing a D6, a real player sometimes goes either way. A little randomness between close options makes the Human Baseline more realistic.
  - **Shape:** when the top options score within a set margin (in pips), choose among them with strategy RNG (never mechanical RNG), weighted by score. The margin goes in the weights file, set by designer scenarios like the other weights. The existing random rule for weak Plant activations folds into it.
  - **Care:** seeds stay reproducible, and decision traces record that a close call was randomized. Fixed-seed tests that depend on a close call will need new seeds.
  - **When:** a later idea, not scheduled; the designer decides when.

---

**December 16, 2026 | v39-01 post-acceptance rulings** — [Decisions](../rules/V39_01_MIGRATION.md). A Ready Plant may be activated only to spend it. The engine supports this, and it is offered only to directors that opt in; no current policy does. Late-Flower readiness is intended. Full Gradle rerun: 2,068 + 89 + 298 passed, 1 opt-in skip.

**December 16, 2026 | v39-01 Task 17** — [Acceptance](../rules/V39_01_MIGRATION.md). The migration is mechanically accepted and was committed as `081b1b29`.
- Designer decisions of 16 Dec are recorded. Reap What You Roll and Root & Scoot were corrected.
- All 21 Root, Vine and Flower gates were released by family after their focused tests passed. The guard is retained.
- Results:
  - `test integrationTest simulationTest`: 2,067 + 89 + 298 passed, 1 opt-in skip.
  - Fixed-seed Training/Full replay matrix: 30/30 passed.
- v39-01 PDF is authoritative; v38-01 is archived. The plan is in [V39_01_MIGRATION_PLAN.md](../rules/V39_01_MIGRATION_PLAN.md).
- Open items moved into the *Road to research* tasks above (R-02 Python failures, R-04 dice audit). Obsolete `bin/` scripts were removed in `073d312d`.

**December 15, 2026 | v39-01 Task 16** — [Policy and research compatibility](../rules/V39_01_MIGRATION.md). Task 15 passed locally per Doug. Run Task 16 Kotlin checks before Task 17. Keep full-game guards in place. Use python3 bin/audit_v39_research.py for the file inventory.

**December 15, 2026 | v39-01 Task 15** — [Final scoring](../rules/V39_01_MIGRATION.md). Verified all 48 printed identities against the exports. Run the Kotlin scoring and export checks before Task 16, policy compatibility. Full-game gates remain in place.

**December 15, 2026 | v39-01 Task 14** — [Flowers](../rules/V39_01_MIGRATION.md). All twelve definitions have routes. Run the Kotlin checks and confirm partial cost-17 resolutions before reviewing full-game readiness. Next is Task 15, final scoring.

**December 15, 2026 | v39-01 Task 13** — [Vines](../rules/V39_01_MIGRATION.md). Verify the seven newly routed Vine effects in Kotlin before lifting their full-game guard. Confirm the empty-target cases. Task 14 covers Flowers.

**December 15, 2026 | v39-01 Task 12** — [Root audit](../rules/V39_01_MIGRATION.md). All twelve identities mapped. Run the Kotlin checks and review the seven guarded routes before clearing their full-game gate. Task 13 covers Vines.

**December 15, 2026 | v39-01 Task 11** — [Wisp and Butterfly audit](../rules/V39_01_MIGRATION.md). Added executable cases for every physical definition and a separate deck event. Fixed Overgrowth's one-step fallback and direct Build claims. Kotlin verification awaits Gradle 8.13. After verification, Task 12 covers Roots. The 21 Plant gates remain.

**December 15, 2026 | v39-01 Task 10** — [Wisp transfers and Wispquake](../rules/V39_01_MIGRATION.md) routed. The catalog matched and 17 Python tests passed. Gradle bootstrap blocked Kotlin verification. Verify locally before Task 11, remaining Wisps and Butterflies. All 21 pending Plant effects remain gated.

**December 15, 2026 | v39-01 Task 09** — [Round cards](../rules/V39_01_MIGRATION.md) routed. The catalog and 17 Python checks passed. Verify Kotlin locally before Task 10, Wisp transfers and Wispquake. The remaining 24 effect gates still apply.

**December 14, 2026 | v39-01 Task 08** — [Growth Pops](../rules/V39_01_MIGRATION.md) implemented for Full Build and Engage. Catalog matched and 17 Python checks passed. Gradle bootstrap blocked Kotlin verification. Verify locally before Task 09, Round cards. Existing readiness gates remain.

**December 14, 2026 | v39-01 Task 07** — [Engagement action accounting](../rules/V39_01_MIGRATION.md) reviewed and updated. Catalog and 17 Python checks passed. Kotlin verification awaits Gradle 8.13. Next is Task 08, Growth Pops. Official readiness gates remain in force.

**December 14, 2026 | v39-01 Task 06** — [Strike scoring and finishing](../rules/V39_01_MIGRATION.md) updated. Run the focused Kotlin checks before Task 07, Engagement action accounting. The catalog matched and 15 Python tests passed. Gradle bootstrap blocked here. Keep historical scoring runs separate.

**December 14, 2026 | v39-01 Task 05** — [Build through Cleanup](../rules/V39_01_MIGRATION.md) updated. Review simultaneous decision passes and spatial assumptions there. Catalog matched and 15 Python checks passed. Focused Gradle verification blocked before compilation. Task 06 follows local checks. All 29 pending gates remain.

**December 14, 2026 | v39-01 Task 04** — [Shared dice and resources](../rules/V39_01_MIGRATION.md) updated. Catalog matched and 15 Python checks passed. Run focused Kotlin tests locally before Task 05. Gradle bootstrap blocked here. Full games still blocked.

**December 14, 2026 | v39-01 Task 03** — [Training and Full setup](../rules/V39_01_MIGRATION.md) implemented. Full is the research default. Mulch belongs to both modes. Vine Yield needs two 1s and a Flower for 2 VP. Catalog unchanged, 15 Python tests passed. Gradle blocked before compilation. Task 04 is next. Keep the 29 pending effect gates in place.

**December 14, 2026 | v39-01 migration** — [Task 02 catalog ingestion](../rules/V39_01_MIGRATION.md) implemented. Audit and 15 Python tests passed. Gradle bootstrap blocked before Kotlin compilation. Full games blocked with 29 pending effects. [Manifest](../rules/V39_01_CATALOG.json) · [ID and override review](../rules/V39_01_CATALOG_CHANGES.md). November evidence below belongs to v38.

---

**Everything below this line is v38-era (November 2026) backlog and history.** It is retained for provenance and is not the active priority unless re-adopted after the v39-01 migration. Its test counts, catalog fingerprints and gates refer to the November catalog.

**Status date:** November 13, 2026 — all revised official effect identities now have implementation routes (`CardEffectReadiness.pending` is empty), but individual card-effect balance is not certified. **NC-25/26 mechanical gate PASS:** the newly uploaded `leaf-current-card-mechanics-20261113-131420.tgz` records 1,807 passed `test`, 88 passed `integrationTest`, and 253 passed `simulationTest` cases (one additional simulation test skipped). It includes the previously repaired integration tests, and its official catalog fingerprint is `1c3ae395d2c24db6db70954b7d81b15b1f4ee6afcec8eb31c0e5a3b12c808ea9`. HEAD at test was `c726183563828c8a580d8dd4e2f9372e8a21965f`; working tree was recorded dirty/unknown. This confirms the regression stage, not full deterministic coverage of every effect, clean source parity or balanced cards.

**A2 calibration attempt, November 13 (`leaf-v38-effect-sensitivity-20261113-135015.tgz`): FAIL_INCOMPLETE.** The v38 official Root Four More R3A training and held-out evaluation completed, but the paired wrapper stopped before suppressed/positive-control comparisons because it counted **two historical fingerprinted directories** and required one. The current changeset fixes this by matching a run's R3A manifest to the current question, Grove, Battle ruleset, source/launcher digests, official CSV/research digests, and training/evaluation settings. It also updates the adapted-countersearch and all-card screening callers, so research history may safely coexist. Python selection tests pass; **the actual four-condition A2 calibration has not yet completed and must be rerun on Ubuntu** before assessing effect sensitivity. Do not advance to 36-Plant balance verdicts based on this failed run.

**NC-27 research follow-up:** `bin/verify_current_card_research_readiness.py` now validates the mechanical evidence against current CSVs and JUnit XML, then optionally executes/validates the existing two-question v38 pilot (Root Four More and Sapping Snapdragon) through the *existing* compile-once, isolated-process runner. It requires actual official effect exercise and enforces provenance, suppression and pairing through the evidence reader. This new gate has Python/unit and plan-only preflight verification; **the Kotlin question pilot has NOT yet been rerun on the November 13 source**. See `doc/research/experiments/card-balance/CURRENT_CARD_RESEARCH_READINESS.md`. NC-24, complete NC-25 effect coverage, the NC-26 current research pilot and A2 sensitivity remain open.

This is the **active top-level backlog**. It is intentionally shorter than the many historical phase/checkpoint documents under `doc/`.

A historical task ID appearing in an older document does **not** mean that task is still open. Inspect current source/tests/results, then use this file as the current prioritization unless the user explicitly changes it.

## Current priority — Human Baseline Build valuation and resource personalities (November 16)

**Status: ORIGINAL BUILD SNAPSHOT PASSED; IMMEDIATE PIP/REWARD ARITHMETIC, FUTURE-ROUND DICE FORECAST, READ-ONLY COMMON BUILD COMPARISON AND RESOURCE PERSONALITY ACQUISITION IMPLEMENTED; NORMAL ROUND COMPOST NOW USES THE FORECAST IN PRODUCTION (NOVEMBER 18), AWAITING UBUNTU ACCEPTANCE.** The uploaded `leaf-human-baseline-build-20261116-214822.tgz` reports `PASS_OBSERVATION_ONLY`, with both simulation snapshot tests passing, four reproducible v38 games, 120 Build decisions and 18 Round-resource lineages. The previous incorrect Wisp filename constant was repaired. Shared immediate arithmetic is implemented; its separate Ubuntu `test` gate is not evidenced by this `simulationTest` capture. A pure, future-only dice lifecycle projector and a read-only common Build-action comparison are implemented with focused tests. The normal Round Compost scorer now **uses** the forecast in production, while the wider common comparator remains read-only. Run the focused tests before marking mathematical or production acceptance complete. See [`doc/policies/human-baseline/BUILD_BEHAVIOR_SNAPSHOT.md`](../policies/human-baseline/BUILD_BEHAVIOR_SNAPSHOT.md). This is the user's explicit new priority for the Human Baseline; it is **not** a request to optimize Human Baseline for wins or import learned-expert coefficients. The intended role is reasonable math plus distinct, fixed human tendencies. It addresses the observed Root Four More Build opportunity-cost failure, so it is a **targeted exception** to the older "defer C04 broad tuning" policy below. Continue NC-24/25 effect and rules correctness gates when implementing affected paths; do not confuse those with valuation quality.

**November 18 verification and decision-quality handoff:** `bin/compare_human_baseline_build` and its Python parser/tests provide an automated observed-choice comparison against the immutable November 16 legacy capture if that archive is available; the wrapper's Python fixture tests passed. Separately, the uploaded **new-policy** capture `leaf-human-baseline-build-20261118-182621.tgz` reports successful observation-only snapshot tests: **4 two-player v38 games, 122 Build records, 65 legal/executable Compost offers, zero Compost selections, and 0/56 scored Compost-versus-Draw opportunities favoring Compost** (mean scored margin −30.7). A focal D12→D20 case had **+16.17 forecast net** against **+10.75 Draw**, yet Draw won final scoring after a **−30** penalty for crossing three Buy-price thresholds. Static rescoring at 5 or 0 penalty per crossed tier makes Compost outrank Draw in only **1/56** or **2/56** comparisons; this penalty is not the sole explanation for the zero-use result. **Decision quality: INVESTIGATE, not PASS or a claim that Compost is weak.** The actual November 16 decision traces are still missing, so no measured pre/post policy transition is established; do not substitute a new-policy capture for the legacy baseline. Full Gradle acceptance is also not demonstrated by these observation runs. See `doc/policies/human-baseline/COMPOST_BUILD_DECISION_COMPARISON.md` and the November 18 decision-quality review. **Resolve the Compost opportunity-cost/personality tasks below before migrating Plant valuations.**

**Detailed source audit, all 36 current Plant effect triage, design constraints, code navigation, test gates and dependencies:**
[`doc/policies/human-baseline/HUMAN_BASELINE_BUILD_VALUATION_AND_PERSONALITIES_PLAN.md`](../policies/human-baseline/HUMAN_BASELINE_BUILD_VALUATION_AND_PERSONALITIES_PLAN.md).

**Source finding:** Current Build scoring already knows actual capped Raises, expected next-die rolls, some upgrade/reroll/Draw mathematics, and legal targets, but it still ranks across independently assigned **legacy priority bases**. Water has inventory constants; Sunlight has a provisional four-pip equivalent; Mulch has timing/target constants and an RNG willingness gate. **Historically**, Compost also had a fixed base plus a small future-round bonus; as of November 18, normal Round Compost uses the new dice-lifetime valuation and no legacy probability gate. Other upgrade-use-now variations still use their legacy heuristic. The earlier source audit found no future-only dice lifetime forecast, unified reward-adjusted Build comparison, or named resource personality; the first two are now implemented as read-only projections. Named/composable Water/Sunlight/Mulch personalities currently affect **Round resource acquisition only**; a Compost preference is **proposed, not implemented**. Their preferences must **not** affect Water Refresh/reroll, Mulch spending, or Sunlight spending: shared tactical evaluators make those decisions. Verify that invariant before behavioral cohorts. Resource-producing Plant effects and the common-value Build migration remain pending. The default director does not enable the optional experimental `modernScoring` path. Ordinary Round Compost is the first narrowly migrated production Build scorer; the read-only common Build comparator and 36 Plant scorers have **not** generally migrated. Do not imply the 36 registered Plant scorers have all passed valuation review.

**November 18 design clarification (extended after decision review):** Water, Sunlight and Mulch personalities govern **acquisition choices only**; spending remains under identical state-dependent tactical rules. The designer now also favors a **fourth, independent Compost preference** for the *choice to upgrade rather than Draw*, because reasonable human players can disagree about investing in future dice versus gaining immediate buying power. A player's personality must **not** change which legal die maximizes the mathematical Compost forecast, alter dice/Buy mechanics, or create additional random decision noise. **A D4/D6 showing 1 or 2 when the next Draw is merely a D4/D6 is a key favorable early-game Compost fixture, not an unconditional hard-coded rule**; later-round timing, reachable purchases, future cycling and actual alternatives still matter. The supplied November 18 source includes no Compost personality axis yet. Earlier guidance to change resource spending by personality is superseded; verify the shared-spending invariant.

### Implementation order — small independently testable changesets

- [x] **Inventory and snapshot existing Build behavior (completed; frozen Ubuntu reference).** Cross-check all 36 official CSV IDs/effective `GameEffect`s with the current scorer/target route; snapshot Draw/Round/Plant chosen alternatives and all legal offers on deterministic v38 seeds. Capture Water/Sunlight/Mulch acquisition **and** subsequent spending. Keep this as an observable old-behavior baseline, not a win-rate goal.
  - [x] Record three current scorer effect-route gaps (Root Appreciation, Alluring Nectar, Bee-loved Bloom) without silently changing their legacy behavior.
  - [x] Implement official Plant scorer/effect inventory, true engine-legal Build offers and chosen alternatives, scored candidates, Support choices, resource transfers/uses, and fixed-seed v38 capture.
  - [x] Add a deterministic replay regression test and a one-command archive-producing launcher; no scoring logic changed.
  - [x] Diagnose uploaded `leaf-human-baseline-build-20261116-210640.tgz` as `FAIL_INCOMPLETE`: snapshot main incorrectly used `CardDataFiles.WISP_CARD_LIST`; correct it to `CardDataFiles.WISP_LIST` without touching the legacy scorer.
  - [x] Reran `bin/capture_human_baseline_build` on Ubuntu: `leaf-human-baseline-build-20261116-214822.tgz` status `PASS_OBSERVATION_ONLY`; two focused simulation tests passed, 4 games, 120 Build decisions, 18 Round-resource lineages. Preserve this unchanged-policy dataset as the reference.
- [x] **Calculate shared immediate pips and roll rewards (tests passed locally 16 Dec 2026).** Reuse existing `DieValueHeuristics`, `CultivationPipOutcome`, `ExpectedDrawProjection` and `SharedDieEffectOutcome`. Expected roll plus eligible roll-1 Critter (provisional +2 equivalent) and roll-2 Wisp (provisional +3 equivalent), while keeping *actual spending pips* separately typed. Account for caps, phase and no-reward effects; no speculative reward from Raise.
  - [x] Add `ImmediatePipValuation` and typed `ImmediatePipValue` with separate expected spending pips, Critter/Wisp option equivalents, supported-die validation and signed reroll/upgrade replacement math; never change production decisions in this step.
  - [x] Add explicit visible reward availability, NORMAL/IGNORE/DEFER support, pure multi-Draw projection, capped Raise and existing deterministic face-effect handling; unsupported effects remain `null` rather than zero.
  - [x] Add focused mathematical/reward regression tests and explain the immediate/future and spending/strategic-value boundaries in [`doc/policies/human-baseline/IMMEDIATE_PIP_AND_ROLL_REWARD_VALUES.md`](../policies/human-baseline/IMMEDIATE_PIP_AND_ROLL_REWARD_VALUES.md).
  - [x] Run `./gradlew test --tests '*ImmediatePipValuationTest'` on Ubuntu and review results; then mark this step complete. *Passed locally in the full Gradle suite, 16 Dec 2026 (R-01).*
- [x] **Forecast dice across future rounds (tests passed locally 16 Dec 2026).** Deterministic, read-only projection of actual Supply→Discard lowest-first cycling and *public* upcoming v38 phase types. **4 draws/Cultivation** by default, 3/5 scenario bounds, 3 opening Battle dice, optional explicitly supplied extra Draws. Record per-die future encounters, purchase latency, strictly future-only expected spending pips and separately estimated reward value; verify D12→D20 expected **+4** per subsequent roll (ordinary upgrades **+1**).
  - [x] Add `FutureDiceForecast`, `FutureDiceZones`, separate per-die/per-round value records, purchase/Hand-upgrade scenario snapshots and visible-only `DecisionContext` adapter; no changes to Build decisions, dice mechanics or RNG.
  - [x] Add test cases for 3/4/5 Draw budgets, real lowest-first refill/cleanup parity, delayed purchased D20, future-only exclusion, upgrade lifetime gains, rewards, explicit special Draw assumptions and invalid inputs.
  - [x] Document assumptions, examples and partial coverage in [`doc/policies/human-baseline/FUTURE_DICE_LIFETIME_FORECAST.md`](../policies/human-baseline/FUTURE_DICE_LIFETIME_FORECAST.md).
  - [x] Run `./gradlew test --tests '*FutureDiceForecastTest' --tests '*ImmediatePipValuationTest'` on Ubuntu and inspect any failures before checking the forecast step complete.
- [ ] **Compare Build actions on a common valuation scale (read-only; tests passed locally 16 Dec 2026; production migration still open).** Keep current-round consequence separate from future-state valuation and compute a typed, explainable result from *actual offered legal Main Actions*. No action scoring is changed yet: Buy thresholds, Plant Refresh and resource options are explicitly partial/unmodeled instead of arbitrary zero or an invented value.
  - [x] Add `CommonBuildActionValuation` / `BuildActionComparison`: Draw1, legal one-step Round Compost targets, Root Four More and straightforward +1 Raises, and Queen's Blossom Draw2; use the same future Draw assumption on both sides of each scenario and report projected target and unpriced consequences.
  - [x] Report current spending pips versus roll-reward equivalents, future spending versus future reward *deltas*, possible Buy-tier crossings and a pip-only ordering; refuse to use a partial result as the production action choice.
  - [x] Add eleven deterministic tests for legal offers/slots, current/future separation, early/late D12→D20, capping, Roll Rewards, Draw2, unsupported Water/Sunlight/Mulch, missing Graft Bed and threshold warnings. Standalone Kotlin checks pass; project Gradle acceptance remains open.
  - [x] Document the measured and unmodeled parts in [`doc/policies/human-baseline/COMMON_BUILD_ACTION_VALUATION.md`](../policies/human-baseline/COMMON_BUILD_ACTION_VALUATION.md).
  - [x] Run `./gradlew test --tests '*CommonBuildActionValuationTest' --tests '*FutureDiceForecastTest' --tests '*ImmediatePipValuationTest'` on Ubuntu and resolve any failures.
  - [ ] Only after personality/resource and target-alignment work: migrate supported production Build decisions from unrelated legacy fixed scores to a comparable value; verify chosen target matches downstream Effect action and old-vs-new decisions are explained. This is *not part of the present read-only patch*.
- [x] **Configure per-player resource personalities (tests passed locally 16 Dec 2026).** Start `NEUTRAL`, `WATER_KEEPER`, `BATTLE_PREPARER`, `WATER_MULCH_NO_SUNLIGHT`. Independently express Water/Sunlight/Mulch `LIKE/NEUTRAL/AVOID` and soft inventory aims (usually 0–2), **without learned win-rate calibration**. Inject via `HumanBaselinePolicy`/director without changing expert policies or another player's preference.
  - [x] Add immutable `ResourcePersonality` / `ResourceGoal` / `ResourceInclination` configuration and four named profiles, including custom per-resource combinations and stable human-readable descriptions for future research manifests.
  - [x] Preserve exact neutral default and configure independent personalities by passing each player's own `HumanBaselinePolicy(resourcePersonality = ...)` to `DecisionDirector.humanBaseline(policy = ...)`. No scoring, action or learned-policy changes in this configuration-only step.
  - [x] Add focused tests for all four profiles, custom independent axes, invalid targets, reproducible descriptions and policy isolation through two separate directors.
  - [x] Run `./gradlew test --tests '*ResourcePersonalityTest' --tests '*HumanBaselineResourcePersonalityWiringTest'` on Ubuntu and confirm existing scorer behavior; then mark this task complete. See [`Resource Personalities — Configuration and Wiring`](../policies/human-baseline/RESOURCE_PERSONALITIES_CONFIGURATION.md).

- [x] **Apply personalities to Round resource acquisition (tests passed locally 16 Dec 2026).** The legacy Water/Sunlight/Mulch valuations remain the context-sensitive starting scores; `ResourceAcquisitionPreference` adds a small, explained LIKE/NEUTRAL/AVOID adjustment against each player's soft resource target. This is **not** a replacement for the pending common pip-engine migration or a learned win-rate weight.
  - [x] Apply each player's own immutable personality **only** to legal Cultivation Round resource acquisitions; Neutral remains a literal scoring no-op, while liking a resource below its soft target promotes near-ties and avoiding it modestly discourages acquisition.
  - [x] Retain Water reserve value, Sunlight remaining-Battle timing, Mulch's actual stored/pending count and compatible Hand target/current Buy-power cost; no target or no remaining Battle cannot be rescued by preference. Preserve current Mulch willingness gate, random consumption and Round slot legality.
  - [x] Add small pure preference tests and observable decision tests for Water versus Draw, Sunlight versus Draw, Mulch versus Draw, and a Round card offering Water and Sunlight in both slots. **No** spending, personality optimization, expert policy or game mechanics changes.
  - [x] Run focused Gradle tests on Ubuntu; keep full seeded personality behavior cohorts and acquisition-versus-spending alignment separate. See [`Round Resource Acquisition and Personalities`](../policies/human-baseline/ROUND_RESOURCE_ACQUISITION_PERSONALITIES.md).
- [x] **Verify resource spending remains independent of personality (tests passed locally 16 Dec 2026).** Keep Water Refresh/reroll, Mulch placement/use, and Battle Sunlight spending under their existing shared tactical and resource-preservation evaluators. A preference for *acquiring* a resource must not impose a personality-specific hold/spend bonus or penalty. Audit any earlier unmerged spending-preference patch before applying it; if present locally, remove only its personality-specific spending influence while preserving the pre-existing worthwhile-use, legality, reserve and future-opportunity checks.
  - [x] Add `ResourceSpendingPersonalityIndependenceTest`: same-state, same-seed selections and scoring across all four named profiles for Water reroll/Refresh, Cultivation/Battle Mulch, Battle Water transition gates, and Sunlight continuation, with worthwhile and conserve-for-later cases. Verify both live Human Baseline choice paths and existing shared tactical evaluators. Personality can still change **whether a resource was previously acquired**.
  - [x] Run the new focused Gradle regression on Ubuntu alongside `CultivationSupportPriorityTest`, `BattleSupportPriorityTest`, `BattleTurnOrchestratorTest`, `SunlightBattleSpendingValueTest`, `ResourceAcquisitionPreferenceTest`, `HumanBaselineResourcePersonalityWiringTest` and existing game-rule/physical-token regressions; confirm no resource-expenditure or action-cap mechanics changed. The new tests cover decision/continuation and gates, **not physical mutations**.
  - [x] Keep acquisition-versus-use telemetry as a requirement for the later behavioral study without asserting personality-specific reluctance to spend once identical resources and game states are supplied. See [`Resource Spending — Shared Tactical Decisions`](../policies/human-baseline/RESOURCE_SPENDING_INDEPENDENCE.md).
- [ ] **Value Compost using the dice-lifetime forecast (production implementation added November 18; math implemented, decision quality INVESTIGATE).** Normal Round Compost now uses `CompostLifetimeValuation` and `CompostLifetimePriority` for its candidate score and downstream Hand-die target, replacing the fixed base/percentage gate. Actual showing-face loss, future encounters, next-size Graft Bed availability, legal Trash fallback, and separate current Buy-tier loss are represented. Draw uses the same future assumption. Nine focused tests plus revised choice tests were added for early/mid/late, Supply/Hand/Discard, targets, replacement scarcity and personality invariance. **Do not mark complete until focused/full Gradle regressions pass AND the opportunity-cost and judgment tests below are reviewed.** The four-game November 18 observation found **zero selections from 65 legal offers**; this is a reason to investigate, not to automatically boost Compost. See [`Compost Dice-Lifetime Valuation`](../policies/human-baseline/COMPOST_DICE_LIFETIME_VALUATION.md).
  - [ ] **C-BUY — Audit the immediate Buy opportunity cost before adjusting weights.** Reconstruct the **actual Game 2, Round 5, Player 2, sequence 364** D12(showing 3)→D20 versus Draw state, including current Hand values, legal purchases and affordability combinations. Inspect the provisional **10-point penalty per crossed Buy threshold**: three lost nominal thresholds do not necessarily represent three independent purchases. Compare best feasible purchase plans under both actions; avoid double counting the same die/purchase opportunity. Retain a visible breakdown of immediate lost pips, truly lost purchase utility, future upgrade value and rewards. Keep canonical Compost rules unchanged; change a penalty only with same-state decision tests and traced explanations.
  - [ ] **C-FIXTURES — Establish human-readable Compost decision contracts.** Include: (a) an **early** D4/D6 showing **1 or 2**, next legal Draw only D4 or D6, with enough rounds for upgraded dice to cycle; this is a strong *candidate* for Compost, not a forced choice; (b) the same dice near the final Battle, when payback may disappear; (c) a high showing die needed for a meaningful immediate purchase; (d) early/late D12→D20 including the observed Game 2 case; (e) unavailable Draw, next-size scarcity/Trash fallback, and changed future Draw budgets. Enumerate **all legal action competitors**, including Plant and other Round effects, and obtain the designer's preferred/acceptable choices where judgment rather than arithmetic determines the answer. Log per-target and chosen-action scores with reasons. Do not tune for a fixed Compost take rate.
  - [ ] **C-PERSONALITY — Add Compost as a fourth independent resource-acquisition inclination.** Keep the **forecast + real opportunity cost** as the common mathematical base. Give each Human Baseline player a configurable, stable `LIKE / NEUTRAL / AVOID` preference or bounded equivalent for **selecting the Compost action over Draw/Plants/Round alternatives**, alongside Water/Sunlight/Mulch. The adjustment must be transparent, modest, deterministic at fixed Decision Variability/seed, and **not** a renamed 75%/50%/10% willingness gate or learned win-rate coefficient. Neutral should reproduce the corrected common valuation. Compost personality must **not** influence legal upgrade targets, the actual upgrade/Trash resolver, purchased dice, or any Water/Mulch/Sunlight spending; keep the existing Decision Variability mechanism separate. Include profile/manifest/trace reporting and same-state isolation tests.
  - [ ] **C-VALIDATE — Re-run captured choices and accept only contextual behavior.** For each fixed fixture compare Compost-averse, neutral and Compost-favoring players with identical state/seeds. Verify target invariance, reasoned low-roll-versus-weak-Draw opportunities, sensible late-game rejection, and personality sway primarily on genuinely close decisions. Broaden from the single two-player Grove to multiple legal Groves, 2/3/4 players and independent seeds. Report legal offers, scored comparisons, actual uses, eventual upgrades, displaced Draw/Buy/Plant actions, and future value realized; do not infer strategy balance from take rate or force equal resource use. Compare to the **genuine November 16 legacy capture** if recovered, or replay an isolated pre-change checkout under matched seeds, marking divergent histories and same-state limitations. Run the full Ubuntu tests and preserve data/code fingerprints. Until verified, do **not** migrate the Plant-effect production scorers.
- [ ] **Use common valuation for measurable Plant effects (blocked on C-BUY/C-FIXTURES/C-PERSONALITY/C-VALIDATE acceptance).** First Root Four More, Queen's Blossom, a grouped Raise and reroll; then the other `E`-tier Cultivation effects in the design doc. Retain separate Battle valuations and target/branch semantics. Compare against Draw/Compost, not just against other Plants.
- [ ] **Extend shared valuation to mixed Plant effects.** Water/Sunlight/Mulch-producing Plants, conditional Draws, Upgrade/use-now and dice return from Discard; explicit support/partial treatment for VP/flip/reuse/opponent-denial effects. Apply personality **only when deciding whether to acquire** a resource through a Plant activation (and only where such a choice can actually be made), not when that resource is spent. Verify official effect legality, target selection and multi-benefit scoring; do not incorrectly classify non-pip consequences as zero.
- [ ] **Verify personalities with repeatable behavioral games.** Small seeded v38 games and legal-state decision contracts verify *opportunity-conditioned* acquisition preferences, actual useful spending under **shared** tactical rules, idle stock and clear profile differences (including the user's Water+Mulch/no-Sunlight example). Report resources offered, legally available, acquired from Round/Plant sources, spent, and left at game end; a held token can differ because acquisition differs, not because identical-state spending heuristics differ. Do **not** score success by win rate or force exact token totals in games with no offers.
- [ ] **Run full regression and research handoff.** Run focused deterministic tests, `test`, `integrationTest`, and v38 `simulationTest`; confirm rules, CSV and learned-policy isolation, provenance, diagnostic explanations, and stable legacy fallback. Only then promote named profiles to A2/A3 comparator configurations.

**Dependencies / next action (November 18):** The legacy snapshot, immediate valuation, future forecast and read-only comparator are implemented; their recorded acceptance gates still apply. **First complete C-BUY and C-FIXTURES**, including review of the low 1/2 versus weak D4/D6 Draw scenario and the actual D12→D20 Buy-threshold reversal; **then add C-PERSONALITY and run C-VALIDATE** with its fourth independent Compost acquisition preference. Do not substitute personality for repairing a demonstrably wrong mathematical penalty, and do not force Compost use by tuning a constant. Preserve personality-independent Water/Mulch/Sunlight **spending** and neutral, reproducible valuation. Only after Compost decision-quality acceptance proceed to measurable Plant-effect valuation, then mixed/resource-producing Plants, broader behavioral cohorts and the full regression/research handoff. Do *not* implement all 36 scorer rewrites in one patch. This is Human Baseline decision-quality certification, not proof of 36-card balance; previous NC/A2 statuses are unchanged.

---

## NEXT ACTIVE PROGRAM — November 5 authoritative CSV integration (NC-01–NC-27)

**Status:** NC-01–NC-22 revised effects are implemented with identified/proposed rules interpretations; FREE-1–4 are designer-approved, while UPGRADE, RAISE, WISP and NOW cases remain provisional. The **November 13 current catalog** passed 1,807 unit, 88 integration and 253 simulation tests (one memory-stress skip) in the uploaded mechanical gate. NC-23 free-action scheduling received positive regressions, but end-to-end policy and telemetry review remains open. NC-24 wider policy/feature compatibility, NC-25 per-effect deterministic coverage, NC-26 fresh two-question research pilot and NC-27 final provenance/release evidence are still partial. **Do not label all cards verified or balanced from the green suite.** This section was originally prepared by comparing the newly attached
`leaf(20261105-234756).tgz` with `leaf(20261105-234502).tgz`, and checking the then-current Kotlin
converter, registry, action scheduler, effect handlers, policy references, and selected tests.
The user has designated the newly supplied files under `data/` as **the new card source of truth**.
They supersede older v38-01 card definitions *for card content*, but do not silently change the
adopted **Three Engagements** Battle structure or the 3/2/2 Round schedule.

**Start here, before A2/A3 or new large research runs.** Previously verified V38-4–V38-7
results belong to the **previous card catalog**. Preserve those results and do not label the new
catalog regression-verified by the new mechanical gate; per-effect coverage and current research replay remain separate gates.

### Audited input and why a migration is required

| File | New inventory | Comparison against immediately preceding archive |
| --- | --- | --- |
| `data/Cultivation_Cards - Root.csv` | 12 Roots, 4 per cost 5/7/9 | **2** changed effects |
| `data/Cultivation_Cards - VF.csv` | 12 Vines + 12 Flowers, 4 per legal cost slot | **11** changed Plant rows, including two title/effect swaps and printed VP-icon changes |
| `data/Wisp_Cards.csv` | 12 Wisp definitions, **32 physical copies** by `quantity` (includes Wispquake quantity 0) | **2** rewritten play effects; **1** Wisp renamed/rekeyed and reworded |
| **Canonical** `data/Round_Cards.csv` | 12 Round definitions, 18 copies | **2** revised Battle Round effects (Surge, Swell); now the single official Round path |
| `data/Turn_Cards.csv` | **Absent** in the November 5 23:57 source archive | Obsolete file intentionally removed by the user; not a fallback |
| `data/research/resync/*-current.csv` | Empty override tables (headers only) | Unchanged; not a substitute for checking the official catalogs |

**NC-02 source conflict resolved (source routing only):** The user deleted
`data/Turn_Cards.csv` in `leaf(20261105-235751).tgz`. Official Kotlin loading,
active research provenance, R0, Sunlight parity, regression evidence scripts and
current documentation now use `data/Round_Cards.csv`. Historical protected-baseline
manifests and legacy documents retain the old path/hash as *archival evidence*.
The new Surge/Swell effect text is authoritative and now maps to distinct
mechanically implemented identities. Execution support is now installed for **NC-21 and NC-22** and the November 13 full Kotlin suite passed; approval of NOW-1/2/4 and complete effect-case coverage remain open. Full Kotlin game execution with
these revised CSVs is **not** claimed to pass until those tasks are complete.

**Converter status:** All **17 previously unmatched exact texts** now map to deliberate
`GameEffect` identities (16 new identities, plus the existing compatible early-Strike
resolver for Wisp's Last Word). All **72 official effect cells** across the 60 CSV
card definitions were recognized in an independently compiled Kotlin converter
smoke check; no `UNKNOWN` was encountered. Originally 16 newly recognized behaviors
required implementation; as of this patch, **none remain in `CardEffectReadiness.pending` as of NC-05/08**.
`CardEffectReadiness` originally blocked unfinished effects and now has an empty
pending set; future incomplete identities must be added before simulation. This
alone does **not** certify complete full-game correctness. The older
effect aliases remain for historical inputs; they are not current-rule substitutes.
The November 13 uploaded Kotlin mechanical suite subsequently PASSED; this previous implementation note is retained for chronology. See the top checkpoint for exact counts and limitations.

New incoming SHA-256 fingerprints (record these in manifests, not as permanently hardcoded
expected hashes):

```text
c1bc70b7d02db2fef139744169170b99b36ae43fbfeca48e7c6e0996cfe6c897  data/Cultivation_Cards - Root.csv
7471bd8c0f05d6f738d9683c930de27cdd33659dd82158db3ce5446fd8e278ad  data/Cultivation_Cards - VF.csv
b2ef7563ca1a09d15af2b6a1f12a016469a14fbfd5d2ea54eb85cb59658470aa  data/Wisp_Cards.csv
7f6378cb62076da69ad16ffe7454b92e708940922b5e4d40a9525478afcd1f1b  data/Round_Cards.csv
# historical e0be7625d20d2689fb4772b2d12919f28f88d68098eda39d8a4d2af992604e93  data/Turn_Cards.csv (archived prior baseline, not present)
```

### Work order and acceptance gates

Complete in the order shown. A checkbox means **work still to do**, not a claim that all underlying
features are missing; many reusable primitives already exist. Keep implementation in small,
reviewable commits and changed-files ZIPs whose paths are relative to the `leaf/` working directory. Do not change official CSV content
without an explicit design decision.

#### P0 — Establish one executable source of truth (do first)

- [x] **NC-01 — Freeze and validate incoming catalogs.** A new read-only
  `bin/audit_authoritative_cards.py` validates all four canonical CSVs, verifies
  36 Plant definitions / nine 4-option legal slots, normalized IDs and duplicate
  rejection, 12 Wisp definitions / 32 copies (Wispquake 0), and 12 Round
  definitions / 18 copies (6 Battle ×1; 6 Cultivation ×2). It emits exact
  definition rows, per-card and per-file fingerprints, git HEAD/dirty status
  when available, and a composite catalog fingerprint. The pinned manifest is
  `doc/research/provenance/card-catalogs/CARD_CATALOG_SNAPSHOT_2026-11-05.json`.
  Run `python3 bin/audit_authoritative_cards.py --out ~/Downloads/leaf-cards-manifest.json`.
  The supplied tarball lacks Git metadata, so its snapshot says unavailable;
  Ubuntu will record the actual checkout. **Static audit passed; no claim of
  executable card-effect coverage.**
- [x] **NC-02 — Migrate official Round source to `Round_Cards.csv`.**
  `CardDataFiles.ROUND_CARD_LIST` now selects the new file; active provenance,
  R0 input audit, Sunlight rule parity, applicable evidence scripts, and active
  research scripts are updated. No code falls back to the obsolete file; the
  audit rejects it if it reappears beside the canonical file. Historical
  baselines remain intact. Tests cover exact new Surge/Swell raw wording and
  strict path selection. **Filename/provenance migration complete; runtime
  mechanical integration is present but full-game regression, designer approvals and NC-23–27 validation remain outstanding.**
- [x] **NC-03 — Recognize all exact new texts and fail closed on pending mechanics.** Added
  16 dedicated `GameEffect` identities, 17 explicit converters (Wisp's Last Word
  reuses the existing equivalent early-Strike handler), and tests covering all
  36 Plants, 12 Wisps and both effects on each of 12 Round cards. Unknown text
  remains `UNKNOWN`; known but incomplete mechanics are explicitly listed in
  `CardEffectReadiness` and rejected at full-game startup or effect execution.
  Historical aliases retain their original meaning. The converter independently
  compiled and recognized 72/72 official effect cells; full Gradle tests await
  Ubuntu. **Do not interpret this checkmark as the research acceptance gate:** handlers
  for the original pending identities are now present, but NC-04 approvals and
  NC-23–27 verification remain necessary before production
  gameplay/research can resume.
- [ ] **NC-04 — Approve the recorded interpretations for revised card mechanics.** A source-backed
  interpretation register and deterministic fixture plan have been prepared in
  `doc/rules/CARD_EFFECT_INTERPRETATIONS.md` and
  `doc/rules/CARD_EFFECT_SCENARIOS.md`. Settled core rules are distinguished from proposed
  decisions about free Bee/Worm/Butterfly actions, conditional upgrade steps, repeated Raise
  targets, Wisp self-targeting and source-card exclusion, and mandatory immediate-use Battle
  placement/capacity. **Designer approval is still needed for the marked PROPOSED decisions;**
  the register must not be mistaken for newly adopted rules. After approval, record accepted
  choices in the register and use its fixture IDs for Kotlin regression tests in NC-05–NC-25.
  November 13 verification: FREE-1–4 code is present in the latest source archive, including
  `BattleFreeSupportState`, the three card handlers and paid/free Engagement accounting. Related
  deterministic test fixtures were repaired across later patches, but no complete passing
  Ubuntu `test integrationTest simulationTest` report was supplied. Do not equate fixture
  readiness with card-effect balance certification. NC-18/19 now implement WISP-1–3 as clearly
  documented, **provisional** rules interpretations. They still require designer approval
  before those mechanics can be considered accepted for game-design research. Other
  NC-04 decisions remain PROPOSED.

#### P1 — Plant mechanics: revised effect execution (13 changed rows)

- [x] **NC-05 — Root Awakening (`Root_07_01`, cost 7).** Executable conditional
  exact-size upgrade: a die showing 3 upgrades **two positions** in the fixed
  D4→D6→D8→D10→D12→D20 ladder; another face upgrades one. Availability of
  the *final* replacement is required, but intermediate stock is irrelevant;
  no fallback, no oversized upgrade, and no partial mutation if no legal target.
  The replacement is rolled in Hand with normal Roll Rewards; in Battle it
  replaces the original die in the same open Grid Square. Updated action
  decisions, Human Baseline approximations, and focused tests. **UPGRADE-1/2
  implemented PROVISIONALLY, not designer-approved**. effect-specific review and
  full research review remain NC-25–27.
- [x] **NC-06 — Root Appreciation (`Root_07_02`, cost 7).** Retain gain-1-Worm and stacking
  **+1 per Worm per activation this round**; add **"Battle: Playing a Worm costs no Support
  Action."** This is a Battle action-economy rule, not just a different Critter value.
  **Nov 12 implementation present:** permission and stacking effects in source;
  focused and whole-game regressions are now mechanically verified under the November 13 gate; detailed effect-specific coverage remains NC-25.
- [x] **NC-07 — Vine Yield (`Vine_07_04`, cost 7).** Replace flat Raise +1 with **Raise one die
  +1 per grafted Flower**. Count the correct current grafted cards (face-up/down as the rules
  define), choose and cap the target die, and verify both phases and Battle row legality.
  **Nov 13 implementation:** one chosen die gets the grafted-Flower count, including face-down
  grafts; executable decision contract, Battle projection and real-CSV test added.
  November 13 Kotlin suites passed; individual effect-case coverage remains under NC-25.
- [x] **NC-08 — Saplink Trellis (`Vine_09_03`, cost 9).** Execute one
  iteration per currently grafted Root/Vine, including spent cards. Each
  iteration chooses up to two **distinct** live owned dice with headroom,
  Raises each +1, then recomputes legal targets for the next iteration.
  Reuse across iterations is legal; if fewer than two can benefit, Raise only
  those available, with caps and Battle row locks enforced. Correct cost-9
  1-VP identity and updated Human Baseline scoring/targeting. **RAISE-1/2
  implemented PROVISIONALLY, not designer-approved**. Exact tactical
  multi-row valuation remains an NC-24 calibration item; Kotlin acceptance is
  NC-25–27.
- [x] **NC-09 — Berry Tasty (`Vine_11_02`, cost 11).** Change **all owned D8s +1 → +2**,
  observing die-face cap, phase and Battle row constraints. Reuse the all-D8 mechanism with an
  explicit magnitude, not a card-name shortcut. **Implemented in Nov 13 patch** using a
  shared magnitude-based D8 Raise with Battle locked-row safeguards; November 13 full suites passed; dedicated balance/coverage review pending.
- [x] **NC-10 — Rise and Vine (`Vine_11_03`, cost 11).** This ID was Saplink Trellis; it is now
  **Raise all your dice +2** (already a known effect) with incoming **2 VP**. Swap name,
  policy/scorer identity and effect semantics consistently with NC-08; update ID/title-based
  fixtures, market selection, research overrides and development reporting. **Nov 13:**
  current ID/Plant scorer, Buy synergy diagnosis and Cultivation activation observations updated;
  the existing +2 all-dice mechanic remains the canonical implementation. Further
  system-wide stale-label/frozen-weight audit remains in NC-24/27.
- [x] **NC-11 — Alluring Nectar (`Flower_11_01`, cost 11).** Keep gain/steal Butterfly and
  refresh all owned Butterflies; add **"Battle: Using a Butterfly costs no Support Action."**
  Cover theft, unavailable colors, Refresh, ordinary resource consumption and free-use timing.
  **Implemented in Nov 12 FREE-action patch;** full regression acceptance remains NC-25/26.
- [x] **NC-12 — Bloom Backbone (`Flower_11_02`, cost 11).** Replace **one die +1 per grafted
  Vine/Flower** with **all your dice +1 for each grafted Vine or Flower**. Test per-die caps,
  card counting, repeated raises, filled/locked Battle rows and absence of dice.
  **Implemented in Nov 13 patch:** all eligible dice gain the capped Vines+Flowers amount;
  current-face state and closed Battle rows are respected. November 13 full suites passed; dedicated balance/coverage review pending.
- [x] **NC-13 — Someday Sunflower (`Flower_11_04`, cost 11).** This was Transplant Tulip;
  now **Gain 2 Sunlight**. Implement bounded Grove supply and ownership, add/verify
  provenance and a reusable count-based gain, and update old Transplant-specific decisions,
  scorer/market identity and tests. Test gaining 0/1/2 when supply is constrained.
  **Nov 13 implementation:** Gaining two Sunlight uses repeated physical transfers, with per-token provenance; limited stock yields one token, empty stock makes the action unavailable. Scorer, decision contract and deterministic tests updated. November 13 full suites passed; deterministic effect-coverage review remains NC-25.
- [x] **NC-14 — Bee-loved Bloom (`Flower_14_01`, cost 14).** Keep gain/steal one Bee and
  stacking **+2 Bee value per activation this round**; add **"Battle: Using a Bee costs no
  Support Action."** Cover stolen/placed Bees and same-round repeat activations.
- [x] **NC-15 — Bloom Backflip (`Flower_14_02`, cost 14).** Replace old **Raise +1 and flip
  every higher opposing die in the same Strike** with **flip one of your dice; in Battle,
  flip one opponent's die**. Implement both chosen targets with valid face/opposite-face
  semantics, lock restrictions, no-reward rules and the phase-specific second step.
  **Nov 13 implementation:** Own die is flipped in either phase; Battle also flips one selected opponent die from an unresolved row. Both selections prevalidated, with no roll rewards. **Provisional edge interpretation:** a D4 is not flippable (existing `Die.flip()`), and Battle requires both an own and an opposing flippable target. Confirm if desired behavior differs before full stress runs. November 13 full suites passed; deterministic effect-coverage review remains NC-25.
- [x] **NC-16 — Petal To Die 4 (`Flower_14_04`, cost 14).** Remove old gain-or-steal path;
  instead **gain a D4 and use it now**, then **discard any number of your D4s and draw the
  same number of dice**. Keep proper supply scarcity, draw order, Roll Rewards, exact dice
  ownership, replacement/placement in a Battle row, and zero-D4 edge cases. Preserve old
  research variants as opt-in history only. **Nov 13 implementation:** source
  must be an available physical Grove D4; it is rolled and placed immediately,
  then any chosen current-Hand D4s (including the gained one) are cycled with
  normal Draws and Roll Rewards. Battle rejects a full/locked Grid, never steals
  an opposing D4, and leaves older experimental branches intact. NOW-1–3 remain
  proposed rulings and Kotlin regression acceptance is pending.
- [x] **NC-17 — Forget-Me-Not (`Flower_17_02`, cost 17).** Replace **roll one die from
  Discard into Hand** with **choose a die from Discard and "Use it now"**. Confirm the
  intended new phase-specific behavior (possibly existing machinery in Cultivation, but
  Battle grid entry/capacity is an added requirement), then test it explicitly.
  **Nov 13 implementation:** explicit current effect identity routes to the
  existing exact-Discard-die recovery and roll pathway, with mandatory legal
  open-row Battle placement instead of silently falling back to Discard.
  Selection and valuation retain the old equivalent operation's logic. NOW-1/2
  interpretations are provisional; full Kotlin suite passed November 13 but effect-specific evidence remains NC-25/26.

#### P2 — Wisp and Round mechanics (not secondary for correctness)

- [x] **NC-18 — Wisp of Honor (`Wisp_Award_VP`).** Replace old **play for +1 VP** with
  **choose one player who has Wisps; that player Trashes one**. This includes the actor if
  allowed by the rule decision. Implement target choice, the target's Wisp choice, timing and
  supply/empty-hand behavior. Preserve its printed **2 end-game VP** if unplayed.
  **Nov 13: implemented targeted player choice and victim-owned selection,
  excluding the played Wisp from legal targets. WISP-1/2 remain PROPOSED,
  not designer-approved, and November 13 full Kotlin suites passed; effect-specific coverage and approval remain outstanding.**
- [x] **NC-19 — Berry Patient (`Wisp_Award_VP2`).** Replace old **play for +1 VP** with
  **each player who has Wisps Trashes one**. Include self as the wording specifies, resolve
  simultaneous/ordered selection deterministically, and preserve printed **3 end-game VP**.
  **Nov 13: implemented as snapshot-based victim choices with atomic validation,
  source-card exclusion and ordinary played-card cleanup unchanged; WISP-2/3
  interpretations remain PROPOSED until approved. November 13 full suites passed; dedicated balance/coverage review pending.**
- [x] **NC-20 — Wisp's Last Word (new ID `Wisps_Last_Word`).** Replace retired
  `Wisps_Resolve` identity and old `"Wisp's Resolve"` title with **"Wisp's Last Word"**:
  **immediately finish any unresolved Strike: Resolve → Doom → Cleanup**. Reuse the verified
  v38 per-row `StrikeFinishCoordinator` where behavior matches; update *all* hard-coded
  references in Wisp evaluators, tests, fixture names, scenario specs, frozen-weight
  compatibility and reports. Confirm it can target the current or later unresolved row and
  cannot touch an already closed row. Keep the legacy alias only for historical replay if needed.
  **Nov 13: current CSV identity was already mapped to the proven early-Strike
  coordinator. Active comments and synthetic scenarios now use Last Word; the
  `Wisps_Resolve` scorer alias remains intentionally for historical compatibility.
  The actual effect semantics are unchanged; November 13 regression suites passed; approval/coverage review remains open.**
- [x] **NC-21 — Round Surge, `Battle_Bloom_Surge`.** Official CSV: **"Gain up to a D12. Place in Discard."** Implemented bounded available-size choice from D4/D6/D8/D10/D12, with invalid-choice rejection before mutation, actual gained die tracked via `Moment.DieGained`, and no Roll Reward or Battle placement. D4 is selectable only if physically present in the Graft Bed; no available qualifying die makes the action unavailable. Human Baseline values the best available size's *future* discounted gain, not a fixed D12. Focused tests added; November 13 full suites passed; deterministic effect-coverage review remains NC-25.
- [x] **NC-22 — Round Swell, `Battle_Scatter_Swell`.** Official CSV: **"Gain up to a D8. Use it now."** Implemented available-size choice from D4/D6/D8, actual gain to Hand, normal roll and Roll Reward, and a legal player-chosen open Battle Square placement, with Chronicle row and provenance. Mandatory capacity precheck prevents full/closed/withdrawn placement; no silent Discard fallback. Human Baseline projects immediate Strike contribution and reward opportunities, not future Discard value. **Provisional NOW-1/2/4 semantics** require designer confirmation before trusting balance results; further audit is needed if an immediate Wisp changes row availability between the Roll Reward and placement. The official CSV's Swell image/icon still depict D12/D10; this is a card-layout issue, not mechanics. Focused tests added; November 13 full suites passed; deterministic effect-coverage review remains NC-25.

#### P3 — Cross-cutting scheduling, decisions, and regressions

- [ ] **NC-23 — Fix free-Support scheduling end to end.** The adopted Three Engagements
  scheduler currently assumes **2 total paid Support uses** and enforces
  `actionCount <= 3` (1 Main + 2 Supports) inside
  `src/main/kotlin/dugsolutions/leaf/simulation/v35/experiment/battlepacing/ThreeEngagementBattle.kt`.
  A newly free Worm/Bee/Butterfly use must not consume a paid slot, but must consume the
  resource/ready Butterfly normally. Update legal generation, action counting, policy
  opportunities, Wisp/Sunlight interactions and telemetry; prevent free-action infinite loops.
  Ensure legacy Battle comparison is either supported consistently or explicitly constrained.
  **PARTIAL Nov 13:** the Three Engagements scheduler already distinguishes paid/free Support slots,
  includes finite-resource guards and telemetry. The engagement continuation policy now also
  accounts for *free* Bee/Butterfly capacity in combined tactical reachability, rather than
  treating all physical moves as paid. Focused cost/reachability tests were added (verified by November 13 mechanical gate). The legacy whole-Battle scheduler remains intentionally unbounded for historical
  comparison; its free permissions must not be represented as the v38 two-paid-slot rule.
  November 13 regression suites passed, including free-Support tests. End-to-end policy/infinite-loop/telemetry coverage remains NC-23/24/25 work.
- [ ] **NC-24 — Update legal choices, strategy/policy valuation, and reports.** Audit
  `GameEffectDecisionRequirements`, family handlers, Human Baseline Plant/Wisp/Round scorers,
  `BattleRoundEffectPriority`, multi-die target strategy, learned/frozen effect features,
  support-capacity/reachability and direct/indirect tactical projections. Replace stale effect
  and title assumptions (especially old Transplant Tulip, Saplink/Rise identities,
  `Wisps_Resolve`, gain-1-VP Wisps and Swell D10). Preserve historical policies and mark
  fingerprint-incompatible weights instead of silently using them for the new catalog.
  **PARTIAL Nov 13:** v38 cumulative Bee/Butterfly continuation now respects FREE permissions;
  older protected/legacy paths were deliberately not rewritten. Complete the remaining
  policy-feature/weight/report audit before treating the Human Baseline or trained policies
  as credible judges of card-effect balance.
- [ ] **NC-25 — Establish deterministic coverage for *every* changed effect and catalog.** Test
  current CSV → converter → correct handler → exact state changes, with no synthetic hard-coded
  definitions taking the place of the new official CSV. Cover both phases where applicable,
  Critter/Butterfly free actions, chaining, scarcity, caps, multi-target Raise, choice legality,
  immediate-use dice, last-row/locked-row cases, Wisp self-targeting, Wispquake, Doom and
  Cleanup. Verify printed VP, name/cost/tier, physical quantity and 4-per-slot invariants.
  **PARTIAL Nov 13:** existing ThreeEngagementBattleTest covers physical free consumption,
  two paid slots and battle cleanup; new BattleSupportActionCostTest and
  EngagementSupportContinuationTest cases cover paid-versus-free classification and
  cumulative reachability with 0/1 paid slots. Catalog structural audit passes, but
  the November 13 Gradle suite has passed, but deterministic effect-case coverage remains incomplete.
- [ ] **NC-26 — Run full v38 and research smoke gates on new definitions.** Execute focused
  new tests, `./gradlew test integrationTest simulationTest`, and the verified deterministic
  2/3/4-player × THREE_ENGAGEMENTS/LEGACY_WHOLE_BATTLE full-game 3/2/2 matrix. Then run
  **two structurally different revised-card questions** through the generic v38 runner,
  checking actual activation, suppressed-effect zero output, policy scope, provenance,
  resumability and report completeness. These are functional checks, **not balance verdicts**.
  **PASS on the uploaded November 13 Ubuntu run:** `bash bin/verify_current_card_mechanics`
  performs one read-only catalog audit followed by a *single Gradle invocation* of the
  three test suites (including the existing v38 2/3/4-player dual-engine matrix),
  and exports logs, JUnit XML and the catalog manifest as one verified `.tgz` in
  `~/Downloads`. The uploaded results include 1,807 unit, 88 integration and 253 simulation cases passing, with one skipped long-memory test. This does **not** replace the two generic research-question smoke tests; run `python3 bin/verify_current_card_research_readiness.py --run --mechanical-archive PATH` for that separate gate.
- [ ] **NC-27 — Rebaseline provenance, update handoff and release in small patches.** Make the
  question runner, manifest, official CSV hash collection and `data/README.md` identify the
  new Round path and all four canonical catalogs; flag archived results/policy weights as
  historical. Keep experimental overrides opt-in, and update the known-effect catalog,
  documentation, `TASKS.md` statuses and repeatable Ubuntu commands. Provide changed-files
  ZIPs whose paths are relative to `leaf/`, a Git commit message per increment and verified failure evidence.
  **PARTIAL Nov 13:** canonical catalog audit and current acceptance launcher are maintained; the new `bin/verify_current_card_research_readiness.py` checks mechanical artifacts, ruleset provenance and the existing two-card v38 pilot evidence in a single upload-ready bundle (Ubuntu pilot not yet run);
  README's obsolete `16 unimplemented` description is corrected. No old result or policy
  weights have been re-fingerprinted. Keep historical results separate from new runs.

**Stop/go:** NC-01–NC-03 establish that the new catalog is recognizable (not yet executable); NC-04–NC-24 establish
real effect and policy parity; NC-25–NC-27 establish that the simulator and generic research
runner can be trusted on **this** card set. Only then progress to A2 targeted evidence-strength
checks and A3/A4 all-36-card effect/purchase analysis. A2 enhancements can be built narrowly
when an individual effect actually requires them; do **not** start an unrelated generalized AI
rewrite or multi-hour balance run now.

**Current scope (Nov 13):** canonical catalog routing and strict conversion are implemented.
The FREE-action increment is present in this archive. The accompanying new Raise patch implements
NC-07/09/10/12, including decision requirements, Human Baseline scoring, Battle tactical
projections, and focused tests against the actual CSVs. The Wisp increment adds NC-18/19 choices, baseline score updates, and NC-20 name cleanup.
This new Round increment adds NC-21/22 bounded die-size choice, Surge Discard gain,
Swell immediate-use Battle roll and placement, policy scoring, and tests; four Plant
official mechanics are now provisionally implemented; the NC-04/23–27 gates remain. WISP-1–3 and NOW-1/2/4 are implemented as provisional
interpretations and must be approved before validity claims. It does **not** change official CSV files,
not yet approved interpretations, the v38 Battle schedule, or protected policy weights.
The current archive has no `.git` metadata and Gradle 8.13 is not available in this execution
environment, so the new Kotlin tests are **authored but not run**. Completing all NC-05–NC-24
and proving effect-level/research parity under NC-25/26 is mandatory before labeling any of the
36 effects balanced or launching an overnight full-catalog study.

---

## Immediate engineering gate — validate the adopted v38-01 rules

The current source contains the following **implemented** v38 changes. They still require the precise validation below; source presence, converter parsing, isolated smoke tests, and historical October 30 readiness do **not** establish end-to-end v38 compliance.

| ID | Work | Source status / acceptance |
| --- | --- | --- |
| **V38-1** | Per-Strike **Resolve → Doom → Cleanup**, lowest-value-only Doom, row-only dice/Critter return, final Refresh, Wisp's Resolve early finish | **Implemented in source** with focused tests; full regression results not supplied in this archive |
| **V38-2** | Make `THREE_ENGAGEMENTS` the default and preserve `LEGACY_WHOLE_BATTLE` explicitly | **Implemented**, including missing-file fallback and rejection of old `CANONICAL`; production-only runtime remains limited |
| **V38-3** | Synchronize two official Plant CSVs, 14 converter additions, Wisp's Resolve definition and Compost unavailable-upgrade Trash fallback | **Implemented**; prior focused converter/valuation smoke checks passed, but complete Gradle regression verification is not recorded here |
| **V38-4** | Execute deterministic **2/3/4-player × both Battle structures** 3/2/2 full-game matrix (two identical-seed runs each), plus `test integrationTest simulationTest` | **PASS — November 5 Ubuntu archive reviewed.** All six targeted cases, 1,740 unit tests, 88 integration tests and 242 simulation tests passed; Gradle returned zero for both runs. One explicitly opt-in 3,000-game memory stress test was skipped by design. The strict checker now permits *only* that named skip. Evidence: `leaf-v38-verification-20261105-135919-2148522.tgz`, git `3304fa6f1351376d249ab2be443a44532a8ed3cd`. |
| **V38-5** | Audit special interactions not proved by the matrix (Wisp's Resolve mid-action and multiple uses; Wispquake locked rows; Pollen Theft ownership; Root & Scoot withdrawal; Sunlight action accounting; per-row cleanup/Refresh and other card targeting) | **PASS — November 5 Ubuntu evidence reviewed.** Both focused Gradle runs succeeded; 16 tests passed (Wispquake 3, Wisp's Resolve 4, cross-effect 2, Engagement scheduler 7), zero failed/skipped. Evidence: `leaf-v38-interactions-20261105-141414-2152905.tgz`. This closes the focused V38-5 acceptance, not a claim of exhaustive all-card interactions. See `doc/battle/V38_01_SPECIAL_INTERACTION_AUDIT.md`. |
| **V38-6** | Move Three Engagements scheduler into `src/main/` and verify a main-only runtime executes the adopted default | **PASS — November 5 Ubuntu evidence reviewed.** Main-only tests 2, Battle routing 4, full-game default routing 1, full-game matrix 6, scheduler 7: **20 passed, zero failed/skipped.** Evidence: `leaf-v38-main-runtime-20261105-142950-2153929.tgz`, Git `7fbad74cf11364de7818aeab92cd84fa6ab47e14`; see `doc/battle/V38_06_MAIN_RUNTIME_MIGRATION.md`. |
| **V38-7** | Record rulebook/CSV/ruleset fingerprints and distinguish archived v37 cohorts from new v38 research | **PASS — November 5 Ubuntu evidence reviewed.** Seven pilot stages completed successfully: Python question/provenance tests, Kotlin compile/option tests, and both paired-frozen and adapted/countersearch stages for Root Four More and Sapping Snapdragon. Each stage archive is checksum-verified; ruleset fingerprint is v38-01 `THREE_ENGAGEMENTS`. Evidence: `leaf-v38-question-runner-verification-20261105-144745.tgz`. Engineering verification only; no card-balance verdict. |

**V38-4 through V38-7 passed. Optional repeat of the provenance/question-runner pilot:**

```bash
bin/verify_v38_question_runner --plan-only
bin/verify_v38_question_runner
```

**To repeat the full v38 regression evidence collection** (optional after code changes):

```bash
bin/verify_v38_full_game
```

Or run the underlying commands manually:

```bash
set -o pipefail
./gradlew simulationTest \
  --tests '*V38BattleStructureFullGameRegressionTest' \
  --rerun-tasks |& tee ~/Downloads/leaf-v38-full-game-regression.log
./gradlew test integrationTest simulationTest \
  |& tee ~/Downloads/leaf-v38-all-regressions.log
```

Do not treat authored test classes as passed tests. The authority at the time was the v38-01 rulebook (now archived at [`doc/legacy/Leaf_and_Let_Die_v38-01.pdf`](../legacy/Leaf_and_Let_Die_v38-01.pdf)) together with the official card CSVs; v39-01 supersedes it. Current-state details are in [`doc/battle/V38_01_CURRENT_STATUS.md`](../battle/V38_01_CURRENT_STATUS.md).

## Parallel research follow-up — Human weak-Plant Refresh judgment

A focused Cultivation Human Baseline adjustment adds bounded, seeded strategy variability for activating weak/no-effect cards when other cards are spent, with a modest long-horizon Refresh nudge. Worm Flip works in both directions, and Human Baseline can spend it to flip the last face-up Plant down and enable natural Cleanup Refresh; Water still provides immediate group Refresh. See `doc/policies/human-baseline/WEAK_PLANT_REFRESH_JUDGMENT.md`.

**Research gate after v38 mechanical acceptance:** Run targeted regression tests and a small paired question pilot, inspect weak-Plant/Refresh decision traces and outcome changes, then resume exploratory 36-Plant screening under an explicitly recorded ruleset. Earlier suppression results are not conclusive balance verdicts and legacy-rule cohorts must not be relabeled as v38 evidence.

## Current priority: all-card sanity and pricing audit

After the v38 correctness gate, the next major design goal is to examine the current Plant catalog and answer two separate questions for every card:

1. **Effect sanity:** Is the effect meaningfully useful somewhere, effectively dead, or so strong that credible alternatives/counters cannot compete?
2. **Purchase/pricing sanity:** At the card's actual cost, printed VP, grafting constraints, timing, and opportunity cost, is acquiring it strategically worthwhile relative to legal alternatives?

Do not collapse these into one metric. A good effect can be overpriced; a weak effect can still be worth buying for VP; a strong effect can be healthy if sufficiently costly/contextual/counterable.

### A1 - Generalize the question runner beyond one bespoke card study

**Status:** IN PROGRESS — A1.1–A1.3 complete; A1.4/A1.5 v38 two-card functional path verified on Ubuntu. The new A1.6 evidence reader produces a common schema and human report for that pilot; A1.7 functional vertical slice passed, while its full arbitrary-condition acceptance remains open. Unsupported effect/price conditions, additional player counts, robust uncertainty, and A2 learning strength remain open.**

This is the correct next step for the current repository. The source already contains much of the machinery needed for reusable Plant research, but it is spread across several generations of focused experiments:

- `R3APlantScreenMain` accepts an arbitrary current Plant target and legal nine-card Grove, and can run targeted versus unrestricted Buy-policy searches; its direct historical runner defaults to legacy, and the new question adapter explicitly selects either v38 or legacy;
- `PlantExperimentConfig` / `PlantExperimentConfigLoader` already provide generic research-only Plant overrides without mutating canonical card data;
- R3B/R3B.1 already provide disabled/positive controls, seat-scoped effect isolation, actual mechanical-output telemetry, fixed-policy comparisons, resumability and provenance safeguards;
- R1/R2 remain Sapping-specific, while R3B/R3B.1 orchestration and the R3A `effect-variant` path still contain card-specific control names/guards for Root Four More and Queen's Blossom;
- there is not yet one declarative question definition that can drive the whole research path for an arbitrary Plant without adding another bespoke launcher.

**A1 definition of done:** a second, structurally unrelated Plant question can be run through the same declarative question file and the same runner, with no Kotlin/Python source edits between questions. The generic path must preserve existing launch/checkpoint/provenance contracts and produce a standard evidence bundle. This is an **engineering reuse gate**, not proof that arbitrary effects are already strategically understood; that remains A2.

#### A1.1 - Inventory and freeze the reusable question-runner boundaries

**Status:** COMPLETE — source inventory and frozen-boundary note: [`doc/research/experiments/card-balance/REUSABLE_QUESTION_RUNNER_ARCHITECTURE.md`](../research/experiments/card-balance/REUSABLE_QUESTION_RUNNER_ARCHITECTURE.md). No runtime behavior changed.

Before changing code, map the current implementation into reusable responsibilities and explicitly decide what the generalized runner will reuse rather than rewrite.

Required work:

- inventory R1, R2, R3A, R3B and R3B.1 launchers/runners and identify which pieces provide question definition, search, evaluation, effect override, telemetry, reporting, checkpointing and archiving;
- inventory the current `PlantExperimentConfig`/loader, seat-scoped research-effect mechanism, R3A target/Grove validation, D1-D10 development telemetry and R3B.1 mechanical-output telemetry;
- identify all currently card-specific assumptions in the generic-looking path, especially `effect-variant` names, target-ID guards, hard-coded card lists, result labels and launcher control matrices;
- record which existing output/checkpoint/manifests must remain backward-compatible or receive an explicit new schema/version;
- define the smallest generic ownership boundary: **question specification -> validated conditions/stages -> existing search/evaluation engines -> common evidence/reporting**.

**Acceptance gate:** a short implementation note or code-level design map identifies the exact classes/scripts to retain, wrap, generalize or leave historical. No game rule, policy or experiment behavior changes in A1.1.

#### A1.2 - Add a declarative Plant question specification and strict validator

**Status:** COMPLETE — schema v1 validator, two example questions, and negative tests; see [`PLANT_QUESTION_SPECIFICATION.md`](../research/experiments/card-balance/PLANT_QUESTION_SPECIFICATION.md). The two example target fingerprints were deliberately updated to match v38 official card-text definitions; **80 Python research-tool tests passed** after this correction. Stage execution is still partial under A1.4–A1.5 and remains pinned to legacy in historical R3A adapters.

Introduce one human-readable question definition that is data, not a new launcher script. Keep the format deliberately small; do not invent a large experiment DSL.

The specification must be able to identify/record:

- stable `question_id`, human question/hypothesis and target Plant title plus current ID/fingerprint;
- exact legal nine-card Grove and player count(s);
- Round/Wisp/game-rule configuration, including the current 3/2/2 setup and **adopted v38 THREE_ENGAGEMENTS** versus explicitly selected historical **LEGACY_WHOLE_BATTLE** rules;
- named comparison conditions such as official, suppressed/no-effect, candidate effect, and later price/cost alternatives;
- whether an intervention applies to all players or only a target seat/role;
- requested research stages: targeted discovery, unrestricted discovery, frozen-policy comparison, adapted/reoptimized comparison, held-out evaluation and countersearch;
- policy/weight inputs, seeds, seat rotation, search/evaluation budgets and practical-effect thresholds needed for reproducibility.

Validation must fail clearly for stale/unknown card IDs, target cards absent from the Grove, illegal type/cost slots, duplicate Grove cards, unknown effects/overrides, invalid player counts, missing referenced weights/files, incompatible stage settings or a question whose stated target fingerprint no longer matches current data.

**Acceptance gate:** deterministic parser/validator tests cover at least two unrelated Plant specifications plus invalid/stale cases. Merely parsing a file is not enough; the resolved spec must print the exact effective card/Grove/rules/policy inputs that will be tested.

#### A1.3 - Generalize experiment conditions and effect/price override resolution

**Status:** COMPLETE — generic fail-closed condition resolver and focused tests; see [`PLANT_QUESTION_CONDITIONS.md`](../research/experiments/card-balance/PLANT_QUESTION_CONDITIONS.md). Execution integration remains A1.4.

Replace the current generic-path dependence on card-specific condition names with a reusable condition model.

Required work:

- represent canonical, suppressed, candidate-effect and explicit cost/scoring/type interventions through the existing `PlantExperimentConfig` machinery wherever possible;
- preserve seat-scoped interventions for one-sided fixed-policy comparisons without leaking the experimental effect to control opponents;
- remove Root Four More / Queen's Blossom target-ID conditionals from the generalized path; a condition should resolve from the question specification plus an executable effect/override, not from a special launcher branch;
- keep canonical CSV/card definitions immutable; candidate mechanics that do not yet exist still require a deliberately implemented/tested executable `GameEffect` or equivalent before a spec may reference them;
- preserve legal Grove resolution when type/cost changes are explicitly being studied; do not silently create an illegal 4x9 market.

**Acceptance gate:** the same condition resolver can express existing no-op, +20 VP, Root Four More Raise +20, Queen's Blossom Draw 4 and Sapping's alternate effect without target-specific runner code. Existing isolation/leakage tests remain valid or are replaced by equivalent generic tests.

#### A1.4 - Introduce one reusable question execution plan and launcher

**Status:** PARTIAL — official/suppressed paired-frozen and adapted/countersearch Buy-only execution passed November 5 v38 Ubuntu pilot for two unrelated cards. Unsupported conditions/player counts and full declared-stage coverage remain open.

Create one top-level entry point (name is implementation choice, e.g. `bin/plant_question`) that reads a validated question specification and expands it into an explicit stage/condition plan.

Required behavior:

- `--plan` prints every condition, Grove, role/policy, seed block, seat treatment, game budget and expected output location without running games;
- selected stages can be enabled/disabled from the question specification rather than by creating another one-off script;
- reuse existing R3A/R3B/R3B.1 engines/adapters initially instead of rewriting learning, game execution or telemetry;
- compile once, then use direct-Java/persistent JVMs or isolated JVMs according to the existing launch architecture and state-isolation requirements;
- preserve deterministic seeds, locks, resumable checkpoints, whole-batch progress/ETA, manifest validation and one verified upload-ready archive copied to `~/Downloads`;
- a failed cohort/stage is retained as a failure and blocks a misleading aggregate assessment; it is never silently dropped.

**Acceptance gate:** `--plan` for two unrelated questions is generated by the same launcher and contains no card-specific Python/Kotlin branches beyond the data in the question files and executable effect registry.

#### A1.5 - Generalize stage adapters for discovery, comparison and countersearch

**Status:** IN PROGRESS — November 5 v38 Ubuntu pilot verified frozen, adapted Buy and countersearch stages for Root Four More and Sapping Snapdragon. Stronger opponent portfolios, additional conditions and multiplayer remain open.

Make the reusable launcher able to invoke the existing research operations by role rather than by historical experiment name.

Minimum stage adapters:

1. **Targeted discovery** - search for a strategy that actually acquires/uses the target; exploration incentives are training-only.
2. **Unrestricted discovery** - search for competitive play without target-use incentives.
3. **Frozen-policy comparison** - hold policy parameters fixed while changing only the declared research condition where meaningful.
4. **Adapted/reoptimized comparison** - independently search under each condition when the changed effect/price can alter strategy.
5. **Held-out evaluation** - no training bonuses; fair seats and independent held-out seed blocks.
6. **Countersearch** - freeze a strong target-using strategy and search/evaluate an unrestricted challenger against it, then confirm with held-out crossplay.

Keep each stage's policy scope explicit. If only Buy is learned and all other decisions are Human Baseline, the manifest/report must say so. The generalized countersearch adapter being executable is an A1 requirement; proving that it is strategically strong enough for arbitrary effects is an A2 requirement.

**Acceptance gate:** each requested stage can be selected for an arbitrary Plant question without adding a card-specific launcher. Training-only incentives cannot leak into held-out evaluation scores.

#### A1.6 - Standardize the per-question evidence bundle and report contract

**Status:** PARTIAL — November 5 v38 two-card evidence reader now consumes the verified pilot archive, verifies cross-stage identity/controls, and produces a common `evidence.json` + `ASSESSMENT.md` with explicit insufficiency findings. See [`PLANT_QUESTION_EVIDENCE.md`](../research/experiments/card-balance/PLANT_QUESTION_EVIDENCE.md). Arbitrary conditions, adequate uncertainty, effect-specific attribution and multi-Grove studies remain open.

Create one generic result layout and schema so later A2-A5 work can consume results without knowing whether the historical origin was R2, R3A or R3B.

At minimum retain/report, when available:

- exact question/condition/Grove/source/data/policy fingerprints and seeds;
- target legal exposure, acquisitions, grafted copies and activations/resolutions;
- actual effect-output telemetry already supported by R3B.1, plus explicit indication when an effect family lacks adequate output attribution;
- named Plant development, dice development, substitutions/competing purchases where current telemetry supports them, Strike/VP/Wound outcomes and final results;
- search success/failure, policy scope, held-out sample counts, seat allocation and uncertainty;
- fixed-policy versus adapted comparisons as distinct estimands;
- countersearch status and best challenger evidence;
- an evidence-sufficiency section that can say **Investigate** rather than manufacture a reassuring verdict.

Do not make A1 invent missing causal measurements just to fill columns. Missing effect-family telemetry should be explicit and flow into A2.

**Acceptance gate:** two unrelated questions emit the same schema/layout and can be summarized by one report reader/aggregator. Card names are primary labels; IDs/fingerprints remain trace keys.

#### A1.7 - Prove the generalized path with two unrelated Plant questions

**Status:** FUNCTIONAL v38 TWO-CARD SLICE PASS — November 5 Ubuntu pilot successfully ran both unrelated card questions using one generic path, with discovery, paired-frozen, adapted and countersearch stages. A1.6 common evidence reader verified those outputs. Full acceptance remains open for arbitrary effects/conditions and research-quality reports.

Run a deliberately small engineering/functional vertical slice, not a balance study.

Use at least:

- one simple/direct Plant effect already covered by calibration infrastructure (for example Root Four More or Queen's Blossom); and
- one structurally different Plant question (preferably Sapping Snapdragon because its alternate effect and older R1/R2 path provide a strong reuse/parity check).

For each, run at least official versus suppressed/no-effect plus whatever existing candidate effect is already executable and useful for parity. The **only** per-question change should be the question specification and referenced override/effect; no source edits between the two runs.

Verify:

- legal Grove and exact target identity;
- targeted and unrestricted search can both execute;
- frozen and adapted/held-out stages produce generic outputs;
- one-sided interventions do not leak to control opponents;
- mechanical output is zero for suppressed effects where that instrumentation applies;
- checkpoints/resume and archive generation work;
- comparable legacy cohorts reproduce or any intentional schema/seed differences are documented rather than hand-waved.

**Acceptance gate:** the second unrelated Plant completes through the same path with no bespoke runner changes. This is the concrete R4 reusable-question milestone.

#### A1.8 - Documentation, compatibility and handoff cleanup

**Status:** BLOCKED on A1.7.

After the vertical slice passes:

- document the new question-file format, runner, stage meanings, output schema and minimal commands;
- update `README.md`, `TASKS.md` and the documentation index to point new work to the reusable runner;
- preserve R1/R2/R3A/R3B/R3B.1 scripts/results for provenance. Convert them to thin compatibility wrappers or mark them historical only after parity/dependency review; do not delete them merely because the generic runner exists;
- record any known unsupported effect families or telemetry gaps as A2 work;
- provide the normal changes-only ZIP, exact tests run/not run and a Git commit message.

**A1 exit gate:** a new Plant-effect or pricing question can normally be added by writing one validated question specification and, only when the mechanic itself is genuinely new, one tested executable effect override. No new experiment architecture or bespoke card launcher is required.

### A2 - Make the balance gate trustworthy for strategically understood effects

**Status:** PARTIAL / OPEN.

**A2 November 13 v38 four-condition pilot (`leaf-v38-effect-sensitivity-20261113-142159.tgz`): PARTIAL / INCONCLUSIVE, not a balance result.** The current manifest-matched launcher completed the suppressed, Raise +20 and +20 VP conditions. The official Root Four More target recorded 61 activations/190 realized Raise pips; suppressed recorded **zero activations and zero output**; Raise +20 recorded 73 activations/308 pips; Gain 20 VP recorded 79 activations/1580 immediate VP (exactly 20 each). All conditions had 8 paired targeted games. The old gate mislabeled the suppressed condition as "did not produce zero output" simply because there were no activations. The gate now distinguishes **zero output with no opportunity exercised** (`INCONCLUSIVE_SUPPRESSION_NEVER_ACTIVATED`) from an executed zero-output suppression. The two positive controls were mechanically exercised; their competitive win effects remain unproven at this sample size (Raise +20: 0 observed win-share change; +20 VP: +0.25 with broad interval). No A3 launch yet. Run `python3 bin/verify_v38_effect_sensitivity.py --reassess-archive <uploaded-pilot.tgz>` to reclassify that exact archive without Gradle or Java; an exit code of 2 means inconclusive, not a mechanics failure. The next A2 slice **has been authored but not yet run on Ubuntu**: `bin/verify_v38_forced_root_four_more.py --run` performs 12 forced Root Four More activations in four matched local v38 Battle states under official, suppressed, and Raise +20 effects. It uses the actual handler, per-seat override, effect-output telemetry, and StrikeResolver; validates actual suppression resolution, caps, local win flips, ties, VP and Wounds. The launcher compiles once and exports one results archive to `~/Downloads`. See `doc/research/experiments/card-balance/V38_FORCED_MATCHED_ROOT_FOUR_MORE.md`. **This is local mechanical sensitivity, not complete-game competitive sensitivity.** The November 13 uploaded forced-state calibration subsequently **PASSED**: four deterministic Battle states × official/suppressed/Raise+20 conditions = 12 executed effects, with correct caps, Strike outcomes, VP and Wounds. This acceptance covers forced **mechanical** sensitivity only. Competitive sensitivity and A3 are not yet approved.

**November 13 current-v38 sensitivity increment (first Ubuntu attempt incomplete; historical-result selector corrected):**
`bin/verify_v38_effect_sensitivity.py` reuses the existing Root Four More question,
R3A official discovery, the target-seat suppressed comparison, and isolated frozen-policy
evaluations for `RESEARCH_RAISE_DIE_PLUS_20` and `RESEARCH_GAIN_TWENTY_VP`.
It checks unchanged control matchup, aligned seeds/seats, exact +20 VP per actual resolution,
zero suppressed mechanical output, and whether the non-VP exaggerated Raise actually
produced raised pips under physical caps. It reports paired win/VP/Strike-VP differences
with exploratory intervals and explicitly **does not** certify outcome sensitivity or card balance.
The official Kotlin/Java cohort ran, but the wrapper failed before the disabled and exaggerated evaluations because it saw multiple historical result manifests. New manifest-matched selection tests pass; the full four-condition calibration remains **NOT COMPLETE**.
The two uploaded research-readiness attempts (`133054`, `133105`) both failed before
launch because the specified mechanical `.tgz` did not exist at the Ubuntu path; rerun
or restore the PASS mechanical archive and execute this pilot on Ubuntu.
See `doc/research/experiments/card-balance/V38_EFFECT_SENSITIVITY.md`.

R3B.1 established important mechanical isolation and sensitivity controls, including no-effect and +20-VP controls. R3B.1a then made Human Baseline effect-aware for the simple calibration controls (no-op, +20 VP, Raise +20 and Draw 4). Those increments still do **not** prove that arbitrary effects, multi-card synergies or long-horizon strategies are evaluated/exploited as strongly as a capable player could exploit them.

Required before strong all-card conclusions:

- preserve/extend R3B.1a's effective-effect awareness beyond the simple calibration controls when a new effect family requires it;
- record effect opportunities, actual mechanical output, caps/supply/row constraints, and whether an effect changed a meaningful tactical/economic outcome;
- distinguish "strong in wording" from "strong in actual realized state";
- retain **Investigate** when an effect was not adequately exercised;
- require a meaningful positive control in addition to the obvious direct +20-VP control;
- include deliberate counterstrategy search before declaring dominance;
- keep purchase learning and effect-use competence conceptually separate.

Do not solve this by hardcoding special intelligence for every experimental card. Prefer reusable consequence/effect-aware evaluation or targeted search infrastructure.

**New A2 competitive-sensitivity pilot (November 13 source, NOT YET run on Ubuntu):**
`bin/verify_v38_competitive_sensitivity.py` coordinates current-rule official,
seat-isolated suppression, Raise +20 and VP20 evaluations with 128-game default
held-out matchups, fresh independent adapted Buy searches, and specific fixed-specialist
countersearch. The previously unhandled fixed-opponent training path now applies the
experimental effect to the **fixed specialist**, not the challenger. Reports separate
frozen, adapted and countersearch estimands, effect resolutions, realized pips, VP,
win-share, paired intervals, actual matched seats and controls. It preserves
compile-once and direct-Java isolation/checkpointing. Python plan and synthetic
attribution tests pass; the Kotlin simulation run **has not been performed**.
See `doc/research/experiments/card-balance/V38_COMPETITIVE_SENSITIVITY.md`.
A2 remains OPEN until fresh Ubuntu experimental evidence and stronger replication.

**A2 opportunity-cost follow-up (Nov 13): NOT YET RUN.** Root Four More's
Human Baseline Cultivation score uses a 58-point activation base plus 3 priority
points per capped Raise pip, versus 35 + 4 points per expected Draw pip (D8 =
53). This is a concrete potential preference-scale mismatch; it is not yet a
causal diagnosis of the +14.8-point suppressed win-share observation. Added an
opt-in, non-mutating Main-decision diagnostic and
`bin/trace_v38_root_four_more_alternatives.py`, which replays frozen Buy
weights from the completed A2 archive and reports the actual action selected
when suppressed Root Four More was a legal choice, including scored Draw,
other Plant/Round alternatives, next-die expected pips, and available +4
Raise headroom. The Kotlin and replay must pass on Ubuntu before changing any
Human Baseline coefficients. The diagnostic does not establish that all
alternative actions were better or make an effect-balance verdict. See
`doc/research/experiments/card-balance/V38_ROOT_FOUR_MORE_OPPORTUNITY_COST.md`.


### A3 - Run the 36-Plant effect sanity audit

**Status:** BLOCKED on A1/A2 being credible enough; not yet a completed all-card study.
**Before A3 execution:** The catalog coordinator now defaults to the current
`root-four-more-v38.json` (`THREE_ENGAGEMENTS`, 3/2/2) and rejects a legacy
Battle template rather than silently running historical rules. This is a
ruleset safeguard, **not** certification of sufficient learning, effect coverage
or countersearch. Validate budgets, fingerprints, and A2 acceptance before any
all-36 catalog run.
The manifest-selection fix is research plumbing, not authorization to run
that historical default as a current-rules balance study.

For each current Plant:

- enumerate exact current card definition and legal market slot;
- find at least one credible context/build that attempts meaningful use;
- compare effect-on versus effect-suppressed while preserving price/printed VP/grafting;
- search for an exploit and then a counter if the effect looks unusually strong;
- use held-out seeds, seat rotation and appropriate opponent diversity;
- report effect opportunities/resolutions and actual output;
- classify as **No concern demonstrated**, **Investigate**, or **Strong balance concern**, with direction such as weak effect / dominant effect / context-specific / insufficient evidence.

A card is not cleared merely because the simulator completed or a learner purchased it.

### A4 - Run the 36-Plant purchase/pricing audit

**Status:** OPEN; can share infrastructure with A3 but must remain a distinct conclusion.

For each current Plant, evaluate whether the card is worth acquiring **at its actual price** relative to what competent players can buy/do instead.

Required evidence should include:

- legal simultaneous alternatives, not just exposure count;
- actual payment die/dice and Critters, overpayment, and purchase feasibility;
- competing purchases/actions forgone;
- printed VP and likely time remaining to exploit the effect;
- graft prerequisites/space and activation opportunity cost;
- named development/build context and duplicate-copy pressure;
- held-out competitive results for successful card-using and non-card strategies.

If pricing looks suspicious, use a **separate explicit legal market experiment** rather than casually changing a cost in a way that creates an illegal 4x9 Grove structure. Preserve one card per legal type/cost slot in serious market comparisons.

Desired outputs distinguish at least:

- effect useful + price reasonable;
- effect useful + likely overpriced;
- effect weak + price/VP still makes purchase viable;
- card/effect too broadly attractive;
- insufficient evidence.

### A5 - Produce one consolidated per-card report/index

**Status:** OPEN after A1-A4.

The all-card result should produce:

- one concise report per Plant;
- one 36-card index sorted by evidence-backed concern;
- direct links/paths to the underlying matchup/scenario evidence;
- exact source/data/policy fingerprints and run settings;
- no false "all balanced" conclusion when a card was insufficiently exercised.

---

## Existing capability to reuse - do not rebuild casually

The project already contains substantial reusable infrastructure. Before adding a new system, inspect and reuse where applicable:

- canonical Kotlin rules engine and deterministic integration harness;
- Human Baseline and modular learned/frozen policy families;
- D1-D10 Buy/development telemetry and reports;
- R0/R1/R2/R3 research-question work;
- R3A all-Plant screening foundation;
- R3B and R3B.1 research effect overrides, mechanical-output telemetry, one-sided effect isolation, negative/positive controls and resumable experiment infrastructure;
- source/data/weight fingerprints and A03 protected-boundary checks;
- direct-Java/persistent-JVM launch architecture;
- existing market/opportunity/substitution reporting;
- current C01-C05 scoring/calibration infrastructure.

The desired direction is **question-driven experiments on shared machinery**, not another fork or a separate launcher architecture for every card.

---

## Parallel research stream: evaluate the adopted Three Engagements rules

The designer **adopted THREE_ENGAGEMENTS in rulebook v38-01**, independently of whether the earlier v37 pacing/fairness research reached statistical acceptance. This section is now about **post-adoption evidence**, not an adoption decision. Mechanical verification is tracked by V38-1–V38-7 above.

### B1 - Battle-structure runtime selection

**Status:** IMPLEMENTED; main-only runtime limitation is V38-6.

`battle.structure=THREE_ENGAGEMENTS` is the default with or without the optional properties file. `battle.structure=LEGACY_WHOLE_BATTLE` explicitly selects the historical engine. The stale `CANONICAL` enum value is rejected. The research A/B runner selects conditions independently; R3A-based historical research is pinned to legacy. See [`doc/battle/BATTLE_STRUCTURE_CONFIGURATION.md`](../battle/BATTLE_STRUCTURE_CONFIGURATION.md).

### B2 - Validate Task 7 fairness/counterfactual extension on the current rules

**Status:** OPEN; the existing Task 7 package was not fully validated and predates adoption.

- Compile and execute the Task 7 extension on the current code; clearly label whether cohorts are v37 legacy or v38.
- Reproduce full 2-/3-/4-player cohorts, including early/mid/final Battles, without dropping failed runs.
- Condition last-actor outcomes on starting row strength, resources, player seat/order and initial Strike status before interpreting advantages.
- Compare the adopted scheduler with controlled order perturbations, while retaining truly comparable legacy A cohorts if useful.
- Measure High-Strike Wound cascades, resource stranding, Wisp effects and per-row Doom under **v38** rather than extrapolating from Candidate B's older end-of-Battle Doom.

### B3 - Human pacing calibration before tabletop-time claims

**Status:** OPEN / empirical.

Task 6 provides transparent pacing proxies, not observed human minutes. Calibrate handoff/execution/reassessment/decision coefficients against playtest video/audio, compare passive-finished waiting separately from consequential observation, report fast/base/slow sensitivity ranges, and never equate JVM CPU time with tabletop time.

### B4 - Post-adoption balance and experience review

**Status:** OPEN; adoption is completed, evaluation is not.

Test actual effects of v38 on last-actor/order bias, High-row Wounds, Support caps, Wisp's Resolve, Doom attrition, card/resource synergies, strategic diversity, learning burden and tabletop downtime. If results reveal a problem, propose a *new, explicit* rule experiment; do not silently revert to the legacy default or claim that earlier v37 measurements proved v38 safe.

---

## Deferred calibration work - do not reopen by default

### C04 and broader Human Baseline fine calibration

**Status:** DEFERRED intentionally.

The source includes C01-C05 increments. C04's reviewed mixed-action acceptance is still diagnostic/partial; C05 establishes explicit phase preference units but states that broad action-family unification is incomplete.

Do **not** turn this into the immediate project again unless a specific experiment shows one of the following:

- a clearly pathological Human Baseline choice that contaminates the research question;
- a rules/legality mismatch;
- failure to recognize or exploit the tested effect strongly enough to make the experiment meaningful;
- inability to detect known extreme controls;
- a specific comparison that cannot be made credibly without a narrow calibration fix.

When such a blocker appears, make the **smallest focused calibration repair**, test it, and return to the research question.

The older master calibration backlog remains useful as a catalog of possible diagnostics, not as a command to execute all phases before doing research.

---

## Later research after the all-card audit

### R5 / wider strategic landscape

**Status:** LATER.

After the reusable all-card method is credible, extend the same machinery toward:

- Wisp effect/luck balance;
- Cultivation and Battle Round-effect balance;
- strategic diversity within fixed nine-card Groves;
- deliberate degenerate strategies (dice-only, Plants-only, cheap-Root VP, Bee/Mulch/Compost extremes, etc.);
- expert-vs-expert counterplay and strategic irreducibility;
- skill-versus-luck estimates across player counts;
- simplification opportunities where complexity contributes little meaningful choice.

Do not require one universal expert policy across 2/3/4 players. Each supported player count should retain meaningful branching and counterplay.

---

## Invariants for all future work

- Preserve the **adopted v38-01 tabletop game mechanics** unless the user explicitly approves another rule change; do not restore older v37 behavior from historical notes.
- Current standard Round structure is **3/2/2**.
- Sunlight Round effects gain a **Sunlight token**, never legacy Raise +3.
- Roll Reward 1 -> Critter and 2 -> Wisp applies according to current rules in both Cultivation and Battle; do not restore obsolete restrictions from old notes.
- Keep official card data, research overrides and game-level rules selection distinct; new v38 balance cohorts must never silently use legacy-only R3A adapters.
- Use current card names as primary report labels and IDs/fingerprints for traceability.
- Do not silently change frozen weights or promote experimental effects to canonical.
- Do not claim balance from Human Baseline comparisons alone.
- Do not treat repeated legal opportunities inside one game as independent samples.
- If a run or cohort fails, do not drop the failure and analyze the remainder as though complete.
- Long-running runs must preserve provenance, deterministic settings, checkpoint/resume, visible progress, and one upload-ready archive.

