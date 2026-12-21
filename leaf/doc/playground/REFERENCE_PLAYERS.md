# Named reference players (PG-04)

**21 December 2026 · v39-02 · for designer review.** Nothing is published until the designer approves it. Registry: [`data/players/reference-players.properties`](../../data/players/reference-players.properties). Contract: [DESIGN.md § A player is a recoverable bundle](DESIGN.md#a-player-is-a-recoverable-bundle).

## Entries

| Name | Status | Candidate | Revision | What it is |
|---|---|---|---|---|
| `HB-2026-12-19-A` | **archive-only** | `8d5305ed…` ([record](evidence/pg04/8d5305ede62654e9ae1527d37447844c75709bb7c1b735e07c81e42bd33387de/)) | `b1fe338c` (same content as `8f9f6384`) | The December Human Baseline characterized on 19 Dec (PG-01), the name reserved for it. Kept as evidence. Its behavior was corrected on 20 Dec, so the name is not used for the corrected player. |
| `HB-2026-12-20-A` | **provisional** (proposed name) | `5fe07931…` ([record](evidence/pg03/5fe0793131ee9b941606929e15d550c8b1f6dc4aed10a61b759fecb108622e0b/)) | `d416d41a` (same content as `74315462`) | The first reference opponent: Human Baseline with the designer-approved corrections of 19–20 Dec (PG-02). Parent `HB-2026-12-19-A`. |

Both: family `human-baseline`, rules v39-02, default weights (`e360c7a2…`), evidence for 2 players.

## How a name loads

`StrategyProfile.named(name, players, allowProvisional = false)` → `ReferencePlayerRegistry.resolve`. On every load it:

1. finds the entry (a repeated field, an unknown field, or one candidate under two names is an error);
2. refuses an archive-only or retired name, pointing at its revision and the replay command; refuses a provisional name unless the caller allows it; refuses a player count outside the record's evidence;
3. checks that the record's `identity.json` hashes to the registered candidate ID;
4. hashes every recorded input in the checkout (all of `src/main`, the build and wrapper files, the four card CSVs, the weights file and the Battle-structure file) and refuses on any change, missing file or file added to `src/main`;
5. returns a profile whose factory builds a fresh Human Baseline director per seat.

The registry and resolver are outside the candidate's inputs (`src/simulation`, `data/players`), so adding a name never changes an existing candidate. Names are written by `bin/human_baseline_candidate.py register` (provisional or archive-only only) and published by `publish NAME --approval "…"`, which records the approval verbatim. Neither runs on its own.

## Evidence

| Check | Result |
|---|---|
| Parity: `HB-2026-12-20-A` by name vs the unmodified `PlayerDecisionFactory.humanBaseline()`, identical seeds and settings | 6 two-player games (Full and Training × seeds 20261221–23): identical chronicles and summaries |
| Stable original after another candidate is added | `HB-2026-12-20-A` replays the same game after a descendant entry joins the registry; the descendant (altered weights) is refused |
| Clean reconstruction of `HB-2026-12-20-A` | `verify --replay` (PG-03): identity matches; pilot game chronicle `c5ff6c4c…` equals the PG-02 fixture |
| Clean reconstruction of `HB-2026-12-19-A` | `verify --replay` at `b1fe338c`: identity matches; pilot game chronicle `8f846b96…` equals the PG-01 fixture ([report](evidence/pg04/verification-original-2026-12-21.json)) |
| Refusals | unpublished, archive-only, unknown, 4 players, reused name, second name for a candidate, altered weights, altered policy file, record not matching its ID: each refused (`ReferencePlayerRegistryTest`, 10 tests) |

## Limitations

- **Two players only.** The acceptance replay runs Human Baseline at 3 and 4 players, but no fixture or parity check binds the reference there; multiplayer claims wait for PG-15.
- **The original cannot co-play with the corrected player.** It is archive-only: it replays at its own revision, not in the current checkout. Mixed matches need one compatible runtime.
- **Parity is by construction.** The named profile uses the same factory as the unmodified path; the six games show the resolution adds no randomness, wrapper or setting. They are not a strength comparison.
- **Settings per seat are not isolated** (PG-05). Both seats must use the default weights, policy and personality; the registry has no way to give one seat different settings.
- **The load check reads source and data files from `leaf/`.** It does not inspect compiled classes, so a stale build of changed sources would pass; Gradle rebuilds before running.
- **Known strategic quirks** are in [BASELINE_REVIEW.md](BASELINE_REVIEW.md): the toss-up disagreement, Forget-Me-Not and Root & Scoot covered in Battle only, Cultivation's Buy reach not deducting held Critter worth, chronicles without alternatives or strategy draws.

## For the designer

1. Is `HB-2026-12-20-A` the right name for the first reference, with `HB-2026-12-19-A` kept for the December original?
2. Approve publishing it? Publishing makes it resolve by default for research tools; it changes no behavior.
