# Reusable Plant question launcher

**22 December 2026:** schema v2 adds named players and an exact Grove; see [the specification](PLANT_QUESTION_SPECIFICATION.md#schema-v2--named-players-pg-08-22-december-2026). Everything below describes schema v1, which is unchanged. `bin/verify_v38_question_runner`, named below, was removed on 16 December 2026 (recover it from commit `6f7c430b`).

## Scope

`bin/plant_question` reads and revalidates schema-v1 questions and A1.3 condition resolutions. Its `--plan` output is stable JSON (`plant-question-plan-v1`) with the effective nine-card Grove, inputs/fingerprints, roles, selected stages, conditions, player counts, seeds, policy inputs, budgets, and intended output locations. This **does not execute games** and is never evidence of balance. Plan output paths designate logical stage folders; historical R3A physical output layout differs.

## Usage (run from inside `leaf/`)

```bash
python3 bin/plant_question doc/research/experiments/card-balance/questions/root-four-more.json --plan
python3 bin/plant_question doc/research/experiments/card-balance/questions/sapping-snapdragon.json --plan
python3 -m unittest discover -s bin/tests -p 'test_plant_question*.py' -v
```

## Execution adapter and critical limitations

`--run-r3a-official --condition official --players 2` invokes the preserved R3A script **only when** the question's selected stages are exactly `targeted_discovery`, `unrestricted_discovery`, `heldout_evaluation`; the requested ruleset is explicitly `LEGACY_WHOLE_BATTLE` or `THREE_ENGAGEMENTS` (v38 support awaiting JVM pilot), policies are Buy/Human with full seat rotation and no frozen weights; and the explicitly declared Grove exactly equals the legacy R3A context-zero Grove. The caller must use an intentionally restricted question file satisfying these conditions; the two full research example files do **not** qualify because they request additional stages and player counts. Failing the gate produces an error before any build or game. No hidden stages or alternative Groves are substituted.

The legacy R3A adapter owns the compile-once/direct-Java process model, its separate training/evaluation JVMs, locks, checkpoint/resume validation, manifests, progress/ETA, and verified `.tgz` archive. The launcher verifies held-out evidence in that archive and copies it to `~/Downloads`, printing `UPLOAD THIS FILE:`. Do not claim this adapter executes target-seat effect isolation, cost changes, unsupported Battle variants, multiplayer, frozen comparisons, adapted comparisons or countersearch. Those require explicit implementations and verification in A1.5. A1.4 remains **partially complete** until the full planned execution path works; status is deliberately not overstated.

Potential research interpretation issue: the R3A training and evaluation seed derivation is preserved, but its historical CLI seeds do not natively distinguish the specification's held-out seed from the evolutionary training seed. Mapping the declared holdout value to R3A's evolution seed is merely a compatibility mapping, not independent held-out RNG isolation certification. Verify that before making inferential claims.

## Safety

Do not edit canonical CSVs or frozen weights. Never silently omit a failed cohort or unsupported condition. Do not run all stages or player counts from a full question spec through the narrow official R3A adapter. Historical launchers and their output schemas remain unchanged.

## Generic one-sided effect suppression slice (A1.4/A1.5)

`bin/plant_question --run-paired-frozen QUESTION.json` invokes `bin/plant_question_pair.py`.
The adapter runs the existing R3A targeted/unrestricted **official Buy discovery** and
held-out evaluation, then evaluates its frozen Buy champions a second time with
`RESEARCH_NO_EFFECT` applied **only to the targeted seat**. This is not full execution
of all declared research stages: multiplayer, adapted comparisons, countersearch,
price/scoring overrides and other candidate conditions remain pending. The adapter
explicitly requires the question to declare official/all-players and
suppressed/target-seat conditions, a two-player cohort, discovery and frozen
held-out stages, and a Grove exactly reproduced by legacy R3A's market seed.

The frozen comparison reuses the same held-out seed schedule, seats and policy
weights. The independent unrestricted-versus-baseline matchup must be identical,
and the suppressed target must produce zero direct mechanical effect telemetry.
It records the observed paired difference in win share and VP, but **cannot yet
issue a balance verdict**. The source is compiled once by R3A; evaluation uses a
separate direct-Java process; checkpoints validate outputs and inputs. A full
archive containing manifest, question plan, frozen weights and both held-out TSVs
is copied to `~/Downloads` and printed as `UPLOAD THIS FILE:` after success.

```bash
python3 bin/plant_question doc/research/experiments/card-balance/questions/root-four-more.json --run-paired-frozen
python3 bin/plant_question doc/research/experiments/card-balance/questions/sapping-snapdragon.json --run-paired-frozen
```

**Research controls (R-05, 16 Dec 2026).** Run `bin/plant_question_pair.py QUESTION.json --run --control <EFFECT>` to evaluate the frozen champions with a positive control on the targeted seat instead of suppression. The controls are `RESEARCH_GAIN_TWENTY_VP`, `RESEARCH_RAISE_DIE_PLUS_20` and `RESEARCH_DRAW_FOUR_DICE`; `RESEARCH_NO_EFFECT` is the default.
- A positive control writes to `paired-<control>/` and `paired-<control>-findings.json`. Its fingerprint includes the control. The suppressed default keeps `paired-suppressed/`, `paired-findings.json` and its historical fingerprint.
- `check_isolation` requires the untreated matchup to be identical in every case. The treated seat must show only that control's output: exactly 20 VP per resolution, die raises only, or at most 4 dice drawn per resolution.
- A positive control that never produces its output fails as `Investigate`, never as a pass.

The generic `effect:RESEARCH_*` executable selection in R3A is deliberately
restricted to research-only enum names. The historical `--effect-variant`
aliases remain unchanged; canonical card data is not modified. **Execution
has not been exercised with a Kotlin JVM in the packaging environment** because
the Gradle wrapper distribution could not be downloaded. The Ubuntu run is the
required integration acceptance check, not a claim of completed A1.5.

## Adapted Buy evaluation and fixed-specialist countersearch (research pilot)

After a successful `--run-paired-frozen`, the new `--run-adapted-countersearch`
uses the existing verified official R3A champions. The pilot:

1. Reoptimizes a target-seeking **Buy-only** policy with the target-seat effect
   suppressed, while all opponents retain official effects.
2. Evaluates the newly learned specialist against the unchanged official
   unrestricted champion under the suppressed target-seat condition, with
   training bonuses disabled and fresh held-out game seeds.
3. Trains an unrestricted Buy challenger directly against the frozen *official*
   targeted champion, rather than the original generic training mixture.
4. Evaluates specialist versus challenger in a held-out official-rules matchup.

The Kotlin R3A training CLI gains optional `--fixed-opponent=PATH`, allowed only
for unrestricted training. The fixed opponent weights are read once into the
current training JVM, and the training fingerprint includes their checksum.
Other objectives and historical launchers retain their default opponent behavior.

From inside `leaf/`:

```bash
./gradlew test
./gradlew writeSimulationRuntimeClasspath
python3 bin/plant_question doc/research/experiments/card-balance/questions/root-four-more.json --run-adapted-countersearch --no-build |& tee ~/Downloads/plant-question-adapted.log
```

The stage wrapper uses separate **direct-Java JVMs** for independent training
and held-out evaluation, validates checkpoint markers, and copies a verified
stage archive to `~/Downloads`. It never modifies `data/ai/` or canonical CSVs.
Existing paired-frozen results must already be present locally under the
question's output directory; uploading an archive to ChatGPT does not install
those results in the user's local repository.

**Research limits:** The adapted and countersearch policies only learn Buy;
Cultivation/Battle/Support remain Human Baseline. Each search is a limited
single-population pilot, not independent multi-seed adversarial search.
No cross-condition balance verdict or statistically adjusted effect interval
is produced. Countersearch in this slice tests the strongest available
*official* specialist, not every adapted variant. Additional repetitions,
policy diversity, countersearch against the adapted specialist, full
condition coverage, and 3-/4-player cohorts remain for later A1.5/A2.
The Kotlin stage adapter and newly selectable v38 execution path have not been run in this packaging environment.

**Ruleset migration (v38):** The R3A, paired and adapted/countersearch engines now pass the explicitly declared `--battle-structure` into both Kotlin Buy training and held-out evaluation. The direct historical R3A script defaults to `LEGACY_WHOLE_BATTLE`, while the generic question always selects the declared structure. New v38 integration is unverified until the Ubuntu pilot passes. Do not relabel pre-v38 research as v38 evidence.

## V38 explicit ruleset and provenance (November 5 engineering patch)

The adopted `THREE_ENGAGEMENTS` Battle structure is now wired through the R3A Kotlin engine's training and evaluation paths via `--battle-structure`. The R3A direct-script default remains `LEGACY_WHOLE_BATTLE` for historical compatibility; the reusable question runner always passes the requested structure explicitly. Output roots are namespaced by Battle structure; research manifests now include ruleset/content fingerprints (v38-01 rulebook, canonical CSVs, optional research inputs, Kotlin sources and launchers).

**Do not** conclude that the older descriptions above saying “legacy only” apply after this patch *passes Ubuntu validation*. Before a passing pilot, the v38 support is implemented but not empirically verified. Run `bin/verify_v38_question_runner` and upload its result archive. The two example `*-v38.json` questions are minimal integration pilots, not balance studies. See `V38_07_RESEARCH_PROVENANCE_AND_PILOT.md`.
