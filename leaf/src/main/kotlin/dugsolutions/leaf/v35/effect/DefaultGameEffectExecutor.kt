package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.game.ResearchEffectOutput
import dugsolutions.leaf.v35.error.effectNotNull
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.effect.handler.BoundedDieGainEffectHandler
import dugsolutions.leaf.v35.effect.handler.CrossPlayerEffectHandler
import dugsolutions.leaf.v35.effect.handler.DieValueEffectHandler
import dugsolutions.leaf.v35.effect.handler.BattleRoundModifierHandler
import dugsolutions.leaf.v35.effect.handler.DeferredRoundEffectHandler
import dugsolutions.leaf.v35.effect.handler.DrawEffectHandler
import dugsolutions.leaf.v35.effect.handler.EffectHandler
import dugsolutions.leaf.v35.effect.handler.ResourceEffectHandler
import dugsolutions.leaf.v35.effect.handler.UpgradeEffectHandler
import dugsolutions.leaf.v35.effect.special.AlluringNectarEffect
import dugsolutions.leaf.v35.effect.special.BeeLovedBloomEffect
import dugsolutions.leaf.v35.effect.special.OEdelweissEffect
import dugsolutions.leaf.v35.effect.special.OvergrowthEffect
import dugsolutions.leaf.v35.effect.special.PartingThornEffect
import dugsolutions.leaf.v35.effect.special.PetalToDie4Effect
import dugsolutions.leaf.v35.effect.special.SnipHappensEffect
import dugsolutions.leaf.v35.effect.special.ShiftHappensEffect
import dugsolutions.leaf.v35.effect.special.VineAndAgainEffect
import dugsolutions.leaf.v35.effect.special.VineAndDineEffect
import dugsolutions.leaf.v35.effect.special.VineAndPunishmentResearchEffect
import dugsolutions.leaf.v35.effect.special.WispTransferEffect
import dugsolutions.leaf.v35.effect.special.LastDrawWispquakeEffect
import dugsolutions.leaf.v35.effect.special.WispTrashEffect
import dugsolutions.leaf.v35.effect.special.WispReckoningEffect
import dugsolutions.leaf.v35.effect.special.WispLastWordEffect
import dugsolutions.leaf.v35.effect.special.WispquakeEffect

/**
 * Top-level effect dispatcher.
 *
 * This class intentionally does NOT contain the mechanics of every GameEffect.
 * It remains the searchable index from GameEffect to a cohesive implementation
 * family or a dedicated complex-effect class.
 */
class DefaultGameEffectExecutor(
    private val dieValueEffects: EffectHandler = DieValueEffectHandler(),
    private val drawEffects: EffectHandler = DrawEffectHandler(),
    private val resourceEffects: EffectHandler = ResourceEffectHandler(),
    private val boundedDieGainEffects: EffectHandler = BoundedDieGainEffectHandler(),
    private val crossPlayerEffects: EffectHandler = CrossPlayerEffectHandler(),
    private val upgradeEffects: EffectHandler = UpgradeEffectHandler(),
    private val vineAndDineEffect: EffectHandler = VineAndDineEffect(),
    private val vineAndPunishmentResearchEffect: EffectHandler = VineAndPunishmentResearchEffect(),
    private val petalToDie4Effect: EffectHandler = PetalToDie4Effect(),
    private val beeLovedBloomEffect: EffectHandler = BeeLovedBloomEffect(),
    private val alluringNectarEffect: EffectHandler = AlluringNectarEffect(),
    private val partingThornEffect: EffectHandler = PartingThornEffect(),
    private val snipHappensEffect: EffectHandler = SnipHappensEffect(),
    private val shiftHappensEffect: EffectHandler = ShiftHappensEffect(),
    private val vineAndAgainEffect: EffectHandler = VineAndAgainEffect(),
    private val oEdelweissEffect: EffectHandler = OEdelweissEffect(),
    private val wispReckoningEffect: EffectHandler = WispReckoningEffect(),
    private val wispTrashEffect: EffectHandler = WispTrashEffect(),
    private val wispLastWordEffect: EffectHandler = WispLastWordEffect(),
    private val overgrowthEffect: EffectHandler = OvergrowthEffect(),
    private val wispquakeEffect: EffectHandler = WispquakeEffect(),
    private val deferredRoundEffects: EffectHandler = DeferredRoundEffectHandler(),
    private val researchNoEffect: EffectHandler = object : EffectHandler {
        override fun canExecute(request: GameEffectRequest): Boolean = true
        override fun execute(request: GameEffectRequest, executor: GameEffectExecutor) = Unit
    }
) : GameEffectExecutor {
    private val flowers = dugsolutions.leaf.v35.effect.handler.FlowerEffectHandler(this)
    private val vineChain = dugsolutions.leaf.v35.effect.handler.VineRootEffect(this, drawEffects)
    private val transplant = dugsolutions.leaf.v35.effect.handler.TransplantEffect()
    private val transfers = WispTransferEffect()
    private val lastDraw = LastDrawWispquakeEffect()
    private val battleModifiers = BattleRoundModifierHandler()

    override fun supports(effect: GameEffect): Boolean =
        effect !in CardEffectReadiness.pending && handlerFor(effect) != null

    override fun canExecute(
        request: GameEffectRequest
    ): Boolean =
        effectiveRequest(request).let { effective ->
            CardEffectReadiness.requireImplemented(effective.effect)
            handlerFor(effective.effect)?.canExecute(effective) ?: false
        }

    private fun effectiveRequest(request: GameEffectRequest): GameEffectRequest {
        CardEffectReadiness.requireImplemented(request.effect)
        return when (val source = request.source) {
            is GameEffectSource.Plant -> {
                val card = source.card.card
                CardEffectReadiness.requireImplemented(card.effect)
                request.copy(effect = request.game.effectFor(request.actor, card))
            }
            is GameEffectSource.Wisp -> {
                CardEffectReadiness.requireImplemented(source.card.effect)
                request
            }
            is GameEffectSource.Round -> {
                val slot = when (source.slot) {
                    RoundEffectSlot.FIRST -> source.card.firstEffect
                    RoundEffectSlot.SECOND -> source.card.secondEffect
                }
                CardEffectReadiness.requireImplemented(slot.effect)
                request
            }
        }
    }

    override fun execute(
        request: GameEffectRequest
    ) {
        val effective = effectiveRequest(request)
        CardEffectReadiness.requireImplemented(effective.effect)
        @Suppress("DEPRECATION") // Reject legacy input at this boundary.
        require(effective.effect != GameEffect.RAISE_DIE_PLUS_3) {
            "Obsolete Sunlight Raise +3 cannot execute; official Sunlight gains a token. " +
                "Replace outdated Round/research input explicitly."
        }
        val handler = effectNotNull(handlerFor(effective.effect)) {
            "GameEffect is not currently supported: ${effective.effect}"
        }
        effectCheck(handler.canExecute(effective)) {
            "GameEffect is not currently executable: ${effective.effect}"
        }
        val source = effective.source
        val recordOutput = effective.game.config.recordResearchEffectOutputs && source is GameEffectSource.Plant
        val beforeHand = if (recordOutput) effective.actor.dice.hand.map { it to it.value } else emptyList()
        val beforeVp = effective.actor.vp
        val phase = when (effective.phase) {
            GameEffectPhase.CULTIVATION -> ChroniclePhase.CULTIVATION
            GameEffectPhase.BATTLE -> ChroniclePhase.BATTLE
        }
        effective.game.chronicle.scoped(
            Moment.EffectResolved(
                playerId = effective.actor.id,
                effect = effective.effect,
                sourceKind = sourceKind(source),
                sourceName = sourceName(source),
                phase = phase
            )
        ) {
            handler.execute(request = effective, executor = this)
        }
        if (recordOutput && source is GameEffectSource.Plant) {
            val after = effective.actor.dice.hand
            val retained = beforeHand.filter { (die, _) -> after.any { it === die } }
            val newlyDrawn = after.filter { die -> beforeHand.none { it.first === die } }
            effective.game.researchEffectOutputs.add(ResearchEffectOutput(
                playerSeat = effective.game.players.indexOfFirst { it === effective.actor },
                plantId = source.card.card.name,
                phase = phase,
                effect = effective.effect,
                immediateVpDelta = effective.actor.vp - beforeVp,
                existingHandDieValueDelta = retained.sumOf { (die, value) -> die.value - value },
                newHandDice = newlyDrawn.size,
                newHandDicePips = newlyDrawn.sumOf { it.value }
            ))
        }
    }

    /**
     * Deliberately explicit routing table.
     *
     * Find an enum value here to see immediately which implementation family
     * owns it. Every defined effect except UNKNOWN is routed here; handler
     * canExecute checks whether that effect is legal in the current state.
     */
    private fun handlerFor(
        effect: GameEffect
    ): EffectHandler? =
        when (effect) {
            GameEffect.RAISE_ALL_TWO_PER_FLOWER,
            GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE,
            GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
            GameEffect.REROLL_PER_DISTINCT_SIZE,
            GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA,
            GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE,
            GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE -> flowers

            GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY -> transplant

            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT,
            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT,
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT -> vineChain

            GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS,
            GameEffect.DISTRIBUTE_FOUR_RAISES,
            GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW,
            GameEffect.DOUBLE_ONE_DIE,
            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE,
            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE,
            GameEffect.RAISE_ALL_DICE_PLUS_2,
            GameEffect.RAISE_ALL_D8S_PLUS_1,
            GameEffect.RAISE_ALL_D8S_PLUS_2,
            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER,
            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE,
            GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.RAISE_ANY_DIE_PLUS_1,
            GameEffect.RAISE_D8_PLUS_1,
            GameEffect.RAISE_LOWEST_DIE_PLUS_1,
            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE,
            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE,
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20,
            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3,
            GameEffect.GAIN_VP_PER_ONE_SHOWING,
            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE,
            GameEffect.SET_DIE_TO_MATCH_ANOTHER,
            GameEffect.SET_DIE_UP_TO_D12_TO_MAX,
            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX ->
                dieValueEffects

            GameEffect.DOUBLE_DIE_DRAW_IF_MAX,
            GameEffect.DRAW_CHOSEN_SUPPLY_DIE,
            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE,
            GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO,
            GameEffect.DRAW_TWO_DICE,
            GameEffect.RESEARCH_DRAW_FOUR_DICE,
            GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE,
            GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS,
            GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.ROLL_DIE_FROM_DISCARD_INTO_HAND,
            GameEffect.USE_DIE_FROM_DISCARD_NOW ->
                drawEffects

            GameEffect.GAIN_D10_TO_DISCARD,
            GameEffect.GAIN_D12_TO_DISCARD,
            GameEffect.GAIN_D20_TO_DISCARD,
            GameEffect.GAIN_ANY_DIE_TO_DISCARD,
            GameEffect.GAIN_ANY_TWO_CRITTERS,
            GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD,
            GameEffect.GAIN_SUNLIGHT_TOKEN,
            GameEffect.GAIN_TWO_SUNLIGHT_TOKENS,
            GameEffect.GAIN_ONE_VP,
            GameEffect.RESEARCH_GAIN_TWENTY_VP,
            GameEffect.GAIN_ONE_WISP,
            GameEffect.REFRESH_CREATURE,
            GameEffect.GAIN_TWO_WORMS,
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_THIS_ROUND,
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_PLUS_1_THIS_ROUND,
            GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT,
            GameEffect.GAIN_OR_REFRESH_GREEN_BUTTERFLY,
            GameEffect.GAIN_OR_REFRESH_PURPLE_BUTTERFLY,
            GameEffect.GAIN_OR_REFRESH_RED_BUTTERFLY,
            GameEffect.GAIN_OR_REFRESH_YELLOW_BUTTERFLY,
            GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT,
            GameEffect.MULCH_CHOSEN_DISCARD_DIE,
            GameEffect.GAIN_WATER_TOKEN,
            GameEffect.STEAL_RANDOM_WISP_FROM_ONE_OPPONENT,
            GameEffect.STEAL_RANDOM_WISP_FROM_ALL_OPPONENTS,
            GameEffect.EACH_OPPONENT_TRASH_ONE_WISP,
            GameEffect.MULCH_DIE_FROM_DISCARD,
            GameEffect.MULCH_DIE_FROM_HAND ->
                resourceEffects

            GameEffect.GAIN_UP_TO_D10_TO_DISCARD,
            GameEffect.GAIN_UP_TO_D12_TO_DISCARD,
            GameEffect.GAIN_UP_TO_D8_AND_USE_NOW ->
                boundedDieGainEffects

            GameEffect.GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE,
            GameEffect.SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE ->
                crossPlayerEffects

            GameEffect.UPGRADE_DIE_AND_USE_NOW,
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
            GameEffect.UPGRADE_DIE_AND_USE_NOW_NO_REWARDS,
            GameEffect.UPGRADE_DISCARD_IN_PLACE,
            GameEffect.UPGRADE_DIE_FROM_HAND ->
                upgradeEffects

            GameEffect.SPEND_CRITTER_TO_RAISE_FIVE,
            GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5 ->
                vineAndDineEffect

            GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S,
            GameEffect.GAIN_D4_SET_TO_4_OR_TRASH_D4_RAISE_ALL_DICE_PLUS_4,
            GameEffect.GAIN_OR_STEAL_D4_THEN_DISCARD_D4S_AND_DRAW,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S ->
                petalToDie4Effect

            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_THIS_ROUND,
            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_PLUS_2_THIS_ROUND,
            GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT ->
                beeLovedBloomEffect

            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3,
            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ->
                vineAndPunishmentResearchEffect

            GameEffect.STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES,
            GameEffect.GAIN_OR_STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES,
            GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT ->
                alluringNectarEffect

            GameEffect.FLIP_OWN_PLANT_OR_WOUND_EACH_OPPONENT_IN_BATTLE,
            GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE ->
                partingThornEffect

            GameEffect.WOUND_OPPONENT_PLANT_OF_YOUR_CHOICE ->
                snipHappensEffect

            GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE,
            GameEffect.FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE ->
                shiftHappensEffect

            GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT ->
                vineAndAgainEffect

            GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE ->
                oEdelweissEffect

            GameEffect.LIMIT_WISPS_AND_TRASH_EXCESS ->
                wispReckoningEffect

            GameEffect.CHOOSE_PLAYER_WITH_WISPS_TRASH_ONE,
            GameEffect.EACH_PLAYER_WITH_WISPS_TRASH_ONE ->
                wispTrashEffect

            GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW ->
                wispLastWordEffect

            GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW ->
                overgrowthEffect

            GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP,
            GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR -> transfers

            GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE -> lastDraw

            GameEffect.REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN ->
                wispquakeEffect

            GameEffect.RESEARCH_NO_EFFECT -> researchNoEffect

            GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS,
            GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND,
            GameEffect.SPARE_OWN_DOOMED_DICE -> battleModifiers

            GameEffect.GAIN_ANY_ROOT_OR_VINE ->
                deferredRoundEffects

            else -> null
        }

    private fun sourceKind(source: GameEffectSource): EffectSourceKind =
        when (source) {
            is GameEffectSource.Plant -> EffectSourceKind.PLANT
            is GameEffectSource.Round -> EffectSourceKind.ROUND
            is GameEffectSource.Wisp -> EffectSourceKind.WISP
        }

    private fun sourceName(source: GameEffectSource): String =
        when (source) {
            is GameEffectSource.Plant -> source.card.card.name
            is GameEffectSource.Round -> "${source.card.name}:${source.slot.name}"
            is GameEffectSource.Wisp -> source.card.name
        }
}
