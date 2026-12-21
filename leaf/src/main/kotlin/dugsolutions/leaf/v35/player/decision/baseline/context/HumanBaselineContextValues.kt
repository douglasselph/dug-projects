package dugsolutions.leaf.v35.player.decision.baseline.context

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.common.PurchaseThresholdChange
import dugsolutions.leaf.v35.player.decision.baseline.common.PurchaseThresholdHeuristics
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.round.domain.RoundCardType

/** Public, shallow phase look-ahead shared by Human Baseline decisions. */
object PhaseProximity {
    fun nextPhase(context: DecisionContext): RoundCardType? =
        context.progress.upcomingRoundTypes.firstOrNull()

    fun battleIsNext(context: DecisionContext): Boolean =
        nextPhase(context) == RoundCardType.BATTLE

    fun roundsUntilBattle(context: DecisionContext): Int? {
        val index = context.progress.upcomingRoundTypes.indexOf(RoundCardType.BATTLE)
        return if (index < 0) null else index + 1
    }
}

data class CreatureRefreshObservation(
    val faceUpCount: Int,
    val faceDownCount: Int,
    val immediateRefresh: Boolean,
    val twoActionRefreshOpportunity: Boolean,
    val battleIsNext: Boolean,
    val restoredCards: List<String>,
    val restoredCultivationBaseTotal: Int,
    val restoredBattleBaseTotal: Int
)

/**
 * Describes the shallow refresh opportunity created by consuming one face-up Plant.
 * It intentionally assigns no calibrated priority bonus yet.
 */
class CreatureRefreshValue(
    private val scorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry()
) {
    /** Refresh credit: the weights file's `refresh.*`; on the last Ready Plant each restored Plant counts `hold_for_battle.max`. */
    fun priorityAdjustment(
        observation: CreatureRefreshObservation,
        weights: PipEquivalents = PipEquivalents.current
    ): Int = when {
        observation.faceDownCount == 0 -> 0
        // Spending a Plant (17 Dec 2026): when the last Ready Plant is spent, each Plant brought back is worth a
        // Ready Plant, `hold_for_battle.max`. It used to be measured by the restored cards' hand-set bases, which no
        // longer differ (all at the origin).
        observation.immediateRefresh -> PipScale.points(weights["refresh.last_ready"] +
            minOf(weights["refresh.restored_max"], observation.faceDownCount * weights["hold_for_battle.max"]))
        // The two-Ready credit is unchanged: the designer's answer covered only the last Ready Plant.
        observation.twoActionRefreshOpportunity -> {
            val restored = if (observation.battleIsNext)
                observation.restoredBattleBaseTotal else observation.restoredCultivationBaseTotal
            weights.points("refresh.two_ready") + (restored / 50).coerceAtMost(weights.points("refresh.two_ready_restored_max"))
        }
        else -> 0
    }

    fun observe(context: DecisionContext, selected: CreatureCardView): CreatureRefreshObservation {
        val creature = context.self.board.creature
        require(selected in creature) { "Selected Plant is not in the acting player's Creature" }
        require(selected.isFaceUp) { "Refresh observation requires a face-up selected Plant" }
        val faceUp = creature.count { it.isFaceUp }
        val faceDown = creature.filter { it.isFaceDown }
        // R-12: the credit is for the other Spent Plants coming back. The selected card coming back
        // only undoes its own spending (a Draw would have kept it Ready), so it is not counted, and
        // with nothing else Spent there is no credit.
        val immediate = faceUp == 1
        val twoAction = faceUp == 2
        val restored = faceDown
        return CreatureRefreshObservation(
            faceUpCount = faceUp,
            faceDownCount = faceDown.size,
            immediateRefresh = immediate,
            twoActionRefreshOpportunity = twoAction,
            battleIsNext = PhaseProximity.battleIsNext(context),
            restoredCards = restored.map { it.name },
            restoredCultivationBaseTotal = restored.sumOf { scorers.forPlant(it).cultivationPlayBase },
            restoredBattleBaseTotal = restored.sumOf { scorers.forPlant(it).battlePlayBase }
        )
    }
}

data class PhasePreservationObservation(
    val battleIsNext: Boolean,
    val roundsUntilBattle: Int?,
    val cultivationBase: Int,
    val battleBase: Int,
    val battleValuePremium: Int,
    val immediateRefresh: Boolean,
    val twoActionRefreshOpportunity: Boolean,
    /** Ready Plants the coming Battle can activate: Main Actions, Sunlight, Growth Pops and chain links. */
    val battleActivationCapacity: Int,
    /** Other Ready Plants worth at least as much in Battle as this one. */
    val strongerOrEqualReadyPlants: Int,
    val holdsWater: Boolean,
    val preservationRelevant: Boolean,
    /** On the one value scale (base 35): its Battle base says nothing about its Battle worth. */
    val onScale: Boolean = false
) {
    /** True when enough better Ready Plants would fill every Battle activation anyway. */
    /**
     * Battle's Main Actions would not reach this Plant. Never for an on-scale card (designer, 17 Dec, R-15):
     * its Battle base is the shared origin, so ranking by it would always call it the weakest.
     */
    val surplusForBattle: Boolean get() = !onScale && strongerOrEqualReadyPlants >= battleActivationCapacity
}

/**
 * Hold or use a Ready Plant in Cultivation. A Plant spent now stays spent through the
 * coming Battle unless the Creature Refreshes first, so a sensible human keeps the
 * Plants that Battle will actually use. The cost applies when Battle is next (in full)
 * or two rounds away (reduced), never when this activation itself Refreshes the
 * Creature, and never for a surplus Plant that better Ready Plants would displace from
 * Battle's limited activations. Holding Water, or a two-action Refresh opportunity,
 * reduces it. Detailed planning of a particular Battle sequence is left to trained players.
 * All numbers come from [HumanBaselinePolicy].
 */
class PhasePreservationValue(
    private val scorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
    private val refreshValue: CreatureRefreshValue = CreatureRefreshValue(scorers),
    private val policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
) {
    companion object {
        /** Rulebook: normally two Main Action tokens per round. */
        private const val BATTLE_MAIN_ACTIONS = 2

        /** Effects that activate another Ready Plant, and how many. */
        private val CHAIN_LINKS = mapOf(
            GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE to 2,
            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT to 1,
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT to 1,
            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT to 1,
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT to 1,
            GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA to 1,
            GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE to 1,
            GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE to 1
        )
    }

    /** Negative means preserve the Plant for the coming Battle. */
    fun priorityAdjustment(observation: PhasePreservationObservation, context: DecisionContext = DecisionContext.EMPTY): Int {
        if (!observation.preservationRelevant || observation.surplusForBattle) return 0
        // Designer, 17 Dec (R-14): an on-scale card costs the full cap (`hold_for_battle.max`) to spend before Battle,
        // since its Battle base is the shared origin; off-scale cards keep the share of their Battle base.
        var penalty = if (observation.onScale) {
            policy.holdForBattleMaxPenalty(context)
        } else {
            ((observation.battleBase.coerceAtLeast(0) * policy.holdForBattlePercentOfBattleValue(context)) / 100)
                .coerceAtMost(policy.holdForBattleMaxPenalty(context))
        }
        if (observation.roundsUntilBattle == 2) penalty = penalty * policy.holdForBattleTwoRoundsAwayPercent(context) / 100
        if (observation.holdsWater) penalty = penalty * policy.holdForBattleWithWaterPercent(context) / 100
        if (observation.twoActionRefreshOpportunity) penalty /= 2
        return -penalty
    }

    fun observe(context: DecisionContext, card: CreatureCardView): PhasePreservationObservation {
        val scorer = scorers.forPlant(card)
        val refresh = refreshValue.observe(context, card)
        val roundsUntilBattle = PhaseProximity.roundsUntilBattle(context)
        val board = context.self.board
        val otherReady = board.creature.filter { it.isFaceUp && it.id != card.id }
        val capacity = BATTLE_MAIN_ACTIONS + board.sunlight + board.earnedGrowthPops.size +
            otherReady.sumOf { CHAIN_LINKS[it.effect] ?: 0 }
        val battleBase = scorer.battlePlayBase
        return PhasePreservationObservation(
            battleIsNext = roundsUntilBattle == 1,
            roundsUntilBattle = roundsUntilBattle,
            cultivationBase = scorer.cultivationPlayBase,
            battleBase = battleBase,
            battleValuePremium = battleBase - scorer.cultivationPlayBase,
            immediateRefresh = refresh.immediateRefresh,
            twoActionRefreshOpportunity = refresh.twoActionRefreshOpportunity,
            battleActivationCapacity = capacity,
            strongerOrEqualReadyPlants = otherReady.count { scorers.forPlant(it).battlePlayBase >= battleBase },
            holdsWater = board.water > 0,
            preservationRelevant = roundsUntilBattle != null && roundsUntilBattle <= 2 && !refresh.immediateRefresh,
            onScale = dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration.onScale(scorer)
        )
    }
}

data class FutureDieAvailabilityObservation(
    val dieSides: Int,
    val supplyDiceBeforeRecycle: Int,
    val lowerSidedDiscardDiceAhead: Int,
    val approximateDrawsUntilAvailable: Int,
    val roundsUntilBattle: Int?,
    val battleIsNext: Boolean,
    val expectedUpcomingSupplySides: List<Int>
)

/** Visible, approximate dice-cycle reasoning; no hidden RNG or future rolls. */
object FutureDiceAvailability {
    fun forDiscardDie(context: DecisionContext, die: DieView): FutureDieAvailabilityObservation {
        require(die in context.self.board.discard) { "Die must be in Discard" }
        val board = context.self.board
        val lowerAhead = board.discard.count { candidate ->
            candidate.index != die.index && (candidate.sides < die.sides ||
                (candidate.sides == die.sides && candidate.index < die.index))
        }
        return FutureDieAvailabilityObservation(
            dieSides = die.sides,
            supplyDiceBeforeRecycle = board.supply.size,
            lowerSidedDiscardDiceAhead = lowerAhead,
            approximateDrawsUntilAvailable = board.supply.size + lowerAhead + 1,
            roundsUntilBattle = PhaseProximity.roundsUntilBattle(context),
            battleIsNext = PhaseProximity.battleIsNext(context),
            expectedUpcomingSupplySides = board.supply.sortedWith(compareBy<DieView> { it.sides }.thenBy { it.index }).map { it.sides }
        )
    }
}

data class DicePoolQualityObservation(
    val ownedDiceCount: Int,
    val d4Count: Int,
    val d6Count: Int,
    val weakDieFraction: Double,
    val preparedMulchCount: Int,
    val nextSupplySides: List<Int>
)

/** Visible pool-quality facts. Deliberate cleanup randomness belongs in strategy code. */
object DicePoolQuality {
    fun observe(context: DecisionContext): DicePoolQualityObservation {
        val board = context.self.board
        val cycling = board.supply + board.hand + board.discard
        val stored = board.mulch.count { it.storedDieSides != null } + board.pendingMulch.count { it.storedDieSides != null }
        val owned = cycling.size + stored
        val d4 = cycling.count { it.sides == 4 }
        val d6 = cycling.count { it.sides == 6 }
        return DicePoolQualityObservation(
            ownedDiceCount = owned,
            d4Count = d4,
            d6Count = d6,
            weakDieFraction = if (cycling.isEmpty()) 0.0 else (d4 + d6).toDouble() / cycling.size,
            preparedMulchCount = stored,
            nextSupplySides = board.supply.sortedWith(compareBy<DieView> { it.sides }.thenBy { it.index }).map { it.sides }
        )
    }
}

data class PurchaseOpportunityObservation(
    val beforePower: Int,
    val afterPower: Int,
    val thresholdChange: PurchaseThresholdChange
)

/** Reuses the canonical Buy-threshold model instead of inventing another one. */
object PurchaseOpportunityCost {
    fun afterPowerChange(context: DecisionContext, valueChange: Int): PurchaseOpportunityObservation {
        val before = PurchaseThresholdHeuristics.purchasingPower(context.self.board)
        val after = (before + valueChange).coerceAtLeast(0)
        val change = PurchaseThresholdHeuristics.change(
            beforePower = before,
            afterPower = after,
            costs = PurchaseThresholdHeuristics.availableCostTiers(context.grove)
        )
        return PurchaseOpportunityObservation(before, after, change)
    }
}
