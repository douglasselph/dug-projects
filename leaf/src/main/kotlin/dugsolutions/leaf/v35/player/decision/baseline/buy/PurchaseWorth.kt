package dugsolutions.leaf.v35.player.decision.baseline.buy

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleOEdelweissAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Critter
import kotlin.math.roundToInt

/**
 * What a purchase is worth to this player, in pips (designer, 18 Dec 2026). Buy compares whole plans by
 * the sum of these.
 *
 * - **Plant:** its VP at `vp` (`vp.last_cultivation_round` in the last Cultivation round), plus its effect's
 *   gain per use x uses left. The gain is measured by the card's own play evaluator, as if every Plant were
 *   Ready, averaged over 12 hashed rolls of the player's next hand in draw order, and includes the change the new Plant makes to the gains and VP of
 *   the Plants already grafted (Saplink Trellis, Sapping Snapdragon). Uses left are
 *   `buy.plant_uses_per_round` x rounds left. A Growth Pop the purchase reaches adds the Plants' typical
 *   gain x rounds left x `buy.growth_pop_use_share`.
 * - **Die:** see [die]: what it does to the dice the player will hold in the next Battle (designer
 *   scenarios, 18 Dec 2026). A die below the player's average is worth less than nothing unless the player
 *   is short of dice.
 * - **Critter spent:** `bee.held` / `worm.held` each.
 *
 * A Plant's rounds left count the rounds after this one; a Battle round counts `buy.battle_round_factor`.
 * Gains are cached by Creature make-up for one Buy decision: create one instance per decision.
 */
internal class PurchaseWorth(
    /** The context of the Buy decision; its hand is the hand every Plant gain is measured on. */
    private val measureContext: DecisionContext,
    private val cardScorers: HumanBaselineCardScorerRegistry,
    private val policy: HumanBaselinePolicy,
    private val weights: PipEquivalents = PipEquivalents.current
) {
    companion object {
        private const val TYPICAL_HANDS = 12
        private const val MIN_HAND_DICE = 3

        /**
         * The dice of the player's next hand (designer, 19 Dec 2026): a Draw takes the smallest Supply die, and
         * the Discard (where this Buy's Hand dice go) refills the Supply only when it is empty, so the next
         * dice are the Supply smallest first, then the Discard smallest first. The hand is [handSize] dice, at
         * least [MIN_HAND_DICE], and no more than the player owns.
         */
        internal fun nextHand(supply: List<Int>, discard: List<Int>, handSize: Int): List<Int> {
            val order = supply.sorted() + discard.sorted()
            return order.take(handSize.coerceAtLeast(MIN_HAND_DICE))
        }

        /** SplitMix64 finalizer: a fixed, well-spread hash. */
        private fun mix(value: Long): Long {
            var z = value + -0x61c8864680b583ebL
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            return z xor (z ushr 31)
        }
    }

    data class Part(val pips: Double, val reason: String)

    private val gainCache = mutableMapOf<String, Map<String, Double>>()

    /** Cultivation rounds after this one, plus Battle rounds weighted by `buy.battle_round_factor`. */
    fun roundsLeft(context: DecisionContext = measureContext): Double {
        val progress = context.progress
        val currentCultivation = if (context.phase == RoundCardType.CULTIVATION) 1 else 0
        val cultivation = ((progress.cultivationRoundsRemaining ?: 0) - currentCultivation).coerceAtLeast(0)
        val battle = (progress.battleRoundsRemaining ?: 0).coerceAtLeast(0)
        return cultivation + weights["buy.battle_round_factor"] * battle
    }

    fun vpWorth(context: DecisionContext): Double =
        if (context.progress.isFinalCultivationRound) weights.vpLastCultivationRound else weights.vp

    /**
     * Worth of grafting [added] into [before] (the Creature without it); [stateContext] carries the player's
     * dice and round at this point of the plan.
     */
    fun plant(stateContext: DecisionContext, before: List<CreatureCardView>, added: CreatureCardView): List<Part> {
        val after = before + added
        val rounds = roundsLeft(stateContext)
        val vpRate = vpWorth(stateContext)
        val parts = mutableListOf<Part>()

        val vp = projectedVp(after, added)
        if (vp > 0) parts += Part(vp * vpRate, "$vp VP at ${fmt(vpRate)} pips")

        val gainsBefore = gains(before)
        val gainsAfter = gains(after)
        val uses = weights["buy.plant_uses_per_round"] * rounds
        val ownGain = gainsAfter[added.name] ?: 0.0
        if (ownGain > 0.0 && uses > 0.0) {
            parts += Part(ownGain * uses, "Effect gains ${fmt(ownGain)} pips a use x ${fmt(uses)} uses left")
        }
        val synergyGain = before.sumOf { (gainsAfter[it.name] ?: 0.0) - (gainsBefore[it.name] ?: 0.0) }
        if (synergyGain != 0.0 && uses > 0.0) {
            parts += Part(synergyGain * uses, "Changes your other Plants' gains by ${fmt(synergyGain)} pips a use")
        }
        val synergyVp = before.sumOf { projectedVp(after, it) - projectedVp(before, it) }
        if (synergyVp != 0) parts += Part(synergyVp * vpRate, "Changes your other Plants' VP by $synergyVp")

        if (PurchasePriority.reachedGrowthPop(stateContext) != null) {
            val typical = if (after.isEmpty()) 0.0 else after.map { gainsAfter[it.name] ?: 0.0 }.average()
            val pop = typical * rounds * weights["buy.growth_pop_use_share"]
            if (pop > 0.0) parts += Part(pop, "Reaches a Growth Pop: ${fmt(typical)} pips a use x ${fmt(rounds)} rounds x " +
                fmt(weights["buy.growth_pop_use_share"]))
        }
        return parts
    }

    /**
     * Worth of adding a die with [sides] to the dice the player owns in [stateContext] (designer scenarios,
     * 18 Dec 2026). A human glances at the dice they will hold in the next Battle, so this does not scale
     * with rounds left; only the last Battle phase halves it.
     * - `buy.die_per_lift_pip` per pip the die moves the player's dice average (negative below it);
     * - for a die that raises the average, `buy.die_per_pip_below_target` per pip the average falls short of
     *   `buy.die_target_average`;
     * - below `buy.dice_minimum` dice (a draw of 3 plus up to 2 more to survive a Battle),
     *   `buy.die_short_per_pip` per pip of the die's average roll;
     * - all of it x `buy.die_last_battle_share` when one Battle is left.
     */
    fun die(stateContext: DecisionContext, sides: Int): List<Part> {
        val board = stateContext.self.board
        val owned = board.supply + board.hand + board.discard
        val average = if (owned.isEmpty()) 0.0 else owned.map { DieValueHeuristics.expectedRoll(it.sides) }.average()
        val roll = DieValueHeuristics.expectedRoll(sides)
        val lift = roll - average
        val lastPhase = (stateContext.progress.battleRoundsRemaining ?: 0) <= 1
        val share = if (lastPhase) weights["buy.die_last_battle_share"] else 1.0
        val shareNote = if (lastPhase) " x ${fmt(share)} (one Battle left)" else ""
        val parts = mutableListOf(
            Part(lift * weights["buy.die_per_lift_pip"] * share, "D$sides: ${fmt(lift)} pips against your dice's average of ${fmt(average)}$shareNote")
        )
        val target = weights["buy.die_target_average"]
        if (lift > 0.0 && average < target) {
            parts += Part((target - average) * weights["buy.die_per_pip_below_target"] * share,
                "Your dice average ${fmt(target - average)} pips below ${fmt(target)}$shareNote")
        }
        val minimum = weights["buy.dice_minimum"].toInt()
        if (owned.size < minimum) {
            parts += Part(roll * weights["buy.die_short_per_pip"] * share,
                "Only ${owned.size} dice, short of $minimum: a whole D$sides in your hands$shareNote")
        }
        return parts
    }

    fun critter(critter: Critter): Double = when (critter) {
        Critter.BEE -> weights["bee.held"]
        Critter.WORM -> weights["worm.held"]
    }

    private fun projectedVp(creature: List<CreatureCardView>, card: CreatureCardView): Int {
        val context = measureContext.copy(self = measureContext.self.copy(board = measureContext.self.board.copy(creature = creature)))
        return CardScoringHelpers.projectedVp(context, card.scoringRule)
    }

    /**
     * Each Plant's measured gain per use, in pips, with every Plant Ready: the average over [typicalHands].
     * Plants act on future hands, not on the Hand now being spent, so the Buy hand's own quirks (a total just
     * short of a Buy cost, a die showing 1) must not decide what a Plant is worth.
     */
    private fun gains(creature: List<CreatureCardView>): Map<String, Double> {
        // Copies of a card gain the same, and order does not matter: key by the multiset of names.
        val key = creature.map { "${it.name}:${it.effect}" }.sorted().joinToString("|")
        return gainCache.getOrPut(key) {
            val ready = creature.map { it.copy(facing = CreatureCard.Facing.FACE_UP) }
            val distinct = ready.distinctBy { it.name }
            val totals = mutableMapOf<String, Double>()
            typicalHands.forEach { hand ->
                val context = measureContext.copy(
                    phase = RoundCardType.CULTIVATION,
                    self = measureContext.self.copy(board = measureContext.self.board.copy(creature = ready, hand = hand))
                )
                val power = policy.normalPurchasingPower(context)
                distinct.forEach { card -> totals[card.name] = (totals[card.name] ?: 0.0) + gain(context, card, power) }
            }
            totals.mapValues { (_, total) -> total / typicalHands.size }
        }
    }

    private fun gain(context: DecisionContext, card: CreatureCardView, power: Int): Double {
        val score = if (card.effect == GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE) {
            BattleOEdelweissAnalyzer(cardScorers).topLevelPriority(context, card.id)?.total ?: PipScale.ORIGIN
        } else if (cardScorers.findByName(card.name) != null) {
            cardScorers.forPlant(card).playScore(context, CardPhase.CULTIVATION, card.name, power).total
        } else {
            // A card outside the catalog (test fixtures, research variants): score its effect directly.
            CardScoringHelpers.playScore(context, CardPhase.CULTIVATION, card.effect, card.name, PipScale.ORIGIN, power).total
        }
        return ((score - PipScale.ORIGIN).toDouble() / PipScale.POINTS_PER_PIP).coerceAtLeast(0.0)
    }

    /**
     * [TYPICAL_HANDS] copies of the player's next hand ([nextHand]) with faces picked by a fixed hash, so the
     * measure is the same every time, does not depend on the order dice sit in, and draws on neither the
     * mechanical nor the strategy random stream.
     */
    private val typicalHands: List<List<DieView>> by lazy {
        val board = measureContext.self.board
        val next = nextHand(board.supply.map { it.sides }, (board.discard + board.hand).map { it.sides }, board.hand.size)
        if (next.isEmpty()) return@lazy listOf(board.hand)
        List(TYPICAL_HANDS) { k ->
            next.mapIndexed { slot, sides ->
                DieView(slot, sides, 1 + Math.floorMod(mix(k.toLong() * 1_000 + slot + 500), sides.toLong()).toInt())
            }
        }
    }

    private fun fmt(value: Double): String = ((value * 100).roundToInt() / 100.0).toString()
}

