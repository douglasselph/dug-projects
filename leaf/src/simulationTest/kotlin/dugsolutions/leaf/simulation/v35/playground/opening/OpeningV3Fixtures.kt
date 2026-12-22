package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.simulation.v35.learning.cultivation.loadCultivationResearchCards
import dugsolutions.leaf.v35.chronicle.ChronicleTextRenderer
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineSettings
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoning
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.random.die.DieSides
import java.nio.file.Files
import java.nio.file.Path
import org.koin.dsl.koinApplication

/** Shared fixtures for the v3 opening-personality tests (PG-07b.2). */
object OpeningV3Fixtures {
    val root: Path = Path.of("")
    private val dir: Path = Path.of("build/tmp/opening-v3-test").also { Files.createDirectories(it) }

    /** The current v3 source digests, in OpeningProfileV3.CODE order. */
    fun codeHashes(): List<String> = OpeningProfileV3.CODE.map { OpeningProfile.sha256(Files.readAllBytes(Path.of(it))) }

    /** A v3 profile text with the current source digests; [edit] alters it for refusal tests. */
    fun text(weight: String, id: String = "opening-dice-test", edit: (String) -> String = { it }): String = edit(listOf(
        "# leaf-opening-profile-v3 rules=v39-02",
        "# test fixture",
        "id=$id",
        "description=Test fixture",
        "scope=${OpeningProfileV3.SCOPE}",
        "dice_development_weight=$weight",
        "code=" + OpeningProfileV3.CODE.joinToString(","),
        "code_sha256=" + codeHashes().joinToString(","),
        ""
    ).joinToString("\n"))

    /** Writes [content] to a fresh file inside the checkout (under build/tmp) and returns its relative path. */
    fun write(name: String, content: String): String {
        val file = dir.resolve(name)
        Files.writeString(file, content)
        return file.toString()
    }

    /** The plans C's Buy weighed through the v3 factory route at [weight], with their worth in pips, best first. */
    fun plans(context: DecisionContext, weight: Double, randomizer: StrategyRandomizer = StrategyRandomizer { 0 }): List<Pair<String, Double>> {
        val recorded = mutableListOf<DecisionReasoning>()
        val director = OpeningProfileV3.decisionFactory(weight).create(randomizer, DecisionReasoningSink { recorded += it })
        director.buy.choosePurchase(request(context))
        val reasoning = recorded.lastOrNull { it.observations["decisionFamily"] == "buy-plan" } ?: return emptyList()
        return reasoning.alternatives.map { it.choiceLabel.removePrefix("Buy ") to it.observations.getValue("worthPips").toDouble() }
            .sortedByDescending { it.second }
    }

    /** C's plain Buy plans on [context] (the reference). */
    fun cPlans(context: DecisionContext): List<Pair<String, Double>> {
        val recorded = mutableListOf<DecisionReasoning>()
        PlayerDecisionFactory.humanBaseline().create(StrategyRandomizer { 0 }, DecisionReasoningSink { recorded += it })
            .buy.choosePurchase(request(context))
        val reasoning = recorded.lastOrNull { it.observations["decisionFamily"] == "buy-plan" } ?: return emptyList()
        return reasoning.alternatives.map { it.choiceLabel.removePrefix("Buy ") to it.observations.getValue("worthPips").toDouble() }
            .sortedByDescending { it.second }
    }

    /** The best plan with close-call band 0 under the opening weights at [weight] (the opening delegate's ranking). */
    fun best(context: DecisionContext, weight: Double): OpeningPositions.Decision =
        HumanBaselineSettings.of(OpeningProfileV3.openingWeights(PipEquivalents.file(), weight)).run { OpeningPositions.decide(context) }

    fun request(context: DecisionContext, purchasesMade: Int = 0): ChoosePurchaseRequest {
        val total = context.self.board.hand.sumOf { it.value }
        val market = context.grove.plantStacks.map { BuyItem.Plant(OpeningPositions.card(it.name)) } +
            DieSides.entries.filter { (context.grove.graftBed[it] ?: 0) > 0 }.map { BuyItem.Die(it) }
        return ChoosePurchaseRequest(market.filter { it.cost <= total }, context, purchasesMade, marketOptions = market)
    }

    fun items(label: String) = label.split(" + ").sorted()
    fun worthOf(plans: List<Pair<String, Double>>, vararg titles: String): Double =
        plans.firstOrNull { items(it.first) == titles.sorted() }?.second ?: error("no plan ${titles.toList()} in $plans")

    /** One played game: its detailed chronicle text and summary. */
    class Played(val chronicle: String, val summary: GameSummary)

    /** Plays one Full two-player game with [seats] on the given seeds, recording reasoning in the chronicle. */
    fun play(seats: List<PlayerDecisionFactory>, seed: Long, strategySeed: Long): Played {
        val application = koinApplication { modules(appModules) }
        try {
            val koin = application.koin
            loadCultivationResearchCards(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
            val factory: GameFactory = koin.get()
            val runner: GameRunner = koin.get()
            val game = factory(GameConfig(playerDecisionFactories = seats, seed = seed, strategySeed = strategySeed,
                gameMode = GameMode.FULL, recordDecisionReasoning = true, chronicleDetail = true))
            val result = runner.run(game)
            return Played(ChronicleTextRenderer.render(game.chronicle.entries, detail = true), GameSummaryExtractor.extract(game, result))
        } finally {
            application.close()
        }
    }
}
