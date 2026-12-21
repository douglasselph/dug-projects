# Per-seat player settings (PG-05)

**21 December 2026 · v39-02.** How two Human Baseline seats in one match play with different settings without either seeing the other's. Contract: [TASKS.md](../../TASKS.md) PG-05. Earlier trace: [BASELINE_REVIEW.md § Effective inputs](BASELINE_REVIEW.md#effective-inputs-by-decision-area).

## Trace: where settings were read

| Setting | Where it was read | Scope before | Problem for two seats |
|---|---|---|---|
| Weights (`data/ai/human-baseline-pip-equivalents.properties`) | `PipEquivalents.current`: 45 reads in 21 files, plus 5 policy defaults | **Process**: read once per JVM | One copy for every seat; no seat could differ |
| Policy (`HumanBaselinePolicy`, including `ResourcePersonality`) | Top-level strategies get the director's policy; **51 sub-analyzer constructions build a fresh default** | Seat at the top, default below | A seat's policy reached only part of its decisions |
| Battle timing and Support continuation | `HumanGuidedEngagementPolicy`, built once per Battle round by the engine (`ThreeEngagementRoundExecutor`) for **all** players | One shared helper with default settings | Timing choices made on a seat's behalf ignored its settings |
| Decision experiment (`GameConfig.decisionExperiment`) | `GameFactory` replaces a seat's Cultivation Main policy with an object built outside the seat | Game | Cannot honor per-seat settings |
| Strategy RNG | One `StrategyRandomizer` per seat from `GameFactory` | Seat | None |
| Rules data, Battle structure, card CSVs | Game configuration | Game | None: shared by design |

No other process-wide state was found under `player/decision` (the only `by lazy` there is the weights file and a per-instance Buy cache).

## Mechanism

- `HumanBaselineSettings` (immutable): one seat's weights (`PipEquivalents`, an immutable copy) and the policy built while those weights are active, so its defaults come from them. `HumanBaselineSettings.defaults()` states the weights file and default policy explicitly.
- `PlayerDecisionFactory.humanBaseline(settings)` builds each seat's fresh director **under** its settings, and wraps each of the 15 decision areas so every call runs under them.
- `PipEquivalents.current` and `HumanBaselinePolicy.active()` (now used by the 51 default-policy sites) answer for the seat whose settings are active on the current thread, and fall back to the file weights and a new default policy outside any seat. Code that never uses settings plays exactly as before.
- `DecisionDirector.seat` lets engine helpers run work as a player. The Battle engagement helper keeps one timing/continuation pair per seat and runs it through the seat. Players without settings share one pair, as before.
- **Refused:**
  - inside `HumanBaselineSettings.isolatedMatch { … }`, any settings read made outside a seat. This catches a seat given no explicit settings, or a value computed after a decision has returned;
  - a decision experiment on a seat that has its own settings.
- **Workers vs seats:** separate experiments running on different threads or JVMs need none of this. The active seat is per thread, and the weights file is read once per JVM and never changed. Per-seat settings are for two players sharing one match.
- A policy subclass must keep no mutable state: one instance serves every director built from the same settings.

## Evidence (`HumanBaselineSettingsIsolationTest`, 7 tests)

Test setting B changes one policy value and one weight, each with a local effect the chronicle prints for the deciding seat:
- the Cultivation Done score: `Done score=… (base=35)` by default, `base=50` for B;
- the Water weight: 7.0 pips by default, so `+28` in Cultivation and `+7` in Battle for "Gain a Water, worth a kept Water"; 10.0 for B, so `+40` and `+10`.

| Check | Result |
|---|---|
| Explicit defaults vs the unmodified Human Baseline (Full and Training) | identical chronicles and summaries |
| A/B and B/A, 3 seeds each | every seat showed only its own Done score and Water credit; both probes were exercised |
| A/B/A, 3 players | only the middle seat showed B |
| Reversed construction order, reused JVM (B/B, A/B, B/A, A/B, B/B, A/A, then the unmodified player) | repeats identical; A/A and the unmodified player identical to the first game; the file weights unchanged |
| A seat without explicit settings inside an isolated match; a decision experiment on a seat with settings | refused |
| Pilot game replay (`bin/baseline-game --detail --players 2 --grove 213414324 19121 29121`) on the plain path | chronicle `c5ff6c4c…`, equal to the PG-02 fixture of `HB-v39-02-B` |

## Effect on the published reference

The change touches Human Baseline code, so the checkout is no longer candidate `5fe07931…`. `HB-v39-02-B` therefore refuses to load here ("incompatible loading") and replays only at its revision. The designer chose (21 Dec 2026) to record the changed code as a new player `HB-v39-02-C`, a descendant of B with identical play under default settings, and to publish it once approved. Recorded from a clean worktree of `23d64c87` as `99f0e0c2…`. It differs from B only in Human Baseline code. A clean-copy `verify --replay` replayed the pilot game to chronicle `c5ff6c4c…`, B's fixture. Registered `HB-v39-02-C` with parent `HB-v39-02-B`. On the designer's approval (21 Dec 2026), C was published and B archived (`archive HB-v39-02-B --reason …`). C loads by name in the checkout; B replays only at `d416d41a`.

## Limits

- Only Human Baseline settings are scoped. A learned or other director can join an isolated match only through `settings.scope(director)`.
- The proxy covers the decision areas the engine calls. A value computed by a seat but read after its call returns falls back to the defaults. This is caught only inside `isolatedMatch`, which the tests use and future roster runners should use.
- The game-wide Compost scoring configuration (`GameConfig.humanScoring`) stays game-wide.
