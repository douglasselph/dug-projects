package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorer
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.round.domain.RoundCard

object BattleMainPriority {
    fun intrinsicScore(
        context: DecisionContext,
        roundCard: RoundCard,
        action: BattleMainAction,
        cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry()
    ): PriorityScore =
        when (action) {
            BattleMainAction.Draw -> BattleDrawUtility.score(context)
            // Spending a Plant (17 Dec 2026): in Battle a no-effect activation changes no Strike, so it is never chosen
            // over a real option.
            is BattleMainAction.ActivatePlant -> if (action.noEffect) {
                PriorityScore(BattleUtilityPolicy.ORIGIN - 100).adjusted(0, "No effect: only spends the Plant")
            } else {
                val effectiveEffect = context.self.board.creature.firstOrNull { it.id == action.card.id }?.effect
                    ?: action.card.card.effect
                plantScore(context, action.card.card.name, effectiveEffect, action.card.id, cardScorers,
                    cardScorers.forPlant(action.card.card))
            }
            BattleMainAction.RoundEffect1 -> BattleRoundEffectPriority.score(context, roundCard.firstEffect.effect, cardScorers)
            BattleMainAction.RoundEffect2 -> BattleRoundEffectPriority.score(context, roundCard.secondEffect.effect, cardScorers)
        }

    /**
     * The Battle score of using a Plant's effect now, by effect: a Strike projection where one exists,
     * otherwise the normalized fallback. Shared by a Plant's own activation, Vine and Again's reuse of a
     * Spent card's effect, and Shift Happens's denial of an opponent's card (scored from their side).
     * [cardId] is needed only by O Edelweiss; without it that effect falls back.
     */
    fun plantScore(
        context: DecisionContext,
        plantName: String,
        effectiveEffect: GameEffect,
        cardId: CreatureCardId?,
        cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
        scorer: HumanBaselineCardScorer = cardScorers.forName(plantName)
    ): PriorityScore {
        val intrinsic = scorer.playScore(
            context = context,
            phase = CardPhase.BATTLE,
            cardName = plantName
        )
        val sapping = BattleSappingActivationPriority()
        val collateral = BattleCollateralActivationPriority()
        val directDie = BattleDirectDieActivationPriority()
        val reroll = BattleRerollActivationPriority()
        val projected = RootsBBattlePriority().score(context, effectiveEffect)
            ?: RootsCBattlePriority().score(context, effectiveEffect)
            ?: VinesABattlePriority(cardScorers).score(context, effectiveEffect)
            ?: VinesBBattlePriority(cardScorers).score(context, effectiveEffect)
            ?: VinesCBattlePriority(cardScorers).score(context, effectiveEffect)
            ?: FlowersABattlePriority(cardScorers).score(context, effectiveEffect)
            ?: FlowersBBattlePriority().score(context, effectiveEffect)
            ?: FlowersCBattlePriority(cardScorers).score(context, effectiveEffect)
        return if (projected != null) {
            projected
        } else if (sapping.isSapping(effectiveEffect)) {
            // Top-level action and downstream target selection use the
            // same complete deterministic projector, not a second
            // initial-Raise/row-need bonus from CardScoringHelpers.
            sapping.score(context, effectiveEffect, intrinsic.base) ?: BattlePlantFallbackScore.normalize(intrinsic)
        } else if (collateral.supports(effectiveEffect)) {
            collateral.score(context, effectiveEffect, intrinsic.base) ?: BattlePlantFallbackScore.normalize(intrinsic)
        } else if (effectiveEffect == GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS) {
            reroll.score(context, effectiveEffect, intrinsic) ?: BattlePlantFallbackScore.normalize(intrinsic)
        } else if (effectiveEffect in BattleDirectDieActivationPriority.DIRECT_EFFECTS) {
            directDie.score(context, effectiveEffect, intrinsic) ?: BattlePlantFallbackScore.normalize(intrinsic)
        } else if (effectiveEffect in BattleWithdrawalActivationPriority.EFFECTS) {
            BattleWithdrawalActivationPriority().score(context, effectiveEffect)
                ?: BattlePlantFallbackScore.normalize(intrinsic)
        } else if (effectiveEffect == GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE && cardId != null) {
            BattleOEdelweissAnalyzer(cardScorers)
                .topLevelPriority(context, cardId)
                ?: BattlePlantFallbackScore.normalize(intrinsic)
        } else {
            BattlePlantFallbackScore.normalize(intrinsic)
        }
    }

    /** Score actual Step-5 Final Main without credit for subsequent Support. */
    fun finalMainScore(
        context: DecisionContext,
        roundCard: RoundCard,
        action: BattleMainAction,
        cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry()
    ): PriorityScore {
        val effect = when (action) {
            BattleMainAction.RoundEffect1 -> roundCard.firstEffect.effect
            BattleMainAction.RoundEffect2 -> roundCard.secondEffect.effect
            else -> null
        }
        if (effect != null) {
            BattleRecoveryResourceUtility.finalMain(context, effect)?.let { return it }
        }
        return score(context, roundCard, action, cardScorers)
    }

    /**
     * All ordinary Battle Main call sites (First Main, Final Main, Sunlight-funded
     * Main, enabling-Support preview) must use the same consequence-aware scorer.
     * In particular, Final Main Draw must not get an unconditional +10 unrelated
     * to legal placement or projected Strike consequences.
     */
    fun score(
        context: DecisionContext,
        roundCard: RoundCard,
        action: BattleMainAction,
        cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry()
    ): PriorityScore = BattleFirstMainPriority(cardScorers)(context, roundCard, action)

}
