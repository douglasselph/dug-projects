# Leaf & Let Die | Rules migration to v39-01

_Planning snapshot · December 14, 2026_

> Converted from the untracked `Leaf_v39_Migration.md.rtf` on 16 December 2026 (Task 17). The text is preserved verbatim; only Markdown structure was added. This is the historical planning snapshot. The [migration record](V39_01_MIGRATION.md) holds current status and the designer decisions that supersede provisional interpretations here.

**Goal** — make a seeded game follow the current tabletop rules, with enough evidence to trust subsequent design experiments. Stop before strategy tuning, training or balance conclusions.

## Where the project stands

The December 14 archive contains the November v38-01 implementation. The Kotlin package name v35 is still active. Keep it. The standard 3/2/2 schedule and three sequential Engagements already exist. ThreeEngagementRoundExecutor calls ThreeEngagementBattle in the main source set. Extend that path and its shared resolvers. A second Battle engine would create two places for the rules to drift.

README and TASKS describe a simulator for testing whether multiple strategies remain viable under strong play and counterplay. The previous mechanical test results belong to the November catalog. The latest Human Baseline work found zero Compost selections in 65 executable offers. Its opportunity-cost investigation and acquisition preferences remain open. A2 sensitivity calibration was incomplete. Preserve those records. Changes to VP, activation opportunities, purchase values and die survival invalidate direct comparisons to older runs.

## Evidence and decisions

The December 14 attachment and project Sources PDF are byte-identical. Use that PDF and the four project CSVs with leaf(20261214-221916).tgz. The earlier same-named PDF and XML are superseded. The repository's v38-01 rulebook is the comparison baseline. This plan records source inspection only. No regression suite has been run for v39.

### Input fingerprints (SHA-256)

```text
46b9ebfedd142705808135b9d394216a26dfdbdbc9c4cc6097508218b1587957  Cultivation_Cards-VF.csv
172a83437b6736b2a8f0dd4d284acfc73b1a213866dc3c3ba05ffcc6e71617a5  Cultivation_Cards-Root.csv
551f6fd6a0f721bc43dcb9ae4af07a681e757a450a68fb91735cc9a13147e4e2  Round_Cards.csv
5860e1a491a38a3348ed3b4cfe049435c029ed83b466e130535d1bb47d0d25cf  Wisp_Cards.csv
3e6c589d75840b6ebb02c1a6dba7300a13c4438ba54bc23ed538a83211293b54  Leaf_and_Let_Die_v39-01.pdf
```

### Findings

| Finding | Consequence |
|---|---|
| All 36 Plant IDs persist, with six copies each. Root_07_03 now means Root Transplant. All six Battle IDs changed. | Compare by ID, title, rules text, VP and resolved behavior. Review every old ID-based strategy and override. |
| Wisp_Quake has quantity 1 and count 0. The other rows total 32. The audit requires equality and 32 physical cards. WispDeck expands quantity. | Proposed interpretation is 32 playable cards and one event reference. Confirm before changing either loader. Never silently deal a 33rd Wisp. |
| Bloom Backbone has victory_per_flower2, currently unrecognized by PlantCardRegistry. The current Flower Almanac explicitly awards 1 VP per grafted Flower. | Map this icon to PerGraftedFlower. With three Flowers, including this one and Spent Flowers, raise each Hand die by 6 capped at maximum and score 3 VP for this card if the count remains three. |
| Vine Yield CSV requires a second 1 for the Flower bonus. The current PDF repeats that requirement in the short text but omits it in the explanation. | Prefer the explicit CSV condition pending confirmation. Test one 1 with a Flower. |
| PDF pp. 15 and 18 list Growth Pop as Support and call it additional. | Confirm whether it uses a normal slot, especially at two spent slots. Also settle any ambiguous Swish, Endure, or Wisp transfer limits against the final text. |
| StrikeResolver uses BASE_STRIKE_VP + woundCandidates.size. | Replace the award and check every preview, feature and report that predicts it. |

## How to run the prompts

Work in order on the cumulative source. Give each session the latest repository, this plan and the authoritative inputs until they are in the repository. Paste the common instruction plus one numbered block. If a decision is pending, skip only dependent behavior and keep its readiness check closed. Record the dependency for the next session.

### Common instruction

Do only the selected Leaf & Let Die migration task. Read AGENTS.md, README.md, TASKS.md, the governing research goals, the current migration record and relevant code/tests. Follow the repo's workflow and Kotlin conventions. Preserve deterministic seeded decisions, historical evidence, frozen weights and separation of official rules from research overrides. Use existing abstractions. For each behavior change update legal choices, execution, decision interfaces and focused tests together. Preserve unrelated edits. Run relevant tests and report commands, results, blockers and remaining decisions. Update the migration record with evidence and the next task. Deliver only changed files in a verified ZIP relative to leaf/ with no leaf/ prefix, plus the Downloads unzip command. Do not begin another task or run training.

## A · Establish the target

### 01 — Reconcile the rulebook and freeze the baseline

Make a documentation-only migration inventory under doc/rules and link it from TASKS.md. Verify the Sources PDF and four CSVs against this plan’s hashes. Compare it to v38-01 and cross-check all four project CSVs, including the Almanac. Use the current PDF for rules and the CSVs for card definitions. Flag genuine disagreements. Ignore earlier XML and PDF drafts. Record PDF pages, CSV IDs, current Kotlin symbols, required changes, tests and status for each rule and card, including unchanged behavior. Separate cosmetic edits from mechanical changes. Resolve or ask me about the conflicts in this plan in one short list. Record the original catalog audit and available baseline test results separately from historical results. Do not change production data or behavior.

### 02 — Make the new catalogs load safely

Install the four exact approved exports under data/ using CardDataFiles names. Update bin/audit_authoritative_cards.py, Kotlin registries, GameEffectConverter, GameEffectDecisionRequirements and CardEffectReadiness together. Identify changed meanings even where IDs persist. Give each new behavior an explicit route or pending status with a diagnostic. Never fall back to an old effect or no-op. Implement the approved Wisp event/deck distinction and VP icon parsing. Test 12 Roots, 12 Vines, 12 Flowers, 12 Wisp definitions, 6 Battle and 6 Cultivation definitions, physical counts and invalid inputs. Emit the new manifest and list stale overrides. Keep unsupported games blocked while allowing isolated tests.

### 03 — Verify setup and modes

Implement the approved Training and Full setup differences using existing game configuration. Use Full as the research default unless directed otherwise. Verify the prescribed Training Grove and Full random Grove, one stack per type/cost, six copies per stack, starting 3D4 + 3D6, Graft Bed stocks and resource supplies. Shuffle 12 Cultivation and 6 Battle cards separately and seed-test the 10-card 3/2/2 schedule. Verify Training excludes Wisps, Butterflies and Growth Pops and Full enables them. Check 2, 3 and 4 players and record the mode in run identity. Leave optional length experiments alone.

## B · Shared game rules

### 04 — Dice, resources and Roll Rewards

Audit the shared draw, roll, reroll, flip, set, Raise, Reduce, gain, upgrade and discard operations against the approved rules. Fix discrepancies only. Test lowest-first refill, immediate rewards in both phases, Training 1 versus Full 1/2, Butterfly kept-result exceptions, D4 flip restrictions, caps and floors. Track Water eligibility by round. Ordinary Water gained this round cannot fund a reroll or Refresh until a later round. Test old and new Water held together, Bath, and the explicit Root Well exception. Verify Water, Worm, Bee, Mulch, Sunlight and Compost timing, unavailable upgrades, D4 return versus larger-die removal, and use-now versus Discard. Test inventory conservation and that a non-roll never generates a reward.

### 05 — Build, Buy, grafting and Refresh

Trace simultaneous Build through contested choices, highest-die comparison, D20 fallback, clockwise Buy, alternate legal choices when stock runs out, payment and Cleanup. Verify purchased dice and cards, legal Root/Vine/Flower attachment and outer-card removal without disconnection. Test first-round and partial Refresh, Butterflies, Water and spent purchases. Make graft, replacement and removal report consistent before/after counts for milestone handling. Document any spatial approximation that prevents rules parity. Avoid unrelated valuation changes.

### 06 — Strike scoring and finishing

Update StrikeResolver and every current scoring preview to award each winning leader ceil(winning Attack Total / 5), including Critters, independently of wounds. Preserve no award on an all-tie. Test 5, 6, 10, 11 and 41, 60 and 61 (13 VP beyond the printed table), split leaders, all tied, no participants and withdrawal. Verify wound margin 5, legal Flip or Snip, then Doom on all individual minimum dice including a lone die, then row cleanup. Trace StrikeFinishCoordinator, DoomResolver and early Wisp completion so each row scores once. Preserve reproducibility of historical runs through explicit versioning or reject incompatible replay.

### 07 — Engagement action accounting

Verify ThreeEngagementBattle, HumanGuidedEngagementPolicy and BattleSupportActionCost against the current Battle sequence. Check rank and placement, highest single row die then leftmost Gnome tie break, clockwise turns, two normal Main tokens per Battle, at most one normal Main and two paid Supports per Strike in any order. Handle Sunlight, free Supports, passing, remaining-row targeting and final Refresh explicitly. Test that Sunlight can grant an extra Main after a normal Main, without using a normal token, and costs a Support in Battle. Test Support before and after Main, exhausted tokens, early-finished rows and effects expiring at the correct boundary. Keep action legality separate from policy preference.

### 08 — Growth Pops

Implement Full Game Growth Pops at first reaching 5 and 8 grafted cards. Track earned milestones separately from availability. Retain them through shrinking, rebuilding, snipping and replacement. Offer one Ready Plant activation per available Pop in Build or the owner's Engage turn using the approved Support cost and no Main token. Reuse normal activation and target validation. Test 4→5→4→5, 7→8, both Pops used, no Ready target, spent target refreshed, activated card removed, no reset between Strikes, round-end reset and Training exclusion. Trace acquisition and use.

## C · Resolve each card family

### 09 — Round cards

Implement the six new Battle pairs Barkskin/Swish, Bubble/Burrow, Surge/Bath, Surge/Sunsoak, Swell/Bloom and Swell/Endure. Verify both slots and all Cultivation combinations including Compost wording. Test Barkskin margins 9/10, Swish after paid slots are exhausted, Bubble staying in Discard, Surge D12 and Swell D10 ceilings, shortages and resource gains. Test Endure with tied minima and no replacement, including early row completion. Check owner scope and expiration. Retire old pairs from official selection only.

### 10 — Wisp transfers and Wispquake

Replace the old trash effects for Wisp of Honor and Berry Patient. For Honor the user inspects and steals from one eligible opponent. For Berry each eligible donor chooses what to give. Test private information, donor choices, empty hands, hand limits under the approved rules, and played-card disposal. Implement last-draw Wispquake once, allowing the drawer to keep up to two dice and others up to one. Resolve reroll rewards without recursion or deck refill. Test zero and partial keeps, empty deck, both phases and Training exclusion.

### 11 — Remaining Wisps and Butterflies

Complete the Wisp registry audit against every remaining row. Test same-size opponent swap without reroll, Critter choice, Butterfly acquisition, transfer, refresh and reward timing, and immediate completion of any unresolved Strike via the shared finish path. Verify remaining effects individually, phase restrictions, Support costs, trash after play and unplayed VP. Check the interrupted turn cannot continue on a closed Strike. Require an executable scenario for each playable definition and a separate event scenario.

### 12 — Roots

Reconcile all 12 Roots by title and ID. Focus on Transplant replacing itself or another legal card in place at exactly +2 cost, returning stock and leaving the new card Ready. Verify Kindred target caps, Loot supply choice, Recall Mulch availability, Scoot withdrawal and nonparticipation, Awakening upgrades, Double Down capped draw, Four More allocation, on a Roll reward suppression, Cause flips, Well allowing immediate enhanced use of newly gained Water, Well and Appreciation duration and free Supports. Test invalid targets, supply exhaustion and both phases where legal. Clear readiness only for proven routes.

### 13 — Vines

Reconcile all 12 Vines. Test Shift Happens targets, Vine and Again reuse and recursion protection, Vine and Punishment phase branches, Vine Yield with zero/one/two 1s and Flower presence, Low & Behold ties, Parting Thorn wound choice, Saplink Trellis distribution and Vine and Dine payment. Exercise each cost-11 effect followed by a Ready Root, with and without a valid Root. Verify sequencing, caps, rewards and activation costs. Check old ID-based policy and test fixtures for stale meanings.

### 14 — Flowers

Reconcile all 12 Flowers. Test Alluring Nectar and Bee-loved Bloom bonuses and free Supports, Bloom Backbone raising all Hand dice by twice the grafted Flower count, Sapping Snapdragon raising one die and in Battle also reducing any remaining die by twice the Vine count, Someday Sunflower, Bloom Backflip later-row restriction, Gust of Petals counting distinct sizes before rerolling and allowing repeat targets but at most one opponent reroll, Petal To Die 4 supply and redraws. For O Edelweiss allow stopping early or repeating a choice, permit flipping another O Edelweiss but forbid activating it. Test all four cost-17 effects for ordering, optional choices, unavailable targets, nested activations and loop prevention. Use approved Almanac interpretations and verify each changed action in an actual legal game state.

### 15 — Final scoring

Independently verify fixed VP for all 36 Plants and all Wisp definitions against the exports. Test variable scores per Butterfly, Flower, Vine and owned D4 using approved multipliers and ownership zones. Explicitly test Bloom Backbone at 1 VP per Flower independent of its +2 per Flower action. Include Ready and Spent cards, removed cards, unplayed versus played Wisps, Training exclusion, VP tokens, most-grafted tiebreak and shared victory. Assert an independently hand-calculated final breakdown and match engine, policy previews and exported totals.

## D · Prove the simulator is usable again

### 16 — Policy compatibility and research isolation

Cross-check the new inventory against HumanBaselineCardScorerRegistry, target selection, learned action catalogs, simulation adapters, telemetry, market files and research overrides. Provide deterministic legal baseline choices for new actions without personality tuning. Check that forced scenarios actually exercise each new choice. Reject incompatible frozen weights, stale overlays and old checkpoint identities with clear diagnostics. Preserve historical artifacts. Include rules edition, mode and catalog digest in provenance. Follow the launch architecture if touching runners. Report unsupported research paths separately from engine failures.

### 17 — Acceptance and handoff

Close the inventory against the approved PDF and four CSVs. Run the authoritative catalog audit, affected Python tests and Gradle test, integrationTest and simulationTest per README. Run short fixed-seed 2/3/4-player Training and Full games twice, comparing decision traces and scores. Include forced scenarios for rare effects random games miss. Verify no pending official effects, illegal choices, double resolution, inventory leaks or stale scoring. Record failures, skips, exact commands, source and catalog hashes. Update README, TASKS and current rules/status links. Keep unrun gates open. Deliver a concise acceptance report and stop before policy tuning or research.

## After acceptance

Resume the Human Baseline Build investigation with a fresh observation snapshot. Revisit Compost versus Draw, acquisition preferences and shared spending before migrating Plant valuations. Then revalidate the current-card pilot and A2 sensitivity controls under the new rules before any broad balance study. A passing migration establishes mechanical confidence only.
