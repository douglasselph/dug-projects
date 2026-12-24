# Leaf & Let Die - Simulation Research Repository

This repository contains the **analysis-only Kotlin rules engine and research tooling** for the board game **Leaf & Let Die**. It is not a player-facing implementation. Its purpose is to make concrete game-design questions **testable, reproducible, and interpretable**.

## Before starting a task in the IDE

Read the current [task list](TASKS.md) and inspect `git status --short` from `leaf/`. Preserve the designer’s work. Follow the requested task or the next eligible open item. A new session does not require a fresh archive, training run or full regression. The checks below apply when the evidence is relevant.

### PG-06 handoff into PG-07

The two-player Full reference is [frozen-v39-02](data/players/rosters/frozen-v39-02.properties). HB-v39-02-C and D are related. LB-v39-02-A inherits C outside learned Buy. Mechanical Control is diagnostic. Preserve the roster, its weights and its original evidence. For PG-07 start with the dry-run schedule described in TASKS. Do not retune, republish or select new seeds to clear a mismatch.

Before the first PG-07 comparison, check the original working files and the committed evidence separately:

```bash
scripts/publish_results verify
scripts/check_pg06
scripts/check_pg06 --head
```

- Confirm the expected publication exists. A count of zero cannot verify PG-06. The working tree can pass while Git HEAD lacks the four training and evaluation logs. Inspect `git check-ignore -v data/research/2p/results/PG-06/bounded-and-probe/files/*.log` and `git status --short --untracked-files=all`. Report the exact gap. Keep the originals. Do not force-add, commit or alter ignore rules without authorization.
- The PG-06 checker is checkpoint-specific. It checks files and hashes, not gameplay. After intentional code or build changes, compare against the recorded revision and explain drift. Never overwrite history to make the checker pass. An unrelated edit can proceed. Resolve evidence or identity gaps before claiming a reproducible challenge.
- If a script is missing, report that and inspect the checkout. A source archive without Git history cannot establish what is committed.

### During and after research

Keep generated work under `output/`. Write new runs separately or resume only matching identities. Preserve logs, checkpoints and failures. Never assume ignored files are disposable. Follow [publishing and backup](doc/playground/PUBLISHING.md) before cleanup. Ask before long experiments and before deleting evidence.

For a durable result, record the actual experiment revision, settings, roster, seeds, failures, coverage and raw archive location. Publish selected compact files under `data/research/<count>p/results/<study>/<run>/` and link the assessment from the task or study record. Verify checksums and inspect Git tracking, especially for logs. Report working-tree, committed and packaged checks separately. Leave unrun checks open. Publishing files does not promote a policy or close a study.

## Source handoff and published evidence

Use `scripts/pack_leaf` for a normal handoff. It includes published evidence and optional `output/handoff/`. Use `--source-only` to omit all working output. Additional output selections are optional. Packaging can include files that Git ignores.

For a PG-06 reference handoff, review the project’s `gradle.properties` for private settings first. The December 21 copy contained only JVM memory settings. If still safe to share, use:

```bash
scripts/pack_leaf --with-gradle-properties
scripts/check_pg06 ~/Downloads/leaf.tgz
```

The default packer omits this file. Keep credentials private even if verification would otherwise fail. Use `scripts/publish_results list` to inspect the evidence index.

## The Playground · December 21, 2026

**Research question** — When does a game element make a meaningful difference, who can exploit it, and what can other players do about it?

We are building a growing collection of named, reproducible players. Keep the collection open to new ideas and freeze the roster for each study. A full challenge puts one candidate against every eligible opponent. A round robin compares all eligible pairs. Report individual matchups and family-level results so a dozen close relatives cannot masquerade as independent confirmation.

**Start with [TASKS.md](TASKS.md): PG-01 to PG-08 are done. The first formal study, PG-09 / RS-01, was played on 23 December and awaits review ([results](doc/playground/RS01_PILOT.md#results-23-december-2026)).** One-card questions run with named players through `bin/plant_question` ([schema v2](doc/research/experiments/card-balance/PLANT_QUESTION_SPECIFICATION.md#schema-v2--named-players-pg-08-22-december-2026), [diagnostic](data/research/2p/results/PG-08/question-path-diagnostic/files/REPORT.md)); [the inventory](doc/playground/STUDY_PATH_INVENTORY.md) lists what studies can measure. The matched opening competition is accepted ([report](data/research/2p/results/PG-07b/opening-competition/files/REPORT.md), [protocol](doc/playground/OPENING_COMPETITION_PROTOCOL.md), tables with `bin/opening_competition_report.py`). Opening profiles ([OPENING_PROFILES.md](doc/playground/OPENING_PROFILES.md); make a weight with `python3 bin/opening_profile.py create --weight W --out data/players/opening/<name>.properties`, sweep with `bin/opening_profile.py sweep` and report with `bin/opening_weight_report.py`, as in [OPENING_WEIGHT_PROTOCOL.md](doc/playground/OPENING_WEIGHT_PROTOCOL.md)) (frozen roster in [ROSTER.md](doc/playground/ROSTER.md); two-player challenges with `bin/playground_challenge`, see [CHALLENGE.md](doc/playground/CHALLENGE.md); PG-07a observational diagnostics of the challenge games with `bin/playground_challenge observe`, see [OBSERVATIONS.md](doc/playground/OBSERVATIONS.md), which since PG-07b.1 also covers opening measurements and the corrected Growth Pop award sizes); follow the first open task.** The published reference player is `HB-v39-02-C`, approved by the designer on 21 Dec 2026 ([REFERENCE_PLAYERS.md](doc/playground/REFERENCE_PLAYERS.md)). Its parents are archive-only: `HB-v39-02-B`, the corrected player (identical play, without per-seat settings), and `HB-v39-02-A`, the December original. Names carry the rules version and a letter per player. Two Human Baseline seats can play one match with different settings ([PLAYER_SETTINGS.md](doc/playground/PLAYER_SETTINGS.md)). The frozen roster (`frozen-v39-02`) holds C, its published resource-personality relative `HB-v39-02-D`, the published learned Buy challenger `LB-v39-02-A` (C's code with trained Buy weights) and Mechanical Control as a diagnostic. Preserve the published default behavior. A changed policy gets a separate identity and fresh compatibility evidence.

[Playground design and acceptance criteria](doc/playground/DESIGN.md) defines players, rosters, evidence and the offline Meta-Evaluator. [Previous backlog](doc/playground/PRIOR_TASKS.md) preserves the detailed R-series record. No new launch commands, completed research gates or approved players are implied by this plan.

### When will we know whether the game works?

[Development and study checklists](TASKS.md) track two different results. PG tasks establish what the simulator can do. RS studies record what it actually found. A completed test harness, a policy score and a balance assessment answer different questions.

| Milestone | Evidence to look for |
|---|---|
| PG-06 through PG-08 | A named roster, reproducible matchups and evidence that deliberate controls are detected. |
| PG-09 with RS-01 | First two-player assessments for Root Four More, Vine Yield and Sapping Snapdragon, plus a separate Root Well comparison. |
| PG-10 with RS-02 | First matched Full-game Growth Pop study. Investigate timing, activation, cycling and competitive shifts before screening all Plants. |
| RS-03/04 and RS-12/13 | Distinguish the two milestones, rushing, permanent retention and changes in dice and support economics. |
| RS-05 through RS-11 | Individual Plant effects and pricing, Wisps, Round cards and other feature studies. Track every definition and every evidence gap. |
| PG-11 through PG-14 | Explain surprises and test strategy advocates against counters. RS-14 through RS-16 record the findings. |
| PG-15 and RS-17 through RS-19 | Multiplayer validation, skill versus luck and a consolidated design decision with explicit limits. |

Read the [study contracts](doc/playground/STUDIES.md), [Growth Pop protocol](doc/playground/GROWTH_POPS.md) and [coverage register](doc/playground/COVERAGE.md). These are prospective studies. The numbers identify stable questions, not a mandatory numerical run order. Finish the existing pilot review before broad work. PG-15 alone cannot establish that a card or feature is balanced.

### What already exists and what is planned

- The rules engine, strategy profiles, decision-area replacements, pip settings, trained families and card-question tools provide starting points. The current v1 question schema restricts discovery to Buy with a Human Baseline companion.
- The next work assembles a compatible roster and demonstrates a small comparison before expanding studies. The pilot retains its controls and independent holdouts. Broad balance conclusions still wait for R-21.
- The Meta-Evaluator will examine selected decisions offline using the existing rules. It can recommend weights for a descendant. It never silently changes a registered player. A search-enabled live player is a separate design.
- After the pilot, studying the current roster and developing new opponents are independent lines of work. The next calibration pass does not block a study the present roster can support.

## Rules status · v39-02 and the December migration

The engine implements the **v39-02** rules ([rulebook](doc/rules/Leaf_and_Let_Die_v39-02small.pdf), kept locally because rulebook PDFs are gitignored) with the four official CSV exports. v39-02 changed no engine behavior from v39-01 (R-01 in [TASKS](TASKS.md)). The [migration record](doc/rules/V39_01_MIGRATION.md) is the current status document. It holds the designer decisions of 14 and 16 December, which supersede conflicting provisional interpretations until v39-02. The record also contains the Task 17 acceptance report. The original 17-task plan is in [V39_01_MIGRATION_PLAN.md](doc/rules/V39_01_MIGRATION_PLAN.md).

- All official effects have implementation routes. `CardEffectReadiness` now blocks **no** official effect. The Root, Vine and Flower gates were released family by family after their focused Kotlin tests passed. The guard itself is permanent and fails closed for future catalog changes.
- `GameConfig` defaults to `GameMode.FULL`. `GameMode.TRAINING` uses the fixed nine-stack Grove and has no Wisps, Butterflies or Growth Pops. Both modes include Mulch. Mode, rules edition and catalog digest are part of batch and checkpoint identity, so use a fresh output directory per mode.
- **Mechanical confidence only.** Passing acceptance does not mean any card is balanced. v38 and earlier evidence, frozen weights, markets and research overlays are not v39 evidence (see the migration record's *Unsupported research paths*). Review stale overrides with the [catalog manifest](doc/rules/V39_01_CATALOG.json) and [catalog changes](doc/rules/V39_01_CATALOG_CHANGES.md) before reusing any prior setup.

## Start here (for a new coding conversation)

Before proposing code changes or experiments:

1. Read this `README.md`, `AGENTS.md` (Kotlin style) and `CLAUDE.md`.
2. Read [`TASKS.md`](TASKS.md). Follow the first eligible open Playground task unless the designer selects another. Read the linked design contract before implementation.
3. Read the [v39-01 migration record](doc/rules/V39_01_MIGRATION.md) for current engine status and designer decisions.
4. Read [`doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md`](doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md) for the governing research philosophy and evidence standards.
5. Read [`doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md`](doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md) before changing launchers, runners, training/evaluation scripts, checkpointing, or long-running experiments.
6. Read [`doc/engineering/SIMULATION_OPERATIONAL_READINESS.md`](doc/engineering/SIMULATION_OPERATIONAL_READINESS.md) before making claims about operational readiness. Its October gate predates v39.
7. The v38 Battle documents ([`V38_01_CURRENT_STATUS.md`](doc/battle/V38_01_CURRENT_STATUS.md), [`BATTLE_STRUCTURE_CONFIGURATION.md`](doc/battle/BATTLE_STRUCTURE_CONFIGURATION.md)) explain the Three Engagements structure that v39 retains. Their verification status is historical.
8. Inspect the **current source and data files themselves** before claiming a mechanic, policy, effect, task, or experiment is implemented or current.

Do **not** treat every older task/checkpoint document under `doc/` as an active task. Many are retained implementation or research records. [`doc/README.md`](doc/README.md) distinguishes current governing documents from historical detail.

---

## What this code is for

The simulator is a scientific instrument for answering design questions such as:

- Is a Plant effect meaningfully useful, effectively dead, or dangerously dominant?
- Is a card reasonably priced at its actual cost, printed VP, grafting constraints, activation opportunity cost, and alternatives?
- Do Wisps or Round effects create excessive random advantage or crowd out strategic choices?
- Are multiple genuinely different development paths viable?
- Can expert play collapse into a simple generally applicable recipe such as "always take X" or "ignore Y"?
- Does better decision-making materially improve outcomes despite substantial dice luck?
- Do rules such as Battle sequencing create order bias, runaway effects, or excessive passive downtime?
- Can a rule, option, or subsystem be simplified or removed without sacrificing meaningful strategy?

The desired output is **not** merely a stronger AI, a trained weights file, or a win rate against Human Baseline. The desired output is a **defensible, actionable answer to a specific game-design question**, with evidence, uncertainty, limitations, and a sensible next experiment.

## Governing design goal: strategic irreducibility

A strong strategy is not automatically a design problem. A learned policy beating Human Baseline is expected.

The serious failure is **strategic collapse**: after strong play and counterplay develop, winning can still be summarized by a short, low-context prescription that remains superior across ordinary game states and adaptive opponents.

Healthy expert play should continue to branch. Different strong approaches may emphasize Plants, dice, Mulch, Water, Sunlight, Compost, particular synergies, or Battle tactics, provided their success depends on context, timing, combinations, opportunity cost, and opponent response.

Healthy design does **not** require equal purchase rates or equal action frequencies. A niche card or action can be healthy. A frequently used option can also be healthy if its correct use is genuinely contextual and counterable.

See [`doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md`](doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md).

---

## Historical Build and personality notes · November 16–18

The following November notes preserve earlier experiments. See the active backlog for current priorities.

The November Human Baseline design track was **shared immediate and future-only pip-equivalent Build valuation plus fixed Water/Sunlight/Mulch personalities**. It is separate from learned/expert policy optimization. See [Build valuation and resource-personality design (including the 36-Plant migration inventory)](doc/policies/human-baseline/HUMAN_BASELINE_BUILD_VALUATION_AND_PERSONALITIES_PLAN.md) and the [previous task sequence](doc/playground/PRIOR_TASKS.md). **The old-behavior capture passed after its Wisp catalog fix (four seeded games, `PASS_OBSERVATION_ONLY`). Pure immediate/future valuation helpers exist but are not yet used for production Build selection. Ubuntu acceptance for the newer mathematical and personality tests remains pending.**

To capture unchanged Human Baseline Build choices before the new valuation and personality work, run `bin/capture_human_baseline_build`. See [Build Behavior Snapshot](doc/policies/human-baseline/BUILD_BEHAVIOR_SNAPSHOT.md) for the report, seeds and evidence limitations. See [Immediate Pip and Roll Reward Values](doc/policies/human-baseline/IMMEDIATE_PIP_AND_ROLL_REWARD_VALUES.md) for the separate current-round arithmetic and test plan. See [Future Dice Lifetime Forecast](doc/policies/human-baseline/FUTURE_DICE_LIFETIME_FORECAST.md) for the read-only 3/4/5-draw and future upgrade valuation model and its tests. See [Common Build Action Valuation](doc/policies/human-baseline/COMMON_BUILD_ACTION_VALUATION.md) for the read-only immediate-plus-future comparisons, known omissions, and acceptance tests (no production strategy change).


**November 18 Compost checkpoint:** The ordinary Round Compost production scorer now compares a particular Hand die's expected future upgrade benefit (or legal Trash) with Draw, explicitly charging the lost current face and Buy-tier opportunity. This also aligns downstream effect targeting and removes the historical percentage willingness gate. The mathematical forecast is independent of resource personalities. **Full Ubuntu Gradle acceptance remains pending**; see [Compost Dice-Lifetime Valuation](doc/policies/human-baseline/COMPOST_DICE_LIFETIME_VALUATION.md).

**Compost Build-choice A/B verification:** The historical four-game observation (`leaf-human-baseline-build-20261116-214822.tgz`) remains the fixed reference. `bin/compare_human_baseline_build` captures the new policy with matching seeds and compares legal Compost opportunities, actual choices, and scored Draw margins, rejecting mismatched catalogs/seeds. It writes an observational report to `~/Downloads`; it cannot certify same-state optimal decisions. See [Compost Build Decision Comparison](doc/policies/human-baseline/COMPOST_BUILD_DECISION_COMPARISON.md). Real Ubuntu A/B capture is pending.

### Human Baseline resource personalities · November record

[Resource Personalities — Configuration and Wiring](doc/policies/human-baseline/RESOURCE_PERSONALITIES_CONFIGURATION.md) explains the four immutable named profiles and per-player policy injection. Configuration **now influences legal Water/Sunlight/Mulch Round resource acquisition**. See [Round Resource Acquisition and Personalities](doc/policies/human-baseline/ROUND_RESOURCE_ACQUISITION_PERSONALITIES.md) for bounded preference rules and focused tests. Resource **spending stays personality-independent**: Water reroll/Refresh, Mulch use and Battle Sunlight continuation use their established tactical and resource-preservation reasoning. The [Resource Spending — Shared Tactical Decisions](doc/policies/human-baseline/RESOURCE_SPENDING_INDEPENDENCE.md) regression verifies this across four personalities (Ubuntu acceptance pending). The shared pip forecast and common Build valuation remain independent of personalities. The forecast now drives **ordinary Round Compost** production selection; the wider common Build-action migration remains pending.

## v38 research sensitivity pilot (historical)

*Historical (v38). The scripts named in this section were removed from `bin/` on 16 Dec 2026 as obsolete under v39-01. Recover them from commit `6f7c430b` if needed.*

The four-state forced Root Four More experiment has verified **local mechanical
sensitivity**. The next full-game research stage is
`bin/verify_v38_competitive_sensitivity.py --plan` (followed by `--run` on Ubuntu).
It conducts current-v38 paired frozen effect comparisons, adapted Buy-policy
search, and fixed-specialist countersearch, with separate evidence and no
premature balance verdict. See
[`V38_COMPETITIVE_SENSITIVITY.md`](doc/research/experiments/card-balance/V38_COMPETITIVE_SENSITIVITY.md).
The 36-Plant catalog coordinator now defaults to the current v38 template
and rejects historical Battle rules; **do not launch all 36 before A2 evidence
has been reviewed**.

## Card balance: keep effect utility and purchase utility separate

Every Plant-card investigation should distinguish at least these two questions:

**Effect utility** - Does resolving the effect meaningfully improve competitive outcomes compared with an otherwise equivalent suppressed/alternative effect?

**Purchase utility / pricing** - Is acquiring the card at its actual cost strategically worthwhile compared with the legal alternatives, after considering printed VP, grafting, timing, payment/overpayment, activation opportunity cost, and what the player gives up instead?

A card can therefore have:

- a useful effect but be overpriced;
- a weak effect but still be purchasable for printed VP or positional reasons;
- a strong effect that is sufficiently costly/contextual to remain healthy;
- a good price and a dominant effect, which is a different problem.

Purchase frequency is evidence, not a verdict. A card is not automatically weak because one limited policy rarely buys it, and not automatically dominant because one learner buys it often.

The longer-term objective after the pilot is an **all-card sanity and pricing audit** that can reliably find both dead/underpowered effects and dominant effects while separately identifying suspicious card pricing. See [`TASKS.md`](TASKS.md).

---

## Evidence discipline

The project separates three different kinds of work:

- **Unit tests**: does an individual rule/helper/scorer behave as intended?
- **Integration tests**: does the real engine produce the correct result in a fully specified legal situation?
- **Simulation research**: what tendencies emerge over repeated complete games or paired states under controlled strategies, seeds, seats, cards, and experimental conditions?

Important rules for interpreting evidence:

- Human Baseline is a **control, diagnostic, and opponent**, not the objective function defining good play.
- Mechanical Control is deliberately naive and exists for deterministic correctness/smoke work.
- Learned-policy behavior is not automatically strategic truth; verify held-out success, policy expressiveness, actual effect use, and counterplay.
- An effect that was not adequately exercised cannot receive a reassuring balance verdict.
- Missing search coverage, missing countersearch, weak policy capability, or wide uncertainty means **Investigate**, not "balanced".
- Distinguish observed correlation, policy preference, causal intervention, and human-time estimates.
- For matched experiments, preserve seeds/seats and report the real independence unit; repeated decisions inside one game are not independent trials.
- Do not silently combine historical results across changed card definitions, data fingerprints, rules, or policy weights.

---

## Historical card-catalog implementation checkpoint - November 13, 2026

All 16 newly identified effect types from the November 5 official CSV migration now have
execution handlers, and `CardEffectReadiness.pending` is empty. This is **not** a completed
mechanical or game-balance verification. Card interpretations marked PROPOSED in
`doc/rules/CARD_EFFECT_INTERPRETATIONS.md` still require designer approval; NC-23/24
support-policy and feature audits and NC-25/26 full Kotlin tests remain open.

For a reproducible **mechanical acceptance run** on Ubuntu, from inside `leaf/`, use:

```bash
bash bin/verify_current_card_mechanics
```

This runs the authoritative four-CSV catalog audit, then `test integrationTest simulationTest`
in a single Gradle invocation (including the existing v38 2/3/4-player two-structure
full-game matrix). It writes an upload-ready `.tgz` with the audit, test log and JUnit XML
to `~/Downloads`, even when tests fail. A successful run establishes **mechanical smoke
readiness only**, not that any of the 36 Plants is balanced. The next gates are two distinct
controlled card-question smoke tests, followed by targeted A2/A3/A4 balance research.

## Forced matched-state effect calibration (A2 mechanical diagnostic)

*Historical (v38). The scripts named in this section were removed from `bin/` on 16 Dec 2026 as obsolete under v39-01. Recover them from commit `6f7c430b` if needed.*

The next A2 vertical slice is `bin/verify_v38_forced_root_four_more.py --run`,
which forces Root Four More activations in identical local v38 Battle states with
its official effect, a suppressed/no-op effect, and Raise +20. It records real
die-value deltas and top-Strike outcomes (VP/Wounds) rather than allowing the
policy to avoid a useless effect. This is **not** a whole-game win-rate or balance
audit. Read [`V38_FORCED_MATCHED_ROOT_FOUR_MORE.md`](doc/research/experiments/card-balance/V38_FORCED_MATCHED_ROOT_FOUR_MORE.md)
for the explicit limitations and run commands. This slice is authored but
requires Ubuntu Kotlin/Java execution before acceptance.

## v38 effect-sensitivity calibration (A2 diagnostic pilot, historical)

*Historical (v38). The scripts named in this section were removed from `bin/` on 16 Dec 2026 as obsolete under v39-01. Recover them from commit `6f7c430b` if needed.*

The first uploaded A2 experiment (`leaf-v38-effect-sensitivity-20261113-135015.tgz`)
was **FAIL_INCOMPLETE**, not an effect-balance result: official Root Four More
discovery/held-out evaluation succeeded, but the frozen-comparison wrapper
assumed its output root contained only one historical R3A result directory.
The wrapper now uses current manifest/ruleset/source/catalog/settings matching
to select the intended run without deleting history; the adapted and 36-card
index callers use the same selector. The actual four-control A2 experiment must
still be rerun on Ubuntu before any sensitivity or balance conclusions.

The green mechanical test suite does **not** prove effect-balance sensitivity. The
November 13 research-readiness attempts uploaded as `133054` and `133105` both stopped
before running games because the path to the earlier mechanical PASS archive did not
exist in `~/Downloads` on Ubuntu. Restore a PASS archive there (or rerun
`bash bin/verify_current_card_mechanics`) before running acceptance experiments.

For a first **mechanically measured, seat-isolated** A2 pilot:

```bash
python3 bin/verify_v38_effect_sensitivity.py --plan
python3 bin/verify_v38_effect_sensitivity.py --run \
  --mechanical-archive ~/Downloads/leaf-current-card-mechanics-20261113-131420.tgz
```

The second command requires that exact file to exist and still match the current
Git HEAD and official catalogs. If it does not, rerun the mechanical gate and
replace the path with its newly printed `UPLOAD THIS FILE:` location. The A2
launcher compiles once, then runs the established frozen Buy-policy comparisons in
isolated Java processes and packages a single `.tgz` in `~/Downloads` even on failure.

It compares official Root Four More, disabled, Raise +20 (capped), and +20 immediate
VP; measures **actual** effect resolutions, pips and VP, and records matched outcome
differences. This is a tiny two-player one-Grove **calibration check**, not an
all-36-card balance result or an assertion that Raise +20 must increase winning.
See [`V38_EFFECT_SENSITIVITY.md`](doc/research/experiments/card-balance/V38_EFFECT_SENSITIVITY.md).

---

## Historical simulator baseline - November 4, 2026

### Operational simulator

The October 30 operational readiness gate passed in the supplied project history: Kotlin regressions, Mechanical Control and Human Baseline complete-game smoke tests, A03 protected-boundary verification, and a small experimental-control probe. That establishes **operational usability**, not a 36-card balance certificate or perfect Human Baseline calibration.

Human Baseline Battle behavior is usable for exploratory research. Detailed C04 human-preference fitting remains intentionally deferred unless a concrete experiment exposes a pathological choice or a research blocker.

The source contains the C01-C05 calibration increments. C04 remains diagnostic/partial, and C05 explicitly states that broad phase-wide preference unification is not complete. Do not restart the entire calibration backlog merely because those historical phases exist.

### Card-effect research infrastructure

The source contains R0/R1/R2/R3-era research infrastructure, including targeted/unrestricted searches, effect overrides, R3B/R3B.1 controls, one-sided effect isolation, effect-output telemetry, deterministic/provenance safeguards, and existing Buy/development reporting. The latest governing research document treats the initial Sapping-oriented R0-R3 path as completed enough to move toward reusable questions rather than continuing to build one bespoke study at a time.

R3B.1a added effect-aware Human Baseline handling for the simple research controls (no-op, +20 VP, Raise +20 and Draw 4), closing an important calibration defect. The remaining limitation is broader: **mechanical execution and local effect-aware scoring are still not the same as discovering the strongest strategy built around an arbitrary effect**. An evaluation must establish that the tested policies can recognize and exploit the relevant effect/combination well enough before making strong underpowered/dominant claims.

The v38 official card-text synchronization changed **definition fingerprints** even where card effect semantics were unchanged. The Root Four More and Sapping Snapdragon *example question specifications* have been deliberately re-fingerprinted to the current official CSV rows (without changing their explicit historical `LEGACY_WHOLE_BATTLE` selection). Their old fingerprints remain historical provenance, not current valid inputs. On this documentation checkpoint, **80 Python research-tool tests passed** after the example correction; these do not exercise the Kotlin game engine or certify the old experiment artifacts against v38.

### November 13 verified mechanical gate and next research check

*Historical (v38). The scripts named in this section were removed from `bin/` on 16 Dec 2026 as obsolete under v39-01. Recover them from commit `6f7c430b` if needed.*

The uploaded mechanical report `leaf-current-card-mechanics-20261113-131420.tgz` reports **PASS**: 1,807 unit, 88 integration and 253 simulation tests passed (one long-memory simulation test skipped). It confirms a current catalog audit and the existing v38 full-game regression tests; it **does not** certify each individual effect or balanced gameplay. Its recorded checkout had uncommitted/unknown changes.

The next reproducible functional gate is:

```bash
python3 bin/verify_current_card_research_readiness.py --plan-only \
  --mechanical-archive ~/Downloads/leaf-current-card-mechanics-20261113-131420.tgz
python3 bin/verify_current_card_research_readiness.py --run \
  --mechanical-archive ~/Downloads/leaf-current-card-mechanics-20261113-131420.tgz
```

This reuses the existing compile-once two-question v38 runner and validates both evidence bundles without launching a second learning system. It checks official effect exercise, suppression, seat pairing and source/ruleset fingerprints, then writes **one** consolidated upload-ready archive. It remains **functional research validation only**, not a credible 36-Plant balance conclusion. See [current card research readiness](doc/research/experiments/card-balance/CURRENT_CARD_RESEARCH_READINESS.md). Rerun the mechanical gate if the checkout/CSV differs from that report.

### v38-01 Battle rules migration and validation

The **Three Engagements** Battle system is now the **adopted rule and code default**, not merely experimental Candidate B. The existing whole-Battle implementation remains selectable strictly for historical comparisons:

- `THREE_ENGAGEMENTS` — v38 default, even if the optional settings file/property is missing.
- `LEGACY_WHOLE_BATTLE` — explicit pre-v38 whole-Battle override. The former `CANONICAL` selector is invalid and rejected with a migration hint.

The optional setting is `battle.structure` in `data/research/resync/game-rules-current.properties`. A game can also override the choice via `GameConfig`.

Source-level changes now include separate **Resolve → Doom → Cleanup** for each High/Middle/Low Strike, lowest-value-only row Doom, row-scoped dice/Critter cleanup, a **single final Refresh**, and Wisp's Resolve finishing an unresolved Strike immediately. The authoritative Root and Vine/Flower CSV wordings were synchronized (15 entries; 14 added converter mappings); the Wisp's Resolve text is present; and Compost has an unavailable-next-size Trash fallback. These changes are implemented and have focused tests, but **do not interpret their presence as complete execution or tabletop rules-fidelity certification**.

The new [`V38BattleStructureFullGameRegressionTest`](src/simulationTest/kotlin/dugsolutions/leaf/simulation/v35/experiment/battlepacing/V38BattleStructureFullGameRegressionTest.kt) runs **2/3/4 players × both Battle structures**, replayed with identical seeds, for the standard 3/2/2 ten-round game. **As of this archive there is no attached Ubuntu test output establishing that all six cases passed.** Run the matrix and full regression suite before declaring the v38 migration verified. Additional special-effect interaction tests and a full v38 rules-compliance audit remain open.

**Runtime limitation:** the adopted scheduler is still in `src/simulation/` and requires the simulation runtime provider. A main-only runtime cannot execute the adopted default; tests that intentionally cover the old production path explicitly select legacy behavior. This is an architectural follow-up, not a reason to silently run legacy when v38 is selected.

The historical v37 Battle-pacing A/B studies and R3A research adapters remain useful, but are **not automatically valid evidence about v38 gameplay**; historical R3A runs are explicitly pinned to legacy. Task 6 modeled pacing estimates remain uncalibrated against human minutes, and Task 7 fairness/counterfactual acceptance remains open. See [`doc/battle/V38_01_CURRENT_STATUS.md`](doc/battle/V38_01_CURRENT_STATUS.md) for current status and [`doc/battle/BATTLE_PACING_RESEARCH_STATUS.md`](doc/battle/BATTLE_PACING_RESEARCH_STATUS.md) for the historical experiment record.

---

## Rules and data sources of truth

Before a serious experiment, record and verify the exact sources actually loaded.

### Canonical card data

The official data files are the primary simulator sources for current card definitions:

```text
data/Cultivation_Cards - Root.csv
data/Cultivation_Cards - VF.csv
data/Wisp_Cards.csv
data/Round_Cards.csv
```

**Canonical catalog contract:** `Round_Cards.csv` is the only official Round CSV;
`Turn_Cards.csv` has been removed. Run the catalog audit before research:

```bash
python3 bin/audit_authoritative_cards.py --out ~/Downloads/leaf-cards-manifest.json
```

The [catalog source-of-truth guide](doc/research/provenance/card-catalogs/CARD_CATALOG_SOURCE_OF_TRUTH.md) describes the four official input files, validation boundaries, and reproducible manifests. Active code, tests, and documentation are named for their purpose rather than transient task IDs; milestone IDs belong in `TASKS.md` and historical records.

It validates and fingerprints the four canonical files. Every authoritative v39-01 effect text has a deliberate `GameEffect` identity and an implementation route. `CardEffectReadiness.pending` and its three family verification sets are empty after Task 17. The guard is retained to fail closed if newly recognized but unfinished effects are added in the future. The v39 catalog digest used in research provenance is recorded in the [migration record](doc/rules/V39_01_MIGRATION.md). Mechanical acceptance is not a balance certificate.

Card **names** are preferred human-facing identifiers. IDs are trace keys and can change as catalogs are reorganized. Preserve fingerprints/checksums when comparing historical results.

### Research resync files

`data/research/resync/resync-current.csv` and `round-resync-current.csv` are opt-in research overlays. In the current source snapshot they are header-only after the October official-data migration. Do not assume old resync interventions are still active.

Game-level experimental rules belong separately in `data/research/resync/game-rules-current.properties`; do not put Battle-structure selection into Plant-card override CSVs.

### Round structure

The intended current research/game structure is **3/2/2**:

```text
3 Cultivation -> Battle -> 2 Cultivation -> Battle -> 2 Cultivation -> Battle
```

### Rulebook

The **authoritative current tabletop rulebook** is [`doc/rules/Leaf_and_Let_Die_v39-02small.pdf`](doc/rules/Leaf_and_Let_Die_v39-02small.pdf) (SHA-256 `61b6b882c9f4a7a43b3282395ae8c1917b30e20a653a8eaad1584dc63fc48e25`). Rulebook PDFs under `doc/rules/` are gitignored; keep the file locally and check its hash. v39-02 prints the 16 December designer decisions, including the general rule: resolve effects in order, skipping any part that cannot be performed, while required costs and stated conditions must still be met. The [migration record](doc/rules/V39_01_MIGRATION.md) remains the place for designer decisions not yet printed (for example, a Ready Plant may be activated only to spend it). It replaces v39-01 (SHA-256 `3e6c589d…3b54`); the five differences are listed in the record's R-01 entry. The previous [`v38-01`](doc/legacy/Leaf_and_Let_Die_v38-01.pdf), [`v37-03`](doc/legacy/Leaf_and_Let_Die_v37-03.pdf) and [`v36-01`](doc/legacy/Leaf_and_Let_Die_v36-01.pdf) rulebooks are historical references only. For the simulator, the official CSVs above are the card-definition source of truth; a research override is **never** automatically an official rule.

The [Card Effect Interpretation Register](doc/rules/CARD_EFFECT_INTERPRETATIONS.md) and its [mechanical test-scenario matrix](doc/rules/CARD_EFFECT_SCENARIOS.md) are v38-era (November) proposals. Several cards have changed since; still-valid scenarios are reused in the per-card work (R-07 onward in [TASKS](TASKS.md)). They are not substitutes for approved card wording.

---

## Architecture and policy roles

Important source sets:

```text
src/main/          production rules engine
src/test/          unit tests
src/integration/   deterministic real-engine scenario tests
src/simulation/    research, training, evaluation, experiments
src/simulationTest/ simulation-layer tests
```

Current strategic roles include:

- **Mechanical Control** - deterministic/legal/naive correctness control.
- **Human Baseline** - hand-authored approximation of reasonable experienced play; control, not strategic truth.
- **Learned/frozen policy families** - modular decision-family policies used for stronger or isolated experiments.
- **Targeted/research policies** - experiment-specific exploration and countersearch where needed.

Keep mechanical randomness separate from strategy randomness. Preserve deterministic seeds and provenance.

For deeper architecture, see [`doc/engineering/CODE_ARCHITECTURE.md`](doc/engineering/CODE_ARCHITECTURE.md) and [`doc/engineering/USING_THE_SIMULATOR.md`](doc/engineering/USING_THE_SIMULATOR.md).

---

## Operational and developer workflow requirements

The user is an experienced programmer working on Ubuntu. Prefer small, reviewable, reproducible changes.

When changing source or research tooling:

- inspect the **current source first**;
- preserve canonical mechanics unless a rule change is explicitly requested;
- respect existing research/provenance contracts (catalog digest, run identity, `CardEffectReadiness`); the A03 boundary guard was retired on 16 Dec 2026;
- prefer focused legal-state tests and the smallest credible experiment;
- keep strategy RNG separate from mechanical RNG;
- do not silently replace frozen policies, canonical data, or approved effects;
- say exactly which tests/commands actually ran and which did not;
- never claim a test passed merely because code compiled or a script parsed.

**Default delivery (designer decision D-5, 16 December 2026):** edit the working tree directly; ZIP delivery is no longer necessary, and nothing is committed until explicitly requested.

**Patch ZIP layout (only when a ZIP is requested):** The user is **already inside the top-level `leaf/` project directory** when running the unzip command. Deliver a **changes-only ZIP whose entries are relative to that directory**, with paths such as `src/...`, `bin/...`, `data/...`, `doc/...`, `README.md`, `AGENTS.md`, or `TASKS.md`. **Never add a containing `leaf/` folder** to the archive, and never instruct the user to extract from its parent directory. Otherwise the patch silently creates a nested `leaf/leaf/` tree rather than updating the project. Exclude `build/`, `.gradle/`, `output/`, caches, and temporary files. Provide a suggested Git commit message.

Installation commands must assume the user is already in `leaf/` and the ZIP was downloaded to `~/Downloads`:

```bash
# Current directory: .../leaf (project root)
unzip -o ~/Downloads/<changed-files.zip>
```

Before delivering any patch, **inspect the archive entry names** and confirm the ZIP has no `leaf/` prefix and would update the intended files in place. This layout applies to every changed-files ZIP that is requested.

For long-running research runs, preserve the compile-once/direct-Java and persistent-JVM architecture where appropriate, while retaining process isolation where policy/condition state requires it. Runs should be resumable, visibly report current stage plus whole-batch progress, elapsed time, ETA and projected finish time, use `|& tee`, and produce **one verified upload-ready archive copied to `~/Downloads`** with an obvious `UPLOAD THIS FILE:` path.

See [`doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md`](doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md).

---

## Quick verification

Gradle task definitions (`build.gradle.kts`, checked 16 December 2026):

| Task | What it runs |
|---|---|
| `./gradlew test` | Unit tests under `dugsolutions.leaf.v35.*` in `src/test`. |
| `./gradlew integrationTest` | Integration tests under `dugsolutions.leaf.integration.v35.*`. It **depends on `test`**. `v35IntegrationTest` is an identical alias. |
| `./gradlew simulationTest` | Simulation-layer tests under `dugsolutions.leaf.simulation.v35.*`. It compiles `src/simulation` and does not run `test`. |
| `./gradlew simulationCheck` | `compileSimulationKotlin` plus `simulationTest`. It is equivalent to `simulationTest`, because compilation is already implied. |
| `./gradlew pythonTest` | pytest over `src/research/python` only. It is not the `bin/tests` unittest suite. |

The complete regression is:

```bash
set -o pipefail
./gradlew test integrationTest simulationTest |& tee ~/Downloads/leaf-regression.log
```

The v39 acceptance replay matrix (Training and Full × 2/3/4 players × Human Baseline and Mechanical Control, each game replayed twice, plus forced-Grove Full games) is part of `simulationTest`:

```bash
./gradlew simulationTest --tests '*V39AcceptanceGameReplayTest'
```

Human Baseline candidate records (21 Dec 2026). A record binds the player's decision code, build files, card data, weights, Battle-structure setting and per-area wiring to a content ID; the revision and creation time are kept beside it, not in it. Recording needs a clean checkout. Nothing approves, tags or promotes a candidate.

```bash
bin/human_baseline_freeze_candidate [OUT_DIR]                      # record (default build/reports/human-baseline-candidates)
python3 bin/human_baseline_candidate.py compare <record folder>   # what the current checkout changes
python3 bin/human_baseline_candidate.py verify --replay <record folder>   # rebuild in a clean copy and replay the pilot game (~2 min)
python3 bin/human_baseline_candidate.py register NAME <record folder> --purpose "..."   # provisional (or --status archive-only)
python3 bin/human_baseline_candidate.py publish NAME --approval "..."   # only on the designer's approval
python3 bin/human_baseline_candidate.py archive NAME --reason "..."     # archive-only: replays only at its revision
python3 bin/human_baseline_candidate.py register NAME <record folder> --personality water-mulch-no-sunlight --parent ... --purpose "..."   # same code, another player
python3 bin/human_baseline_candidate.py register NAME <record folder> --weights data/ai/2p/<file>.weights --purpose "..."   # learned buyer: record's code, trained Buy
python3 -m unittest discover -s bin/tests -p 'test_human_baseline_candidate.py'
```

A registered name loads with `StrategyProfile.named(name, players)`; it re-checks the record against the checkout on every load and refuses drift, unpublished and archive-only names (`ReferencePlayerRegistryTest`). A name is `<family>-<rules>-<letter>`, such as `HB-v39-02-C`. Any change to Human Baseline code makes the published name refuse to load until a descendant is recorded from a clean commit and published.

Rosters: `data/players/rosters/*.properties`, loaded by `ReferenceRoster.load(path)`, which checks every member against the registry (`./gradlew simulationTest --tests '*InitialRosterTest' --tests '*LearnedBuyRosterTest'`, about 1.5 minutes).

Per-seat settings: `PlayerDecisionFactory.humanBaseline(HumanBaselineSettings.of(weights) { policy })` gives one seat its own weights and policy. `HumanBaselineSettings.defaults()` plays exactly as the unmodified player. Run mixed matches inside `HumanBaselineSettings.isolatedMatch { … }`, which refuses any settings read made outside a seat (`./gradlew simulationTest --tests '*HumanBaselineSettingsIsolationTest'`).

Catalog and Python checks:

```bash
python3 bin/audit_authoritative_cards.py --out /tmp/leaf-cards-manifest.json   # compare with doc/rules/V39_01_CATALOG.json
python3 -m unittest discover -s bin/tests -p 'test_authoritative_card_inventory.py'
python3 -m unittest discover -s bin/tests -p 'test_*.py'   # every remaining research-tool test
python3 -m unittest discover -s bin/tests -p 'test_b08_sunlight_parity.py'
python3 bin/audit_v39_research.py
```

Full `bin/tests` discovery passes with no failures (69 tests as of R-05, 16 Dec 2026). Keep it that way: a failing research-tool test is an open defect, not background noise.

`bash bin/verify_current_card_mechanics` packages the catalog audit and the three Gradle suites into an upload-ready `.tgz`. It is catalog-agnostic, despite its historical "NC-25/26" labels. The `bin/verify_v38_*` gates and `doc/SIMULATION_OPERATIONAL_READINESS.sh` predate v39. Do not treat their output as v39 evidence without review. None of these proves balance, statistical power, policy optimality or human pacing.

## Documentation map

For current work, use these as the front door:

- [`TASKS.md`](TASKS.md) - active and deferred backlog.
- [`doc/rules/V39_01_MIGRATION.md`](doc/rules/V39_01_MIGRATION.md) - current v39-01 engine status, designer decisions and Task 17 acceptance.
- [`doc/README.md`](doc/README.md) - documentation map and current-vs-historical guidance.
- [`doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md`](doc/LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md) - research mission, evidence standards, card assessment method, strategy-diversity goals.
- [`doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md`](doc/engineering/SIMULATION_LAUNCH_ARCHITECTURE.md) - execution architecture and operational constraints.
- [`doc/engineering/SIMULATION_OPERATIONAL_READINESS.md`](doc/engineering/SIMULATION_OPERATIONAL_READINESS.md) - stop-and-use-it gate.
- [`doc/battle/V38_01_CURRENT_STATUS.md`](doc/battle/V38_01_CURRENT_STATUS.md) - historical v38 Battle adoption and verification record.
- [`doc/battle/BATTLE_STRUCTURE_CONFIGURATION.md`](doc/battle/BATTLE_STRUCTURE_CONFIGURATION.md) - current simulation Battle-selection configuration.
- [`doc/battle/BATTLE_PACING_RESEARCH_STATUS.md`](doc/battle/BATTLE_PACING_RESEARCH_STATUS.md) - historical v37 pacing A/B research status; not the v38 adoption status.
- [`doc/engineering/CODE_ARCHITECTURE.md`](doc/engineering/CODE_ARCHITECTURE.md) - programming architecture.
- [`doc/engineering/USING_THE_SIMULATOR.md`](doc/engineering/USING_THE_SIMULATOR.md) - practical simulator workflow.
- [`doc/engineering/TESTING_AND_VERIFICATION.md`](doc/engineering/TESTING_AND_VERIFICATION.md) - verification boundaries and commands.

The repository is the handoff. A fresh conversation should not require a separate stand-alone Codex/status prompt if it has the current source tree and reads the files above.


## Repository-root file conventions

The root keeps `README.md` (orientation), `TASKS.md` (active backlog), `AGENTS.md` (coding-agent Kotlin style rules) and `CLAUDE.md` (Claude Code instructions). Gradle configuration and wrapper entry points stay at the root. Subject-specific historical notes live under `doc/`; see [documentation index](doc/README.md).

### v38 reusable Plant-question research checkpoint

*Historical (v38). The scripts named in this section were removed from `bin/` on 16 Dec 2026 as obsolete under v39-01. Recover them from commit `6f7c430b` if needed.*

`V38-6` main-runtime integration passed on November 5 (20 focused Kotlin tests), and `V38-7` passed its seven-stage Ubuntu v38 two-question pilot. Its direct-Java output was independently reviewed with `bin/plant_question_evidence.py`, which produces comparable `evidence.json` and `ASSESSMENT.md` reports after verifying original stage-archive checksums, paired suppression and ruleset identities. Run `python3 bin/plant_question_evidence.py ~/Downloads/leaf-v38-question-runner-verification-20261105-144745.tgz` to recreate the report without new games. See `doc/research/experiments/card-balance/PLANT_QUESTION_EVIDENCE.md` and `TASKS.md`. The pilot is intentionally too small for any card-balance conclusion; old legacy Battle cohorts remain separate.

### A2 v38 Root Four More activation opportunity-cost diagnostic

*Historical (v38). The scripts named in this section were removed from `bin/` on 16 Dec 2026 as obsolete under v39-01. Recover them from commit `6f7c430b` if needed.*

To see which Main Actions the Human Baseline **actually takes** when Root
Four More's effect is suppressed, replay the saved competitive-study Buy
weights without retraining:

```bash
python3 bin/trace_v38_root_four_more_alternatives.py \
  --archive ~/Downloads/leaf-v38-competitive-sensitivity-f2854f6546708175e408.tgz \
  --games 32 --plan
python3 bin/trace_v38_root_four_more_alternatives.py \
  --archive ~/Downloads/leaf-v38-competitive-sensitivity-f2854f6546708175e408.tgz \
  --games 32
```

See `doc/research/experiments/card-balance/V38_ROOT_FOUR_MORE_OPPORTUNITY_COST.md`
for the documented priority-scale mismatch, emitted Main-action alternatives,
limitations and acceptance criteria. This is diagnostic replay, not a card
balance certification.
