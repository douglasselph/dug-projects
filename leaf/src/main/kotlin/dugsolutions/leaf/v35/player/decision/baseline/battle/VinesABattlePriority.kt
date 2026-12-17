package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesACardPlay
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import kotlin.math.roundToInt
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.OpponentView
import dugsolutions.leaf.v35.player.decision.context.SelfPlayerView

/**
 * Vines A in Battle (designer-agreed 17 Dec 2026). Vine and Punishment's Strike-row reduction is a
 * collateral projection (`BattleCollateralActivationPriority`); the other three are scored here:
 * - Vine Yield: each VP at the weights file's `vp` (1 point per pip of Strike margin, as in Cultivation);
 * - Vine and Again: the best Spent Root or Vine effect, scored as if that card were activated now;
 * - Shift Happens: flip down the opponent's Ready Root or Vine whose Battle effect would do the most,
 *   scored from their side; or, with Sunlight held for another Main Action, ready your best Spent Plant.
 */
class VinesABattlePriority(
    private val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry()
) {
    private val origin = BattleUtilityPolicy.ORIGIN

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? = when (effect) {
        GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS -> vineYield(context)
        VinesACardPlay.VINE_AND_AGAIN -> vineAndAgain(context)
        VinesACardPlay.SHIFT -> shift(context)
        else -> null
    }

    private fun vineYield(context: DecisionContext): PriorityScore {
        val openIndices = context.battle?.rows.orEmpty().filterNot { it.closed }
            .flatMap { row -> row.forPlayer(context.self.id)?.dice.orEmpty() }.map { it.handIndex }.toSet()
        val ones = context.self.board.hand.count { it.index in openIndices && it.value == 1 }
        val limit = if (context.self.board.creature.any { it.type == PlantType.FLOWER }) 2 else 1
        val vp = minOf(limit, ones)
        if (vp == 0) return PriorityScore(origin - 100).adjusted(0, "No die showing 1 in an open Strike")
        return PriorityScore(origin).adjusted(BattleResourceUtility.immediateVp(vp), "$vp VP at the weights file's VP worth")
    }

    /** The Battle score of using [card]'s effect now, from [context]'s point of view. */
    fun effectScore(context: DecisionContext, card: CreatureCardView): PriorityScore? {
        if (card.effect in VinesACardPlay.NESTED) return null
        return BattleMainPriority.plantScore(context, card.name, card.effect, card.id, cardScorers, cardScorers.forPlant(card))
    }

    private fun vineAndAgain(context: DecisionContext): PriorityScore {
        val best = VinesACardPlay.reuseCandidates(context)
            .mapNotNull { card -> effectScore(context, card)?.let { card to it } }
            .maxByOrNull { it.second.total }
            ?: return PriorityScore(origin - 100).adjusted(0, "No Spent Root or Vine to reuse")
        return best.second.adjusted(0, "Reuses ${best.first.title}'s effect")
    }

    /**
     * What flipping down [card] denies its owner: `deny.share` of their score for it, seen from their side,
     * above origin (they can often get the same swing another way; designer, 17 Dec).
     */
    fun denial(context: DecisionContext, owner: OpponentView, card: CreatureCardView): Int {
        val theirs = asSeenBy(context, owner)
        val full = ((effectScore(theirs, card)?.total ?: origin) - origin).coerceAtLeast(0)
        return (full * PipEquivalents.current["deny.share"]).roundToInt()
    }

    private fun shift(context: DecisionContext): PriorityScore {
        val denial = context.opponents.flatMap { owner ->
            owner.board.creature.filter { it.isFaceUp && (it.type == PlantType.ROOT || it.type == PlantType.VINE) }
                .map { card -> card to denial(context, owner, card) }
        }.maxByOrNull { it.second }
        val own = if (context.self.board.sunlight > 0) {
            context.self.board.creature.filter { it.isFaceDown }
                .mapNotNull { card -> effectScore(context, card)?.let { card to (it.total - origin).coerceAtLeast(0) } }
                .maxByOrNull { it.second }
        } else null
        if (denial == null && own == null) return PriorityScore(origin - 100).adjusted(0, "No card worth flipping")
        return if ((own?.second ?: -1) > (denial?.second ?: -1)) {
            PriorityScore(origin).adjusted(own!!.second, "Readies ${own.first.title} for the Sunlight Main Action")
        } else {
            PriorityScore(origin).adjusted(denial!!.second, "Flips down the opponent's ${denial.first.title}")
        }
    }

    companion object {
        /** [context] as [owner] sees it: their board as self, ours among the opponents. */
        fun asSeenBy(context: DecisionContext, owner: OpponentView): DecisionContext = context.copy(
            self = SelfPlayerView(owner.board, emptyList()),
            opponents = listOf(OpponentView(context.self.board, context.self.wispCount)) +
                context.opponents.filter { it.id != owner.id }
        )
    }
}
