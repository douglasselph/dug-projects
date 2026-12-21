# Growth Pops · first investigation after pilot review

[Study rules](STUDIES.md) · [Development dependencies](../../TASKS.md) · [Prior evidence](BASELINE_REVIEW.md) · [Feature implementation record](../rules/V39_01_MIGRATION.md)

**Designer question.** Does extra activation capacity at five and eight grafted Plants help larger Creatures cycle while leaving compact Creatures, dice development and other plans competitive? Does it instead reward cheap-card rushing, amplify early leads or make a later Snip unexpectedly beneficial?

Current crossing, Training, Battle accounting, feature-switch and purchase fixtures address implementation and policy recognition. They cannot answer competitive impact. The baseline scores 65.37 versus 61.77 from the four-Plant fixture are purchasing estimates only. This is a prospective protocol.

**Preliminary observation, 21 Dec 2026 (PG-07a, not RS-02 evidence).** These figures come from the 60 PG-07 games with Growth Pops always on ([OBSERVATIONS.md](OBSERVATIONS.md)).
- Every player-game earned the first Pop.
- Pops caused 40% of Plant activations.
- Early 5-Plant development went with fewer dice before Battle 1 and more inexpensive Roots.
- Uses after a Snip below the milestone were rare: 7 of 729.

Without a Growth Pops-off condition these figures cannot show what the rule changes. The measurement code (`bin/playground_challenge observe`) can serve the RS-02 measurement sheet.

## RS-02 · What changes when the rule is present?

Start after PG-09 review, using PG-10 to validate the route. Keep two-player Full, the same rules, Three Engagements, Grove, quantities, player pair, seat schedule and other features. Never use Training as the off condition.

| Condition | Five | Eight | Wisps, Butterflies, Wispquake |
|---|---|---|---|
| OFF | none | none | all on |
| BOTH | permanent reward | second permanent reward | all on |
| FIVE, RS-03 only | permanent reward | none | all on |

The existing GameFeatures.growthPops flag expresses OFF and BOTH through GameConfig.researchFeatures. Verify support end to end. An engine switch alone does not guarantee the launcher, learned artifacts, report or resume path support it. Keep a separate identity per condition. Print actual effective switches and verify Grove, policy context and recorded outcomes agree. Do not modify official defaults.

### Credibility checks before a long run

- Confirm default Full versus explicitly enabled parity. Off must never offer, award or use a Pop or credit it in purchasing. Confirm normal first crossings at five and eight, including a second purchase reaching the threshold. Verify retained Pops survive shrinking without duplicate awards on rebuilding.
- Trace activation of a Ready Plant, no Main Action charge, once per Pop per round, reset timing and the Battle Support slot. Distinguish a Pop activation from a chained activation or Sunlight. Verify that normal support limits, Refresh, VP and inventory still reconcile.
- Include a forced crossing and a case where a Pop has no useful target. Distinguish unavailable telemetry from a genuine zero. Replay the same short schedule twice, including interruption and restart. Reject mismatched conditions.
- Bind an eligible roster to both conditions. If a policy artifact cannot legally cross conditions, report the gap. A separately trained roster per condition answers an adaptation question and cannot substitute for the fixed-policy contrast.

### Two levels of evidence

**First, measure changes in play.** Use the pilot Grove and contrasting legal Groves chosen before confirmation. Include compact, large-Creature and dice-oriented play when available. Record independent starts and both seat orders in each condition. Pair matching scenario, opponent, seat and chance inputs. Different choices can consume different random draws. Note where pairing stops corresponding. Preserve incomplete blocks as failures.

**Then, measure which approaches benefit.** For a named strategy against the same rival, estimate its win share under BOTH minus its share under OFF. State the tie convention. Average the seat rotations within each start, then compare matched starts. Include the difference in VP margin, an uncertainty interval, game counts and individual and family-level results. The mean win share of everyone in a two-player field is fixed when win credit is shared. It cannot tell us if Growth Pops helped one strategy.

Before launch define the smallest advantage that would alter a design decision, an acceptable uncertainty range, a sample and runtime budget, held-out confirmations and a stopping rule. Use a short approved pilot to estimate variability. Do not borrow the card pilot’s game count or Root Well alert as a Growth Pop standard.

### Measurement sheet

| Question | Required observations |
|---|---|
| Who expands? | Plants acquired by tier and type, maximum and ending count, dice purchases and supply, VP forgone, cheap Roots and untouched acquisitions. |
| Who gets there? | First crossing round of five and eight, including never reached. Record equivalent card-count crossings under OFF and rounds left to benefit. |
| Is capacity used? | Earned, available and used Pop-rounds by milestone and phase, unused opportunities, distinct Plants activated, chains, displaced Main or Support options and Water/Sunlight use. |
| Does cycling improve? | Ordinary versus Water Refresh, time between Refreshes, spent duration of key cards, end-of-game unfinished cycles and damage. Compare similar starting inventories. |
| Does the lead grow? | VP before the decision, Battle and Plant VP, subsequent margins, early leader conversion and final win share by strategy, matchup and Grove. |
| Are alternatives lost? | Actual development paths, counterstrategy costs, reliance on rushing, concentration of winning builds and strategies that remain competitive. |

**Deliverable.** Report the shift in coverage, utilization, cycling and named matchups. Separate large-Creature benefits from rewards for simply acquiring cheap cards. Explain one consequential sequence and a contrasting case. If nobody reaches eight or uses the reward well, state that the second milestone remains unresolved. Decide whether to retain the current conditions for the Plant screen or investigate first.

## RS-03 · What does the second reward add?

FIVE requires a separately validated research variant. Preserve the first permanent reward and suppress only the second, including its expected Buy credit. Verify the actual transition and identity at seven to eight and on subsequent shrinkage. Run FIVE versus OFF for the first reward and BOTH versus FIVE for the second. Comparing BOTH with OFF alone cannot separate them. Report natural reach and remaining rounds alongside targeted near-threshold comparisons. Do not generalize from players who reached eight to all players.

## RS-04 · Can someone exploit the rule?

1. **Rushing.** Explore a race to five, a race to eight, repeated cheap Roots, compact high-quality Plants, dice concentration and unrestricted alternatives. Confirm the behavior actually differs. Run the same strategy contrasts under OFF and BOTH, adding FIVE if available. Identify who benefits from the change and whether a counter requires copying. PG-14 supplies missing adversaries.
2. **Shrinkage.** Record whether retained capacity after losing Plants accelerates access to strong cards. Separate deliberate legal actions, forced Wounds and opponent choices. Compare a matched continuation with the ordinary legal alternative where one exists. Report whether the situation can be assembled intentionally and its cost.
3. **Leader amplification.** Track pre-award position. First-to-five win rate is descriptive because leaders may already be ahead. Where supported, branch the same eligible pre-award position into ordinary award and a labeled research suppression of that particular reward. Specify whether later re-award is prevented and preserve all other consequences. Let later play diverge. If such branching is unavailable, leave the causal claim open.
4. **Confirmation.** Retest discoveries on fresh seeds, opponents and Groves. Report changes in practical counterplay. Repeat consequential findings under RS-17 before extending to multiplayer.

A positive finding should distinguish healthier throughput, a narrow tactic, a broad incentive to rush and a genuine dominant strategy. A rule revision requires a separate designer decision and fresh evidence for affected studies.
