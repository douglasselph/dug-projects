# PG-07a: observational diagnostics of the PG-07 round robin

**Scope.** These are exploratory observations of one small competition that had already been played. It covers 60 games on roster `frozen-v39-02`: 10 seed pairs, each played in both seat orders, in three matchups (the source is `output/playground/pg07-a`). The identical rerun `pg07-b` is not counted again. Nothing was retrained, tuned or changed. Every number below is a measurement. Sentences marked *possible explanation* are hypotheses for later study. They are not findings. This report makes no balance verdict and recommends no rule change.

Measured tables: [measured-tables.md](measured-tables.md). Definitions: [measurement-definitions.md](measurement-definitions.md). Per-game data: the CSV files listed in [provenance.md](provenance.md).

## Replay validation

- All 60 games were replayed in one JVM from the run's recorded roster, schedule and seeds. Each replay matched its recorded row: players, seats, both seeds, both scores, rounds and winner. No game was excluded. See `replay-verification.csv`.
- **Observation does not change play.** It reads the finished game's structured chronicle and adds nothing to the game.
  - The replayed chronicles of games 0 and 59 are byte-identical to the ones published with PG-07.
  - A test plays a game, observes it and plays it again in the same session. Both runs produce equal chronicles and results.
- The Plant counts built from Graft and Snip events agree with every end-of-round snapshot in all 60 games.
- **Identical games.** Games 8 = 10 and 9 = 11 played out move for move the same, with only the Human Baseline player's name changed. Seed pair 1 gave `HB-v39-02-C` and its relative `HB-v39-02-D` the same decisions throughout. So 4 of the learned player's 40 games are 2 observations, and its wins in games 9 and 11 are one game counted twice.

## Growth Pops

Denominators: 120 player-games in 60 games.

- **Acquisition.** Every player reached 5 Plants and so earned the first Pop (120/120). 101/120 also earned the second, at 8 Plants. In 45/120 the first Pop came before Battle 1, which is the round 3 snapshot.
  - `HB-v39-02-C`: 12/40.
  - `HB-v39-02-D`: 10/40.
  - `LB-v39-02-A`: 23/40.
- **Use.** 729 uses: 365 in Cultivation, 364 in Battle. By Pop: 529 of the first Pop (5 Plants) and 200 of the second (8 Plants).
  - Battle rounds: 87% of the pop-rounds a player owned were used.
  - Cultivation rounds: 51% of owned pop-rounds were used. The Support decision listed a Pop as legal in 68% of owned Cultivation pop-rounds, and the Pop was used in 76% of those.
  - Battle offers are not recorded, so Battle has no legal-opportunity measure.
- **Share of Plant activity.** Growth Pops caused 40% of all Plant activations: 729 of 1,830. Main actions caused 795 (43%), and Plant effects activating another Plant caused 306 (17%). That is 0.92 Pop activations per main-action activation.
- **Targets.** The most Pop-activated Plants were:
  - Flower_11_01 Alluring Nectar: 80;
  - Root_05_01: 74;
  - Root_07_01: 69;
  - Vine_11_04: 60.
- **Timing.** Use rises through the game. The most uses fall in the final Battle (round 10), and uses in rounds 7–10 far outnumber those in rounds 3–6.
- **Against the purchase assumption.** `buy.growth_pop_use_share` is 0.5. From its award to game end, a Pop was used in 65% of rounds (C 0.70, D 0.67, LB 0.59). A higher observed use than assumed says nothing about the value of each use.
- **Below a milestone.** 7 of 729 uses came after a Snip had taken the Creature below that Pop's milestone, in 6 player-games. Pops stayed owned, as the rules say.
- **Support limit.** The Swish Round card lifted the Support limit in only 2 of 360 player-Battles. Pop uses averaged about 1.0 per player per Battle, against about 3.8 other Supports.
- **Winning.**
  - **Pooled over all games.** The player who used more Pops won 31 of 55 games. The player who reached 5 Plants first won half of the 42 games where one was earlier. These pooled figures mix in the learned player, which develops early and loses (below).
  - **Between the two Human Baseline players (C vs D, 20 games).**
    - Reaching 5 first: the earlier player won 11 of 16 games.
    - Reaching 8 first: the earlier player won 6 of 9. When only one player reached 8, that player won 6 of 8.
    - More Pop uses: the player who used more won 12 of 19.
  - These samples are small and C and D are relatives. They are associations: a stronger position produces both more Plants and more wins.
- **Early Pops and dice.** A player whose first Pop came before Battle 1 entered Battle 1 with fewer dice, within each player:
  - C: 6.3 dice against 8.4;
  - D: 6.3 against 8.1;
  - LB: 6.1 against 6.8.

  The same player-games bought more inexpensive Roots (cost ≤ 7: 4.1–4.7 against 2.8–3.1) and spent more on Plants. Within C and D, the early-Pop games won slightly more often (0.75 against 0.68; 0.80 against 0.63, n = 10–30).

## Why the learned buyer `LB-v39-02-A` did poorly

**Measured.** All figures compare LB with its opponents in the same 40 games.

1. **LB almost never buys dice.** 0.6 die purchases a game against 3.4. Die spend 3.6 against 46.1. Plant spend is the same (91.0 against 90.6), with the same number of Plants and the same mean printed cost.
2. **Its dice pool shrinks through the game.**

   | Before Battle | LB dice (mean size) | Opponent dice (mean size) |
   |---|---|---|
   | 1 | 6.4 (d5.7) | 7.7 (d6.5) |
   | 2 | 4.5 (d7.2) | 7.0 (d8.7) |
   | 3 | 2.6 (d9.5) | 6.4 (d11.3) |

   Doom removed 5.7 LB dice a game, and LB replaced almost none. LB finished 13 of 40 games with no dice at all. No Human Baseline player ever did.
3. **It builds Plants faster early.** 4.7 Plants before Battle 1 against 3.4, and 7.5 before Battle 2 against 6.5. It is level by Battle 3: 10.1 against 10.0. It reached 5 Plants earlier: round 3.9 against 5.1.
4. **Its Plant mix differs.** Vines 5.5, Roots 4.1, Flowers 0.8, against the Human Baselines' 3.3 / 3.9 / 3.0. 24 of its 40 games had no Flower at all. Its most-bought cards are Vine_11_04 and Root_07_04. The Human Baselines' most-bought are Flower_11_01 and the D20.
5. **It falls behind in every Battle, by more each time.** VP gained in Battles 1, 2 and 3: 2.7, 3.3, 2.2 against 3.9, 6.3, 9.1. It won 2.75 of 9 Strikes against 5.9. The VP gap grows: −1.3 after Battle 1, −4.3 after Battle 2, −11.1 at the end.
   - In 17 games it was behind from Battle 1 to the end, in 10 from Battle 2, in 6 only after Battle 3.
   - End-game Plant VP is close: 20.8 against 22.8. The gap is Strike VP: 7.9 against 17.4.
6. **Its Growth Pop use is ordinary.** 6.3 uses a game against 6.1, with Pops earned earlier. Its share of owned pop-rounds used is a little lower (45% in Cultivation against 54–57%).
7. **Recovery.** It took a similar number of Snips (0.35 against 0.25). Its Doom losses were heavier relative to its pool, and it did not replace them.
8. **In its wins** (games 9 = 11, 50, 53 and 58), it entered Battle 3 with 3–5 dice, against a typical 2–3. Its Battle 3 VP rose with the dice it held: 1.0–1.4 with 1–2 dice, about 3 with 3–4 dice (n = 4–14 each).

**Possible explanations (hypotheses, not findings).**

- The learned Buy policy may value Plants over dice so heavily that its Battle pool runs out. Fewer and smaller dice would then lose Strikes, and Strikes are where the VP gap opens.
- The learned buyer was at parity (53.4%) in its held-out evaluation. That evaluation used the fixed first-game Grove it trained on. The challenge draws each game's Grove from the seed. A policy tuned to one Grove's Plants may misjudge dice against others. The Grove is not summarized in this report, so this is untested.
- Its Flower avoidance may come from the same training Grove. It may also leave it without Flower_11_01, the Human Baselines' most-bought and most-activated card.

## Representative games

Chronicles are in `chronicles/`. Any game can be replayed with `bin/playground_challenge replay --out output/playground/pg07-a --game N`.

| Example | Game | Seats | VP |
|---|---:|---|---|
| Largest learned-player victory | 50 | LB / D | 57–29 |
| Largest learned-player defeat (LB has 2 dice after Battle 1, none at the end) | 2 | C / LB | 62–22 |
| Early first Growth Pop, then defeat (D, margin −27) | 7 | D / C | 25–52 |
| Winner with fewer Growth Pop uses (D: 2 against 8) | 47 | LB / D | 27–36 |
| Close C vs D game (margin 3; also published with PG-07) | 0 | C / D | 35–38 |
| Growth Pop used below its milestone after Snips (D, Creature at 3 in round 8) | 6 | C / D | 29–33 |
| Most Growth Pop uses in one game (D: 12) | 13 | D / C | 44–35 |
| Identical games (C and D swapped) | 9 = 11 | LB / C, LB / D | 50–36 |

## Anomalies and surprises

- Games 8 = 10 and 9 = 11 are identical: C and D made the same choices throughout seed pair 1. Their personalities differ only in Water, Mulch and Sunlight choices, which did not come up differently there.
- LB ended 13 of 40 games with no dice.
- No player failed to reach 5 Plants. The first Pop is universal in this format, so "has a Growth Pop" does not separate players. Timing and use do.
- Swish lifted the Support limit only twice, so the exceptional-limit path has almost no observations here.
- Every Plant activation was classified as main-action, Growth Pop or chained. None was unattributed.

## Not measured

- Ready, Spent and Dormant Plant states: not in the chronicle.
- Legal Growth Pop opportunities in Battle.
- Whether a Pop's Support displaced another useful Support.
- Water acquired: only holdings and uses are measured.
- The Grove of each game.

## Statistical limits

- 60 games, which is 20 per matchup and 10 seed pairs per matchup. Seed pairs are the paired units.
- C and D are relatives, and two of the LB game pairs are duplicates.
- Player-level averages pool two matchups, 20 games each. Within-player splits have n = 10–30.
- No intervals are given for the descriptive splits. None of them is a test, and none supports a causal claim.

## Hypotheses for later study (not started)

1. Growth Pops change development timing. This needs the formal Growth Pops on/off comparison planned in `GROWTH_POPS.md`, on seed pairs.
2. The learned buyer's weakness is its dice-versus-Plants Buy balance. Test it by evaluating the learned buyer on drawn Groves against the first-game Grove, with the Grove recorded per game.
3. Early 5-Plant development trades dice for Plants and still wins between Human Baselines. Test it within one player, on paired seeds, with intervals.
4. Cultivation Pop use (about half of owned rounds) is limited by legal opportunity rather than choice. To test it, log Battle Support offers or decision alternatives.
