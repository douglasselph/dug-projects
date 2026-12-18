package dugsolutions.leaf.v35.player.decision.baseline.cultivation

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleOEdelweissAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesACardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.baseline.context.CreatureRefreshValue
import dugsolutions.leaf.v35.player.decision.baseline.context.PhasePreservationValue
import dugsolutions.leaf.v35.player.decision.context.DecisionContext

/**
 * Compares a legal Plant activation with the other Cultivation Main Actions.
 *
 * Card-local knowledge remains in [HumanBaselineCardScorerRegistry]: each Plant
 * supplies its ordinary Cultivation value and the shared card-scoring helpers
 * add the visible value the effect can realize in the current state. This
 * wrapper adds only cross-cutting Cultivation policy that should not be copied
 * into every individual Plant scorer.
 *
 * In particular:
 *
 * - Buy-threshold reasoning uses [HumanBaselinePolicy.normalPurchasingPower],
 *   so protected Critters are not silently treated as ordinary cash.
 * - A Plant whose effect unambiguously improves permanent dice-pool strength
 *   receives the same modest, capped development nudge used by other permanent
 *   dice-development actions such as Compost.
 * - Activating a Plant does not receive a generic "Plant development" bonus:
 *   activation reuses an already grafted Plant and does not increase Plant count.
 *
 * B6 aligns downstream Cultivation target/branch valuation with the visible
 * value used here: die-target effects share reserve-aware threshold assumptions,
 * and specialized branch effects such as Petal To Die 4 share branch scoring.
 * Broader Effect-choice certification remains a separate Milestone-2 area.
 */
object PlantActivationPriority {
    fun score(
        context: DecisionContext,
        card: CreatureCard,
        cardScorers: HumanBaselineCardScorerRegistry,
        policy: HumanBaselinePolicy,
        mainActionsRemaining: Int = 1,
        noEffect: Boolean = false
    ): PriorityScore {
        if (noEffect) return noEffectScore(context, card, cardScorers)
        // O Edelweiss plans its two choices; like every Plant it then carries the Refresh and hold-for-Battle
        // adjustments below (Flowers C, 17 Dec).
        var score = if ((context.self.board.creature.firstOrNull { it.id == card.id }?.effect ?: card.card.effect) ==
            GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE
        ) {
            BattleOEdelweissAnalyzer(cardScorers).topLevelPriority(context, card.id) ?: PriorityScore(RootsCCardPlay.ORIGIN)
        } else cardScorers.forPlant(card.card).playScore(
            context = context,
            phase = CardPhase.CULTIVATION,
            cardName = card.card.name,
            normalPurchasingPower = policy.normalPurchasingPower(context)
        )

        val selectedView = context.self.board.creature.firstOrNull { it.id == card.id }
        // Roots B (17 Dec): Root Well is worth the best use of the Water it makes available now.
        // When that use is a Refresh, Root Well comes back Ready, so it carries no holding cost.
        var refreshesItself = false
        if (selectedView != null && selectedView.effect == GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT) {
            val plan = RootsBCardPlay.rootWellPlan(context, selectedView, cardScorers, policy, score.base)
            score = if (plan == null) score.adjusted(0, "No Water to spend this round")
            else plan.activation.adjustments.fold(score) { acc, adjustment -> acc.adjusted(adjustment) }
            refreshesItself = plan?.use == RootsBCardPlay.WaterUse.REFRESH &&
                plan.supportScore > policy.cultivationDoneScore(context)
        }
        // Vines A (17 Dec): with a Main Action still to come, a Plant Shift Happens readies can be used now.
        if (selectedView != null && selectedView.effect in VinesBCardPlay.OWN_FLIP && mainActionsRemaining >= 2) {
            val later = VinesACardPlay.shiftCultivationGain(context, selectedView.id, cardScorers, mainActionAfter = false)
            val now = VinesACardPlay.shiftCultivationGain(context, selectedView.id, cardScorers, mainActionAfter = true)
            if (now > later) score = score.adjusted(now - later, "The readied Plant can use the Main Action still to come")
        }
        // Shift Happens flips a card itself, so its own value already covers the Refresh.
        if (selectedView != null && selectedView.isFaceUp && !refreshesItself && selectedView.effect !in VinesBCardPlay.OWN_FLIP) {
            val refreshValue = CreatureRefreshValue(cardScorers)
            val refresh = refreshValue.observe(context, selectedView)
            val refreshAdjustment = refreshValue.priorityAdjustment(refresh)
            // Spending a Plant (designer, 17 Dec): the Refresh counts even when the card gains nothing.
            if (refreshAdjustment != 0) {
                score = score.adjusted(refreshAdjustment, "Shared Creature Refresh Value")
            }

            val preservationValue = PhasePreservationValue(cardScorers, refreshValue, policy)
            val preservation = preservationValue.observe(context, selectedView)
            val preservationAdjustment = preservationValue.priorityAdjustment(preservation, context)
            if (preservationAdjustment != 0) {
                score = score.adjusted(preservationAdjustment, "Hold for Battle")
            }
        }

        if (permanentlyImprovesDicePool(selectedView?.effect ?: card.card.effect)) {
            val developmentBonus = policy.cultivationDiceDevelopmentBonus(context)
            if (developmentBonus != 0) {
                score = score.adjusted(
                    developmentBonus,
                    "Behind permanent dice-development target"
                )
            }
        }

        return score
    }

    /**
     * A Ready Plant with no possible effect, activated only to spend it (designer, 17 Dec 2026): worth the
     * all-Spent Refresh it triggers when it is the last Ready Plant and others are Spent. It then carries no
     * hold-for-Battle cost, since the Refresh makes it Ready again. Otherwise it is not worth a Main Action.
     */
    fun noEffectScore(context: DecisionContext, card: CreatureCard, cardScorers: HumanBaselineCardScorerRegistry): PriorityScore {
        val view = context.self.board.creature.firstOrNull { it.id == card.id && it.isFaceUp }
            ?: return PriorityScore(PipScale.ORIGIN - NO_REFRESH_PENALTY).adjusted(0, "No effect")
        val refreshValue = CreatureRefreshValue(cardScorers)
        val refresh = refreshValue.observe(context, view)
        if (!refresh.immediateRefresh || refresh.faceDownCount == 0) {
            return PriorityScore(PipScale.ORIGIN - NO_REFRESH_PENALTY).adjusted(0, "No effect and no Refresh: only spends the Plant")
        }
        return PriorityScore(PipScale.ORIGIN).adjusted(refreshValue.priorityAdjustment(refresh),
            "No effect: the last Ready Plant, spent to Refresh ${refresh.faceDownCount} Spent Plant(s)")
    }

    private const val NO_REFRESH_PENALTY = 100

    /**
     * Effects included here must improve the permanent dice pool regardless of
     * a later branch choice. Conditional effects stay out unless permanent
     * development is guaranteed by the chosen branch.
     */
    // Designer, 17 Dec (R-12): Root Awakening's upgraded die is kept, so it gets the same credit.
    private fun permanentlyImprovesDicePool(effect: GameEffect): Boolean =
        effect == GameEffect.UPGRADE_DIE_AND_USE_NOW || effect == GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW
}
