# PG-07b.2 · File-driven opening personalities
## Implementation prompt for Claude in the Leaf repository

Resume PG-07b.2 from the designer review in `doc/playground/DICE_FIRST_DESIGN_NOTES.md`. This is the designer’s direction to implement the next experiment. Read the project instructions, TASKS, OPENING_PROFILES and the design notes first. Recheck the source against this design, based on the 21 December handoff ending 021449. Preserve work already in the checkout. Implement, test, document and report the results. Stop before PG-07b.3 and PG-08.

### 1. What the designer wants

I want one competent evaluator and a family of players who differ in the importance they attach to dice versus Plants. I should be able to create another strength of that preference by changing a number in a new file. The same profile must sometimes take an attractive Plant, sometimes a die, and sometimes a mixed plan. It should be possible to explain each choice in terms of the existing valuation.

The question for this task is whether a modest change in relative value produces a meaningful change in development while retaining both types of purchase. The later competition asks whether that strategy wins. Keep those questions separate.

**Decision.** Try a single dimensionless multiplier on ordinary dice development. Keep Plant valuation fixed as the reference unit. A value of 1.00 reproduces C. A value above 1 favors better dice. Below 1 gives Plants a relative advantage. A low value does not specifically target Growth Pops. Preserve GF-A as the existing milestone-oriented opponent. Do not silently replace it with a low multiplier.

This supersedes the requirement that a Dice First profile must overturn scenario E. Preserve that scenario as a diagnostic. Do not impose a quota, forbid a purchase, penalize the fifth Plant, add a flat bonus, cap D20 value, raise the catch-up target, change close-call probabilities or hard-code a response to a particular hand. Actual upgrades and effect selection remain C’s. Call this a buying personality. A broader dice-development strategy is a separate question.

### 2. Why use the existing weights?

DF-A collected its bonus on each die. DF-B increased the lift coefficient from 9 to effectively 15 for positive lift and left catch-up at 9. In the documented 40 openings per profile, A and B bought no Plant in 19 and 14 cases respectively, compared with three for C. Both were calibrated to force a 54-pip D12 above 72.8 pips of Roots. That requires roughly a 35% increase in the D12’s entire opening value. It is a poor definition of a moderate preference.

The current planner passes PriorityScore(0) to the modifier. Multiplying that score cannot work. An earlier suggestion to change this interface is unnecessary for the first experiment. PurchaseWorth already reads the two coefficients we need from PipEquivalents.current when instantiated by the planner. Use an immutable per-seat override at the Buy boundary. Retain C’s purchase rules, payment costs, continuation search, deduplication and randomization.

### 3. Exact scoring contract

Let m be the profile’s relative dice weight. Use m only in Cultivation while battleRoundsCompleted is zero. With no valid context or outside that window, delegate to the original C strategy. Inside that window, use C unchanged whenever its own count of Supply + Hand + Discard is below buy.dice_minimum at entry to a Buy sequence. This protects the entire replenishment decision, including the negative lift of cheap dice. Keep that choice through the sequence and reset on the next Buy. This safeguard is a design choice for this experiment. Record how often it applies.

Otherwise derive a copy of the verified parent weights. Multiply exactly these two values, taking the base numbers from the parent file.

| Key | C in this checkout | Example at m = 1.15 |
|---|---:|---:|
| buy.die_per_lift_pip | 9 | 10.35 |
| buy.die_per_pip_below_target | 9 | 10.35 |

Leave every other key unchanged. In particular preserve buy.die_target_average, buy.dice_minimum, buy.die_short_per_pip, buy.die_last_battle_share, VP, Plant effects, synergy, Growth Pop value, critters and buy.close_call_band. Never scale the cost, whole plan, payment, held resources or opponent. Do not multiply a value twice.

For an ordinary die the resulting score is share × [m × (lift component + catch-up component) + shortage component]. Lift is signed. A negative ordinary lift remains negative. The shortage safeguard above uses m = 1 throughout the affected Buy. Retain the existing hypothetical state after each step. A mixed plan scales the die component only. Keep native Double calculations. Round only where C already rounds.

**Known limitation.** C gives the same catch-up amount to every improving die at a given state. Scaling both terms preserves the baseline’s relative ranking of all-dice plans with no other costs. It does not repair possible overvaluation of small dice or measure draw accessibility. Check for those outcomes explicitly. A new inventory-quality evaluator would be a separate design experiment.

### 4. One profile schema, many files

Add a v3 reader and factory under the existing simulation playground/opening package. Keep the bound v1 and v2 sources and files byte-identical. Use the existing opening-profile registry type. Example of a new file under data/players/opening/ (generate actual source paths and hashes before loading):

```properties
# leaf-opening-profile-v3 rules=v39-02
id=opening-dice-115
description=Opening Buy with 1.15 relative dice development
scope=cultivation-before-first-battle
dice_development_weight=1.15
code=<ordered implementation paths>
code_sha256=<ordered source digests>
```

Only dice_development_weight changes strategic strength. Identity and description must never select behavior. Keep scope fixed for v3. Bind C through the registry’s existing candidate record and parent, not a second editable baseline. Preserve the distinction between an opening file and learned Buy weights.

- Parse strictly. Require the complete schema, unique keys, valid rules, exact scope, nonblank identity, finite positive multiplier and verified ordered source list. Reject missing, unknown, duplicate, malformed or incompatible fields before play. Java Properties silently overwrites duplicates, so validate duplicates explicitly. Keep paths inside the checkout. No silent default.
- Extend ReferencePlayerRegistry.kt dispatch and bin/human_baseline_candidate.py registration to recognize v3. Search other validators, roster tools and tests. Keep v1/v2 loading and verification intact. Verify parent and complete profile digest. Bind the new reader, factory, routing and any other code deciding v3 play. Include effective multiplier, parent, profile digest and effective coefficients in run metadata. Reject incompatible resume inputs.
- Provide a reproducible command to generate a candidate file and its source bindings from a weight. A second strength must require no Kotlin, Python, enum or schema change. Keep temporary sweep candidates in an isolated development registry or equivalent supported path. Use the same loader as named profiles. Keep 1.00 a parity fixture, not an independent competitor. Never overwrite a registered file. Register only a selected new candidate as provisional under an unused name, with C as parent. No automatic promotion.
- Example future studies can vary the same axis below 1.00. Do not add a generic multiplier for all Plants by changing global VP or plant_uses_per_round. Those quantities mean different things. A genuinely independent Plant axis will need a separately reviewed component-level hook.

### 5. Kotlin integration path

Prefer changes under src/simulation. Confirm the frozen input list before editing. Preserve the PG-06 check, named players and existing historical evidence. Do not edit C’s properties file, PurchaseWorth, HumanBaselineBuyPlanner or the v1/v2 modifiers to implement this experiment.

Use the following as implementation guidance, adapting construction to the actual registry and director APIs.

```kotlin
val base = PipEquivalents.file() // after C's registered inputs verify
val lift = "buy.die_per_lift_pip"
val catchUp = "buy.die_per_pip_below_target"
val opening = HumanBaselineSettings.of(
    base.with(lift to base[lift] * m, catchUp to base[catchUp] * m)
)
```

1. Build C with its normal scoped director and supplied seat randomizer and reasoning sink. Create a fresh opening Buy delegate per seat under opening.run, using HumanBaselineBuyStrategy with the same supplied strategy randomizer, C-equivalent policy and trace wiring. One practical route is opening.director(randomizer, sink).buy alongside the ordinary base director. Use only its scoped Buy delegate. Verify construction consumes no extra random draws. Do not nest a base-scoped Buy inside opening.run because the inner base scope can mask the override.
2. Return the base director with only buy replaced by a small simulation-side BuyStrategy router. Preserve DecisionSeat and all other decision areas. Cover all PlayerDecisionFactory.create overloads, including replay with reasoning enabled. Keep mutable sequence state local to this director. No shared strategy instance, global mutation, mechanical RNG use or new strategy draw.
3. On choosePurchase with purchasesMadeThisBuy == 0 choose the delegate from phase, completed Battles, context and shortage check. Reuse that same delegate for continuations and choosePayment. HumanBaselineBuyStrategy caches plannedSteps and pendingPlannedStep. Rebuilding it per decision loses the selected payment or second purchase. Clear routing state at Done and reselect on every new Buy. A standalone payment uses C. A missing sequence or mismatched phase must not inherit stale opening behavior. Exercise re-entry after invalidation.
4. Preserve traces. Prove the two weights actually reach PurchaseWorth and are restored on return or exception. Record profile and active weight alongside existing explanations without changing canonical chronicles or resampling a decision. If a frozen-source change appears necessary, first test whether the public scoped director path works. Document a concrete limitation before proposing any new frozen identity.

### 6. Acceptance tests before any sweep

| Test | Required evidence |
|---|---|
| Neutral | m = 1.00 reproduces C choices, payments, strategy RNG consumption, chronicles and scores on matched seeds in both seats. Exercise the v3 route, not just an identity shortcut. |
| Scale | Starting three D4 and three D6, ordinary opening D6/D12/D20 worth 27/54/90 at 1.00 and 31.05/62.10/103.50 at 1.15, before payment. Verify both coefficients. |
| Alternatives | Check two D6, D12, two Roots, D20, mixed die + Plant, fifth Plant, already owning a D12 or D20, and no affordable improving die. Recompute the second step on its actual hypothetical board. Compare identical states, not different play histories. |
| Scenario E | D12 62.1 versus Roots about 72.8 at 1.15. With band zero Roots still rank higher. With the normal 20% band the D12 is eligible among those two. Check the full candidate set separately. No forced winner. |
| Scope | Short pool, below-average die, empty context, Battle, first Cultivation after Battle 1 and final round use the specified rules. Post-opening parity means identical decisions for identical state and RNG. Different earlier decisions can change later states. |
| Isolation | Different multipliers simultaneously, swapped seats, repeated matches, isolated workers, exception cleanup, two-step payment and fallback. Check all other effective keys and non-Buy areas against C. |
| Identity | Invalid files, changed hashes, duplicate keys, wrong rules, mixed roster resume, unchanged v1/v2 fixtures, registry verification and replay. Show another weight loads from file with no code change. |

Run the applicable project test commands, including focused simulationTest coverage, candidate registration Python tests, settings isolation, old opening profile and registry tests, scripts/check_pg06 and scripts/publish_results verify. Record results and unrun checks. Do not infer Git HEAD or archive status from a working-tree check.

### 7. Calibration and decision rule

Before examining outcomes, write a versioned protocol and dry-run schedule. Sweep 1.00, 1.05, 1.10, 1.15, 1.20, 1.25, 1.30, 1.35. Start with fixed positions and verify a below-1.00 test fixture too. Use the original development seed pairs only, separate from the future competition. Reuse the existing matched development challenge.

For each weight play the candidate against C and GF-A on ten development seed pairs in both seat orders. That gives 40 candidate openings per setting. Reuse the unchanged C versus GF-A reference block once if compatible. With eight settings this is up to 320 candidate games plus 20 reference games. At 1.00 use a controlled C mirror or equivalent parity fixture if duplicate competitors are prohibited. Do not weaken roster checks. Match Grove, rules, seed pair and seat across strengths. Print actual counts, runtime, disk estimate and approval needs before a long run. Respect project authorization for long runs. Do not consume PG-07b.3 evaluation seeds.

Report each weight against its matched 1.00 candidate in the same seat against the same opponent. Separately reproduce the original B1–B5 comparisons using the three-way roster denominators. Never count the reused reference block as independent evidence. Keep these pre-existing goals visible.

- B1. At least 0.5 more dice bought than C and 1.0 more than GF-A.
- B2. Average expected roll before Battle 1 at least 0.10 above C and 0.25 above GF-A.
- B3. At least one Plant in 36/40 openings and mean at least 2.0 Plants.
- B4. Early first Pop at least 10 percentage points less frequent than C, with GF-A at least 15 points above C.
- B5. Complete, error-free, reconciled games and replay verification. Preserve existing recovery reporting for rounds 5–6.

Select the smallest above-neutral multiplier meeting the recorded behavior and integrity goals. Show whether the matched comparisons support the same direction. Flag dependence on one opponent or seed. If none passes, report the trade-off and keep PG-07b.2 open. In particular, a player improving quality without buying 0.5 more dice may be strategically interesting. Present it for designer review instead of silently changing B1. Do not choose or tune by VP or wins. A short development sample cannot establish balance.

### 8. Evidence and stopping point

Produce a compact per-weight table with opening dice purchased by size, pool quality, eligibility and actual first draws, upgrades, Plant count distribution including zero, mixed purchases, fifth-Plant timing, recovery by Battle 2 and shortage fallback frequency. Show the first differing purchase for representative matched cases with available plans, scores, payment and choice. Report ties or unchanged behavior honestly. Do not demand monotonic changes to full games after trajectories diverge.

Publish the protocol, configurations, hashes, commands, matched CSVs, representative traces, tests, reconciliation and recommendation in a new PG-07b bundle per PUBLISHING.md. Keep bulky working files outside the compact publication. Verify inclusion in the standard handoff. Preserve all older bundles. Update TASKS.md, OPENING_PROFILES.md and the relevant README instructions with the exact commands to create a new weight, validate it and reproduce the comparison. Keep the historical design notes as the record of earlier attempts.

End with a concise designer report. Which settings changed choices? Did Plants remain viable? Which weight, if any, deserves the provisional slot? What evidence would justify eventually redesigning pool quality? State what remains untested. Stop for review before the 300-game competition. Do not start PG-08, retrain, change rules, promote a profile or commit changes.
