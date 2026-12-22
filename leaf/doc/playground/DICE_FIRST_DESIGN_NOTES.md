# Dice First: design notes for the designer's review

**21 December 2026 · v39-02 · for offline review; no further implementation until the designer decides.**

These notes cover four things:
- how the reference player (HB-v39-02-C, "Balanced") decides what to buy;
- each Dice First design tried so far, with what it did;
- the variant proposed last, and the decisions still open;
- every player and personality installed so far.

Numbers in pips: the scale on which every Human Baseline choice is made (a die drawn is worth its average roll). Companion record with tests and run details: [OPENING_PROFILES.md](OPENING_PROFILES.md).

---

## 1. How Balanced (C) buys

Every purchase gets a worth in pips. Buy builds every **plan** the hand can pay for: up to two purchases when the hand holds six dice or fewer, otherwise one. It sums the purchases' worths and takes the best plan. Settings come from `data/ai/human-baseline-pip-equivalents.properties`; the rules are in `PurchaseWorth.kt` and `HumanBaselineBuyPlanner.kt`.

- **Close calls.** A plan within 20% of the best plan's worth may be chosen instead, with a chance that tapers to zero at 20% (`buy.close_call_band = 0.20`). At 70 against 60 the split is 78% / 22%. So near-equal options are not always decided the same way.
- **Done.** Done means nothing is worth more than 0 pips.
- **Payment.** It pays with the cheapest sufficient group of dice, never with a spare die, topping up with Bees or Worms at their held worth if needed.

### 1.1 What a die is worth to C

C looks at the dice it will hold in the next Battle (all dice owned: Supply, Hand and Discard). The die's worth does not grow with rounds left. It is the sum of three parts:

| Part | Rule | Setting |
|---|---|---|
| **Lift** | 9 pips × (the die's average roll − the average roll of the dice owned). Negative for a die below the average | `buy.die_per_lift_pip = 9` |
| **Catch-up** | For a die that raises the average, while that average is below **5.5**: 9 pips × (5.5 − the average) | `buy.die_per_pip_below_target = 9`, `buy.die_target_average = 5.5` |
| **Short of dice** | While owning fewer than 5 dice: 8 pips × the die's average roll | `buy.dice_minimum = 5`, `buy.die_short_per_pip = 8` |

With one Battle left, everything is halved (`buy.die_last_battle_share = 0.5`).

Average rolls: D4 2.5, D6 3.5, D8 4.5, D10 5.5, D12 6.5, D20 10.5.

**Worked example: the starting dice** (three D4 and three D6, average 3.0):

| Die (cost) | Lift | Catch-up | Worth |
|---|---:|---:|---:|
| D6 (6) | 9 × 0.5 = 4.5 | 9 × 2.5 = 22.5 | **27.0** |
| D8 (8) | 13.5 | 22.5 | **36.0** |
| D10 (10) | 22.5 | 22.5 | **45.0** |
| D12 (12) | 31.5 | 22.5 | **54.0** |
| D20 (20) | 67.5 | 22.5 | **90.0** |

Things to notice:
- **Catch-up is the same for every die** that raises the average. That is why, from the starting dice, **two D6 (52.7) are worth almost as much as one D12 (54.0)**: the second D6 is judged against the new average 3.07 and adds 25.7.
- **Catch-up shrinks as the dice improve.** After a D12 (average 3.5) it is 18; after a D12 and a D20 (about 4.4) it is about 10; it reaches 0 at an average of 5.5. This is C's "the more dice you have, the less you buy more": its trigger point is 5.5.
- **Lift is what makes big dice worth more than small ones.** It also shrinks as the average rises: a second D20 lifts less than the first.

### 1.2 What a Plant is worth to C

| Part | Rule | Setting |
|---|---|---|
| **VP** | Its VP × 5 pips (× 12 in the last Cultivation round) | `vp = 5`, `vp.last_cultivation_round = 12` |
| **Effect** | Gain per use × 0.4 uses per round × rounds left. The gain is measured by playing the card's effect over 12 typical hands of your own dice. Rounds left: Cultivation rounds after this one, plus each Battle counted 1.25 | `buy.plant_uses_per_round = 0.4`, `buy.battle_round_factor = 1.25` |
| **Synergy** | The change it makes to your other Plants' gains and VP | — |
| **Growth Pop** | If this Plant makes the 5th (or 8th) and that Pop is not yet earned: the Plants' typical gain × rounds left × 0.5 | `buy.growth_pop_use_share = 0.5` |

On round 2, rounds left = 5 Cultivation rounds after this one + 3 Battles × 1.25 = 8.75, so a Plant expects 3.5 uses. A Plant is worth most early, and the Pop is worth most early.

Example positions (round 2, the starting dice, 12 to spend; designer scenarios A and E):
- Root Four More + Root Awakening: **72.8**
- D12: **54.0**
- Vine's the Limit: **45.9** (scenario A; it needs a Root to graft onto)

**C picks the two Roots.** Your scenarios A and E only compare pairs (a D12 beats Vine's the Limit; two Roots beat a D12), and C honors both.

### 1.3 What C actually did before Battle 1

Per game, average of 40 player-games each. Two separate sets of games: the PG-07 challenge and this task's development games (seeds 280000+).

| | PG-07 | Development |
|---|---:|---:|
| Dice bought | 1.77 | 1.83 |
| Plants bought | 3.35 | 3.10 |
| Average roll of dice owned at Battle 1 | 3.78 | 3.87 |
| First Growth Pop before Battle 1 | 12 / 40 | 12 / 40 |

---

## 2. The Dice First designs so far

Every profile is **C plus one adjustment to purchase worth, used only in Cultivation before the first Battle**. From Battle 1 on it buys exactly as C does. Nothing else changes: Battle, Plant use, resources, information, the rules. The adjustment is added beside C's worths, so it is a preference, never a rule. A purchase C values much more still wins, and nothing is forced or removed.

The 60 development games are the same for every check: 10 seed pairs × 2 seat orders × 3 matchups. Wins are never used to choose settings.

### 2.1 Dice First A (`DF-v39-02-A`, registered, provisional): too extreme

- +19 pips for **any die that raises the dice average**, D6 included.
- −19 pips for the **Plant that would earn the first Growth Pop** (the fifth Plant).
- **Calibration:** 19 is the smallest whole number that makes a D12 beat Root Awakening + Root Four More in scenario E (54 + 19 = 73 against 72.8).

**What went wrong.** The bonus is per die, so two cheap dice collect it twice. From the starting dice two D6 (52.7 + 38 = 90.7) beat a D12 (73) and everything else. It nearly always bought dice.

| Before Battle 1 (development games) | C | Dice First A |
|---|---:|---:|
| Dice bought | 1.83 | 3.98 |
| Plants bought | 3.10 | 0.90 |
| Games with **no Plant at all** | 3 | **19** |
| First Pop never earned | 1 | 7 |

### 2.2 Dice First B (`DF-v39-02-B`, registered, provisional): still too dice-heavy

- 6 pips × (the die's average roll − the dice average), **no Plant penalty**. From the starting dice: D6 +3, D8 +9, D10 +15, D12 +21, **D20 +45**.
- **Calibration:** 6 is the smallest whole number that makes a D12 beat the two Roots in scenario E (54 + 21 = 75 against 72.8).

**What went wrong.** Scaling by lift fixed the two-D6 problem but rewarded the biggest dice most.
- A D20 got about +43 pips. It bought 27 D20 and 35 D12 before Battle 1; C bought 12 and 13.
- A D20 costs a whole 20-point hand, so purchases fell from 4.95 to 4.17 a game, and the missing purchases were Plants.

| Before Battle 1 (development games) | C | Dice First B |
|---|---:|---:|
| Dice bought | 1.83 | 2.83 |
| Plants bought | 3.13 | 1.35 |
| Games with no Plant after round 3 | 3 | **14** |
| First Pop before Battle 1 | 12 | 2 |
| Average roll of dice owned | 3.89 | 4.31 |

Criterion B3 (a Plant in at least 36 of 40 games, at least 2.0 Plants) failed: 26 of 40, 1.35.

### 2.3 Tried on paper only: moving C's trigger point

**Idea (designer):** a dice-heavy player is C with the point where dice stop mattering moved up, by raising C's catch-up target of 5.5. Tested only on fixed positions, never in games.

| Your example | C | Trigger 6.5 | Trigger 7.0 and above |
|---|---|---|---|
| 12 to spend, starting dice | Two Roots | Two Roots | **Two D6** |
| 15 to spend, already own a D12 | Two Roots | **A Plant + a D10** | A Plant + a D10 |
| 20 to spend, already own a D20 | Two Root Loot | Plants | Plants (up to 7.5) |

**Why it falls short.** It matches "already have nice dice, buy a Plant" and "less likely to buy a second D20". But it never gives "12 to spend → D12": catch-up is paid equally to every die, so moving the trigger makes two D6 win before it makes a D12 win.

### 2.4 Proposed last: capped lift bonus (not built)

- 6 pips × the die's lift, but **no die gets more than a D12 gets from the starting dice: 21 pips**. From the starting dice: D6 +3, D8 +9, D10 +15, D12 +21, D20 +21.
- Optionally the bonus stops once the dice average reaches a chosen level ("once you have nice dice"): 4.0, 4.5 or 5.5 were offered.
- Plants are valued as C values them.

On fixed positions (close-call band 0):

| Example | C | Capped Dice First |
|---|---|---|
| 1. 12 to spend, starting dice | Two Roots (72.8) | **D12** (75.0) |
| 2. 15 to spend, already own a D12 | Two Roots | **Root Four More + D10** (76.6 against 72.8) |
| 3. 20 to spend, starting dice | Root Awakening + Vine's the Limit (96.7) | **D12 + Root Awakening** (117.1) |
| 4. 20 to spend, already own a D20 | Two Root Loot (92.5) | Two Root Loot (92.5; a second D20 91.7 is a close call, chosen sometimes) |
| 5. 8 to spend, one Plant | Root Awakening (44.1) | D8 (45.0; close call) |
| 6. 9 to spend, four Plants, the fifth earns the Pop | Root Awakening (64.4) | **Root Awakening**: the Pop's Plant beats a D8 at 45.0 |

It never prefers two D6 to a D12. The stopping level made no difference in these positions, because none of them reaches an average of 4.5. In games it would end the preference after roughly a D12 and a D20.

**Not yet known:** how this behaves over whole games. That would be measured on the same 60 development games against criteria written down first.

---

## 3. The Dice First player being designed

In the designer's words (21 Dec):
> "First you prioritize making sure you got some dice to work with before you have plant cards. But if you have those nice dice then it's okay to get a plant card. It's not that you always buy dice whenever you get the chance … Also that means upgrading dice when you get the chance … Once you have a D20, you would less likely buy a second one. It's as if the more you get your dice the less likely you will buy more … A dice heavy strategy means this type of trigger point is just moved a bit."

Restated as checkable behavior, before the first Battle:
1. **Dice before cards while the dice are weak.** From the starting dice with 12 to spend, a D12 rather than any card or cards.
2. **Diminishing want.** Each good die bought makes the next die less wanted. A second D20 is unlikely.
3. **Then Plants.** With nice dice and money to spare (15 to spend, a D12 already owned), a Plant is fine, often alongside a die.
4. **Upgrades.** Upgrade dice when the chance comes. (Upgrades come from Plant effects and are not part of Buy. None of the designs so far changes how upgrades are chosen; see the open questions.)
5. **Moderate, not extreme.** Plants still bought before Battle 1 in most games; the first Pop deferred, typically to between Battles 1 and 2.
6. **After Battle 1:** C's buying, so Plants catch up in rounds 5–6.

### Balancing points the designer can set

| Lever | Current / proposed | Effect of raising it |
|---|---|---|
| Lift bonus per pip | 6 (A: flat 19; B: 6 uncapped) | Bigger dice wanted more strongly |
| Cap on the bonus | none in B; proposed 21 pips (a D12 from the starting dice) | A higher cap lets D20s dominate again |
| Stopping level (dice average) | none in B; offered 4.0 / 4.5 / 5.5 | A higher level keeps buying dice longer |
| C's own catch-up target | 5.5 (C, unchanged) | Moving it for Dice First pays every die equally (favors cheap dice) |
| Fifth-Plant penalty | A: −19; B and proposed: none | Defers the first Pop harder |
| Calibration scenario | E: D12 against two Roots | A different scenario of yours gives a different strength |

Behavioral targets used so far (all set before the games):
- **Dice First:** ≥ 0.5 more dice than C before Battle 1, better dice, and the first Pop before Battle 1 at least 10 points rarer than C's.
- **Moderation:** a Plant in ≥ 36 of 40 games, ≥ 2.0 Plants before Battle 1.

---

## 4. Open questions for the designer

1. Should the Dice First bonus scale with die size (lift), be capped at a D12's value, or both? And should it stop at a dice average, and at which?
2. Is "12 to spend from the starting dice → D12 over two Roots" the right calibration? Your earlier scenario E says C prefers the two Roots, so Dice First must override C there by about 19 pips.
3. Should two D6 ever count as dice development, or only dice of D8 and up?
4. Upgrades: should Dice First also prefer Plant effects that upgrade dice (for example Root Awakening, "upgrade 1 die by 2 steps"), or upgrade choices inside effects? Today it values them exactly as C.
5. Are the moderation targets right: a Plant in 36 of 40 games, 2.0 Plants before Battle 1?
6. Should Dice First keep avoiding the fifth Plant before Battle 1 (A did, B does not)?

---

## 5. All players and personalities installed

### 5.1 Registered players

Registry: `data/players/reference-players.properties`. Every one is built on the same Human Baseline code record (`99f0e0c2…`), except the two archived parents.

| Name | Status | What it is | How it plays |
|---|---|---|---|
| `HB-v39-02-A` | archive-only | The December Human Baseline (PG-01) | Replays only at its own revision; superseded by B's corrections |
| `HB-v39-02-B` | archive-only | A with the designer-approved corrections of 19–20 Dec | Replays only at `d416d41a`; identical play to C |
| `HB-v39-02-C` | **published**: the reference, "Balanced" | B's play with per-seat settings support | Section 1. Neutral resources |
| `HB-v39-02-D` | **published** | C with the resource personality `water-mulch-no-sunlight` | Buys as C; in Cultivation it likes Water and Mulch (aims for 2 each) and tends to avoid Sunlight. PG-07: 1.62 dice / 3.42 Plants before Battle 1, first Pop early 10/40 |
| `LB-v39-02-A` | **published** | C in every area except Buy, which trained weights decide (20 generations × 16 candidates × 40 games against C) | The **Plant-heavy extreme**. PG-07: 0.4 dice and 4.7 Plants before Battle 1, no die bought before Battle 1 in 28/40 games, first Pop early 23/40; ended 13/40 games with no dice bought. Held-out 53.4% against C's 51.7% (parity within noise) |
| `DF-v39-02-A` | provisional, experimental only | Dice First A (section 2.1) | The **dice-heavy extreme** |
| `DF-v39-02-B` | provisional, experimental only | Dice First B (section 2.2) | Dice-heavy, milder than A; big dice favored |
| `GF-v39-02-A` | provisional, experimental only | Growth First: C + 9 pips per Plant while under five, before Battle 1 | The moderate Plant profile. Development games: 4.15 Plants and 1.15 dice before Battle 1, a die bought in 35/40, first Pop early 21–22/40 (C 12) |

**Rosters**
- `frozen-v39-02` (frozen): C, D, LB-A, plus Mechanical Control as a diagnostic.
- `opening-v39-02` (experimental): C, DF-A, GF-A.
- `opening-moderate-v39-02` (experimental): C, DF-B, GF-A.
- Experimental rosters may hold provisional profiles, which are never promoted by playing in them.

### 5.2 Resource personalities available (not players by themselves)

These are soft preferences for Water, Sunlight and Mulch in Cultivation resource choices: a liked resource is sought up to a soft target, an avoided one passed over. Buy, Battle, Support spending and Plant effects are unchanged. Defined in `ResourcePersonality.kt`.

| Id | Water | Sunlight | Mulch | Registered as |
|---|---|---|---|---|
| `neutral` | — | — | — | C (default) |
| `water-keeper` | like, aim 2 | — | — | not registered |
| `battle-preparer` | — | like, aim 2 | like, aim 2 | not registered |
| `water-mulch-no-sunlight` | like, aim 2 | avoid, aim 0 | like, aim 2 | `HB-v39-02-D` |

### 5.3 Other players

- **Mechanical Control:** a deterministic engine control, kept outside competitive results (a diagnostic in `frozen-v39-02`).
- **Planned Baseline** (`StrategyProfile.plannedBaseline`): a research tool that layers an exact Plant-acquisition plan onto C's Buy through the same purchase-worth hook the opening profiles use. Not registered.

---

## 6. State of the work

- Built, tested and recorded: Dice First A, Dice First B, Growth First A and both experimental rosters. See [OPENING_PROFILES.md](OPENING_PROFILES.md) and TASKS.md.
- Not built: the trigger-point variant (2.3) and the capped variant (2.4). Their numbers come from fixed-position probes only.
- Nothing is published, and nothing is committed.
- PG-07b.2 stays open until the designer settles the Dice First design. PG-07b.3 (the 300-game competition) waits for that.
