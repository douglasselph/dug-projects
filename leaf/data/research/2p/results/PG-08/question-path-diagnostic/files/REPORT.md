# PG-08 · Does the question path work?

**22 December 2026 · v39-02 · two-player Full · diagnostic, not a balance study.**

**Yes, for two-player Buy questions with named players.** A known change to one card reached the engine, showed up in that
card's own measurements, and arrived in the paired report. It appeared on the treated seat and nowhere else. The path also
showed what it cannot do yet: this run's trained buyers are far too weak to judge a card.

## What ran

- **Card:** Root Four More, on the first-game Grove (the PG-09 pilot Grove).
- **Players:** roster `frozen-v39-02`. The question trains two Buy policies. `HB-v39-02-C` plays their other decisions and is
  the training opponent. `HB-v39-02-D` and `LB-v39-02-A` are held out: training never meets them.
- **Games:** 24 training games, then 140 held-out games under each of five conditions (20 per matchup): the official card and
  four controls that replace its effect on one seat. Same seeds and seats in every condition.

## 1. Did the change arrive?

All four controls were detected. Every game without the treated seat was identical, row for row (60 games per control).

| Effect on the treated seat | Activations (80 games) | What it produced |
|---|---:|---|
| Official: raise 1 pip, four times | 787 | 2,881 pips raised |
| No effect | 8 | nothing |
| Gain 20 VP | 1,424 | 28,480 VP, exactly 20 each |
| Raise a die by 20 | 815 | 3,912 pips raised |
| Draw four dice | 510 | 1,104 dice drawn |

The counts of activations move because the player sees the changed effect and chooses again. "No effect" is mostly detected
because the player stops using the card.

## 2. Did it change results?

A separate question, with a different answer for each control. Win-share change for the treated seat, 20 games per opponent:

| Control | vs unrestricted buyer | vs `HB-v39-02-C` | vs `HB-v39-02-D` | vs `LB-v39-02-A` |
|---|---:|---:|---:|---:|
| No effect | −0.05 ± 0.32 | +0.03 ± 0.16 | 0.00 ± 0.26 | −0.15 ± 0.17 |
| Gain 20 VP | **+0.45 ± 0.24** | **+0.95 ± 0.10** | **+0.85 ± 0.17** | **+0.85 ± 0.17** |
| Raise a die by 20 | 0.00 ± 0.21 | 0.00 ± 0.15 | 0.00 ± 0.26 | 0.00 ± 0.26 |
| Draw four dice | +0.25 ± 0.30 | **+0.55 ± 0.28** | **+0.40 ± 0.28** | +0.30 ± 0.34 |

Bold: the approximate 95% interval excludes zero. There are 64 such intervals in [tables.md](tables.md), unadjusted.

**The raise control is the useful example.** It was clearly detected and moved no result. For this card it is also a weak
contrast: the official effect already raises up to 4 pips, and a die cannot pass its top face, so "+20" gave only 36% more pips.

## 3. What this does not show

- **Nothing about Root Four More's balance.** One generation of training gives poor buyers: they won 5–15% against the three
  named players. With so little left to lose, removing the card's effect can hardly show in win share.
- "No change shown" means 20 games could not show one. It does not mean the effect is worthless.
- `HB-v39-02-D` is a relative of `HB-v39-02-C`, and `LB-v39-02-A` shares all its decisions but Buy. They are not independent
  confirmations of each other.

## Other checks

- **Refusals:** an incompatible companion, a missing negative control, a missing positive control, an experimental roster and a
  three-player question were each refused before any process started or file was written ([refusals.txt](refusals.txt)).
- **Resume:** a repeated run skipped every finished phase and left all evidence unchanged.
- **Schema v1:** 27 of 27 result files identical before and after the change ([v1-unchanged.txt](v1-unchanged.txt)).
- **Adapted search and countersearch** also ran to the end with the named roster
  ([manifest](adapted-countersearch-manifest.json)). Plumbing only: their results are not interpreted here.
- **Provenance:** run from a working tree with uncommitted changes on top of `90c2708b`. `manifest.json` and
  `question-plan.json` record hashes of the source and inputs, which identify it.

## Files

`question.json` the question · `question-plan.json` resolved plan, roles and seeds · `manifest.json`, `run-identity.txt` run
identity · `holdout-*.tsv` every held-out game and seat · `report-*.json`, `tables.md` detection and outcome tables ·
`*-champion.weights` the two trained buyers · [RAW_ARCHIVE.md](RAW_ARCHIVE.md) where the full output is kept.

Reproduce, from `leaf/`:

```bash
Q=doc/research/experiments/card-balance/questions/pg08-root-four-more-diagnostic.json
python3 bin/plant_question $Q --roles
for c in RESEARCH_NO_EFFECT RESEARCH_GAIN_TWENTY_VP RESEARCH_RAISE_DIE_PLUS_20 RESEARCH_DRAW_FOUR_DICE; do
  python3 bin/plant_question_pair.py $Q --run --control $c
done
```
