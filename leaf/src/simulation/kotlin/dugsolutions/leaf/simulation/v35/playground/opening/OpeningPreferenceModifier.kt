package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchasePriority
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseScoreModifier
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.round.domain.RoundCardType

/**
 * A soft opening preference added to HB-v39-02-C's ordinary purchase worth (Playground PG-07b.2). It acts only in
 * Cultivation before the first Battle has been played (`progress.battleRoundsCompleted == 0`), using public game
 * progress and the player's own position; from Battle 1 on it adds nothing, so the player buys exactly as C does.
 *
 * - [OpeningPreference.DICE_FIRST]: a die whose average roll is above the average of the dice the player owns
 *   (Supply, Hand and Discard, as C's purchase worth counts them) gains [nudgePips]; a Plant that would earn the
 *   first Growth Pop (the Creature's fifth Plant) loses [nudgePips].
 * - [OpeningPreference.GROWTH_FIRST]: a Plant bought while the Creature has fewer than five Plants gains [nudgePips].
 *
 * The nudge is a worth in pips beside C's own, so a purchase C values more highly by more than the nudge still wins:
 * exceptions stay possible. Holds no state; one instance may serve every seat.
 */
class OpeningPreferenceModifier(val preference: OpeningPreference, val nudgePips: Int) : PurchaseScoreModifier {
    init {
        require(nudgePips >= 0) { "An opening nudge is a non-negative number of pips: $nudgePips" }
    }

    override fun modify(context: DecisionContext, item: BuyItem, score: PriorityScore): PriorityScore {
        if (!isOpening(context) || nudgePips == 0) return score
        val points = nudgePips * PipScale.POINTS_PER_PIP
        return when (preference) {
            OpeningPreference.DICE_FIRST -> when (item) {
                is BuyItem.Die -> {
                    val average = ownedAverage(context)
                    val roll = DieValueHeuristics.expectedRoll(item.sides.value)
                    if (roll > average) score.adjusted(points,
                        "Dice First: D${item.sides.value} raises your dice average of ${"%.2f".format(average)} before Battle 1 (+$nudgePips pips)")
                    else score
                }
                is BuyItem.Plant ->
                    if (PurchasePriority.reachedGrowthPop(context) == FIRST_POP) score.adjusted(-points,
                        "Dice First: ${item.card.title} would earn the first Growth Pop before Battle 1 (-$nudgePips pips)")
                    else score
            }
            OpeningPreference.GROWTH_FIRST -> when (item) {
                is BuyItem.Plant ->
                    if (context.self.board.creature.size < FIRST_POP) score.adjusted(points,
                        "Growth First: Plant ${context.self.board.creature.size + 1} of $FIRST_POP before Battle 1 (+$nudgePips pips)")
                    else score
                is BuyItem.Die -> score
            }
        }
    }

    companion object {
        private const val FIRST_POP = 5

        /** Cultivation before any Battle has been played. */
        fun isOpening(context: DecisionContext): Boolean =
            context.phase == RoundCardType.CULTIVATION && context.progress.battleRoundsCompleted == 0

        /** The average roll of the dice the player owns, as C's purchase worth counts them. */
        fun ownedAverage(context: DecisionContext): Double {
            val board = context.self.board
            val owned = board.supply + board.hand + board.discard
            return if (owned.isEmpty()) 0.0 else owned.map { DieValueHeuristics.expectedRoll(it.sides) }.average()
        }
    }
}

enum class OpeningPreference(val id: String) {
    DICE_FIRST("dice-first"),
    GROWTH_FIRST("growth-first");

    companion object {
        fun of(id: String): OpeningPreference = entries.firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("Unknown opening preference '$id'; known: ${entries.map { it.id }}")
    }
}
