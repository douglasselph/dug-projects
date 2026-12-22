# Dice Refinement · Can Root Awakening make a lean dice pool dominant?

**Future work · PG-14a specialist and RS-15a study · 22 December 2026**  
[Task list](../../TASKS.md) · [Study contracts](STUDIES.md) · [Roster](ROSTER.md) · [Publication](PUBLISHING.md)

This is a design brief for a later IDE session. Keep the current opening comparison, frozen participants and published observations unchanged. Building the player and answering the balance question are separate milestones.

## The designer’s hypothesis

A player may be able to keep rolling strong dice by repeatedly improving weak ones and parking the remaining D4s and D6s on Mulch. Root Awakening could make this practical early enough to win repeatedly. Compost might sustain the plan even when the card is absent. Does an opponent have a reasonable alternative to copying it or denying the card?

**Dice First** changes opening purchases. **Dice Refinement** manages the composition of the dice that will actually come back into Hand throughout the game. A player who buys a D20 but never draws it before the decisive Battle has yet to realize that investment. A player who keeps a D4 off the next refill may improve the opening draw without buying a die.

## PG-14a · Build the specialist

Start from the verified Balanced parent appropriate to the rules edition (currently HB-v39-02-C). Use the same policy in every Grove. Inspect the public market and exploit the card when available. Do not give the policy privileged knowledge of experiment conditions, future rolls or hidden information. Keep it active through all three Battles.

### What to value

Track the dice in Supply, Hand, Discard, Mulch and any other legal location separately. Distinguish total ownership from dice in ordinary circulation and the subset reachable at each decision. Use the engine’s draw and refill order. Forecast the next opening draw, optional draws, die-drawing effects, and capacity to recover after Doom. Keep the normal Hand size and draw rules.

- Favor a compact pool that can support the next three required draws and useful further draws. Five circulating dice is a starting hypothesis when two extra draws are valuable. Allow more for draw effects, imminent losses or uncertain recovery. Test the reserve rather than enforcing a fixed cap.
- Prefer upgrades that remove a weak die from circulation while improving what will be drawn. Add a strong die when it can contribute or restores depth. A second D20 has to justify its cost against a Plant, an upgrade or a mixed purchase.
- Value reachable improvements over inventory averages alone. Charge lost purchasing power, actions, scarce storage, foregone activations and the risk of running short. Preserve valuable Plants and ordinary VP priorities.

### Decisions to implement and observe

| Decision | Intended behavior | Example of a reason to decline |
|---|---|---|
| Acquire Root Awakening, Root_07_01, cost 7 | Seek it early when repeatable upgrades will reach play. Value another copy by likely additional uses. | No usable activation window or a more valuable reachable plan |
| Activate Root Awakening | Evaluate legal targets. A die showing 3 gets two steps, otherwise one. Account for using the new die immediately and its later circulation. | Another target or action does more for this Battle or purchase |
| Compost | Use the Cultivation Round effect to upgrade a legal Hand die. Compare with drawing, playing a Plant or using the other Round effect. | The action costs a critical purchase or the upgrade cannot be made |
| Store on Mulch | Give D4s first preference, then D6s, all else equal. Prefer a small die even when a larger die shows a similarly low face. | Removing it would leave inadequate depth, lose a critical Buy, or displace a stronger storage plan |
| Hold or use Mulch | Keep the weak die parked through a useful refill when legal. Release it when the immediate benefit or need for depth exceeds the future filtering benefit. | Spending as soon as allowed would immediately undo the benefit |
| Doom and recovery | When a legal decision influences the loss, compare sacrificing a weak die with retaining it. Replenish when the remaining pool is fragile. | A low face on a valuable die is not a reason to retire that die |

Follow actual effect availability, stock, activation, timing, support and target rules. A **D4** is a die size. A **3** is a rolled face. Track both. Mulch is temporary storage, an upgrade replaces a die, and Doom is a loss. Never count a parked die as destroyed or assume the player chooses Doom victims freely. Check other legal Mulch sources separately, including discard storage if offered.

### Implementation boundaries

1. Trace the chosen Buy, Main, Support, target and release paths before coding. Start with `PurchaseWorth.kt`, `RootAwakeningBaseline.kt`, `MulchPriority.kt`, `MulchTargetPolicy.kt` and the actual effect handlers. Verify the approved CSVs and rules at implementation time. The existing Mulch score values the stored die’s future roll against the face and purchasing power surrendered. Raising its flat premium alone cannot reverse the ranking of two targets.
2. Reuse per-seat settings and the existing registry. Introduce reusable evaluation components only where current choices cannot express the preference. The opening-only v3 multiplier cannot by itself control later activations, targets and retention. Keep old schemas and their bound files stable. If a new evaluator version is necessary, retain the historical reference and prove parity at neutral settings before comparing descendants.
3. Store numeric preferences in a versioned profile under data/players using the supported registry conventions. Suggested dimensions are reachable dice quality, shortage risk, upgrade opportunity, weak-die storage and retention. Neutral values reproduce the parent. Use one common evaluator for all strengths. No player-name branches, forced purchases or unconditional bonus for a card ID. Give the buyer credit for a future activation only to the extent it is feasible. Avoid counting the same projected improvement twice within one choice.
4. Score the action and choose the target consistently. Compare the projected state after a legal choice with its best feasible alternative. Use exact draw order where known and expected outcomes for uncertainty. Preserve the original strategy and mechanical random streams. Log the reasons a D4 was stored, upgraded, spent or deliberately left alone.
5. Freeze two provisional profiles before evaluation. **Refinement** uses the whole strategy. **Refinement with ordinary Mulch** keeps identical upgrade, Buy and reserve preferences but restores the parent’s Mulch priority, target and release behavior. Confirm that indirect scoring cannot silently reintroduce the special Mulch preference in the control.

### Behavioral acceptance before measuring wins

Use development positions and development seeds only. Include legal and affordable alternatives. Publish the initial state, reasons, selected target, cost and resulting draw order for each example.

- Offer D4, D6 and D12 with comparable low faces and ample depth. Demonstrate D4 storage, then D6 when D4 is unavailable. Repeat with a D4 that completes a valuable purchase and with a dangerously thin pool. Show rational exceptions.
- Compare storing a weak die, spending the token at the first legal moment, and retaining it across a refill. Show where the next draw changes and where the die would not have returned anyway.
- Provide Root Awakening with a die showing 3 and alternatives showing other faces. Verify the upgrade path, actual stock, immediate use, and the next cycle. Include an unavailable upgrade, a spent card and an occasion when Compost is preferable.
- Test an opening with the Root absent, another where the rival takes available copies, a strong pool with surplus dice, and a post-Doom shortage. Verify no illegal action or double counting. Check both seats, independent profiles and deterministic replay.
- Establish behavior thresholds before development runs. Compare opportunities and actual choices against Balanced. Show more weak-die filtering when feasible, meaningful upgrades and continued ability to field dice. Record failures and counterexamples. A profile that never encounters a choice has insufficient coverage. Never select weights by wins.

Close PG-14a only with a reproducible profile, matched examples, neutral and isolation tests, behavior evidence and a frozen experimental roster. Leave RS-15a open.

## RS-15a · Test the conditional exploit

**Primary question.** Does Refinement gain an unusually large and repeatable competitive advantage specifically when Root Awakening is in the Grove? **Mechanism question.** How much does low-die Mulch contribute beyond the same player’s upgrade strategy?

Start with two-player Full and official rules. Use the verified study controls and PG-14a profiles. Keep the ordinary Growth Pop rules constant. The separate Growth Pop experiment may later investigate amplification if justified.

| Comparison | Hold fixed | What it tells us |
|---|---|---|
| Refinement vs Balanced with Root Awakening present and absent | Other eight stacks, opponent, seat rotation, seeds and legal starting quantities | Whether the specialist’s advantage depends on this card slot |
| Refinement vs ordinary-Mulch variant, each against the same rivals | Grove, upgrade preferences, opponents and paired conditions | Incremental contribution of weak-die storage and retention |
| Repeat against Dice First, Growth First and independent credible rivals | Same setup blocks and both seat orders | Whether the result survives opposition beyond the parent family |
| Fresh counterplay and natural Groves | Frozen specialist and held-out seeds | Whether the plan is common, contestable and costly to counter |

### Experimental safeguards

- Construct legal matched Groves. Replace only the cost-7 Root slot with each eligible alternative across multiple backgrounds. Keep stack quantities legal, record replacements and report each separately. A contrast against one weak substitute cannot establish general dominance. Include the fixed first-game Grove as a named case if still legal. It includes Root Awakening in the current source.
- Both seats can buy the card. Record first opportunity, affordability, access, purchases, denial, activation and failure to acquire. Include **every assigned game** in the main comparison. An analysis limited to successful buyers selects for existing advantages.
- Match mechanical and strategy seeds and rotate seats. Check realized starting conditions. Where possible match Round schedules. Record Compost and Mulch opportunities, including their timing relative to Battles. Treat naturally occurring exposure as descriptive. If controlled schedules are later used, verify legality and give them a separate run identity.
- Before evaluation define a practically concerning win-share margin, uncertainty requirement, repeatability across Groves, sample size, stopping rule and counterplay budget. Use an independent evaluation set. Dry-run, estimate cost and follow approval rules before long runs. Report uncertainty at the matched seed and Grove level. Do not count both seats or related policies as independent replications.
- For each opponent compute Refinement win share with the Root minus its win share with a replacement. Repeat for ordinary Mulch. Compare these differences to estimate whether the storage preference matters particularly with the Root. Also report absolute win shares, ties and VP margins. A large improvement from a weak starting point may still leave the specialist uncompetitive.
- Test accessible responses such as contesting the Root, pursuing fast Plant growth or buying larger dice. Report the opportunity cost of denial and whether rivals must copy the plan. Recheck promising results on fresh seeds and Groves. Use RS-17 for multiplayer claims.

### Evidence to retain

Per game and seat record the Grove, profile hashes, seeds, Round opportunities and final result. At each Battle record active and stored dice by size, projected and actual opening draws, missing draws, Doom losses, replenishment, Strike VP and total VP. For each upgrade record source, original size and face, resulting size, immediate use and later availability. For Mulch record legal targets, choice, storage duration, intervening refills, release, and lost Buy options. Separate measured events from estimated alternative draws. Use verified branching for claims about a particular skipped choice.

Publish under the existing research conventions with a concise report, compact CSVs, representative legal replays, counterexamples, provenance and coverage gaps. Preserve old evidence, verify publication and packed handoff, and link results from TASKS and STUDIES. Classify the finding as insufficient coverage, viable alternative, conditional advantage, or credible exploit candidate requiring confirmation. Report which Groves and opponents support the conclusion and which contradict it. No automatic rules change or claim that untested exploits are absent.

## Lead from PG-07b.3: Battle 2

*Kept as a research lead by the designer, 22 December 2026. Not investigated, and not evidence for the hypothesis above.*

In the [opening competition](../../data/research/2p/results/PG-07b/opening-competition/files/REPORT.md), Dice First's better dice did not
last. Its opening draw at Battle 1 averaged +0.10 ± 0.09 pips per die over Human Baseline C in matched games. By Battle 2 that was gone,
and its Strike VP there was 0.96 ± 0.72 lower. This is one of 36 unadjusted intervals, so it may be chance.

A question for PG-14a and RS-15a: do dice bought early stop paying by Battle 2 because weak dice keep returning to Hand, and would
keeping them out change that?
