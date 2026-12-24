package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersACardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesACardPlay
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import kotlin.math.roundToInt

/**
 * Flowers A in Battle (designer-agreed 17 Dec 2026), 1 point per pip of Strike margin, a VP at `vp`:
 * - Bloom Backbone: every die raised 2 per grafted Flower, by the Raise planner.
 * - Sapping Snapdragon: the Raise and the cut together ([SnapdragonBattlePriority]).
 * - Alluring Nectar: the Butterfly gained or stolen (its pips, VP included) and the refresh, plus each Ready
 *   Butterfly's free keep-the-better reroll on the own Strike die with most to gain. Its gain is what matters
 *   (designer): it beats a +4 that changes nothing, and loses to a +4 that changes a Strike.
 * - Someday Sunflower: the first token funds the best other Ready Plant now (its Battle score above the origin);
 *   the second is kept for a later Battle at the token worth.
 */
class FlowersABattlePriority(
    private val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
    private val policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
) {
    private val origin = BattleUtilityPolicy.ORIGIN
    private val vinesC = VinesCBattlePriority(cardScorers, policy)

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? {
        if (context.battle == null) return null
        return when (effect) {
            GameEffect.RAISE_ALL_TWO_PER_FLOWER -> {
                val amount = 2 * context.self.board.creature.count { it.type == PlantType.FLOWER }
                BattleProjectedActionScore.fromCompleteProjection(vinesC.raiseAllOpen(context, amount), "+$amount on every die")
            }
            SnapdragonBattlePriority.EFFECT -> SnapdragonBattlePriority(policy).score(context)
            FlowersACardPlay.NECTAR -> {
                val butterflies = FlowersACardPlay.nectarPips(context)
                val ready = context.self.board.butterflies.size + (if (butterflies > 0.0) 1 else 0)
                val rerolls = vinesC.openDiceOf(context)
                    .map { DieValueHeuristics.expectedKeepBestRerollGain(it.sides, it.value) }
                    .sortedDescending().take(ready).sum()
                BattleProjectedActionScore.fromCompleteProjection(butterflies + rerolls, "Butterfly gained or stolen, plus free rerolls")
            }
            GameEffect.GAIN_TWO_SUNLIGHT_TOKENS -> {
                val gained = minOf(2, context.grove.sunlight)
                if (gained == 0) return BattleProjectedActionScore.fromCompleteProjection(0.0, "No Sunlight left in the Grove")
                // Funds another Plant, never a Sunflower: with two Ready, each would fund the other without end.
                val vinesA = VinesABattlePriority(cardScorers)
                val funded = context.self.board.creature.filter { it.isFaceUp && it.effect != effect }
                    .mapNotNull { vinesA.effectScore(context, it)?.let { s -> (s.total - origin).coerceAtLeast(0) } }
                    .maxOrNull() ?: 0
                val kept = if (gained > 1) FlowersACardPlay.sunflowerPips(context) / 2 else 0.0
                BattleProjectedActionScore.fromCompleteProjection(funded + kept, "Funds another Main Action now; keeps a token")
            }
            else -> null
        }
    }
}
