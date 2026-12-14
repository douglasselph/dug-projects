package dugsolutions.leaf.v35.effect

/**
 * Stable names for the player-decision seams an effect may ask for.
 *
 * This is audit/strategy metadata, not execution logic. It lets integration
 * tests and future simulation agents verify that every CSV-backed effect has a
 * deliberately understood decision surface instead of discovering a missing
 * decision only after a rare card is played.
 *
 * Generic consequences are included when the effect itself delegates to a
 * different decision family (for example a Battle placement for a newly drawn
 * die, a Critter choice, or normal Wound resolution).
 */
enum class EffectDecisionMechanism {
    EFFECT_DIE,
    EFFECT_BATTLE_DIE,
    EFFECT_ROOT_WELL_BATTLE,
    EFFECT_CROSS_PLAYER_DIE_SWAP,
    EFFECT_OPTIONAL_DIE,
    EFFECT_DICE_SET,
    EFFECT_DIE_PAIR,
    EFFECT_OPTIONAL_DIE_PAIR,
    EFFECT_CRITTER_AND_DIE,
    EFFECT_PETAL_TO_DIE_4,
    EFFECT_PETAL_D4_SOURCE,
    EFFECT_BEE_SOURCE,
    EFFECT_BUTTERFLY_TARGET,
    EFFECT_OPTIONAL_PLANT,
    EFFECT_OPPONENT_PLANT_WOUND,
    EFFECT_PLANT_EFFECT,
    EFFECT_O_EDELWEISS,
    EFFECT_WISPS_TO_KEEP,
    EFFECT_WISP_TO_TRASH,
    EFFECT_PLANT_MARKET_CARD,
    GRAFT_PLACEMENT,
    EFFECT_DIE_SIZE,
    EFFECT_PLAYER,
    EFFECT_STRIKE_ROW,
    REWARD_CRITTER,
    WOUND_RESOLUTION,
    BATTLE_DIE_PLACEMENT,
    EFFECT_DRAW_OR_VINE,
    EFFECT_WISP_TO_STEAL,
    EFFECT_WISP_TO_GIVE
}

/** Phase-aware decision surface for one [GameEffect]. */
data class GameEffectDecisionRequirement(
    val cultivation: Set<EffectDecisionMechanism> = emptySet(),
    val battle: Set<EffectDecisionMechanism> = cultivation
) {
    fun forPhase(phase: GameEffectPhase): Set<EffectDecisionMechanism> =
        when (phase) {
            GameEffectPhase.CULTIVATION -> cultivation
            GameEffectPhase.BATTLE -> battle
        }
}

/**
 * Exhaustive decision contract for every defined v35 effect.
 *
 * An empty set is intentional: it means the effect is deterministic once it
 * is chosen/triggered. UNKNOWN deliberately has no contract.
 */
object GameEffectDecisionRequirements {

    @Suppress("DEPRECATION") // The retired Sunlight identity must have no decision contract.
    fun forEffect(effect: GameEffect): GameEffectDecisionRequirement? =
        when (effect) {
            GameEffect.DOUBLE_DIE_DRAW_IF_MAX ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.DISTRIBUTE_FOUR_RAISES ->
                same(EffectDecisionMechanism.EFFECT_DIE)

            GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT ->
                same()

            GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY ->
                same(
                    EffectDecisionMechanism.EFFECT_PLANT_EFFECT,
                    EffectDecisionMechanism.EFFECT_PLANT_MARKET_CARD
                )

            GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DICE_SET),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DICE_SET,
                        EffectDecisionMechanism.EFFECT_STRIKE_ROW
                    )
                )

            GameEffect.DRAW_CHOSEN_SUPPLY_DIE ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_DIE_SIZE,
                        EffectDecisionMechanism.REWARD_CRITTER
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE_SIZE,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.MULCH_CHOSEN_DISCARD_DIE ->
                same(EffectDecisionMechanism.EFFECT_DIE)

            GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE ->
                same(EffectDecisionMechanism.EFFECT_PLANT_EFFECT)

            GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS ->
                same()

            GameEffect.SPEND_CRITTER_TO_RAISE_FIVE ->
                same(EffectDecisionMechanism.EFFECT_CRITTER_AND_DIE)

            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT ->
                same(EffectDecisionMechanism.EFFECT_PLANT_EFFECT)

            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT ->
                same(EffectDecisionMechanism.EFFECT_PLANT_EFFECT)

            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT ->
                same(
                    EffectDecisionMechanism.EFFECT_DIE,
                    EffectDecisionMechanism.EFFECT_PLANT_EFFECT
                )

            GameEffect.RAISE_ALL_TWO_PER_FLOWER ->
                same()

            GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_BATTLE_DIE
                    )
                )

            GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_BATTLE_DIE
                    )
                )

            GameEffect.REROLL_PER_DISTINCT_SIZE ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_BATTLE_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER
                    )
                )

            GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT,
                        EffectDecisionMechanism.REWARD_CRITTER
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_DRAW_OR_VINE,
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT,
                        EffectDecisionMechanism.REWARD_CRITTER
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DRAW_OR_VINE,
                        EffectDecisionMechanism.EFFECT_PLANT_EFFECT,
                        EffectDecisionMechanism.REWARD_CRITTER,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND ->
                same()

            GameEffect.UPGRADE_DISCARD_IN_PLACE ->
                phased(
                    cultivation = setOf(),
                    battle = setOf(EffectDecisionMechanism.EFFECT_DIE)
                )

            GameEffect.GAIN_UP_TO_D10_TO_DISCARD ->
                phased(
                    cultivation = setOf(),
                    battle = setOf(EffectDecisionMechanism.EFFECT_DIE_SIZE)
                )

            GameEffect.SPARE_OWN_DOOMED_DICE ->
                same()

            GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP ->
                same(
                    EffectDecisionMechanism.EFFECT_PLAYER,
                    EffectDecisionMechanism.EFFECT_WISP_TO_STEAL
                )

            GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR ->
                same(EffectDecisionMechanism.EFFECT_WISP_TO_GIVE)

            GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE ->
                same(
                    EffectDecisionMechanism.EFFECT_DICE_SET,
                    EffectDecisionMechanism.REWARD_CRITTER
                )

            GameEffect.UNKNOWN,
            GameEffect.RAISE_DIE_PLUS_3 -> null // Retired or unknown; never fabricate a legal decision
            GameEffect.RESEARCH_NO_EFFECT -> same()

            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DICE_SET),
                    battle = setOf(EffectDecisionMechanism.EFFECT_DIE)
                )

            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_OPTIONAL_DIE_PAIR
                    )
                )

            GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE ->
                phased(
                    cultivation = emptySet(),
                    battle = setOf(
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT,
                        EffectDecisionMechanism.EFFECT_DIE_PAIR
                    )
                )

            GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.DISCARD_ONE_DIE_DRAW_TWO ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.DOUBLE_ONE_DIE -> same(EffectDecisionMechanism.EFFECT_DIE)

            GameEffect.DRAW_TWO_DICE,
            GameEffect.RESEARCH_DRAW_FOUR_DICE ->
                phased(
                    cultivation = emptySet(),
                    battle = setOf(EffectDecisionMechanism.BATTLE_DIE_PLACEMENT)
                )

            GameEffect.WOUND_OPPONENT_PLANT_OF_YOUR_CHOICE ->
                same(EffectDecisionMechanism.EFFECT_OPPONENT_PLANT_WOUND)

            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE ->
                same(EffectDecisionMechanism.EFFECT_DIE)

            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_BATTLE_DIE
                    )
                )

            GameEffect.FLIP_OWN_PLANT_OR_WOUND_EACH_OPPONENT_IN_BATTLE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_OPTIONAL_PLANT),
                    battle = setOf(EffectDecisionMechanism.WOUND_RESOLUTION)
                )

            GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_OPTIONAL_PLANT),
                    battle = setOf(EffectDecisionMechanism.EFFECT_OPPONENT_PLANT_WOUND)
                )

            GameEffect.FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_PLANT_EFFECT),
                    battle = setOf(EffectDecisionMechanism.EFFECT_OPPONENT_PLANT_WOUND)
                )

            GameEffect.GAIN_ANY_DIE_TO_DISCARD,
            GameEffect.GAIN_UP_TO_D12_TO_DISCARD ->
                same(EffectDecisionMechanism.EFFECT_DIE_SIZE)

            GameEffect.GAIN_UP_TO_D8_AND_USE_NOW ->
                phased(
                    cultivation = emptySet(),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE_SIZE,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.GAIN_ANY_TWO_CRITTERS ->
                same(EffectDecisionMechanism.REWARD_CRITTER)

            GameEffect.GAIN_D10_TO_DISCARD,
            GameEffect.GAIN_D12_TO_DISCARD,
            GameEffect.GAIN_D20_TO_DISCARD,
            GameEffect.GAIN_ONE_VP,
            GameEffect.RESEARCH_GAIN_TWENTY_VP,
            GameEffect.GAIN_VP_PER_ONE_SHOWING,
            GameEffect.GAIN_ONE_WISP,
            GameEffect.GAIN_OR_REFRESH_GREEN_BUTTERFLY,
            GameEffect.GAIN_OR_REFRESH_PURPLE_BUTTERFLY,
            GameEffect.GAIN_OR_REFRESH_RED_BUTTERFLY,
            GameEffect.GAIN_OR_REFRESH_YELLOW_BUTTERFLY,
            GameEffect.GAIN_TWO_WORMS,
            GameEffect.GAIN_WATER_TOKEN,
            GameEffect.GAIN_SUNLIGHT_TOKEN,
            GameEffect.GAIN_TWO_SUNLIGHT_TOKENS,
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_THIS_ROUND,
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_PLUS_1_THIS_ROUND,
            GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT,
            GameEffect.RAISE_ALL_DICE_PLUS_2,
            GameEffect.RAISE_ALL_D8S_PLUS_1,
            GameEffect.RAISE_ALL_D8S_PLUS_2,
            GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.STEAL_RANDOM_WISP_FROM_ALL_OPPONENTS ->
                same()

            GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DICE_SET),
                    battle = setOf(
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT,
                        EffectDecisionMechanism.EFFECT_DICE_SET
                    )
                )

            GameEffect.GAIN_D4_SET_TO_4_OR_TRASH_D4_RAISE_ALL_DICE_PLUS_4 ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_PETAL_TO_DIE_4),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_PETAL_TO_DIE_4,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.GAIN_OR_STEAL_D4_THEN_DISCARD_D4S_AND_DRAW,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S ->
                phased(
                    cultivation = setOf(
                        EffectDecisionMechanism.EFFECT_PETAL_D4_SOURCE,
                        EffectDecisionMechanism.EFFECT_DICE_SET
                    ),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_PETAL_D4_SOURCE,
                        EffectDecisionMechanism.EFFECT_DICE_SET,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD,
            GameEffect.MULCH_DIE_FROM_DISCARD,
            GameEffect.MULCH_DIE_FROM_HAND ->
                same(EffectDecisionMechanism.EFFECT_DIE)

            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_THIS_ROUND,
            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_PLUS_2_THIS_ROUND,
            GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT ->
                same(EffectDecisionMechanism.EFFECT_BEE_SOURCE)

            GameEffect.GAIN_OR_STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES,
            GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT ->
                same(EffectDecisionMechanism.EFFECT_BUTTERFLY_TARGET)

            GameEffect.GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE ->
                phased(
                    cultivation = emptySet(),
                    battle = setOf(EffectDecisionMechanism.EFFECT_ROOT_WELL_BATTLE)
                )

            GameEffect.LIMIT_WISPS_AND_TRASH_EXCESS,
            GameEffect.EACH_PLAYER_WITH_WISPS_TRASH_ONE ->
                same(EffectDecisionMechanism.EFFECT_WISPS_TO_KEEP)

            GameEffect.CHOOSE_PLAYER_WITH_WISPS_TRASH_ONE ->
                same(
                    EffectDecisionMechanism.EFFECT_PLAYER,
                    EffectDecisionMechanism.EFFECT_WISPS_TO_KEEP
                )

            GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE ->
                same(EffectDecisionMechanism.EFFECT_O_EDELWEISS)

            GameEffect.RAISE_ANY_DIE_PLUS_1,
            GameEffect.RAISE_D8_PLUS_1,
            GameEffect.RAISE_LOWEST_DIE_PLUS_1,
            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER,
            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE,
            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE,
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20,
            GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS,
            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE,
            GameEffect.SET_DIE_UP_TO_D12_TO_MAX,
            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX,
            GameEffect.UPGRADE_DIE_AND_USE_NOW,
            GameEffect.UPGRADE_DIE_AND_USE_NOW_NO_REWARDS,
            GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW ->
                same(EffectDecisionMechanism.EFFECT_DIE)

            GameEffect.UPGRADE_DIE_FROM_HAND ->
                same(EffectDecisionMechanism.EFFECT_DIE, EffectDecisionMechanism.EFFECT_OPTIONAL_DIE)

            GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW ->
                same(EffectDecisionMechanism.EFFECT_DIE)

            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_STRIKE_ROW
                    )
                )

            GameEffect.REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN ->
                same(EffectDecisionMechanism.EFFECT_OPTIONAL_DIE)

            GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_STRIKE_ROW
                    )
                )

            GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW ->
                phased(
                    cultivation = emptySet(),
                    battle = setOf(EffectDecisionMechanism.EFFECT_STRIKE_ROW)
                )

            GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT ->
                same(EffectDecisionMechanism.EFFECT_PLANT_EFFECT)

            GameEffect.ROLL_DIE_FROM_DISCARD_INTO_HAND,
            GameEffect.USE_DIE_FROM_DISCARD_NOW ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(EffectDecisionMechanism.EFFECT_STRIKE_ROW)
                )

            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_DIE),
                    battle = setOf(
                        EffectDecisionMechanism.EFFECT_DIE,
                        EffectDecisionMechanism.EFFECT_STRIKE_ROW,
                        EffectDecisionMechanism.BATTLE_DIE_PLACEMENT
                    )
                )

            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ->
                phased(
                    cultivation = setOf(EffectDecisionMechanism.EFFECT_OPTIONAL_DIE),
                    battle = setOf(EffectDecisionMechanism.EFFECT_STRIKE_ROW)
                )

            GameEffect.SET_DIE_TO_MATCH_ANOTHER ->
                same(EffectDecisionMechanism.EFFECT_DIE_PAIR)

            GameEffect.STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES ->
                same(EffectDecisionMechanism.EFFECT_BUTTERFLY_TARGET)

            GameEffect.REFRESH_CREATURE,
            GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS ->
                same()

            GameEffect.EACH_OPPONENT_TRASH_ONE_WISP ->
                same(EffectDecisionMechanism.EFFECT_WISP_TO_TRASH)

            GameEffect.GAIN_ANY_ROOT_OR_VINE ->
                same(
                    EffectDecisionMechanism.EFFECT_PLANT_MARKET_CARD,
                    EffectDecisionMechanism.GRAFT_PLACEMENT
                )

            GameEffect.STEAL_RANDOM_WISP_FROM_ONE_OPPONENT ->
                same(EffectDecisionMechanism.EFFECT_PLAYER)

            GameEffect.SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE ->
                phased(
                    cultivation = emptySet(),
                    battle = setOf(EffectDecisionMechanism.EFFECT_CROSS_PLAYER_DIE_SWAP)
                )

            GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5 ->
                same(EffectDecisionMechanism.EFFECT_CRITTER_AND_DIE)
        }

    fun forPhase(
        effect: GameEffect,
        phase: GameEffectPhase
    ): Set<EffectDecisionMechanism> =
        requireNotNull(forEffect(effect)) {
            "No decision contract exists for effect: $effect"
        }.forPhase(phase)

    private fun same(
        vararg mechanisms: EffectDecisionMechanism
    ): GameEffectDecisionRequirement =
        GameEffectDecisionRequirement(
            cultivation = mechanisms.toSet()
        )

    private fun phased(
        cultivation: Set<EffectDecisionMechanism>,
        battle: Set<EffectDecisionMechanism>
    ): GameEffectDecisionRequirement =
        GameEffectDecisionRequirement(
            cultivation = cultivation,
            battle = battle
        )
}
