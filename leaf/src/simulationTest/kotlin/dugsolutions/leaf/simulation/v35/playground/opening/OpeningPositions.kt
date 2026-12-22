package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.buy.HumanBaselineBuyStrategy
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseScoreModifier
import dugsolutions.leaf.v35.player.decision.baseline.scoring.BaselineScoreEngine
import dugsolutions.leaf.v35.player.decision.buy.BuyChoice
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.PlantStackView
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoning
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType

/**
 * Buy positions for the opening profiles (Playground PG-07b.2), built as the designer's value-based Buy scenarios
 * build them (DesignerScenarioTest.ValueBasedBuy, 18 Dec 2026): the rulebook's first-game Grove, every die size
 * available, round chart 1-3 Cultivation, 4 Battle, 5-6 Cultivation, 7 Battle, 8-9 Cultivation, 10 final Battle.
 * The Hand pays; the dice the player owns are the Hand plus [supply].
 */
object OpeningPositions {
    const val FOUR_MORE = "Root_05_02"
    const val AWAKENING = "Root_07_01"
    const val LIMIT = "Vine_11_04"
    val GROVE = listOf("Root_05_02", "Root_07_01", "Root_09_03", "Vine_07_04", "Vine_09_01",
        "Vine_11_04", "Flower_11_03", "Flower_14_02", "Flower_17_04")

    private val manager: PlantCardManager by lazy {
        val registry = PlantCardRegistry().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST), CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
        }
        PlantCardManager().apply { loadCards(registry) }
    }

    fun card(name: String): PlantCard = checkNotNull(manager.getCard(name)) { "No card $name" }

    fun die(index: Int, sides: Int, value: Int) = DieView(index, sides, value)

    fun grafted(name: String, slot: Int): CreatureCardView {
        val c = card(name)
        return CreatureCardView(CreatureCardId(slot), c.name, c.title, c.type, c.cost, c.effect, c.scoringRule,
            CreatureSide.LEFT, CreaturePosition(-slot, 0), CreatureCard.Facing.FACE_DOWN, true)
    }

    /**
     * A Cultivation Buy in [round] (2, 3, 5, 6, 8 or 9) with [hand] to spend, [supply] the rest of the player's dice,
     * [creature] the grafted Plants, and the Grove's dice stacks at [dieStock] each.
     */
    fun position(
        round: Int,
        hand: List<DieView>,
        supply: List<Int>,
        creature: List<String>,
        dieStock: Int = 4,
        grove: List<String> = GROVE,
        earnedPops: List<Int> = emptyList()
    ): DecisionContext {
        val (cultivationLeft, battlesLeft, battlesDone) = when (round) {
            2 -> Triple(6, 3, 0); 3 -> Triple(5, 3, 0); 5 -> Triple(4, 2, 1); 6 -> Triple(3, 2, 1)
            8 -> Triple(2, 1, 2); 9 -> Triple(1, 1, 2); else -> error("round $round is not a Cultivation round")
        }
        val base = DecisionContext.EMPTY
        val plants = grove.map(::card)
        return base.copy(
            phase = RoundCardType.CULTIVATION,
            progress = base.progress.copy(roundNumber = round, cultivationRoundsRemaining = cultivationLeft,
                battleRoundsRemaining = battlesLeft, battleRoundsCompleted = battlesDone,
                isFinalCultivationRound = round == 9),
            grove = base.grove.copy(
                plantStacks = plants.map { PlantStackView(it.name, it.title, it.type, it.cost, it.effect, it.scoringRule, 4) },
                graftBed = DieSides.entries.associateWith { dieStock },
                growthPopsEnabled = true
            ),
            self = base.self.copy(board = base.self.board.copy(
                hand = hand,
                supply = supply.mapIndexed { i, sides -> die(hand.size + i, sides, 1) },
                creature = creature.mapIndexed { i, name -> grafted(name, i + 1) },
                earnedGrowthPops = earnedPops
            ))
        )
    }

    /** What a Buy decides in [context], and every plan it weighed with its worth in pips. */
    class Decision(val first: BuyItem?, val plans: List<Pair<String, Double>>) {
        val chosen: String get() = plans.firstOrNull { it.first == chosenLabel }?.first ?: chosenLabel
        var chosenLabel: String = "Nothing"
        fun worth(label: String): Double? = plans.firstOrNull { it.first == label }?.second
        override fun toString() = "chose $chosenLabel; plans " + plans.take(6).joinToString { "${it.first} ${"%.1f".format(it.second)}" }
    }

    /** Runs C's Buy (close-call band [band]) with [modifier] on [context]; the first purchase and the plans weighed. */
    fun decide(context: DecisionContext, modifier: PurchaseScoreModifier = PurchaseScoreModifier.NONE, band: Double = 0.0): Decision {
        val recorded = mutableListOf<DecisionReasoning>()
        val strategy = HumanBaselineBuyStrategy(
            scoreEngine = BaselineScoreEngine(StrategyRandomizer { 0 }) { recorded += it },
            purchaseScoreModifier = modifier,
            strategyRandomizer = StrategyRandomizer { 0 },
            policy = HumanBaselinePolicy(buyCloseCallBandValue = band)
        )
        val total = context.self.board.hand.sumOf { it.value }
        val market = context.grove.plantStacks.map { BuyItem.Plant(card(it.name)) } +
            DieSides.entries.filter { (context.grove.graftBed[it] ?: 0) > 0 }.map { BuyItem.Die(it) }
        val choice = strategy.choosePurchase(ChoosePurchaseRequest(market.filter { it.cost <= total }, context, marketOptions = market))
        val reasoning = recorded.lastOrNull { it.observations["decisionFamily"] == "buy-plan" }
        val plans = reasoning?.alternatives.orEmpty()
            .map { it.choiceLabel.removePrefix("Buy ") to (it.observations["worthPips"]?.toDouble() ?: Double.NaN) }
            .sortedByDescending { it.second }
        return Decision((choice as? BuyChoice.Purchase)?.item, plans).also { d ->
            d.chosenLabel = reasoning?.alternatives?.firstOrNull { it.selected }?.choiceLabel?.removePrefix("Buy ") ?: "Nothing"
        }
    }

    fun isDicePlan(label: String) = label.split(" + ").any { it.matches(Regex("D\\d+")) }
    fun isPlantsOnly(label: String) = label != "Nothing" && label.split(" + ").none { it.matches(Regex("D\\d+")) }

    /**
     * Designer scenario A / E position: round 2, the starting dice (three D4, three D6), 12 to spend. The Hand is
     * D6:6, D6:5, D4:1 so every option the designer compared is payable exactly: Vine's the Limit (11) with 6+5,
     * Root Awakening (7) with 6+1 beside Root Four More (5) with 5, a D12 (12) with all three.
     */
    val START_SUPPLY = listOf(4, 4, 6)
    val TWELVE = listOf(die(0, 6, 6), die(1, 6, 5), die(2, 4, 1))
    fun scenarioA() = position(2, TWELVE, START_SUPPLY, listOf(FOUR_MORE, "Vine_09_01"))
    fun scenarioE() = position(2, TWELVE, START_SUPPLY, emptyList())
}
