# v39-01 · Catalog changes and research overrides

The comparison starts from the November catalog in the December 14 source archive. [Task 02](V39_01_MIGRATION.md) records verification. This ledger describes the current code, not historical results. “Routed” means a dispatcher path exists. Readiness for full games requires all selected effects and the last-draw event.

## Card identities

Raw CSV IDs retain the Flower sorting prefix. Kotlin strips it. VP columns show old → new scoring, independently of effect text. Cards with unchanged routes and scoring are included to distinguish formatting changes. All Round slots are routed as of Task 09. Task 10 routes the two transfers and the last-draw event. Task 12 routes seven Roots for isolated verification. Task 13 routes seven Vine effects for isolated verification. Task 14 routes the remaining seven Flower effects. All three groups of seven were verified in Kotlin and released from the full-game gate by family in Task 17 (16 December 2026). Vine Yield awards 1 VP for at least one 1. Only a second 1 plus a grafted Flower earns the additional VP (maximum 2). All Wisp event routing is separate from printed quantity.

| CSV ID | November → December title | Old GameEffect | Incoming GameEffect and status | VP |
|---|---|---|---|---|
| `Root_05_01` | Root Double Down | DOUBLE_ONE_DIE | DOUBLE_DIE_DRAW_IF_MAX (routed, verified and released in Task 17) | 1 |
| `Root_05_02` | Root Four More | RAISE_DIE_PLUS_4 | DISTRIBUTE_FOUR_RAISES (routed, verified and released in Task 17) | 1 |
| `Root_05_03` | Root on a Roll | REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS | REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS (routed) | 1 |
| `Root_05_04` | Root Well | GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE | GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT (routed, verified and released in Task 17) | 1 |
| `Root_07_01` | Root Awakening | UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW | UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW (routed) | 1 → 2 |
| `Root_07_02` | Root Appreciation | GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT | GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT (routed) | 1 → 2 |
| `Root_07_03` | Root Down Payment → Root Transplant | GAIN_VP_PER_ONE_SHOWING | TRANSPLANT_GRAFT_PLUS_TWO_READY (routed, verified and released in Task 17) | 1 |
| `Root_07_04` | Root Loot → Root Kindred | MULCH_DIE_FROM_DISCARD | SET_DIE_TO_MATCH_ANOTHER (routed) | 1 → 2 |
| `Root_09_01` | Root & Scoot | RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE | DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW (routed, verified and released in Task 17) | 1 → 2 |
| `Root_09_02` | Root Cause | FLIP_OWN_DIE_TO_OPPOSITE_FACE | FLIP_OWN_DIE_TO_OPPOSITE_FACE (routed) | 1 → 2 |
| `Root_09_03` | Root Kindred → Root Loot | SET_DIE_TO_MATCH_ANOTHER | DRAW_CHOSEN_SUPPLY_DIE (routed, verified and released in Task 17) | 1 → 2 |
| `Root_09_04` | Root Recall | DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE | MULCH_CHOSEN_DISCARD_DIE (routed, verified and released in Task 17) | 1 → 2 |
| `Vine_07_01` | Shift Happens | FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE | FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE (routed, verified and released in Task 17) | 1 → 2 |
| `Vine_07_02` | Vine and Again | REUSE_SPENT_ROOT_OR_VINE_EFFECT | REUSE_SPENT_ROOT_OR_VINE_EFFECT (routed) | 1 → 2 |
| `Vine_07_03` | Vine and Punishment | REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 | REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 (routed) | 1 → 2 |
| `Vine_07_04` | Vine Yield | RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER | GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS (routed, verified and released in Task 17) | 1/flower → 1 |
| `Vine_09_01` | Low & Behold | SET_LOWEST_VALUE_DIE_TO_MAX | SET_LOWEST_VALUE_DIE_TO_MAX (routed) | 1 → 2 |
| `Vine_09_02` | Parting Thorn | FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE | FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE (routed) | 1 → 2 |
| `Vine_09_03` | Saplink Trellis | RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE | RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE (routed) | 1 → 2 |
| `Vine_09_04` | Vine and Dine | TRASH_CRITTER_TO_RAISE_DIE_PLUS_5 | SPEND_CRITTER_TO_RAISE_FIVE (routed, verified and released in Task 17) | 1 → 2 |
| `Vine_11_01` | Reap What You Roll | DISCARD_ONE_DIE_DRAW_TWO | DISCARD_DRAW_TWO_ACTIVATE_ROOT (routed, verified and released in Task 17) | 1 → 2 |
| `Vine_11_02` | Berry Tasty | RAISE_ALL_D8S_PLUS_2 | RAISE_D8S_FOUR_ACTIVATE_ROOT (routed, verified and released in Task 17) | 3 |
| `Vine_11_03` | Rise and Vine | RAISE_ALL_DICE_PLUS_2 | RAISE_ALL_TWO_ACTIVATE_ROOT (routed, verified and released in Task 17) | 2 |
| `Vine_11_04` | Vine's the Limit | SET_DIE_UP_TO_D12_TO_MAX | MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT (routed, verified and released in Task 17) | 1 → 2 |
| `zFlower_11_01` | Alluring Nectar | GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT | GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT (routed) | 1/butterfly |
| `zFlower_11_02` | Bloom Backbone | RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER | RAISE_ALL_TWO_PER_FLOWER (routed, verified and released in Task 17) | 1 → 1/flower |
| `zFlower_11_03` | Sapping Snapdragon | RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW | RAISE_AND_REDUCE_TWO_PER_VINE (routed, verified and released in Task 17) | 1 → 1/vine |
| `zFlower_11_04` | Someday Sunflower | GAIN_TWO_SUNLIGHT_TOKENS | GAIN_TWO_SUNLIGHT_TOKENS (routed) | 1 → 2 |
| `zFlower_14_01` | Bee-loved Bloom | GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT | GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT (routed) | 1 → 2 |
| `zFlower_14_02` | Bloom Backflip | FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE | FLIP_OWN_AND_LATER_OPPONENT_DIE (routed, verified and released in Task 17) | 1 → 2 |
| `zFlower_14_03` | Gust of Petals | REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW | REROLL_PER_DISTINCT_SIZE (routed, verified and released in Task 17) | 1 → 2 |
| `zFlower_14_04` | Petal To Die 4 | GAIN_D4_USE_NOW_THEN_CYCLE_D4S | GAIN_D4_USE_NOW_THEN_CYCLE_D4S (routed) | 1/D4 |
| `zFlower_17_01` | Bursting Blossom | RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE | ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA (routed, verified and released in Task 17) | 1 → 2 |
| `zFlower_17_02` | Forget-Me-Not | USE_DIE_FROM_DISCARD_NOW | USE_DISCARD_NOW_ACTIVATE_VINE (routed, verified and released in Task 17) | 1 → 2 |
| `zFlower_17_03` | O Edelweiss | PLAY_OR_FLIP_ANOTHER_CARD_TWICE | PLAY_OR_FLIP_ANOTHER_CARD_TWICE (routed) | 1 → 2 |
| `zFlower_17_04` | Queen’s Blossom → Queen's Blossom | DRAW_TWO_DICE | DRAW_THEN_DRAW_OR_ACTIVATE_VINE (routed, verified and released in Task 17) | 1 → 2 |
| `Battle_Barkskin_Swish` | Barkskin + Swish | new pair | BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS (routed) / IGNORE_SUPPORT_LIMIT_THIS_ROUND (routed) | — |
| `Battle_Bubble_Burrow` | Bubble + Burrow | new pair | UPGRADE_DISCARD_IN_PLACE (routed) / GAIN_TWO_WORMS (routed) | — |
| `Battle_Surge_Bath` | Surge + Bath | new pair | GAIN_UP_TO_D12_TO_DISCARD (routed) / GAIN_WATER_TOKEN (routed) | — |
| `Battle_Surge_Sunsoak` | Surge + Sunsoak | new pair | GAIN_UP_TO_D12_TO_DISCARD (routed) / GAIN_SUNLIGHT_TOKEN (routed) | — |
| `Battle_Swell_Bloom` | Swell + Bloom | new pair | GAIN_UP_TO_D10_TO_DISCARD (routed) / GAIN_ONE_VP (routed) | — |
| `Battle_Swell_Endure` | Swell + Endure | new pair | GAIN_UP_TO_D10_TO_DISCARD (routed) / SPARE_OWN_DOOMED_DICE (routed) | — |
| `Resource_Compost_Mulch` | Compost + Mulch | UPGRADE_DIE_FROM_HAND / MULCH_DIE_FROM_HAND | UPGRADE_DIE_FROM_HAND (routed) / MULCH_DIE_FROM_HAND (routed) | — |
| `Resource_Sunlight_Compost` | Sunlight + Compost | GAIN_SUNLIGHT_TOKEN / UPGRADE_DIE_FROM_HAND | GAIN_SUNLIGHT_TOKEN (routed) / UPGRADE_DIE_FROM_HAND (routed) | — |
| `Resource_Sunlight_Mulch` | Sunlight + Mulch | GAIN_SUNLIGHT_TOKEN / MULCH_DIE_FROM_HAND | GAIN_SUNLIGHT_TOKEN (routed) / MULCH_DIE_FROM_HAND (routed) | — |
| `Resource_Sunlight_Water` | Sunlight + Water | GAIN_SUNLIGHT_TOKEN / GAIN_WATER_TOKEN | GAIN_SUNLIGHT_TOKEN (routed) / GAIN_WATER_TOKEN (routed) | — |
| `Resource_Water_Compost` | Water + Compost | GAIN_WATER_TOKEN / UPGRADE_DIE_FROM_HAND | GAIN_WATER_TOKEN (routed) / UPGRADE_DIE_FROM_HAND (routed) | — |
| `Resource_Water_Mulch` | Water + Mulch | GAIN_WATER_TOKEN / MULCH_DIE_FROM_HAND | GAIN_WATER_TOKEN (routed) / MULCH_DIE_FROM_HAND (routed) | — |
| `Wisp_Award_VP` | Wisp of Honor | CHOOSE_PLAYER_WITH_WISPS_TRASH_ONE | INSPECT_AND_STEAL_CHOSEN_WISP (routed) | 2 |
| `Wisp_Award_VP2` | Berry Patient | EACH_PLAYER_WITH_WISPS_TRASH_ONE | RECEIVE_ONE_WISP_FROM_EACH_DONOR (routed) | 3 |
| `Wisp_Gain_Critters` | Whispering Wings | GAIN_ANY_TWO_CRITTERS | GAIN_ANY_TWO_CRITTERS (routed) | 1 |
| `Wisp_Gain_Green` | Pollinating Wisp | GAIN_OR_REFRESH_GREEN_BUTTERFLY | GAIN_OR_REFRESH_GREEN_BUTTERFLY (routed) | 1 |
| `Wisp_Gain_Purple` | Pollinating Wisp | GAIN_OR_REFRESH_PURPLE_BUTTERFLY | GAIN_OR_REFRESH_PURPLE_BUTTERFLY (routed) | 1 |
| `Wisp_Gain_Red` | Pollinating Wisp | GAIN_OR_REFRESH_RED_BUTTERFLY | GAIN_OR_REFRESH_RED_BUTTERFLY (routed) | 1 |
| `Wisp_Gain_Yellow` | Pollinating Wisp | GAIN_OR_REFRESH_YELLOW_BUTTERFLY | GAIN_OR_REFRESH_YELLOW_BUTTERFLY (routed) | 1 |
| `Wisp_Mulch_Die` | Pocketed Spark | GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD | GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD (routed) | 1 |
| `Wisp_Quake` | Wispquake | REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN | LAST_WISP_QUAKE_KEEP_TWO_OR_ONE (routed) | 0 |
| `Wisp_Swap_Die` | Pollen Theft | SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE | SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE (routed) | 1 |
| `Wisp_Upgrade_Die` | Overgrowth | UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW | UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW (routed) | 1 |
| `Wisps_Last_Word` | Wisp's Last Word | RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW | RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW (routed) | 1 |

Retired from official selection — Battle_Barkskin_Flow, Battle_Bloom_Burrow, Battle_Bloom_Surge, Battle_Scatter_Swell, Battle_Sprawl_Bath, Battle_Whisper_Burst.

## Override review

No override file changed. Both current resync CSVs are header-only. The game properties file still selects THREE_ENGAGEMENTS. The table covers every nonempty CSV below data/research. A “rebase” entry lists every target whose official effect or VP changed since the supplied baseline, plus any missing ID. A “review” entry has no such direct difference but belongs to an earlier experiment. Historical interventions can intentionally differ from the base, so a flag is not permission to rewrite them.

- Root_07_03 cost studies now hit Root Transplant instead of Down Payment. Root_07_04 is now Kindred and Root_09_03 is Loot. Do not reuse price results across those moves.
- Earlier Berry experiments naming Vine_07_01 target Shift Happens. Earlier Punishment studies naming Vine_11_03 target Rise and Vine. Today's Berry Tasty and Vine and Punishment are Vine_11_02 and Vine_07_03 respectively.
- Old Flower_11_03 reduction experiments target a different Sapping Snapdragon. Verify both its Vine scoring and new target selection before reusing a market. Compost use-now is experimental. Sunlight-token resync matches the current gain route and is redundant.

| File relative to data/research | Disposition | Changed or absent targets |
|---|---|---|
| `market-configurations/m01-berry7-down-simple7-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Vine_07_01 |
| `market-configurations/m02-berry7-down-original7-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Vine_07_01 |
| `market-configurations/m03-berry7-down-simple9-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Root_09_02, Vine_07_01 |
| `market-configurations/m04-berry7-down-original9-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Root_09_02, Vine_07_01 |
| `market-configurations/m05-berry9-down-simple7-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_09_02 |
| `market-configurations/m06-berry11-punish7-cult-down-simple7-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_11_03 |
| `market-configurations/m07-berry11-punish7-both-down-simple7-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_11_03 |
| `market-configurations/m08-berry11-punish9-cult-down-simple7-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_09_02, Vine_11_03 |
| `market-configurations/m09-berry11-punish9-both-down-simple7-bee14.csv` | Rebase | Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_09_02, Vine_11_03 |
| `market-configurations/m10-berry7-bee11-sapping14-current-down-simple7.csv` | Rebase | Flower_11_03, Flower_14_01, Root_07_03, Root_09_01, Vine_07_01 |
| `market-configurations/m11-berry7-bee11-sapping14-enhanced-down-simple7.csv` | Rebase | Flower_11_03, Flower_14_01, Root_07_03, Root_09_01, Vine_07_01 |
| `market-configurations/m12-combined-punish7-cult-sapping14-current.csv` | Rebase | Flower_11_03, Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_11_03 |
| `market-configurations/m13-combined-punish7-both-sapping14-current.csv` | Rebase | Flower_11_03, Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_11_03 |
| `market-configurations/m14-combined-punish7-cult-sapping14-enhanced.csv` | Rebase | Flower_11_03, Flower_14_01, Root_07_03, Root_09_01, Vine_07_01, Vine_11_03 |
| `market-configurations/m15-gone-with-the-vine7-berry14-comparator.csv` | Rebase | Flower_14_01, Flower_14_03, Root_07_03, Root_09_01, Vine_07_01 |
| `plant-overrides/berry-important-cost-11-d8-plus-1.csv` | Rebase | Vine_07_01, Vine_07_04 |
| `plant-overrides/berry-important-cost-11-lowest-plus-1.csv` | Rebase | Vine_07_01, Vine_07_04 |
| `plant-overrides/berry-important-cost-14-d8-plus-1.csv` | Rebase | Vine_07_01, Vine_07_04 |
| `plant-overrides/berry-tasty-flower14-all-d8-plus1.csv` | Rebase | Vine_07_01 |
| `plant-overrides/flower-14-01-beeloved-as-vine7.csv` | Rebase | Flower_14_01 |
| `plant-overrides/flower-14-03-gust-as-vine7.csv` | Rebase | Flower_14_03 |
| `plant-overrides/flower-14-04-petal-as-vine7.csv` | Review | — |
| `plant-overrides/root-07-03-cost-11.csv` | Rebase | Root_07_03, Vine_07_01, Vine_07_04 |
| `plant-overrides/root-07-03-cost-14.csv` | Rebase | Root_07_03, Vine_07_01, Vine_07_04 |
| `plant-overrides/root-07-03-cost-7.csv` | Rebase | Root_07_03, Vine_07_01, Vine_07_04 |
| `plant-overrides/root-07-03-cost-9.csv` | Rebase | Root_07_03, Vine_07_01, Vine_07_04 |
| `plant-overrides/root-07-03-down-payment-cost-11-resync.csv` | Rebase | Root_07_03 |
| `plant-overrides/root-07-03-down-payment-cost-9-resync.csv` | Rebase | Root_07_03 |
| `plant-overrides/v7-known-outliers-excluded.csv` | Rebase | Vine_07_01, Vine_07_04 |
| `plant-overrides/vine-11-03-punishment-cost-7-resync.csv` | Rebase | Vine_11_03 |
| `plant-overrides/vine-11-03-punishment-cost-9-resync.csv` | Rebase | Vine_11_03 |
| `resync/resync-pre-official-20261023.csv` | Rebase | Flower_11_03, Flower_14_01, Flower_14_03, Root_07_01, Root_07_02, Root_07_03, Root_07_04, Root_09_01, Root_09_04, Vine_07_01, Vine_07_04, Vine_11_03 |
| `resync/resync-v01.csv` | Rebase | Vine_07_01, Vine_07_04 |
| `resync/round-resync-pre-official-20261023.csv` | Review | — |
| `round-overrides/compost-use-now.csv` | Review | — |
| `round-overrides/sunlight-token.csv` | Review | — |
