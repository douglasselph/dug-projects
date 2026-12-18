package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.wisp.domain.WispCard
import kotlin.math.ceil
import kotlin.math.max

/**
 * Wisps (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md), in pips. An unplayed Wisp scores its VP at game end
 * and playing it gives that VP up, so a Wisp is played only when its measured gain beats its VP.
 *
 * - Pollinating Wisp: an owned Butterfly is worth `butterfly` per use left (one per `butterfly.rounds_per_use`
 *   rounds left), plus `vp` per Nectar grafted; taking it from an opponent adds `deny.share` of their worth.
 *   Refreshing your own face-down one is one use.
 * - Whispering Wings: the two best critters in the Grove, at `bee.held` and `worm.held`.
 * - Pocketed Spark: the Mulch stores the biggest Discard die, worth its average roll later.
 * - Wisp of Honor: the stolen Wisp's VP (unseen until played: the deck's average) plus the denial.
 * - Berry Patient: 1 VP per opponent holding a Wisp (each gives its least useful) plus the denial.
 * The denial is `deny.share` split across the opponents: a VP taken slows only that one opponent.
 * Overgrowth, Pollen Theft and Wisp's Last Word keep their measured effect scoring.
 */
object WispsCardPlay {
    /** Average end-game VP of an official Wisp a player can hold: 36 VP over 32 cards (Wispquake is a deck event). */
    const val AVERAGE_WISP_VP = 36.0 / 32.0

    private val BUTTERFLY_OF = mapOf(
        GameEffect.GAIN_OR_REFRESH_GREEN_BUTTERFLY to Butterfly.GREEN,
        GameEffect.GAIN_OR_REFRESH_PURPLE_BUTTERFLY to Butterfly.PURPLE,
        GameEffect.GAIN_OR_REFRESH_RED_BUTTERFLY to Butterfly.RED,
        GameEffect.GAIN_OR_REFRESH_YELLOW_BUTTERFLY to Butterfly.YELLOW
    )

    fun isPollinating(effect: GameEffect) = effect in BUTTERFLY_OF

    /** Rounds left in the game, this one included. */
    fun roundsLeft(context: DecisionContext): Int =
        (context.progress.totalRounds - context.progress.roundsCompleted).coerceAtLeast(1)

    /** Uses an owned Butterfly will get: one per `butterfly.rounds_per_use` rounds left, at least one. */
    fun butterflyUses(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Int =
        max(1, ceil(roundsLeft(context) / weights["butterfly.rounds_per_use"]).toInt())

    /** Pips of owning a Butterfly for the rest of the game, before any Nectar VP. */
    fun ownedButterfly(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Double =
        weights.butterfly * butterflyUses(context, weights)

    /** The VP a played Wisp gives up, in pips (Cultivation) or Battle points (1 per pip). */
    fun vpCost(context: DecisionContext, card: WispCard, battle: Boolean, weights: PipEquivalents = PipEquivalents.current): Double =
        card.endGameVp * if (battle) weights.vp else CardScoringHelpers.vpPips(context, weights)

    /** Pollinating Wisp: refresh your own, or gain it from the Grove or an opponent. */
    fun pollinatingPips(context: DecisionContext, effect: GameEffect, weights: PipEquivalents = PipEquivalents.current): Double {
        val butterfly = BUTTERFLY_OF[effect] ?: return 0.0
        context.self.board.butterflies.firstOrNull { it.butterfly == butterfly }?.let { own ->
            return if (own.isFaceUp) 0.0 else weights.butterfly
        }
        val owner = context.opponents.firstOrNull { o -> o.board.butterflies.any { it.butterfly == butterfly } }
        return FlowersACardPlay.sourceValue(context, owner?.id, butterfly, weights, minNectars = 0) ?: 0.0
    }

    /** Whispering Wings: the two best critters the Grove holds. */
    fun critterPips(context: DecisionContext, weights: PipEquivalents = PipEquivalents.current): Double {
        val bees = minOf(2, context.grove.bees)
        val worms = minOf(2 - bees, context.grove.worms)
        return bees * weights["bee.held"] + worms * weights["worm.held"]
    }

    /** Pocketed Spark: the biggest Discard die stored for later, at its average roll. */
    fun pocketedSparkPips(context: DecisionContext): Double =
        context.self.board.discard.maxOfOrNull { DieValueHeuristics.expectedRoll(it.sides) } ?: 0.0

    /** Denying one opponent a VP: `deny.share` split across the opponents, since it slows only one of them. */
    private fun denyShare(context: DecisionContext, weights: PipEquivalents) =
        weights["deny.share"] / context.opponents.size.coerceAtLeast(1)

    /** Wisp of Honor: the stolen Wisp's VP, unseen, plus the denial; nothing with no opponent Wisp. */
    fun honorPips(context: DecisionContext, battle: Boolean, weights: PipEquivalents = PipEquivalents.current): Double {
        if (context.opponents.none { it.wispCount > 0 }) return 0.0
        val vp = if (battle) weights.vp else CardScoringHelpers.vpPips(context, weights)
        return AVERAGE_WISP_VP * vp * (1 + denyShare(context, weights))
    }

    /**
     * Berry Patient: 1 VP from each opponent holding a Wisp (each gives its least useful), plus the denial split
     * across opponents (designer, 17 Dec: kept with 2 or 3 players, played with 4 when every opponent holds one).
     */
    fun berryPips(context: DecisionContext, battle: Boolean, weights: PipEquivalents = PipEquivalents.current): Double {
        val vp = if (battle) weights.vp else CardScoringHelpers.vpPips(context, weights)
        return context.opponents.count { it.wispCount > 0 } * vp * (1 + denyShare(context, weights))
    }
}
