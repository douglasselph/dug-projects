# Named reference players (PG-04)

**21 December 2026 · v39-02 · published reference: `HB-v39-02-C`.** Each approval and archive reason is recorded word for word in the registry. Registry: [`data/players/reference-players.properties`](../../data/players/reference-players.properties). Contract: [DESIGN.md § A player is a recoverable bundle](DESIGN.md#a-player-is-a-recoverable-bundle).

## Entries

| Name | Status | Candidate | Revision | What it is |
|---|---|---|---|---|
| `HB-v39-02-A` | **archive-only** | `8d5305ed…` ([record](evidence/pg04/8d5305ede62654e9ae1527d37447844c75709bb7c1b735e07c81e42bd33387de/)) | `b1fe338c` (same content as `8f9f6384`) | The December Human Baseline characterized on 19 Dec (PG-01). Kept as evidence. Its behavior was corrected on 20 Dec, so the corrected player takes the next letter. |
| `HB-v39-02-B` | **archive-only** (published and archived 21 Dec 2026) | `5fe07931…` ([record](evidence/pg03/5fe0793131ee9b941606929e15d550c8b1f6dc4aed10a61b759fecb108622e0b/)) | `d416d41a` (same content as `74315462`) | The first reference opponent: Human Baseline with the designer-approved corrections of 19–20 Dec (PG-02). Parent `HB-v39-02-A`. Superseded by `HB-v39-02-C`; replays only at `d416d41a`. |
| `HB-v39-02-C` | **published** (21 Dec 2026) | `99f0e0c2…` ([record](evidence/pg05/99f0e0c26dfe0828345f95cd18bf3902fe51e236ed3272eed5066ae41e192ed9/)) | `23d64c87` | `HB-v39-02-B`'s play with per-seat settings support ([PLAYER_SETTINGS.md](PLAYER_SETTINGS.md)); identical games under default settings. Differs from B only in Human Baseline code (55 files changed, 2 added). Parent `HB-v39-02-B`. |
| `HB-v39-02-D` | **published** (21 Dec 2026) | `99f0e0c2…` (C's record) | `23d64c87` | `HB-v39-02-C`'s code with the resource personality `water-mulch-no-sunlight`: the contrasting member of the [initial roster](ROSTER.md). A relative of C (same family), not independent confirmation. Parent `HB-v39-02-C`. |
| `DF-v39-02-A` | **provisional**, experimental only (21 Dec 2026) | `99f0e0c2…` (C's record) + opening profile `63187600…` | `23d64c87` | Dice First opening profile (PG-07b.2): C with +19 pips for a die that raises its dice average and −19 for the first Growth Pop's Plant, before Battle 1 only. Family `human-baseline`, relative of C. Never promoted. See [OPENING_PROFILES.md](OPENING_PROFILES.md). |
| `GF-v39-02-A` | **provisional**, experimental only (21 Dec 2026) | `99f0e0c2…` (C's record) + opening profile `b787c569…` | `23d64c87` | Growth First opening profile (PG-07b.2): C with +9 pips per Plant toward five, before Battle 1 only. Family `human-baseline`, relative of C. Never promoted. See [OPENING_PROFILES.md](OPENING_PROFILES.md). |
| `DF-v39-02-B` | **provisional**, experimental only (21 Dec 2026) | `99f0e0c2…` (C's record) + opening profile `102fe074…` | `23d64c87` | Moderate Dice First (PG-07b.2): C with +6 pips per pip a die lifts the dice average, before Battle 1 only. Superseded as a design by the dice-development weight (v3 profiles); kept as a record. Family `human-baseline`, relative of C. Never promoted. See [OPENING_PROFILES.md](OPENING_PROFILES.md). |
| `DF-v39-02-C` | **provisional**, experimental only (22 Dec 2026) | `99f0e0c2…` (C's record) + opening profile `1920653f…` | `23d64c87` | Dice First for the opening competition (PG-07b.3): C with dice development × 1.10 before Battle 1 only. Accepted by the designer with an exception to criterion B3 (35/40 against 36/40). Family `human-baseline`, relative of C. Never promoted. See [OPENING_PROFILES.md](OPENING_PROFILES.md#designer-decision-weight-110-accepted-22-dec-2026). |
| `LB-v39-02-A` | **published** (21 Dec 2026) | `99f0e0c2…` (C's record) + weights `0df9a31d…` | `23d64c87` | Learned Buy challenger: C's code in every area except Buy, which trained weights (`data/ai/2p/buy-trained-against-HB-v39-02-C.weights`) decide. Held-out 53.40% vs C's 51.70% over 2,000 games (parity within noise). Family `learned-buy`. See [ROSTER.md](ROSTER.md). |

Both: family `human-baseline`, rules v39-02, default weights (`e360c7a2…`), evidence for 2 players.

## How a name loads

`StrategyProfile.named(name, players, allowProvisional = false)` → `ReferencePlayerRegistry.resolve`. On every load it:

1. finds the entry (a repeated field, an unknown field, or one candidate under two names is an error);
2. refuses an archive-only or retired name, pointing at its revision and the replay command; refuses a provisional name unless the caller allows it; refuses a player count outside the record's evidence;
3. refuses a published entry with no recorded approval;
4. checks that the record's `identity.json` hashes to the registered candidate ID;
5. hashes every recorded input in the checkout (all of `src/main`, the build and wrapper files, the four card CSVs, the weights file and the Battle-structure file) and refuses on any change, missing file or file added to `src/main`;
6. returns a profile whose factory builds a fresh Human Baseline director per seat.

The registry and resolver are outside the candidate's inputs (`src/simulation`, `data/players`), so adding a name never changes an existing candidate. Names are written by `bin/human_baseline_candidate.py register` (provisional or archive-only only) and published by `publish NAME --approval "…"`, which records the approval verbatim. Neither runs on its own.

## Evidence

| Check | Result |
|---|---|
| Parity: `HB-v39-02-B` by name vs the unmodified `PlayerDecisionFactory.humanBaseline()`, identical seeds and settings | 6 two-player games (Full and Training × seeds 20261221–23): identical chronicles and summaries |
| Stable original after another candidate is added | `HB-v39-02-B` replays the same game after a descendant entry joins the registry; the descendant (altered weights) is refused |
| Clean reconstruction of `HB-v39-02-B` | `verify --replay` (PG-03): identity matches; pilot game chronicle `c5ff6c4c…` equals the PG-02 fixture |
| Clean reconstruction of `HB-v39-02-A` | `verify --replay` at `b1fe338c`: identity matches; pilot game chronicle `8f846b96…` equals the PG-01 fixture ([report](evidence/pg04/verification-original-2026-12-21.json)) |
| Refusals | unpublished, published without approval, archive-only, unknown, 4 players, reused name, second name for a candidate, altered weights, altered policy file, record not matching its ID: each refused; a name without its rules version refused (`ReferencePlayerRegistryTest`, 12 tests) |

## Limitations

- **Two players only.** The acceptance replay runs Human Baseline at 3 and 4 players, but no fixture or parity check binds the reference there; multiplayer claims wait for PG-15.
- **The original cannot co-play with the corrected player.** It is archive-only: it replays at its own revision, not in the current checkout. Mixed matches need one compatible runtime.
- **Parity is by construction.** The named profile uses the same factory as the unmodified path; the six games show the resolution adds no randomness, wrapper or setting. They are not a strength comparison.
- **Per-seat settings (PG-05, 21 Dec 2026)** are now possible through `PlayerDecisionFactory.humanBaseline(settings)` ([PLAYER_SETTINGS.md](PLAYER_SETTINGS.md)). A registry name still loads with the default settings. The change altered Human Baseline code, so `HB-v39-02-B` no longer loads in the checkout. Its descendant `HB-v39-02-C` (`99f0e0c2…`, revision `23d64c87`) is the published reference. A clean-copy `verify --replay` rebuilt its identity and replayed the pilot game to chronicle `c5ff6c4c…`, B's fixture ([report](evidence/pg05/verification-2026-12-21.json)).
- **The load check reads source and data files from `leaf/`.** It does not inspect compiled classes, so a stale build of changed sources would pass; Gradle rebuilds before running.
- **Known strategic quirks** are in [BASELINE_REVIEW.md](BASELINE_REVIEW.md): the toss-up disagreement, Forget-Me-Not and Root & Scoot covered in Battle only, Cultivation's Buy reach not deducting held Critter worth, chronicles without alternatives or strategy draws.

## Designer decision · 21 Dec 2026

A reference name carries the rules version it was recorded under, not a date: `<family>-<rules>-<letter>`, one letter per player under those rules (A, B, …). So the December original is `HB-v39-02-A` and the corrected player `HB-v39-02-B`. They were first registered under dated names (`HB-2026-12-19-A`, `HB-2026-12-20-A`), never published, and renamed before publication. `register` and the loader refuse a name in any other form (test: *designer naming rule - a reference name carries its rules version and a letter*). Publication of `HB-v39-02-B` approved. Published with `python3 bin/human_baseline_candidate.py publish HB-v39-02-B --approval "Designer approved 21 Dec 2026: publish HB-v39-02-B as the first reference player; names carry the rules version (v39-02) and a letter per player under those rules"`. It resolved by default (`StrategyProfile.named("HB-v39-02-B", 2)`); behavior is unchanged.

Later the same day, per-seat settings changed Human Baseline code without changing play ([PLAYER_SETTINGS.md](PLAYER_SETTINGS.md)). The designer chose to record that code as `HB-v39-02-C`, approved publishing it, and approved archiving `HB-v39-02-B`. Ran `publish HB-v39-02-C --approval "Designer approved 21 Dec 2026: publish HB-v39-02-C as the reference player, replacing HB-v39-02-B"` and `archive HB-v39-02-B --reason "Designer decision 21 Dec 2026: superseded by HB-v39-02-C (identical play under default settings, per-seat settings support); replays only at revision d416d41a"`. `StrategyProfile.named("HB-v39-02-C", 2)` is now the default reference.
