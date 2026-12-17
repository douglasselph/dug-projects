package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.effect.TransplantChoice

/**
 * R-08: the agreed human play for Root Transplant, Root Loot, Root Recall and the
 * Supply half of Root & Scoot. See doc/policies/human-baseline/CARD_PLAY_GUIDE.md.
 */
object RootCardPlay {
    /** D4 and D6 are the small dice a human cycles past; D8 and up are worth waiting for. */
    private const val SMALL = 6
    private const val BIG = 8

    // Tiers sit at least 100 apart, so the replacement-quality tie-break (0..99) cannot cross one;
    // swapping Transplant itself in the last round stays a near-tie with a Spent card, as agreed.
    private const val SPENT_OTHER = 1000
    private const val TRANSPLANT_ITSELF_LAST = 990
    private const val TRANSPLANT_ITSELF = 500
    private const val READY_OTHER = 0

    /**
     * Root & Scoot Supply discard. Draws take the smallest Supply die first, so the
     * smallest dice are the next draws: discard up to three D4/D6 when a D8 or bigger
     * waits behind them, so the big dice come up sooner. Otherwise discard nothing.
     */
    fun scootDiscard(supply: List<DieView>): List<DieView> {
        if (supply.none { it.sides >= BIG }) return emptyList()
        return supply.sortedWith(compareBy({ it.sides }, { it.index }))
            .takeWhile { it.sides <= SMALL }
            .take(3)
    }

    /**
     * Root & Scoot in Cultivation (R-12): how much the next Draw's expected roll rises once
     * [scootDiscard] cycles the small dice away. Zero when nothing is cycled.
     */
    fun scootGain(supply: List<DieView>): Double {
        val cycled = scootDiscard(supply)
        if (cycled.isEmpty()) return 0.0
        val remaining = supply - cycled.toSet()
        val before = supply.minOf { it.sides }
        val after = remaining.minOfOrNull { it.sides } ?: return 0.0
        return DieValueHeuristics.expectedRoll(after) - DieValueHeuristics.expectedRoll(before)
    }

    /** Root Loot: expected pips over a plain Draw (which takes the smallest Supply die); null when the Supply is empty. */
    fun lootGain(supply: List<DieView>): Double? {
        val biggest = supply.maxOfOrNull { it.sides } ?: return null
        val nextDraw = supply.minOf { it.sides }
        return DieValueHeuristics.expectedRoll(biggest) - DieValueHeuristics.expectedRoll(nextDraw)
    }

    /** Root Recall: the Discard die worth Mulching (the biggest, D8 or more), or null. */
    fun recallTarget(discard: List<DieView>): Int? =
        discard.maxOfOrNull { it.sides }?.takeIf { it >= BIG }

    /**
     * Root Transplant activation: true when a spent (face-down) card other than a
     * Transplant has a +2 card in stock. Grove geometry and the old card's room in its
     * stack are not in the decision context, so this is an approximation; the effect
     * is offered only when at least one swap is legal.
     */
    fun transplantHasSpentSwap(context: DecisionContext): Boolean =
        context.self.board.creature.any { card ->
            card.isFaceDown && card.effect != GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY &&
                context.grove.plantStacks.any { it.remaining > 0 && it.cost == card.cost + 2 }
        }

    /** True when keeping Transplant for a later Cultivation swap no longer pays. */
    fun noLaterCultivation(context: DecisionContext): Boolean =
        context.progress.isFinalCultivationRound || context.progress.cultivationRoundsRemaining == 0

    /**
     * Root Transplant target preference (designer-agreed 16 Dec): swap a spent card
     * other than Transplant, so it returns Ready and Transplant is kept; swap
     * Transplant itself only when nothing else is spent, or once no later
     * Cultivation round remains; never prefer swapping away a Ready card.
     * [replacementQuality] breaks ties within a tier and is kept below 100.
     */
    fun transplantTier(context: DecisionContext, choice: TransplantChoice): Int {
        val target = context.self.board.creature.firstOrNull { it.id == choice.target.cardId }
        val itself = target?.effect == GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY
        return when {
            itself -> if (noLaterCultivation(context)) TRANSPLANT_ITSELF_LAST else TRANSPLANT_ITSELF
            !choice.target.isFaceUp -> SPENT_OTHER
            else -> READY_OTHER
        }
    }
}
