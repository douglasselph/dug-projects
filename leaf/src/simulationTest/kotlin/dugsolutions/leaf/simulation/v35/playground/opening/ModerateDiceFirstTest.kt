package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeFormat
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSchedule
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSession
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSpec
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.AWAKENING
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.FOUR_MORE
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.START_SUPPLY
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.TWELVE
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.decide
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.die
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.position
import dugsolutions.leaf.simulation.v35.strategy.StrategyLevel
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry.ReferencePlayerException
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.player.decision.DecisionArea
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoning
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.random.die.DieSides
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The moderate Dice First profile DF-v39-02-B (Playground PG-07b.2, designer 21 Dec 2026): HB-v39-02-C with 6 pips
 * per pip a die lifts the dice average before Battle 1, and Plants valued as C values them. Close-call band 0 here, so
 * each test shows the best plan; in play the profile shares C's band.
 */
class ModerateDiceFirstTest {
    companion object {
        private val ROSTER = Path.of(ReferenceRoster.DIRECTORY, "opening-moderate-v39-02.properties")
        private const val FILE = "data/players/opening/dice-first-moderate.properties"
        private const val BALANCED = "HB-v39-02-C"
        private const val MODERATE = "DF-v39-02-B"
        private const val GROWTH_FIRST = "GF-v39-02-A"
        private val root = Path.of("")
        private val db: DiceLiftPreferenceModifier by lazy { OpeningProfileV2.load(root, FILE).modifier }
        private val four = listOf(FOUR_MORE, AWAKENING, "Vine_09_01", "Vine_07_04")
    }

    private val fourMore = OpeningPositions.card(FOUR_MORE).title
    private val awakening = OpeningPositions.card(AWAKENING).title
    private fun items(label: String) = label.split(" + ").sorted()
    private fun OpeningPositions.Decision.worthOf(vararg titles: String): Double =
        plans.firstOrNull { items(it.first) == titles.sorted() }?.second ?: error("no plan ${titles.toList()} in $this")
    private fun OpeningPositions.Decision.chose(vararg titles: String) = assertEquals(titles.sorted(), items(chosenLabel), toString())

    private val milestone: DecisionContext get() = position(3, listOf(die(0, 6, 5), die(1, 4, 4)), listOf(4, 4, 6, 6), four)

    @Test
    fun `designer scenario E - 6 pips per pip of lift is the smallest that makes a D12 worth more than Root Awakening plus Root Four More`() {
        assertEquals(6, db.pipsPerLiftPip)
        fun margin(k: Int) = decide(OpeningPositions.scenarioE(), DiceLiftPreferenceModifier(k))
            .let { it.worthOf("D12") - it.worthOf(fourMore, awakening) }
        assertTrue(margin(6) > 0.0, "6: ${margin(6)}")
        assertTrue(margin(5) < 0.0, "5: ${margin(5)}")
    }

    /**
     * Scenario A (12 to spend, Root Four More and Low & Behold). C buys Root Four More + Root Awakening (72.8). Dice
     * First B's D12 lifts the average 3.0 by 3.5: 54.0 + 21 = 75.0, so it buys one D12. A D6 lifts only 0.5 (+3), so
     * two D6, which Dice First A preferred, fall well behind. Vine's the Limit stays at C's 45.9.
     */
    @Test
    fun `the 12-spend Vine against two Roots - Dice First B buys one D12, not two D6, and leaves Plants as C values them`() {
        val a = OpeningPositions.scenarioA()
        val c = decide(a)
        val d = decide(a, db)
        c.chose(fourMore, awakening)
        d.chose("D12")
        assertEquals(c.worthOf("D12") + 21.0, d.worthOf("D12"), 0.01)
        assertEquals(c.worthOf(fourMore, awakening), d.worthOf(fourMore, awakening), 0.01)
        assertEquals(c.worthOf("Vine's the Limit"), d.worthOf("Vine's the Limit"), 0.01)
        assertTrue(d.plans.none { items(it.first) == listOf("D6", "D6") && it.second > d.worthOf("D12") }, d.toString())
    }

    /**
     * Round 3, four Plants, 9 to spend. The fifth Plant with its Pop (Root Awakening, 64.4) beats the D8 even with its
     * lift bonus (36.0 + 9 = 45.0): unlike Dice First A, the moderate profile takes the milestone when it is worth more.
     */
    @Test
    fun `a die against the first Growth Pop - Dice First B takes the fifth Plant when C values it above the lifted die`() {
        val c = decide(milestone)
        val d = decide(milestone, db)
        c.chose(awakening)
        d.chose(awakening)
        assertEquals(c.worthOf("D8") + 9.0, d.worthOf("D8"), 0.01)
        assertEquals(c.worthOf(awakening), d.worthOf(awakening), 0.01)
    }

    /** No dice in the Grove, or strong dice already (a D12 is worth 37 even with its bonus): Dice First B buys what C buys. */
    @Test
    fun `a depleted dice pool and an exceptional Plant - Dice First B buys what C buys`() {
        val depleted = position(2, TWELVE, START_SUPPLY, emptyList(), dieStock = 0)
        assertEquals(decide(depleted).plans, decide(depleted, db).plans)
        val strong = position(2, listOf(die(0, 10, 7), die(1, 8, 5)), listOf(8, 10, 12, 6), emptyList())
        decide(strong, db).chose(fourMore, awakening)
        assertEquals(decide(strong).chosenLabel, decide(strong, db).chosenLabel)
    }

    /** The D8 sold out at the milestone: the next raising die (a D6, 27.0 + 3) is far behind; it takes Root Awakening, legally. */
    @Test
    fun `an unavailable preferred die - Dice First B falls back to its next legal choice`() {
        val noD8 = milestone.copy(grove = milestone.grove.copy(graftBed = milestone.grove.graftBed + (DieSides.D8 to 0)))
        val d = decide(noD8, db)
        d.chose(awakening)
        assertTrue(d.plans.none { "D8" in items(it.first) }, d.toString())
        assertEquals(decide(noD8).worthOf("D6") + 3.0, d.worthOf("D6"), 0.01)
    }

    @Test
    fun `post-opening parity - from Battle 1 on Dice First B weighs exactly C's plans`() {
        listOf(
            position(5, TWELVE, START_SUPPLY, emptyList()),
            position(6, TWELVE, START_SUPPLY, listOf(FOUR_MORE, "Vine_09_01")),
            position(8, listOf(die(0, 10, 7), die(1, 8, 5)), listOf(8, 10, 12, 6), four),
            position(9, TWELVE, START_SUPPLY, four, earnedPops = listOf(5))
        ).forEach { context -> assertEquals(decide(context).plans, decide(context, db).plans, "round ${context.progress.roundNumber}") }
        assertNotEquals(decide(OpeningPositions.scenarioE()).plans, decide(OpeningPositions.scenarioE(), db).plans)
    }

    @Test
    fun `seat isolation and identity - the registry seat carries only its own reasons, C's seat none`() {
        val registry = ReferencePlayerRegistry()
        fun reasons(name: String): String {
            val recorded = mutableListOf<DecisionReasoning>()
            val context = OpeningPositions.scenarioE()
            val total = context.self.board.hand.sumOf { it.value }
            val market = context.grove.plantStacks.map { BuyItem.Plant(OpeningPositions.card(it.name)) } + DieSides.entries.map { BuyItem.Die(it) }
            registry.resolve(name, 2, allowProvisional = true).decisionFactory
                .create(StrategyRandomizer { 0 }, DecisionReasoningSink { recorded += it }).buy
                .choosePurchase(ChoosePurchaseRequest(market.filter { it.cost <= total }, context, marketOptions = market))
            return recorded.flatMap { r -> r.alternatives.flatMap { it.adjustments } + r.adjustments }.joinToString("\n") { it.reason }
        }
        assertTrue("Dice First" !in reasons(BALANCED))
        assertTrue("Dice First (moderate)" in reasons(MODERATE))
        val entry = registry.entries.getValue(MODERATE)
        assertEquals(ReferencePlayerRegistry.Status.PROVISIONAL, entry.status)
        assertEquals(registry.entries.getValue(BALANCED).candidate, entry.candidate)
        val profile = registry.resolve(MODERATE, 2, allowProvisional = true)
        assertTrue(DecisionArea.entries.all { profile.levels.getValue(it) == StrategyLevel.HUMAN_BASELINE })
        // The first-format profiles still load: their sources are untouched.
        registry.resolve("DF-v39-02-A", 2, allowProvisional = true)
        registry.resolve(GROWTH_FIRST, 2, allowProvisional = true)
    }

    @Test
    fun `the moderate roster is experimental, one family, and its games repeat identically`() {
        val roster = ReferenceRoster.load(ROSTER)
        assertEquals(ReferenceRoster.Status.EXPERIMENTAL, roster.status)
        assertEquals(listOf(MODERATE, GROWTH_FIRST, BALANCED), roster.members.map { it.name })
        assertEquals(mapOf("human-baseline" to listOf(MODERATE, GROWTH_FIRST, BALANCED)), roster.families)
        val schedule = ChallengeSchedule.build(ChallengeSpec(ChallengeFormat.ROUND_ROBIN, null, 1, 280_900L, 380_900L, false), roster)
        val game = schedule.games.first { it.matchup == "$MODERATE-vs-$GROWTH_FIRST" }
        val first = ChallengeSession(roster).use { it.play(game).summary.toString() }
        assertEquals(first, ChallengeSession(roster).use { it.play(game).summary.toString() })
    }

    @Test
    fun `a v2 profile is refused when its source or fields change`() {
        val dir = Path.of("build/tmp/moderate-dice-first-test").also { Files.createDirectories(it) }
        val original = Files.readString(Path.of(FILE))
        fun refused(expected: String, text: String) {
            val file = dir.resolve("p.properties").also { Files.writeString(it, text) }
            assertContains(assertFailsWith<IllegalStateException> { OpeningProfileV2.load(root, file.toString()) }.message!!, expected)
        }
        refused("source changed", original.replace(Regex("code_sha256=[0-9a-f]"), "code_sha256=0"))
        refused("not a v2 opening profile", original.replace("leaf-opening-profile-v2", "leaf-opening-profile-v1"))
        refused("preference must be dice-lift", original.replace("preference=dice-lift", "preference=dice-first"))
        refused("unknown field", "$original\nextra=1\n")
        val registryText = Files.readString(Path.of(ReferencePlayerRegistry.REGISTRY))
        val changed = dir.resolve("changed.properties").also { Files.writeString(it, original.replace("pips_per_lift_pip=6", "pips_per_lift_pip=7")) }
        val file = dir.resolve("registry.properties").also { Files.writeString(it, registryText.replace("$MODERATE.opening=$FILE", "$MODERATE.opening=$changed")) }
        assertContains(assertFailsWith<ReferencePlayerException> {
            ReferencePlayerRegistry(registry = file).resolve(MODERATE, 2, allowProvisional = true)
        }.message!!, "changed opening profile")
    }
}
