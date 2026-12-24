package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Vines A (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md) in Cultivation, on the one value scale.
 * Battle projections live in `VinesABattlePriority`.
 */
object VinesACardPlay {
    val SHIFT = GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE
    val VINE_AND_AGAIN = GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT
    val VINE_AND_PUNISHMENT = GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3

    /** Effects that act on other cards; measured as zero inside each other so scoring never loops. */
    val NESTED: Set<GameEffect> = setOf(
        SHIFT, VINE_AND_AGAIN, GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE,
        GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE,
        // Vines C chain into another Root; scored zero inside each other so chains never loop.
        GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT, GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT,
        GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT, GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT
    )

    /**
     * Cultivation points a card's effect gains if used now: its score without its hand-set base.
     * [laterRound] leaves out this round's Buy-cost credit, for a Plant that waits for a later round.
     */
    fun measuredGain(
        context: DecisionContext,
        card: CreatureCardView,
        registry: HumanBaselineCardScorerRegistry,
        laterRound: Boolean = false,
        /** Whether the effect must be used, so a loss counts (designer, 20 Dec 2026: no floor at zero). */
        forced: Boolean = false
    ): Int {
        if (card.effect in NESTED) return 0
        val score = registry.forPlant(card).playScore(context, CardPhase.CULTIVATION, card.name)
        if (score.base <= -1_000) return 0
        val buyCost = if (laterRound) {
            score.adjustments.filter { it.reason in CardScoringHelpers.BUY_COST_REASONS }.sumOf { it.amount }
        } else 0
        return (score.total - score.base - buyCost).let { if (forced) it else it.coerceAtLeast(0) }
    }

    /** Spent Roots and Vines whose effect Vine and Again may use. */
    fun reuseCandidates(context: DecisionContext): List<CreatureCardView> =
        context.self.board.creature.filter {
            it.isFaceDown && (it.type == PlantType.ROOT || it.type == PlantType.VINE) && it.effect != VINE_AND_AGAIN
        }

    /** Vine and Again: the best Spent Root or Vine effect, used now (points). */
    fun vineAndAgainGain(context: DecisionContext, registry: HumanBaselineCardScorerRegistry): Int =
        reuseCandidates(context).maxOfOrNull { measuredGain(context, it, registry) } ?: 0

    /**
     * Shift Happens readying your best Spent Plant (points). With a Main Action still to come it can be
     * used now, so its gain less the Draw that action would otherwise take; otherwise it waits for a later
     * round and is worth `shift.ready_later_share` of its gain (designer scenarios, 17 Dec).
     */
    fun shiftReadyGain(
        context: DecisionContext,
        registry: HumanBaselineCardScorerRegistry,
        mainActionAfter: Boolean,
        weights: PipEquivalents = PipEquivalents.current
    ): Int {
        val spent = context.self.board.creature.filter { it.isFaceDown }
        if (spent.isEmpty()) return 0
        val later = (spent.maxOf { measuredGain(context, it, registry, laterRound = true) } *
            weights["shift.ready_later_share"]).roundToInt()
        if (!mainActionAfter) return later
        val now = spent.maxOf { measuredGain(context, it, registry) } - PipScale.points(RootsBCardPlay.drawBonusPips(context))
        return max(now, later)
    }

    /**
     * Shift Happens flipping your last other Ready Plant face down, so every Plant is Spent and all
     * Refresh at Cleanup (designer, 17 Dec): the Refresh weights for the other Spent Plants (points).
     */
    fun shiftFlipDownGain(
        context: DecisionContext,
        shiftCardId: CreatureCardId?,
        registry: HumanBaselineCardScorerRegistry,
        weights: PipEquivalents = PipEquivalents.current
    ): Int {
        val creature = context.self.board.creature
        val otherReady = creature.filter { it.isFaceUp && it.id != shiftCardId }
        val spent = creature.filter { it.isFaceDown }
        if (otherReady.size != 1 || spent.isEmpty()) return 0
        // Spending a Plant (17 Dec): each Plant brought back is worth `hold_for_battle.max`, as in CreatureRefreshValue.
        return PipScale.points(weights["refresh.last_ready"] +
            minOf(weights["refresh.restored_max"], spent.size * weights["hold_for_battle.max"]))
    }

    /** Shift Happens in Cultivation: the better of readying a Plant and completing the Refresh (points). */
    fun shiftCultivationGain(
        context: DecisionContext,
        shiftCardId: CreatureCardId?,
        registry: HumanBaselineCardScorerRegistry,
        mainActionAfter: Boolean
    ): Int = max(shiftReadyGain(context, registry, mainActionAfter), shiftFlipDownGain(context, shiftCardId, registry))

    /**
     * Vine and Punishment in Cultivation: the reroll's expected change plus the chance of rolling a 3
     * (1 in sides) times the next Draw's expected roll (pips).
     */
    fun punishmentGain(context: DecisionContext, sides: Int, value: Int): Double =
        DieValueHeuristics.expectedRoll(sides) - value +
            if (sides >= 3) RootsBCardPlay.drawBonusPips(context) / sides else 0.0
}
