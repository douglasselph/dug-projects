# Claude Code onboarding review

> **Status, 16 December 2026:** you approved decisions D-1 to D-6 and Task 17 addressed them. See the Task 17 entry and the *Designer decisions · 16 December* table in [`doc/rules/V39_01_MIGRATION.md`](doc/rules/V39_01_MIGRATION.md). This file is retained unchanged below as the pre-decision assessment. Its "guard blocks every game" analysis no longer describes the current code.

**16 December 2026 · Branch `card_experiment` at `6346e0e7` (Task 16) · Assessment only: no implementation changes**

This review covers the project, the state of the v39-01 migration, how to build and verify, and everything that needs your decision before Task 17. The only files I have written are `CLAUDE.md` and this file.

## 1. What was examined and what was run

**Read:** `README.md`, `TASKS.md`, `AGENTS.md`, `doc/README.md`, `doc/rules/V39_01_MIGRATION.md` (latest entries, designer decisions, evidence, rule matrix and handoff), `doc/engineering/TESTING_AND_VERIFICATION.md`, `doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md` (sections 1–3), `.cursorrules` (opening rules), the untracked migration plan `Leaf_v39_Migration.md.rtf` (converted to text in a scratch directory), `CardEffectReadiness.kt`, `GameRunner.kt`, `ExecutableGameFixture.kt`, `CardEffectReadinessTest.kt`, `build.gradle.kts`, the Gradle wrapper properties and the git history.

**Run (cheap, read-only):**

| Check | Result |
|---|---|
| `sha256sum data/*.csv` | All four match the migration plan's input fingerprints (Root `172a8343…`, VF `46b9ebfe…`, Round `551f6fd6…`, Wisp `5860e1a4…`). |
| Existing JUnit XML under `build/test-results/` (parsed, not re-run) | Local run of 15 Dec 22:37: `test` 2,064 passed out of 2,064; `integrationTest` 89 passed out of 89. Run of 22:47: a filtered `simulationTest` of 3 classes (`BuildBehaviorSnapshotTest`, `ForcedRootFourMoreExperimentTest`, `PlantExperimentEffectiveValuesTest`), 10 passed out of 10. Commit `6346e0e7` was made at 22:47:36, so these probably correspond to HEAD. I have **not** confirmed that the compiled source matches HEAD exactly. |
| Environment | Gradle 8.13 is cached in `~/.gradle/wrapper/dists`. JDK 11 is on PATH and `jvmTarget = "11"`. |

**Not run:** no Gradle task, Python test suite, catalog audit script, game, simulation or training run.

## 2. Understanding of the project

The project is an analysis-only Kotlin rules engine and research toolkit for *Leaf & Let Die*. Its output is a defensible answer to a game-design question, with evidence and uncertainty. A strong AI is not the goal. The central concern is **strategic collapse**: whether expert play reduces to a short recipe that wins in most situations. Card questions keep **effect utility** separate from **purchase utility / pricing**. Human Baseline is a control and a diagnostic. It is not the definition of good play.

The engineering rules that matter most for this work: seeded determinism with mechanical RNG kept separate from strategy RNG; provenance (catalog digest, rules edition, game mode) attached to every result; no silent mixing of evidence across rule or catalog versions; frozen weights and historical artifacts are never edited; research overrides stay separate from official data. Reports must say what actually ran. Code that compiles has not passed.

Code is organized in source sets: `src/main` (engine, active package `dugsolutions.leaf.v35`), `src/test`, `src/integration`, `src/simulation` (research, training, experiments) and `src/simulationTest`. Python tooling lives in `bin/` with tests in `bin/tests`. The git root is the parent `dug-projects/` directory.

## 3. Migration status

The migration plan (`Leaf_v39_Migration.md.rtf`, a planning snapshot dated 14 December) defines 17 tasks. Its goal is for a seeded game to follow the v39-01 tabletop rules with enough evidence to trust later experiments. It stops before any strategy tuning or balance work.

| Task(s) | Status |
|---|---|
| 01–02 | Inventory written; catalogs installed; manifest `doc/rules/V39_01_CATALOG.json`; approved catalog digest `298089369cc0…fa74`. |
| 03–08 | Training/Full modes, dice and resources, Build/Buy, Strike scoring (`ceil(total/5)`), Engagement accounting and Growth Pops implemented and committed. |
| 09–15 | Round cards, Wisps and Wispquake, 12 Roots, 12 Vines, 12 Flowers and final scoring routed and committed. TASKS says Task 15 "passed locally per Doug". |
| 16 | Policy compatibility and provenance committed. The migration record still lists the Kotlin rerun as pending. The local XML above suggests the focused classes passed. |
| **17** | **Not started.** Close the inventory; run the catalog audit, Python tests and all three Gradle suites; run fixed-seed 2/3/4-player Training and Full games twice and compare decision traces; add forced scenarios for rare effects; update README, TASKS and status links; write an acceptance report. Stop before tuning. |

**Why the records keep saying "Kotlin pending":** the Codex sandbox could not download Gradle 8.13 for any task from 02 to 16, so no Kotlin result came from there. You ran the checks locally and Codex fixed failing fixtures in follow-up passes. On this machine I can run Gradle directly.

## 4. Build and verification procedure

All commands run from `leaf/`.

1. **Catalog:** `python3 bin/audit_authoritative_cards.py --out <tmp>.json` and compare the result with `doc/rules/V39_01_CATALOG.json`. Then run `python3 bin/audit_v39_research.py` for the research input inventory.
2. **Python tools:** `python3 -m unittest discover -s bin/tests`.
3. **Focused Kotlin tests:** each migration entry lists its command. Task 16's is `./gradlew test integrationTest compileSimulationKotlin simulationTest --tests '*V39ScoreExportTest' --tests '*ForcedRootFourMoreExperimentTest' --tests '*BaselineChunkCheckpointTest' --tests '*ExperimentConfigLoaderTest' --tests '*B02SunlightRoundRuntimeTest' --tests '*PlantExperimentEffectiveValuesTest'`.
4. **Full regression:** `./gradlew test integrationTest simulationTest`. `TESTING_AND_VERIFICATION.md` prefers `simulationCheck` in place of `simulationTest`; see I-6.
5. **Packaged gate:** `bash bin/verify_current_card_mechanics` writes an upload-ready `.tgz`. It is long and v38-era, so it needs a v39 review before use.
6. **Task 17 games:** see section 5. They cannot run today.

Long runs (full suites, `bin/verify_*`, games, training) wait for your approval.

## 5. The full-game readiness guard and Task 17

### 5.1 What the guard is

| Item | Detail |
|---|---|
| **Name** | `CardEffectReadiness.requireExecutableGame(game)`. Its blocked set is the computed property `CardEffectReadiness.blockedForFullGames`. |
| **Source file** | `src/main/kotlin/dugsolutions/leaf/v35/effect/CardEffectReadiness.kt` |
| **Definition lines** | `object CardEffectReadiness` line 12; `awaitingRootVerification` line 14; `awaitingVineVerification` line 24; `pending` (empty) line 34; `awaitingFlowerVerification` line 36; `blockedForFullGames` lines 46–47 (union of all four sets); `requireExecutableGame` line 60; the failing `check(missing.isEmpty())` line 94. |
| **Production call site** | `src/main/kotlin/dugsolutions/leaf/v35/game/GameRunner.kt:31`, inside `GameRunner.run(game)`, before `game.start()`. |
| **Companion guard** | `CardEffectReadiness.requireImplemented(effect)` (line 49) checks only the empty `pending` set. It is called per effect in `DefaultGameEffectExecutor.kt:86–117` and `HumanBaselineCardScorerRegistry.kt:141`. It does not block anything at present. |
| **Introduced** | The three `awaiting*Verification` sets were added in Tasks 12–14 (first in `fde520c7`, 15 Dec). |

**Purpose.** The KDoc says a newly loaded card must never be silently treated as a legacy effect or a no-op, and that an identity may leave the full-game gate "only after its handler, decisions and tests pass". The guard stops anyone from producing complete-game evidence (simulation batches, research runs, Human Baseline snapshots) with Plant effects whose code exists but has not been confirmed in Kotlin. The `awaiting*` sets are separate from `pending`: these effects **can execute** in isolated unit scenarios, but full games refuse them.

**When it is enabled.** It always runs. There is no flag, system property, `GameConfig` option or test hook to turn it off. It fires on every `GameRunner.run` when any of the following carries one of the 21 blocked effects:

- a Plant stack in the selected Grove;
- a per-seat research override of a Grove Plant (`game.effectFor`);
- a Wisp held by a player or in the Wisp deck;
- either slot of a Round card in the Round deck, including research Round overrides.

The 21 blocked effects:

- **Roots (7):** Double Down, Four More, Well, Transplant, Scoot, Loot, Recall.
- **Vines (7):** Shift Happens, Vine Yield, Vine and Dine, and all four cost-11 Vines (Reap, Rise and Vine, Berry Tasty, Vine's the Limit).
- **Flowers (7):** Bloom Backbone, Sapping Snapdragon, Bloom Backflip, Gust of Petals, Bursting, Forget-Me-Not, Queen's Blossom.

`CardEffectReadinessTest.routedPlantsStillNeedFullGameVerification` asserts exactly 7 entries per group. `V39RootsTest:128` and `V39FlowersTest:176` assert that games containing these cards **fail** the guard.

### 5.2 Why it conflicts with Task 17

Task 17 asks for "short fixed-seed 2/3/4-player Training and Full games twice, comparing decision traces and scores", a check that there are "no pending official effects", and a passing `simulationTest`. With the guard as it stands, none of these can succeed using the official catalog:

1. **No Training game can run.** The prescribed Training Grove is fixed. Seven of its nine stacks carry blocked effects: Root_05_02 Four More, Root_09_03 Loot, Vine_07_04 Yield, Vine_11_04 Vine's the Limit, zFlower_11_03 Snapdragon, zFlower_14_02 Backflip and zFlower_17_04 Queen's Blossom. Only Root_07_01 Awakening and Vine_09_01 Low & Behold are unguarded.
2. **No Full game can run.** The Full Grove draws one design for each type and cost tier. **All four cost-11 Vines are blocked**, so every possible Full Grove contains at least one blocked effect. The chance of an unblocked Full game is zero, not merely low.
3. **`simulationTest` cannot pass in full.** The Task 16 follow-up records 17 simulation failures that reached `requireExecutableGame`. The record does not name the 17. A text search shows that the simulation tests that drive games include `V38BattleStructureFullGameRegressionTest`, `V38DefaultFullGameRoutingTest`, `GameSummaryBatchRunnerTest` and `ExperimentOrchestrationTest`. These are likely among them, but that is unconfirmed. My local XML shows only a filtered 10-test run, so the complete suite has not been run green.
4. **The tests encode the block.** `CardEffectReadinessTest` and the V39 family tests assert that the guard is active. Clearing it will intentionally make those assertions fail until they are updated with it.
5. **The workaround is not acceptance evidence.** `ExecutableGameFixture.lifecyclePlants` (test scope) runs full games with a hand-picked unguarded Grove, including a cost-9 Vine moved into the 11 slot. The migration record says these runs are not official evidence. They cannot satisfy Task 17's official Training/Full requirement.

So the deadlock is this: Task 17 needs full-game evidence to finish verifying the migration, and the guard refuses full games until verification is finished. The plan never says when or how the 21 entries come out. Tasks 12–14 say "clear only proven entries after the Kotlin suite passes", and Task 16 defers the readiness review to Task 17, which in turn assumes full games can run.

### 5.3 Recommended resolution (preserves the guard's intent)

The guard exists to stop unverified mechanics producing evidence that looks trustworthy. It does not have to stop the verification run itself. I recommend a **staged, evidence-gated release** with no bypass switch:

1. **Establish isolated verification first.** Run the focused V39 family tests (`V39RootsTest`, `V39VinesTest`, `V39FlowersTest`, `V39GrowthPopTest`, contract and converter tests) plus the complete `test` and `integrationTest` suites. Record exact results in the migration record.
2. **Get decisions on the provisional interpretations** (D-1 below). An effect whose missing-step behavior is unconfirmed has not been verified, however well it executes.
3. **Release by family, one reviewable change at a time.** For each family (Roots, then Vines, then Flowers, matching the existing sets and the Task 12–14 boundaries), remove only the entries whose isolated tests passed and whose interpretations you approved. Update the count assertions (`CardEffectReadinessTest`, `V39*Test` guard expectations) in the same change. Record which test proved each entry. Each change is your sign-off on that family.
4. **Then run Task 17's games.** Once every Training Grove effect is released, run the fixed-seed Training games. Full games follow once all four cost-11 Vines and the remaining tiers are released. Run the full `simulationTest` last. If a full game exposes a defect, put that effect back in its awaiting set and record the failure.
5. **Keep the mechanism.** Keep `requireExecutableGame`, the empty `pending` set, and the `awaiting*` set definitions even when the sets become empty. They continue to fail closed for future catalog changes.

**Options I recommend against:**

- **A runtime bypass flag or "verification mode".** It could leak into research launchers and reverse the guard's purpose.
- **Clearing all 21 at once without the provisional rulings.**
- **Counting lifecycle-fixture games as acceptance.**

**One alternative, if you prefer it:** a *test-scope-only* executor that runs the official Training/Full Grove past the guard, with the guard unchanged in production. This allows full-game smoke tests before release. It is weaker, though, because research paths still cannot be exercised, and the guard and its bypass are then easy to confuse.

## 6. Decisions required (designer or owner)

- **D-1 · Provisional card interpretations. These block clearing the guard.** Codex marked these as unconfirmed. Each needs approval or correction:
  - *Flowers (Task 14):* Bursting may draw from existing maxima without a usable Vine. Forget-Me-Not and Queen's Blossom may activate a legal Vine when the initial die is unavailable. Resolve available steps only, and reject the activation if no step can run. Bloom Backflip may resolve a single eligible half.
  - *Vines (Task 13):* Reap requires a discard. Berry Tasty and Vine's the Limit may proceed with only a valid Root when there is no primary die. A missing legal Root leaves the first step intact.
  - *Roots (Task 12):* Shortages use the independent-bonus pattern. An empty Water supply still allows Well's modifier without creating Water. Double Down keeps its Raise when no die or legal Battle space remains. Scoot requires a die in the square it withdraws from.
- **D-2 · How to release the guard.** Choose staged release by family (recommended), a test-only executor, or another approach (section 5.3).
- **D-3 · Rulebook in the repository.** The v39-01 PDF (SHA-256 `3e6c589d…3b54`) is not in the repo. The migration record says the PDF "remain[s] external". Should it be added under `doc/rules/`, with v38-01 moved to `doc/legacy/`?
- **D-4 · Status of the migration plan.** `Leaf_v39_Migration.md.rtf` (852 KB RTF, 16 KB of text) is untracked at the repo root, and the name suggests it was meant to be Markdown. Should it be converted to Markdown under `doc/rules/` and committed? (Its text is the only place Task 17's full definition appears.)
- **D-5 · How changes are delivered.** The ZIP convention in `AGENTS.md`/`README.md` was designed for chat-based handoff. I set `CLAUDE.md` to: edit the working tree directly, produce ZIPs only on request, and commit only when asked. Confirm, or ask for ZIPs and/or commits by default.
- **D-6 · `.cursorrules` conventions.** It requires Law of Demeter, `function_condition_expectedResult` test names, and `// Arrange // Act // Assert` sections. Recent tests (for example `CardEffectReadinessTest.routedPlantsStillNeedFullGameVerification`) follow none of these. Are these rules still in force, or historical?

## 7. Documentation inconsistencies

- **I-1 · README line 9** says "29 effect identities awaiting implementation" and "Full games are blocked". Now: 0 pending, 21 routed and awaiting verification. Full games are still blocked.
- **I-2 · README "Rules and data sources of truth" → Rulebook** and **`doc/README.md`** both name `Leaf_and_Let_Die_v38-01.pdf` as the authoritative current rulebook. The migration treats v39-01 as authoritative. README line 273 ("pending-effect list is currently empty… NC-23–27") is a v38-era statement that now reads as current.
- **I-3 · README "Start here"** points to ChatGPT and treats the v38 Battle status documents as current work. The v39 migration record is not in the start-here list.
- **I-4 · Migration record header** reads "Task 16 · Kotlin verification pending". The local XML suggests the focused Task 16 classes passed. If so, it should be recorded with exact counts.
- **I-5 · TASKS.md** is 874 lines. The 16 dated v39 entries are at the top, but the body below still opens with November priorities ("Current priority — Human Baseline Build valuation", "NEXT ACTIVE PROGRAM — NC-01–NC-27"). A reader can mistake these for the active backlog.
- **I-6 · Full verification command differs between documents.** README uses `test integrationTest simulationTest`; `TESTING_AND_VERIFICATION.md` uses `test integrationTest simulationCheck`; the migration record uses `compileSimulationKotlin`.
- **I-7 · `ExecutableGameFixture` KDoc** still says "until NC-05..NC-22" (v38 task IDs). Its `plants()` list deliberately includes guarded cards and is asserted to fail (`ExecutableGameFixtureTest:32`). That is intended, but the comment is out of date.
- **I-8 · `bin/verify_current_card_mechanics`** and the `bin/verify_v38_*` gates are described in README as current acceptance tools. They predate v39 and may assume v38 catalog fingerprints. They need review before Task 17 uses them.

## 8. Blockers and risks

- **B-1 · The guard deadlock** (section 5). This is the main blocker for Task 17.
- **B-2 · Complete `simulationTest` has never been run green on v39.** Only filtered runs exist. Expect failures beyond the 17 guard cases once games can run.
- **B-3 · Java version.** The shell has JDK 11. Some IntelliJ reports came from Java 23 (Byte Buddy warning noted in Task 12). Results should state which JVM was used.
- **B-4 · Stale research inputs.** All ten checked-in weight files lack current provenance. The 15 markets, 16 Plant interventions, 2 Round interventions and 3 historical resync files need review before any post-migration research. This is outside Task 17's scope, but the acceptance report should say so.
- **B-5 · Interpretation drift.** Several shortage and missing-step behaviors (D-1) were chosen by Codex by analogy. Running full games before they are settled would build evidence on unapproved rules.

## 9. Questions for you

1. Have you run the complete `test integrationTest simulationTest` locally since `6346e0e7`? If so, can you share the summary, or should I run it?
2. Do you approve the staged per-family release in 5.3 (D-2)?
3. Can you rule on the D-1 interpretations now, or should Task 17 start with the parts that don't depend on them?
4. Should I commit the v39 PDF and a Markdown version of the plan (D-3, D-4)?
5. How should changes be delivered: direct edits, ZIPs, commits (D-5)? Are the `.cursorrules` conventions still in force (D-6)?
6. Should the documentation fixes (I-1 to I-8) be part of Task 17's "Update README, TASKS and current rules/status links", or a separate change first?

**Proposed first step after approval:** the catalog audit, the Python tests and Task 16's focused Gradle command. This should take minutes and gives a confirmed v39 Kotlin baseline before any guard change.
