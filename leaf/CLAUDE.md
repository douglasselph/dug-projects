# CLAUDE.md — Leaf & Let Die simulator

Analysis-only Kotlin rules engine and research tooling for the board game *Leaf & Let Die*. The goal is defensible answers to game-design questions, not a stronger AI. The documents below are authoritative. This file only points to them.

## Read first (in order)

1. `AGENTS.md`: Kotlin member ordering (`companion object` near the top) and the patch-ZIP convention.
2. Read [Before starting a task in the IDE](README.md#before-starting-a-task-in-the-ide) first. Apply its PG-06 checks before the first PG-07 comparison. Preserve working evidence and distinguish Git, local and handoff verification. Read the README workflow and sources of truth.
3. `TASKS.md` is the active Playground plan. Read `doc/playground/DESIGN.md` for acceptance contracts. `doc/playground/PRIOR_TASKS.md` is archival only.
4. `doc/rules/V39_01_MIGRATION.md`: current migration record, newest entry first. Also read the *Designer decisions · 14 December* table, the rule matrix and the card ledger.
5. `doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md`: evidence standards.
6. Read `doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md` before touching launchers, runners or checkpoints.
7. Read `doc/engineering/TESTING_AND_VERIFICATION.md` for the unit / integration / simulation boundaries.

Inspect the current source before claiming a mechanic or effect is implemented. Many `doc/` files are historical (see `doc/README.md`).

## Current state (v39-02 rules)

- Migration Tasks 01–17 are complete and committed (`081b1b29`). The plan was `doc/rules/V39_01_MIGRATION_PLAN.md`.
- Rules come from `doc/rules/Leaf_and_Let_Die_v39-02small.pdf` (gitignored; SHA-256 `61b6b882c9f4…`) plus designer decisions in `doc/rules/V39_01_MIGRATION.md` that are not yet printed. v39-02 prints the 16 Dec decisions and changed no engine behavior. The general principle: resolve effects in order, skip any part that cannot be performed, and still meet required costs and conditions. Bring genuinely new rules ambiguities to the user; do not decide them silently.
- Card data is the four CSVs in `data/`. The catalog digest and hashes are in the migration record.
- `CardEffectReadiness` (`src/main/kotlin/dugsolutions/leaf/v35/effect/`) is a permanent guard with no bypass. It currently blocks nothing. A newly recognized effect goes into `pending` or a family set until its focused tests pass.
- The Kotlin package `v35` is still the active package. Do not rename it. Extend the existing `ThreeEngagementBattle` path. Do not create a parallel engine.
- `bin/` is tracked through a `!bin/` negation in `leaf/.gitignore`; the parent repository still ignores `bin/` elsewhere. Obsolete v38 and pre-v39 scripts were removed on 16 Dec 2026 and remain recoverable from commit `6f7c430b`.
- Human Baseline scoring principle (designer, 17 Dec 2026): every choice is driven by its measured expected gain, on the same scale as drawing a die (worth its average roll); in Battle, by the change in each Strike Square's total and its effect on the Strike. A weight is used only for an effect with no direct pip value and must state its pip equivalent. R-12 brought the remaining cards onto this scale.
- Human Baseline weights (designer, 17 Dec 2026): a weight for an effect with no direct pip value lives in `data/ai/human-baseline-pip-equivalents.properties`, stated in pips. Its value comes from the designer's answers to concrete choice scenarios (the effect against an option of known pip value). From 17 Dec on, every such scenario is codified as a clearly named test ("designer scenario: ...") that sets up the position and confirms the expected choice. Not retroactive.
- Follow the first eligible PG item in `TASKS.md` unless directed otherwise. Keep one reviewable change per task. PG-06 established frozen-v39-02. Preserve the roster and published players. Read `doc/playground/STUDIES.md` for RS work, `GROWTH_POPS.md` in that directory for the first post-pilot study and `COVERAGE.md` for definition-level evidence. Keep PG and RS statuses separate. Carry PG-09 pilot evidence into RS-01, then prioritize Growth Pops. Keep broad studies behind pilot review. Offline analysis never modifies live players.

## Build and verify (run from `leaf/`; the git root is the parent `dug-projects/`)

- Gradle 8.13 is cached locally and runs with JDK 11 (`jvmTarget = "11"`). Entries for Tasks 02–16 say "Kotlin pending" because the Codex sandbox could not bootstrap Gradle.
- Unit tests: `./gradlew test`. Integration (also runs `test`): `./gradlew integrationTest`. Simulation layer: `./gradlew simulationTest`. Combined, about 3 minutes: `./gradlew test integrationTest simulationTest`. README's *Quick verification* table lists the actual task definitions.
- v39 acceptance replay: `./gradlew simulationTest --tests '*V39AcceptanceGameReplayTest'`.
- Focused tests: `./gradlew test --tests '*V39RootsTest'`. Each migration entry lists the exact focused command for its task.
- Catalog audit: `python3 bin/audit_authoritative_cards.py --out <file>`. Compare the output with `doc/rules/V39_01_CATALOG.json`.
- Python: `python3 -m unittest discover -s bin/tests -p 'test_*.py'` must pass with no failures (69 tests as of R-05). Run one suite with `-p '<name>.py'`. Research inventory: `python3 bin/audit_v39_research.py`.
- Training and multi-game experiments are long; ask before launching them. `bin/verify_current_card_mechanics` (catalog audit plus all three Gradle suites, archive to `~/Downloads`) takes a few minutes.

## Working rules

- Report exactly which commands ran and their results. Compiling is not passing. Record unrun gates as open.
- Preserve seeds, mechanical vs strategy RNG separation, frozen weights, historical evidence and provenance. Keep official data separate from research overrides.
- For Playground work record evidence and open gates in `TASKS.md` or its linked study record. For a rules migration step, add an entry to `doc/rules/V39_01_MIGRATION.md` and tick the task in `TASKS.md`. Follow their existing terse style.
- Commit only when asked. Do not create commits or PRs on the user's behalf by default.
- Commit messages describe only what changed. Never put a task number (such as `R-09`) or a migration task name in a commit message; they mean nothing in git history.
- Edit files directly in the working tree. Produce a changed-files ZIP only when the user asks for one. Follow the `AGENTS.md` / `README.md` convention: entries relative to `leaf/`, no `leaf/` prefix, and verify the entry list.
