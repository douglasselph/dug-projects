package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.SunlightTokenPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.tokens.Butterfly

/**
 * Flowers A (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md), in pips.
 *
 * Alluring Nectar: a gained Butterfly is worth `butterfly` per use left (a reroll that returns at each Refresh) plus
 * `vp` per Nectar its holder has grafted (1 VP per Butterfly at game end). Stealing also takes `deny.share` of
 * the owner's worth from them, so a steal beats the Grove (designer: "no question steal the butterfly").
 * Someday Sunflower: two Sunlight tokens at the designer-set token worth, the second with one more held.
 */
object FlowersACardPlay {
    val NECTAR = GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT

    private fun nectars(creature: List<dugsolutions.leaf.v35.player.decision.context.CreatureCardView>) =
        creature.count { it.scoringRule == PlantScoringRule.PerButterfly }

    /**
     * Pips of owning one Butterfly for the rest of the game to a holder with [nectarCount] Nectars grafted:
     * `butterfly` per use left (Wisps, 17 Dec: it was one use before) plus `vp` per Nectar.
     */
    fun butterflyWorth(context: DecisionContext, nectarCount: Int, weights: PipEquivalents = PipEquivalents.current): Double =
        WispsCardPlay.ownedButterfly(context, weights) + nectarCount * weights.vp

    /**
     * Pips of taking [butterfly] from the Grove ([ownerId] null) or an opponent, or null when it is not there.
     * [minNectars] is 1 when Nectar itself takes it (it is grafted), 0 for a Pollinating Wisp.
     */
    fun sourceValue(
        context: DecisionContext,
        ownerId: PlayerId?,
        butterfly: Butterfly,
        weights: PipEquivalents = PipEquivalents.current,
        minNectars: Int = 1
    ): Double? {
        val mine = butterflyWorth(context, nectars(context.self.board.creature).coerceAtLeast(minNectars), weights)
        if (ownerId == null) return if (butterfly in context.grove.butterflies) mine else null
        val owner = context.opponents.firstOrNull { it.id == ownerId } ?: return null
        if (owner.board.butterflies.none { it.butterfly == butterfly }) return null
        return mine + weights["deny.share"] * butterflyWorth(context, nectars(owner.board.creature), weights)
    }

    /** Pips of turning own face-down Butterflies up (worth nothing extra when the Refresh is due anyway). */
    fun refreshValue(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Double {
        val creature = context.self.board.creature
        val refreshDue = creature.count { it.isFaceUp } <= 1 && creature.none { it.isFaceUp && it.effect != NECTAR }
        return context.self.board.butterflies.count { !it.isFaceUp } * (if (refreshDue) weights.butterflyRefreshDue else weights.butterfly)
    }

    /** Best gain or steal plus the refresh, in pips. */
    fun nectarPips(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Double {
        val sources = context.grove.butterflies.mapNotNull { sourceValue(context, null, it, weights) } +
            context.opponents.flatMap { o -> o.board.butterflies.mapNotNull { sourceValue(context, o.id, it.butterfly, weights) } }
        return (sources.maxOrNull() ?: 0.0) + refreshValue(context, weights)
    }

    /** Pips of Someday Sunflower's two Sunlight tokens, as many as the Grove holds. */
    fun sunflowerPips(context: DecisionContext): Double {
        var held = context.self.board.sunlight
        var total = 0.0
        repeat(minOf(2, context.grove.sunlight)) {
            val at = context.copy(self = context.self.copy(board = context.self.board.copy(sunlight = held)))
            total += SunlightTokenPriority.observe(at).estimatedPipValue
            held++
        }
        return total
    }
}
