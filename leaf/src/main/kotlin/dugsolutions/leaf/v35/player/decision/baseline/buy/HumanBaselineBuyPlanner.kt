package dugsolutions.leaf.v35.player.decision.baseline.buy

import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.common.GraftTopologyEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.scoring.BaselineScoreEngine
import dugsolutions.leaf.v35.player.decision.baseline.scoring.CloseCallChooser
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.baseline.scoring.ScoredChoice
import dugsolutions.leaf.v35.player.decision.buy.BuyCritterResource
import dugsolutions.leaf.v35.player.decision.buy.BuyDieResource
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.BuyPayment
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.GroveView
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.tokens.Critter
import kotlin.math.roundToInt

/**
 * Value-based Human Baseline Buy (designer, 18 Dec 2026).
 *
 * Every way to spend the Hand on up to two purchases is a plan: each purchase is paid by a group of Hand dice
 * that cannot lose a die and still pay, topped up with Bees or Worms only when the dice fall short. A plan is
 * worth the sum of its purchases' [PurchaseWorth] less the held worth of the Critters it spends; pips left
 * unspent are lost. A purchase worth nothing or less on its own is never part of a plan. Each plan is its first purchase plus the best continuation from what remains. The plan is
 * picked by [CloseCallChooser] within the policy's close-call band, so near-equal plans vary between games.
 * Plans worth nothing or less are never bought.
 *
 * Bought dice are projected into the Discard and bought Plants into a hypothetical Creature, so the second
 * purchase sees the first (a Vine making a Flower legal, a Growth Pop reached, the dice average changed).
 * A Flower that would take the Creature's last growth slot is bought only in the last Cultivation round.
 */
internal class HumanBaselineBuyPlanner(
    private val policy: HumanBaselinePolicy,
    private val cardScorers: HumanBaselineCardScorerRegistry,
    private val purchaseScoreModifier: PurchaseScoreModifier,
    private val strategyRandomizer: StrategyRandomizer,
    private val scoreEngine: BaselineScoreEngine = BaselineScoreEngine()
) {
    companion object {
        /** Hands larger than this plan one purchase at a time, to bound the dice-group search. */
        private const val MAX_TWO_STEP_HAND_DICE = 6
        private const val MAX_HAND_DICE = 10
    }

    data class PlannedStep(
        val item: BuyItem,
        val payment: BuyPayment
    )

    private data class Plan(
        val steps: List<PlannedStep>,
        val worth: Double,
        val parts: List<PurchaseWorth.Part>
    ) {
        val label: String
            get() = steps.joinToString(" + ") { step ->
                when (val item = step.item) {
                    is BuyItem.Plant -> item.card.title
                    is BuyItem.Die -> "D${item.sides.value}"
                }
            }.ifEmpty { "Nothing" }
    }

    private data class Market(
        val plantsByName: Map<String, BuyItem.Plant>,
        val plantRemaining: Map<String, Int>,
        val dieRemaining: Map<DieSides, Int>
    )

    private data class State(
        val context: DecisionContext,
        val hand: List<DieView>,
        val market: Market
    )

    private data class Option(val step: PlannedStep, val worth: Double, val parts: List<PurchaseWorth.Part>, val next: State)

    private lateinit var worth: PurchaseWorth
    private val itemWorthCache = mutableMapOf<String, List<PurchaseWorth.Part>>()
    private val continuationCache = mutableMapOf<String, Plan>()

    fun plan(request: ChoosePurchaseRequest): List<PlannedStep> {
        val context = request.context
        if (context == DecisionContext.EMPTY) return emptyList()
        if (context.self.board.hand.size > MAX_HAND_DICE) return emptyList()
        worth = PurchaseWorth(context, cardScorers, policy)
        itemWorthCache.clear()
        continuationCache.clear()

        val state = State(context, context.self.board.hand, initialMarket(request))
        val depth = if (state.hand.size <= MAX_TWO_STEP_HAND_DICE) 2 else 1
        val plans = options(state).map { option ->
            val rest = bestContinuation(option.next, depth - 1)
            Plan(listOf(option.step) + rest.steps, option.worth + rest.worth, option.parts + rest.parts)
        }
            // The first purchase must be one the rules engine offers now; later ones are rechecked when reached.
            .filter { it.steps.first().item in request.options && it.worth > 0.0 }
        if (plans.isEmpty()) return emptyList()

        // One candidate per set of purchases, keeping its best payment grouping.
        val distinct = plans.groupBy { plan -> plan.steps.map { key(it.item) }.sorted() }
            .values.map { group -> group.maxByOrNull { it.worth }!! }
        val chosen = CloseCallChooser.choose(distinct, { it.worth }, policy.buyCloseCallBand(context), strategyRandomizer)
        record(context, chosen, distinct)
        return chosen.steps
    }

    private fun bestContinuation(state: State, depth: Int): Plan {
        val none = Plan(emptyList(), 0.0, emptyList())
        if (depth <= 0 || state.hand.isEmpty() && critterPower(state.context) == 0) return none
        // Many first purchases leave the same position; search each position once.
        return continuationCache.getOrPut(signature(state) + "#" + depth) {
            options(state).map { option ->
                val rest = bestContinuation(option.next, depth - 1)
                Plan(listOf(option.step) + rest.steps, option.worth + rest.worth, option.parts + rest.parts)
            }.filter { it.worth > 0.0 }.maxByOrNull { it.worth } ?: none
        }
    }

    /** Everything a later purchase's options and worth depend on. */
    private fun signature(state: State): String {
        val board = state.context.self.board
        return listOf(
            state.hand.map { it.sides * 100 + it.value }.sorted(),
            board.creature.map { it.name }.sorted(),
            (board.supply + board.hand + board.discard).map { it.sides }.sorted(),
            board.bees, board.worms,
            state.market.plantRemaining.toSortedMap(), state.market.dieRemaining.toSortedMap()
        ).joinToString(";")
    }

    /** Every purchase reachable from [state], each with its cheapest sufficient payment per dice group. */
    private fun options(state: State): List<Option> {
        // Value each item once for this position; one worth nothing on its own is never part of a plan.
        val affordable = state.hand.sumOf { it.value } + critterPower(state.context)
        val items = (legalPlants(state) + availableDice(state))
            .filter { it.cost <= affordable }
            .mapNotNull { item -> itemWorth(state, item)?.let { parts -> Triple(item, parts, parts.sumOf { it.pips }) } }
            .filter { it.third > 0.0 }
        if (items.isEmpty()) return emptyList()
        val result = mutableListOf<Option>()
        val seen = mutableSetOf<String>()
        for (group in diceGroups(state.hand)) {
            val dicePower = group.sumOf { it.value }
            val groupKey = group.map { it.sides * 100 + it.value }.sorted().toString()
            for ((item, itemParts, itemPips) in items) {
                val critters = critterTopUp(state.context, item.cost, dicePower, group) ?: continue
                if (!seen.add(key(item) + "|" + groupKey + "|" + critters.map { it.critter })) continue
                val critterParts = critters.groupBy { it.critter }.map { (critter, spent) ->
                    PurchaseWorth.Part(-worth.critter(critter) * spent.size, "Spends ${spent.size} ${critter.name.lowercase()}(s)")
                }
                val pips = itemPips + critterParts.sumOf { it.pips }
                if (pips <= 0.0) continue
                val step = PlannedStep(item, BuyPayment(dice = group.map { BuyDieResource(it.sides, it.value) }, critters = critters))
                val next = applyStep(state, group, step) ?: continue
                result += Option(step, pips, itemParts + critterParts, next)
            }
        }
        return result
    }

    private fun key(item: BuyItem): String = when (item) {
        is BuyItem.Plant -> item.card.name
        is BuyItem.Die -> "D${item.sides.value}"
    }

    /**
     * Critters added to [group] to pay [cost]: none when the dice pay and no die is spare; the cheapest
     * sufficient Bee/Worm mix (by held worth) when they fall short; null when the group is not a sensible
     * payment (a spare die, or not enough even with every Critter).
     */
    private fun critterTopUp(context: DecisionContext, cost: Int, dicePower: Int, group: List<DieView>): List<BuyCritterResource>? {
        val board = context.self.board
        if (dicePower >= cost) {
            if (group.isEmpty()) return emptyList()
            return if (dicePower - group.minOf { it.value } < cost) emptyList() else null
        }
        val gap = cost - dicePower
        var best: Pair<Int, Int>? = null
        var bestCost = Double.MAX_VALUE
        for (bees in 0..board.bees) for (worms in 0..board.worms) {
            val power = bees * board.beeValue + worms * board.wormValue
            if (power < gap) continue
            // Minimal: no Critter can be dropped.
            if (bees > 0 && power - board.beeValue >= gap) continue
            if (worms > 0 && power - board.wormValue >= gap) continue
            val spend = bees * worth.critter(Critter.BEE) + worms * worth.critter(Critter.WORM)
            if (spend < bestCost) { bestCost = spend; best = bees to worms }
        }
        val (bees, worms) = best ?: return null
        return List(bees) { BuyCritterResource(Critter.BEE, board.beeValue) } +
            List(worms) { BuyCritterResource(Critter.WORM, board.wormValue) }
    }

    private fun critterPower(context: DecisionContext): Int =
        context.self.board.bees * context.self.board.beeValue + context.self.board.worms * context.self.board.wormValue

    /** Distinct sub-multisets of the Hand by visible size and value, the empty group included. */
    private fun diceGroups(hand: List<DieView>): List<List<DieView>> {
        val groups = mutableListOf<List<DieView>>()
        val seen = mutableSetOf<String>()
        for (mask in 0 until (1 shl hand.size)) {
            val group = hand.filterIndexed { index, _ -> mask and (1 shl index) != 0 }
            val signature = group.map { it.sides to it.value }.sortedWith(compareBy({ it.first }, { it.second })).toString()
            if (seen.add(signature)) groups += group
        }
        return groups
    }

    private fun itemWorth(state: State, item: BuyItem): List<PurchaseWorth.Part>? {
        val board = state.context.self.board
        val key = key(item) + "|" + board.creature.joinToString(",") { it.name } + "|" +
            (board.supply + board.hand + board.discard).map { it.sides }.sorted()
        itemWorthCache[key]?.let { return it }
        val parts = when (item) {
            is BuyItem.Die -> worth.die(state.context, item.sides.value)
            is BuyItem.Plant -> {
                if (item.card.type == PlantType.FLOWER &&
                    GraftTopologyEvaluator.wouldFlowerConsumeLastGrowthSlot(board.creature) &&
                    !state.context.progress.isFinalCultivationRound
                ) return null
                val added = graftHypothetically(board.creature, item, state.context.grove) ?: return null
                worth.plant(state.context, board.creature, added)
            }
        }
        val modified = modifierPart(state.context, item)
        val all = if (modified == null) parts else parts + modified
        itemWorthCache[key] = all
        return all
    }

    /** A research [PurchaseScoreModifier] adds score points; four points are one pip. */
    private fun modifierPart(context: DecisionContext, item: BuyItem): PurchaseWorth.Part? {
        val modified = purchaseScoreModifier.modify(context, item, PriorityScore(0))
        if (modified.total == 0) return null
        return PurchaseWorth.Part(
            modified.total.toDouble() / PipScale.POINTS_PER_PIP,
            modified.adjustments.joinToString("; ") { it.reason }.ifEmpty { "Purchase modifier" }
        )
    }

    private fun record(context: DecisionContext, chosen: Plan, plans: List<Plan>) {
        fun scored(plan: Plan) = ScoredChoice(
            choice = plan.label,
            score = plan.parts.fold(PriorityScore(0)) { score, part ->
                score.adjusted((part.pips * PipScale.POINTS_PER_PIP).roundToInt(), part.reason)
            },
            label = "Buy ${plan.label}",
            observations = mapOf("decisionFamily" to "buy-plan", "worthPips" to "%.2f".format(plan.worth))
        )
        val alternatives = plans.sortedByDescending { it.worth }.take(12).let { top ->
            if (chosen in top) top else top + chosen
        }.map(::scored)
        scoreEngine.recordSelection(scored(chosen), alternatives)
    }

    private fun legalPlants(state: State): List<BuyItem.Plant> =
        state.market.plantsByName.values
            .filter { (state.market.plantRemaining[it.card.name] ?: 0) > 0 }
            .filter { GraftTopologyEvaluator.legalPlacements(state.context.self.board.creature, it.card.type).isNotEmpty() }

    private fun availableDice(state: State): List<BuyItem.Die> =
        DieSides.entries
            .filter { (state.market.dieRemaining[it] ?: 0) > 0 }
            .map { BuyItem.Die(it) }

    private fun applyStep(state: State, paidDice: List<DieView>, step: PlannedStep): State? {
        val paidIndices = paidDice.map { it.index }.toSet()
        val remainingHand = state.hand.filterNot { it.index in paidIndices }
        var board = state.context.self.board.copy(
            hand = remainingHand,
            discard = state.context.self.board.discard + paidDice,
            bees = state.context.self.board.bees - step.payment.critters.count { it.critter == Critter.BEE },
            worms = state.context.self.board.worms - step.payment.critters.count { it.critter == Critter.WORM }
        )
        var market = state.market
        var grove = state.context.grove

        when (val item = step.item) {
            is BuyItem.Die -> {
                val remaining = (market.dieRemaining[item.sides] ?: 0) - 1
                if (remaining < 0) return null
                market = market.copy(dieRemaining = market.dieRemaining + (item.sides to remaining))
                grove = grove.copy(graftBed = grove.graftBed + (item.sides to remaining))
                val nextIndex = (board.supply + board.hand + board.discard).maxOfOrNull { it.index }?.plus(1) ?: 0
                board = board.copy(discard = board.discard + DieView(nextIndex, item.sides.value, 1))
            }

            is BuyItem.Plant -> {
                val remaining = (market.plantRemaining[item.card.name] ?: 0) - 1
                if (remaining < 0) return null
                val added = graftHypothetically(board.creature, item, grove) ?: return null
                board = board.copy(creature = board.creature + added)
                market = market.copy(plantRemaining = market.plantRemaining + (item.card.name to remaining))
                grove = grove.copy(
                    plantStacks = grove.plantStacks.map { stack ->
                        if (stack.name == item.card.name) stack.copy(remaining = remaining) else stack
                    }
                )
            }
        }

        val spentBees = step.payment.critters.count { it.critter == Critter.BEE }
        val spentWorms = step.payment.critters.count { it.critter == Critter.WORM }
        if (spentBees > 0 || spentWorms > 0) {
            grove = grove.copy(bees = grove.bees + spentBees, worms = grove.worms + spentWorms)
        }

        return State(
            context = state.context.copy(self = state.context.self.copy(board = board), grove = grove),
            hand = remainingHand,
            market = market
        )
    }

    private fun graftHypothetically(
        creature: List<CreatureCardView>,
        item: BuyItem.Plant,
        grove: GroveView
    ): CreatureCardView? {
        val card = item.card
        val placements = GraftTopologyEvaluator.legalPlacements(creature, card.type)
        if (placements.isEmpty()) return null
        val placement = placements.maxByOrNull { candidate ->
            GraftTopologyEvaluator.futureGrowthSlotsAfter(creature, card.type, candidate)
        } ?: return null
        val nextId = (creature.maxOfOrNull { it.id.value } ?: 0) + 1
        return CreatureCardView(
            id = CreatureCardId(nextId),
            name = card.name,
            title = card.title,
            type = card.type,
            cost = item.cost,
            effect = grove.plantStacks.firstOrNull { it.name == card.name }?.effect ?: card.effect,
            scoringRule = grove.plantStacks.firstOrNull { it.name == card.name }?.scoringRule ?: card.scoringRule,
            side = placement.side,
            position = placement.position,
            facing = CreatureCard.Facing.FACE_DOWN,
            isSnippable = true
        )
    }

    private fun initialMarket(request: ChoosePurchaseRequest): Market {
        val plants = request.marketOptions.filterIsInstance<BuyItem.Plant>()
        val dice = request.marketOptions.filterIsInstance<BuyItem.Die>()
        val stackCounts = request.context.grove.plantStacks.associate { it.name to it.remaining }
        val dieCounts = request.context.grove.graftBed
        return Market(
            plantsByName = plants.associateBy { it.card.name },
            plantRemaining = plants.associate { plant -> plant.card.name to (stackCounts[plant.card.name] ?: 1) },
            dieRemaining = dice.associate { die -> die.sides to (dieCounts[die.sides] ?: 1) }
        )
    }
}
