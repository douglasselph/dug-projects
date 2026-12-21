package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.OpponentView
import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import kotlin.math.roundToInt

/**
 * Vines B in Battle (designer-agreed 17 Dec 2026). Low & Behold is a direct own-die projection
 * (`BattleDirectDieActivationPriority`); the other three are scored here:
 * - Saplink Trellis: the best placement of its +1s (two different dice per Root or Vine), by Strike projection;
 * - Vine and Dine: the best capped +5 by Strike projection, less the paid critter's +1 or +2;
 * - Parting Thorn: the best legal Wound. A Ready card flipped down is worth `deny.share` of what it would do
 *   for its owner; once all their Plants are Spent, a Snip is worth `wound.snip_battle` plus the card's VP.
 */
class VinesBBattlePriority(
    private val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
    policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),
    private val weights: PipEquivalents = PipEquivalents.current
) {
    private val origin = BattleUtilityPolicy.ORIGIN
    private val raises = RootsBBattlePriority(policy)

    fun score(context: DecisionContext, effect: GameEffect): PriorityScore? = when (effect) {
        GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE -> saplink(context)
        in VinesBCardPlay.VINE_AND_DINE -> vineAndDine(context)
        VinesBCardPlay.PARTING_THORN -> partingThorn(context)
        else -> null
    }

    private fun openDice(context: DecisionContext): List<EffectDieChoice> =
        context.battle?.rows.orEmpty().filterNot { it.closed }.flatMap { row ->
            row.forPlayer(context.self.id)?.takeUnless { it.withdrawn }?.dice.orEmpty()
                .map { EffectDieChoice(it.handIndex, it.sides, it.value) }
        }

    private fun saplink(context: DecisionContext): PriorityScore {
        val count = context.self.board.creature.count { it.type == PlantType.ROOT || it.type == PlantType.VINE }
        val plan = raises.fourMorePlan(context, openDice(context), remaining = 2 * count, perDieCap = count)
            ?: return PriorityScore(origin - 100).adjusted(0, "No die can take a Raise")
        return BattleProjectedActionScore.fromCompleteProjection(plan.second, "Best placement of $count pairs of +1")
    }

    private fun vineAndDine(context: DecisionContext): PriorityScore {
        val critter = VinesBCardPlay.cheapestCritter(context)
            ?: return PriorityScore(origin - 100).adjusted(0, "No Bee or Worm to pay")
        val best = openDice(context).mapNotNull { raises.fourMorePlan(context, listOf(it), 5)?.second }.maxOrNull()
            ?: return PriorityScore(origin - 100).adjusted(0, "No die can take a Raise")
        return BattleProjectedActionScore.fromCompleteProjection(best, "Best +5 Raise")
            .adjusted(-VinesBCardPlay.critterPips(critter), "Pays a ${critter.name.lowercase()} back to the Grove")
    }

    /** Parting Thorn flipping [card] down: `deny.share` of its owner's score for it, above origin. */
    fun flipValue(context: DecisionContext, owner: OpponentView, card: CreatureCardView): Int =
        VinesABattlePriority(cardScorers).denial(context, owner, card)

    /** Parting Thorn Snipping [card]: `wound.snip_battle` plus its VP for its owner at `vp`. */
    fun snipValue(context: DecisionContext, owner: OpponentView, card: CreatureCardView): Int {
        val vp = CardScoringHelpers.projectedVp(VinesABattlePriority.asSeenBy(context, owner), card.scoringRule)
        return (weights["wound.snip_battle"] + vp * weights.vp).roundToInt()
    }

    private fun partingThorn(context: DecisionContext): PriorityScore {
        val options = context.opponents.flatMap { owner ->
            val ready = owner.board.creature.filter { it.isFaceUp }
            if (ready.isNotEmpty()) ready.map { "Flips down the opponent's ${it.title}" to flipValue(context, owner, it) }
            else owner.board.creature.filter { it.isSnippable }.map { "Snips the opponent's ${it.title}" to snipValue(context, owner, it) }
        }
        val best = options.maxByOrNull { it.second }
            ?: return PriorityScore(origin - 100).adjusted(0, "No opponent Plant to Wound")
        return PriorityScore(origin).adjusted(best.second, best.first)
    }
}
