package dugsolutions.leaf.v35.player.decision.baseline.battle

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.SunlightTokenPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import kotlin.math.roundToInt

/**
 * Battle Round effects (Round cards, designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md), 1 point per pip; earlier
 * C04 notes follow. Contextual, observable Round-effect outcomes. Most resource effects
 * (Discard dice and Wisps) have no immediate Strike consequence. The historical D8 route is an
 * exception: its new immediate-use die is scored with the Strike projector.
 * A zero available gain must never receive the former high fixed score.
 * These values are not represented as BattleConsequenceValue or Strike VP.
 */
object BattleRoundEffectPriority {
    private const val ORIGIN = BattleResourceUtility.ORIGIN

    /**
     * A die gained for good (Round cards, designer-agreed 17 Dec 2026): drawn about once every 4 Cultivation
     * rounds, so worth `die.gained_per_cultivation_round` of its average roll per Cultivation round left.
     * Surge, Swell, Bubble and Endure's spared die use it.
     */
    fun lastingDiePips(context: DecisionContext, sides: Int, weights: PipEquivalents = PipEquivalents.current): Double =
        DieValueHeuristics.expectedRoll(sides) * weights["die.gained_per_cultivation_round"] *
            (context.progress.cultivationRoundsRemaining ?: 0).coerceAtLeast(0)

    /** Open Strikes where you are behind by a Wounding margin that Barkskin's 10 would spare. */
    private fun barkskinRows(context: DecisionContext): Int = context.battle?.rows.orEmpty().filterNot { it.closed }.count { row ->
        val mine = row.forPlayer(context.self.id)?.takeUnless { it.withdrawn } ?: return@count false
        val best = row.players.filter { it.playerId != context.self.id && !it.withdrawn }.maxOfOrNull { it.total } ?: return@count false
        (best - mine.total) in 5..9
    }

    /** What one Wound costs you: their best flip of your Ready Plant, or a Snip once all are Spent (VinesB weights). */
    private fun woundCost(context: DecisionContext, cardScorers: HumanBaselineCardScorerRegistry, weights: PipEquivalents): Int {
        val creature = context.self.board.creature
        val ready = creature.filter { it.isFaceUp }
        val vinesA = VinesABattlePriority(cardScorers)
        return if (ready.isNotEmpty()) ready.maxOf {
            (((vinesA.effectScore(context, it)?.total ?: ORIGIN) - ORIGIN).coerceAtLeast(0) * weights["deny.share"]).roundToInt()
        } else creature.filter { it.isSnippable }.maxOfOrNull {
            (weights["wound.snip_battle"] + CardScoringHelpers.projectedVp(context, it.scoringRule) * weights.vp).roundToInt()
        } ?: 0
    }

    /** Your dice that are a row's lowest in an open Strike, so Doom would trash them. */
    private fun doomedDice(context: DecisionContext): List<Int> = context.battle?.rows.orEmpty().filterNot { it.closed }.flatMap { row ->
        val low = row.players.flatMap { it.dice }.minOfOrNull { it.value } ?: return@flatMap emptyList()
        row.forPlayer(context.self.id)?.dice.orEmpty().filter { it.value == low }.map { it.sides }
    }

    fun score(context: DecisionContext, effect: GameEffect, cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry()): PriorityScore = when (effect) {
        GameEffect.GAIN_ONE_WISP -> {
            val available = BattleResourceUtility.availableWispGain(context)
            if (available == 0) PriorityScore(0).adjusted(0, "No Wisp can be acquired")
            else PriorityScore(ORIGIN).adjusted(BattleResourceUtility.wisps(available),
                "One available Wisp: future effect/VP option, not a Strike award")
        }
        GameEffect.STEAL_RANDOM_WISP_FROM_ONE_OPPONENT,
        GameEffect.STEAL_RANDOM_WISP_FROM_ALL_OPPONENTS -> {
            val count = BattleResourceUtility.opponentWispTransfers(context,
                effect == GameEffect.STEAL_RANDOM_WISP_FROM_ALL_OPPONENTS)
            if (count == 0) PriorityScore(0).adjusted(0, "No transferable opponent Wisps")
            else PriorityScore(ORIGIN).adjusted(
                BattleResourceUtility.wisps(count) + BattleResourceUtility.deniedWisps(count),
                "Transfer $count Wisps: future option plus opponent denial, not Strike VP")
        }
        GameEffect.GAIN_D20_TO_DISCARD -> futureDie(context, 20)
        GameEffect.GAIN_D12_TO_DISCARD -> futureDie(context, 12)
        GameEffect.GAIN_D10_TO_DISCARD -> futureDie(context, 10)
        GameEffect.GAIN_ANY_DIE_TO_DISCARD -> futureDie(context, 20)
        GameEffect.GAIN_UP_TO_D10_TO_DISCARD -> boundedDiscardDie(context, 10)
        GameEffect.UPGRADE_DISCARD_IN_PLACE -> {
            val ladder = dugsolutions.leaf.v35.game.operation.UpgradeResolver()
            val delta = context.self.board.discard.maxOfOrNull { die ->
                val next = ladder.nextNormalStep(dugsolutions.leaf.v35.random.die.DieSides.from(die.sides))
                if (next == null || (context.grove.graftBed[next] ?: 0) == 0) 0
                else (lastingDiePips(context, next.value) - lastingDiePips(context, die.sides)).roundToInt()
            } ?: 0
            PriorityScore(ORIGIN).adjusted(delta, "Bubble changes a future Discard draw")
        }
        GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS -> {
            val rows = barkskinRows(context)
            PriorityScore(ORIGIN).adjusted(rows * woundCost(context, cardScorers, PipEquivalents.current),
                "Barkskin spares $rows Wound(s): their best flip of your Ready Plant, or a Snip")
        }
        GameEffect.SPARE_OWN_DOOMED_DICE -> {
            val dice = doomedDice(context)
            PriorityScore(ORIGIN).adjusted(dice.sumOf { lastingDiePips(context, it) }.roundToInt(),
                "Endure spares ${dice.size} die/dice Doom would trash, each a lasting die")
        }
        // Not measurable yet: the Battle view says whether Swish is active, not how many paid Supports the
        // 2-per-Strike limit is blocking.
        GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND ->
            PriorityScore(ORIGIN).adjusted(0, "Swish: the blocked Supports are not visible to measure")
        GameEffect.GAIN_WATER_TOKEN -> PriorityScore(ORIGIN).adjusted(
            PipEquivalents.current.water.roundToInt(), "Gain a Water, worth a kept Water")
        GameEffect.GAIN_SUNLIGHT_TOKEN -> {
            // Spendable now on another Main Action, or kept at the token worth.
            val kept = SunlightTokenPriority.observe(context).estimatedPipValue
            val vinesA = VinesABattlePriority(cardScorers)
            val now = context.self.board.creature.filter { it.isFaceUp }
                .mapNotNull { vinesA.effectScore(context, it)?.total?.minus(ORIGIN) }.maxOrNull() ?: 0
            if (now > kept) PriorityScore(ORIGIN).adjusted(now, "Sunlight spent on another Ready Plant now")
            else PriorityScore(ORIGIN).adjusted(kept.roundToInt(), "Sunlight kept, at the token worth")
        }
        GameEffect.GAIN_UP_TO_D12_TO_DISCARD -> boundedDiscardDie(context, 12)
        GameEffect.GAIN_UP_TO_D8_AND_USE_NOW -> boundedDieUsedNow(context, 8)
        GameEffect.GAIN_ONE_VP -> PriorityScore(ORIGIN).adjusted(
            BattleResourceUtility.immediateVp(1), "Immediate non-Strike VP")
        GameEffect.REFRESH_CREATURE -> recovery(BattleRecoveryResourceUtility.refresh(context))
        GameEffect.GAIN_TWO_WORMS -> {
            // The better of a Worm flip now and the Worms held (`worm.held` each).
            val held = (minOf(2, context.grove.worms) * PipEquivalents.current["worm.held"]).roundToInt()
            val now = BattleRecoveryResourceUtility.worms(context)
            if (now.available && now.increment > held) recovery(now)
            else if (held > 0) PriorityScore(ORIGIN).adjusted(held, "Two Worms held")
            else PriorityScore(0).adjusted(0, "No Worms left in the Grove")
        }
        else -> PriorityScore(ORIGIN).adjusted(0,
            "Unsupported Round outcome: unprojected, no arbitrary priority premium")
    }

    private fun boundedDiscardDie(context: DecisionContext, maxSides: Int): PriorityScore {
        val best = context.grove.graftBed
            .filter { (sides, count) -> sides.value <= maxSides && count > 0 }
            .keys.maxByOrNull { it.value }
            ?: return PriorityScore(0).adjusted(0, "No available Graft Bed die up to D$maxSides")
        return futureDie(context, best.value)
    }

    private fun boundedDieUsedNow(context: DecisionContext, maxSides: Int): PriorityScore {
        val best = context.grove.graftBed
            .filter { (sides, count) -> sides.value <= maxSides && count > 0 }
            .keys.maxByOrNull { it.value }
            ?: return PriorityScore(0).adjusted(0, "No available Graft Bed die up to D$maxSides")
        val expected = (best.value + 1) / 2.0
        // Unlike a gained Discard die, the historical D8 contributes to the current Strike.
        // The same tactical projector used for a normal Battle Draw accounts for
        // the Strike outcome, including VP, only once.
        val projection = BattleConsequenceEvaluator()
            .placedDie(context, expected, BattleAnalysisMode.EXPECTED)
            .filter { it.legal }
            .maxByOrNull { it.tacticalPreference }
            ?: return PriorityScore(0).adjusted(0, "No open Strike Square for gained D${best.value}")
        val intrinsic = (expected + BattleDrawRollRewardUtility.expected(context, best.value)).roundToInt()
        return PriorityScore(ORIGIN).adjusted(
            intrinsic + projection.tacticalPreference.roundToInt(),
            "Swell D${best.value}: immediate rolled die, available rewards and projected Strike impact"
        )
    }

    private fun recovery(opportunity: BattleRecoveryResourceUtility.Opportunity): PriorityScore =
        if (!opportunity.available) PriorityScore(0).adjusted(0, opportunity.explanation)
        else PriorityScore(ORIGIN).adjusted(opportunity.increment, opportunity.explanation)

    private fun futureDie(context: DecisionContext, sides: Int): PriorityScore {
        val gain = lastingDiePips(context, sides).roundToInt()
        if (gain == 0) return PriorityScore(0).adjusted(0, "No Cultivation round left to draw a gained D$sides")
        return PriorityScore(ORIGIN).adjusted(gain, "A lasting D$sides, drawn about once every 4 Cultivation rounds")
    }
}
