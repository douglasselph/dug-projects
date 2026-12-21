# The Playground — design and acceptance contract

**December 21 update.** PG-01 through PG-05 are recorded complete. See [reference players](REFERENCE_PLAYERS.md) and [per-seat settings](PLAYER_SETTINGS.md) for the current implementation. HB-v39-02-C is published. Earlier snapshot findings and first-stamp decisions below are historical. The [study contracts](STUDIES.md) extend this plan. See [Growth Pops](GROWTH_POPS.md) and [coverage](COVERAGE.md). The pilot contract remains in force.

Working plan adopted for documentation on December 19, 2026. See [active tasks](../../TASKS.md), [research goals](../LEAF_RESEARCH_GOALS_AND_EXPERIMENT_DESIGN.md), [migration evidence](../rules/V39_01_MIGRATION.md) and [prior task record](PRIOR_TASKS.md). The supplied Playground vision is the rationale. This file keeps the decisions needed to work without a copy of the Word document. Proposed capabilities below are specifications until verified.

## Why preserve an imperfect player?

A learned buyer that defeats a particular opponent may have discovered only that opponent’s habit. If the opponent is continually replaced, a subsequent win rate can no longer be compared cleanly with the first. Keep old playmates, give changed ones new names and compare them under the same conditions. Preserve a useful specialist even if it loses overall when it exposes an overlooked counter.

The aim is to discover meaningful strategic choices, dead effects and simple approaches that crowd out alternatives. An independent player finding a move the designer missed is a successful research result. The highest tournament score alone says little about which mechanic deserves revision.

## December 19 snapshot before PG-01 through PG-05

Source reference for comparison only: `leaf(20261219-164211).tgz`. Its SHA-256 is `2b9e319deafaebc28c553c289deb020c4309f6a83e0f0f7d6165fae14a4eec8b`. The supplied pip file hashes to `e360c7a20334e47dfecef2b8f1df2bac30c4e83960ff346d5e84735a9d56b2ed`. A new archive can have different packaging. Verify actual effective files in the live checkout. Neither hash is a Git revision.

| Starting point in the archive | Implication |
|---|---|
| `StrategyProfile.kt`, `PlayerDecisionFactory`, `HumanBaselineDecisionDirector` | Reuse names, fresh directors and decision-area substitution. Determine which entry points bypass the profile before relying on it. |
| `PipEquivalents.kt` | Required keys, strict parsing, a copy-with-overrides facility and a lazily loaded shared current instance. The archive has 21 production Kotlin files referencing `PipEquivalents.current`. Audit direct reads and indirectly captured defaults. |
| `HumanBaselinePolicy.kt`, `ResourcePersonality.kt` | Some choices depend on injected policy, constants or context. Personality can affect acquisition without changing every spending decision. Record reachable settings rather than assuming every declared field is active. |
| `HumanBaselineBuyPlanner.kt` and `HumanBaselineBuyStrategy.kt` | Two-step planning for up to six Hand dice, one step above that size, with re-entry and payment validation. The projected second purchase can see the first. Strategy randomness handles close calls. |
| `PurchaseWorth.kt` and the baseline projection package | Twelve repeatable hands, Ready assumptions, projected VP and effect gains, synergy, Growth Pop and dice heuristics. Local projections already exist. They do not constitute a general search over future turns. |
| `bin/human_baseline_freeze_candidate` | Offers a candidate manifest. Its explicit file selection omits properties files. Check its expected paths, including research overlays, against current v39 conventions. Preserve official no-override semantics. |
| `bin/plant_question_spec.py` and `bin/plant_question` | Existing v1 discovery supports Buy with Human Baseline companion. A profile in Kotlin does not automatically become a legal v1 research configuration. |

The active engine uses the v35 package with v39-02 rules. Keep its legal transition logic, Three Engagements Battle, catalog guard and strategy versus mechanical randomness boundaries. Keep Full as the research default. Do not import pre-v39 trained meanings or substitute historical overlays.

## Readiness decision

Separate the questions “Can we recover this identical player?” and “Can we vary any parameter independently?” Only the first is essential for a single historical stamp. The second becomes important when comparing variants. A decision rule can be reproducible while fixed in code.

| PG-01 disposition | Consequence |
|---|---|
| Reproducible with current logic | Record provenance and characterize the existing choices. Continue to PG-02 without optimizing for strength. |
| Wiring or evidence gap | Capture before changes. Repair only the configuration, tracing or recovery path needed for the current claim. Require original versus candidate parity before publishing. |
| Required behavior change | Keep the original as evidence only. Explain why the intended player cannot work without changing decisions. Defer the official stamp, agree the correction, document changed examples and capture a new candidate. Do not reuse the proposed December identity for later behavior. |

The first review should distinguish a defect list from a preferences list. A broken legal transition, invisible fallback or unrecoverable setting compromises a reference. A tendency to favor D20s is a research finding. A policy missing the combination at issue is unsuitable as the only judge of that combination.

### What to inspect and how to compare

For each decision area, record the live constructor, default source, units, override paths, where values are read or cached, reachable inputs, ignored settings and who owns fallback decisions. Include Buy payment, action ordering, targeting, support, Wounds and disposition of dice. Document whether a value is per game, seat, process or global. Check the resolved runtime use of `human-scoring.properties` and `decision-experiment.properties` before including or excluding them.

In isolated tests, vary one input far enough to cross a known boundary. Observe the score component as well as the action. A score can change without changing the winner. A stored setting that never reaches the scorer is a wiring problem. Restore the original settings. Never edit a registered player or mutate shared properties between seats.

Use a fixed input bank. Record normalized decision traces, legal options, score parts when exposed, targets, purchases, payments, dice locations, important token and Ready transitions, terminal scores, errors and seeds. Exclude timestamps and diagnostic formatting from parity. Repeat a run to identify nondeterminism, then compare the candidate against the pre-change path. Report the first divergent decision, even if the winner stayed the same. Replaying the new version twice proves repeatability only.

| Fixture | What to record |
|---|---|
| Round 5, 7 and 5 legally spendable, two each of D6/D8/D10, no Plants | The quoted 50.8 versus 29.1 is historical evidence. Capture actual hand, payment, Grove, order and scores. The designer subsequently preferred both Roots. Do not force a tie. |
| Root Loot present, Ready versus Spent | Check Cleanup, refill and Root target availability. Record the observed preference even if it disagrees with the designer. |
| Three and four existing Plants | Compare a Vine with the pair. Inspect the second step, both branches crossing five where applicable, and a player who already retained a Growth Pop. |
| Inventory and timing | Recover the twelve designer die scenarios, a seven-die Hand, last Cultivation, a close call and a nonpositive plan. Include a payment using Critters. |
| Full games | Use the existing acceptance matrix and a recorded decision trace for representative games. A final score match alone is inadequate. Disclose missing trace coverage. |

## A player is a recoverable bundle

A published entry binds a stable name to an immutable identity. A digest verifies content but cannot recover vanished files. Keep a recoverable revision and assets or a self-contained replay bundle. A registry entry should resolve its actual dependencies without reading today’s defaults. Verify on load and reject drift.

- Record immutable ID, display name, family, parent, purpose, status, known weaknesses, compatible rule editions, modes, player counts and artifact locations.
- Bind decision code, effective properties, policy overrides, personality, per-area implementations, inherited companions, learned artifacts and supported engine identity. Include randomness and tie-breaking algorithms and applicable search budgets.
- Keep creation time in metadata. Keep the actual game seeds, roster, seat assignment, market and experimental condition in the run manifest. Do not create a different player just because a game uses another seed.
- Distinguish draft, replay-verified, approved and retired entries. Retirement preserves historical replay. A changed rule or behavior requires a compatible descendant or explicit exclusion. Never retarget an old ID.
- Historical recovery can use a pinned old runtime. Mixed matches need genuinely compatible engine and policy implementations. An old checkout alone does not demonstrate co-play with a new descendant. Classify archive-only cases explicitly.

## Independent calibration

Keep the existing live flow from a decision request to the player’s policy to a legal action. An analysis runner reads a scenario or a captured decision, reconstructs an isolated state, evaluates branches with the rules engine and writes evidence. No search result is required to construct or run the historical player. If new live search is desired later, give the search-enabled policy a separate identity.

For a bounded decision, define the available information, permitted actions, opponent response, chance treatment, stopping point, score and resource budget before searching. Include intra-effect choices, passing, paid actions, spent cards, support limits and triggered effects. If a replay lacks hidden state needed by the rules, reconstruct it legitimately or declare the scenario unsupported. Keep hidden data out of policy decisions. Do not let a projected branch alter the root or another branch.

At chance nodes average legal outcomes with their probabilities. At a decision compare the expected values of the choices the player can actually see. Exact small checks include a guaranteed four versus a D6 before rolling (four beats 3.5 with no other rewards), and D05’s five draws (32.5 versus 26.5 expected total for D8/D10/D10/D12/D20 versus that inventory plus D8). D06 adds Reap What You Roll and Root Loot. Its preference reversal is a prediction to test, not an assertion.

Use integer faces and preserve important triggers. Bound larger searches by declared nodes, time or samples. Label incomplete branches and sampling uncertainty. Show an alternative trace and compare with exact cases. End-of-Build pips, accessible payments, Battle VP, resources after Doom, final margins and win share answer different questions. Escalate only if an omitted consequence could change the decision. If the answer remains unstable, say so.

Weight advice requires a recurring, consequential discrepancy. Show whether a parameter can address it or whether the player never considered the action. Use fresh decisions and opponents as checks. Keep artificial incentives out of competitive evaluation. A human-authored change follows the designer-scenario tests in AGENTS.md. An automated optimization creates a Tuned Baseline. Neither overwrites the reference. No neural network or full training cycle is required.

## Roster and study contract

A player collection grows. A roster is an immutable selection for one study. Freeze names and digests, family assignments, eligibility, exclusions, discovery versus evaluation roles and per-area composition. Preserve identical-roster comparisons separately from new-opposition results.

A candidate versus N eligible opponents has N two-player matchups. A round robin of M unique players has M × (M − 1) / 2 before seed repeats and seat rotation. Report mirrors separately. Multiplayer coverage of each opponent is weaker than coverage of every lineup. List sampled lineups, rotations, exclusions and unfilled seats. Report named results and family summaries with explicit weighting.

Pair matched opportunities, rotate seats and withhold seeds and opponents from tuning. An extra draw can shift subsequent chance streams despite equal initial seeds. Record the pairing unit. Report ties, win shares, VP and margin definitions, uncertainty, actual exposures, failures and counterexamples. Repeated actions from one game are dependent. A missing matchup keeps the complete-roster claim open. Discovery, verification and evidence of competitive dominance are separate.

## Pilot contract

Retain the R-21 two-player Full pilot. Its proposed first-game Grove is Root Four More, Root Awakening, Root Loot, Vine Yield, Low & Behold, Vine’s the Limit, Sapping Snapdragon, Bloom Backflip and Queen’s Blossom. Confirm actual loaded IDs before launch. Study Root Four More, Vine Yield and Sapping Snapdragon. Preserve the proposed budget of about 400 held-out games per matchup, with actual samples and rotations reported separately.

Compare the official condition with the R-05 controls `RESEARCH_NO_EFFECT`, `RESEARCH_GAIN_TWENTY_VP`, `RESEARCH_RAISE_DIE_PLUS_20` and `RESEARCH_DRAW_FOUR_DICE`. Verify the control operates, changes the intended measurement and reaches the report. At the eight-game smoke budget only the VP control moved win share. Report inconclusive sensitivity honestly. Do not tune the test until an effect appears significant.

For Root Well, specify a separate legal Grove containing it. Compare the official same-round Water rule with a research-only disabled condition using the same baseline version in both seats and the same seeds, 1,000 games per condition as previously proposed. Define the owner measure and the unit of the historical five-point alert before launch. If using win share, make the percentage-point convention explicit. Separate changes in who buys it from changes in what it accomplishes. This is a flag for review, not proof of an exploit.

For each card distinguish opportunity, effect contribution with scoring held fixed, purchase versus alternatives, price sensitivity and competitive counterplay. Include one useful replay and one adverse case when available. Report **No concern demonstrated**, **Investigate** or **Strong balance concern** with direction, limits and the smallest useful follow-up. A price change is a separate experimental condition. Broad screening waits for the pilot review.

## Verification and handoff

Follow [the root verification instructions](../../README.md#quick-verification) and [launch architecture](../engineering/SIMULATION_LAUNCH_ARCHITECTURE.md). Run from leaf/. Match checks to the change and record exact results. The commands below are existing checks, not assertions that they passed.

```bash
./gradlew simulationTest --tests '*V39AcceptanceGameReplayTest'
./gradlew test integrationTest simulationTest
python3 -m unittest discover -s bin/tests -p 'test_*.py'
python3 bin/audit_v39_research.py
```

Use the catalog audit when relevant. Run affected research Python tests separately from bin/tests. Preserve unresolved tooling failures. Long runs follow the repository’s approval, progress, immutable manifest, resume and verified archive requirements. Report time, actual coverage, skips, errors, commands and pending gates. This plan does not authorize a training run, new rules, commits, release tags or automatic promotion.
