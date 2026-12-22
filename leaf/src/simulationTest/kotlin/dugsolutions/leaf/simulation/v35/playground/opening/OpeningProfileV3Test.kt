package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.AWAKENING
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.FOUR_MORE
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.START_SUPPLY
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.TWELVE
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.die
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.position
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningV3Fixtures.best
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningV3Fixtures.cPlans
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningV3Fixtures.items
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningV3Fixtures.plans
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningV3Fixtures.worthOf
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineSettings
import dugsolutions.leaf.v35.player.decision.baseline.scoring.CloseCallChooser
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.buy.BuyChoice
import dugsolutions.leaf.v35.player.decision.buy.BuyPayment
import dugsolutions.leaf.v35.player.decision.buy.BuyStrategy
import dugsolutions.leaf.v35.player.decision.buy.ChoosePaymentRequest
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.round.domain.RoundCardType
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import org.junit.jupiter.api.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * File-driven opening personalities (Playground PG-07b.2, designer direction 21 Dec 2026): HB-v39-02-C whose two
 * ordinary dice-development coefficients are multiplied by one weight in Cultivation before the first Battle.
 * The tests follow the acceptance table of the design: neutral, scale, alternatives, scenario E, scope, isolation.
 */
class OpeningProfileV3Test {
    private val fourMore = OpeningPositions.card(FOUR_MORE).title
    private val awakening = OpeningPositions.card(AWAKENING).title
    private val four = listOf(FOUR_MORE, AWAKENING, "Vine_09_01", "Vine_07_04")
    private val start = listOf(4, 4, 4, 6, 6, 6)

    /** Plan worth is read from the reasoning, which prints it to two decimals; a scaled value carries that rounding. */
    private val ROUNDED = 0.012

    /** The starting dice with [hand] (drawn from them) in the Hand and the rest in Supply; round 2, no Plants. */
    private fun starting(vararg hand: Pair<Int, Int>, creature: List<String> = emptyList(), round: Int = 2): DecisionContext {
        val rest = start.toMutableList().apply { hand.forEach { remove(it.first) } }
        return position(round, hand.mapIndexed { i, (sides, value) -> die(i, sides, value) }, rest, creature)
    }

    // --- scale ------------------------------------------------------------------------------------------------------

    @Test
    fun `scale - from the starting dice an opening D6, D12 and D20 are worth 27, 54, 90 at 1·00 and 31·05, 62·10, 103·50 at 1·15`() {
        val d6 = starting(6 to 6)
        val d12 = starting(6 to 6, 6 to 6)
        val d20 = starting(6 to 6, 6 to 6, 6 to 5, 4 to 3)
        assertEquals(27.0, worthOf(plans(d6, 1.0), "D6"), ROUNDED)
        assertEquals(54.0, worthOf(plans(d12, 1.0), "D12"), ROUNDED)
        assertEquals(90.0, worthOf(plans(d20, 1.0), "D20"), ROUNDED)
        assertEquals(31.05, worthOf(plans(d6, 1.15), "D6"), ROUNDED)
        assertEquals(62.10, worthOf(plans(d12, 1.15), "D12"), ROUNDED)
        assertEquals(103.50, worthOf(plans(d20, 1.15), "D20"), ROUNDED)
        // Both coefficients, and only they, change: lift 4.5 + catch-up 22.5 for the D6, each x 1.15.
        val file = PipEquivalents.file()
        val opening = OpeningProfileV3.openingWeights(file, 1.15)
        assertEquals(10.35, opening[OpeningProfileV3.LIFT], 1e-12)
        assertEquals(10.35, opening[OpeningProfileV3.CATCH_UP], 1e-12)
        val keys = Properties().apply { Files.newInputStream(Path.of("data/ai/human-baseline-pip-equivalents.properties")).use(::load) }
            .stringPropertyNames()
        assertTrue(keys.size > 30)
        keys.filter { it != OpeningProfileV3.LIFT && it != OpeningProfileV3.CATCH_UP }.forEach { key ->
            assertEquals(file[key], opening[key], "unchanged $key")
        }
    }

    // --- alternatives on identical states ------------------------------------------------------------------------------

    /**
     * On one state each plan's worth changes by (weight - 1) x its dice-development part only. Plant-only plans keep
     * C's worth exactly; an all-dice plan scales whole (two D6: the second judged on the board after the first); a
     * mixed plan changes by its die part alone.
     */
    @Test
    fun `alternatives - Plants keep C's worth, all-dice plans scale whole, mixed plans scale their die only`() {
        val twelve = position(2, TWELVE, START_SUPPLY, emptyList())
        val c = plans(twelve, 1.0)
        val w = plans(twelve, 1.15)
        assertEquals(c, cPlans(twelve), "1.00 through the v3 route is C")
        assertEquals(worthOf(c, fourMore, awakening), worthOf(w, fourMore, awakening), ROUNDED)
        assertEquals(worthOf(c, "D12") * 1.15, worthOf(w, "D12"), ROUNDED)
        assertEquals(worthOf(c, "D10") * 1.15, worthOf(w, "D10"), ROUNDED)
        // Mixed: Root Four More + D6. The D6 alone at this state is 27.0 at 1.00, so the plan gains 0.15 x 27.0.
        assertEquals(worthOf(c, fourMore, "D6") + 0.15 * 27.0, worthOf(w, fourMore, "D6"), ROUNDED)

        // A D20 from the starting dice with 20 to spend, and the fifth Plant (with its Pop) at round 3.
        val twenty = starting(6 to 6, 6 to 6, 6 to 5, 4 to 3)
        assertEquals(worthOf(plans(twenty, 1.0), "D20") * 1.15, worthOf(plans(twenty, 1.15), "D20"), ROUNDED)
        // Two dice (the second judged on the board after the first) scale whole too.
        assertEquals(worthOf(plans(twenty, 1.0), "D8", "D10") * 1.15, worthOf(plans(twenty, 1.15), "D8", "D10"), ROUNDED)
        val milestone = position(3, listOf(die(0, 6, 5), die(1, 4, 4)), listOf(4, 4, 6, 6), four)
        val cm = plans(milestone, 1.0)
        val wm = plans(milestone, 1.15)
        assertEquals(worthOf(cm, awakening), worthOf(wm, awakening), ROUNDED)
        assertEquals(worthOf(cm, "D8") * 1.15, worthOf(wm, "D8"), ROUNDED)
        assertEquals(awakening, best(milestone, 1.15).chosenLabel, "the fifth Plant still wins at 1.15")
    }

    /** Already owning a D12 or a D20: the catch-up shrinks with the better pool, and the scaling follows that state. */
    @Test
    fun `alternatives - owning a D12 or D20 already, and no affordable improving die`() {
        val ownD12 = position(2, listOf(die(0, 6, 6), die(1, 6, 5), die(2, 4, 4)), listOf(4, 4, 6, 12), emptyList())
        val c12 = plans(ownD12, 1.0)
        val w12 = plans(ownD12, 1.15)
        assertEquals(worthOf(c12, "D10") * 1.15, worthOf(w12, "D10"), ROUNDED)
        assertEquals(worthOf(c12, fourMore, awakening), worthOf(w12, fourMore, awakening), ROUNDED)
        assertTrue(worthOf(c12, "D10") < 45.0, "a D10 is worth less with a D12 already owned: ${worthOf(c12, "D10")}")

        val ownD20 = position(3, listOf(die(0, 6, 6), die(1, 6, 6), die(2, 4, 4), die(3, 4, 4)), listOf(4, 6, 20), listOf(FOUR_MORE))
        val c20 = plans(ownD20, 1.0)
        val w20 = plans(ownD20, 1.15)
        assertEquals(worthOf(c20, "D20") * 1.15, worthOf(w20, "D20"), ROUNDED)

        // Strong dice and only 6 to spend: no affordable die improves the pool, so dice never appear and nothing changes.
        val strong = position(2, listOf(die(0, 6, 6)), listOf(8, 8, 10, 10, 12), emptyList())
        assertEquals(plans(strong, 1.0), plans(strong, 1.15))
        assertTrue(plans(strong, 1.15).none { p -> items(p.first).any { it.startsWith("D") } })
    }

    // --- scenario E (diagnostic) ------------------------------------------------------------------------------------------

    /** Scenario E at 1.15: the D12 is 62.1 against the Roots' 72.8; band 0 keeps the Roots, C's 20% band admits the D12. */
    @Test
    fun `designer scenario E as a diagnostic - at 1·15 the D12 is 62·1 against 72·8 Roots, eligible only under the close-call band`() {
        val e = OpeningPositions.scenarioE()
        val w = plans(e, 1.15)
        assertEquals(62.1, worthOf(w, "D12"), ROUNDED)
        assertEquals(72.8, worthOf(w, fourMore, awakening), 0.05)
        assertEquals(listOf(awakening, fourMore).sorted(), items(best(e, 1.15).chosenLabel))
        val band = PipEquivalents.file()["buy.close_call_band"]
        assertTrue(CloseCallChooser.weight(worthOf(w, fourMore, awakening), worthOf(w, "D12"), band) > 0.0)
        // The whole candidate set, not just the pair: every plan within the band of the best is eligible.
        val top = w.first().second
        val eligible = w.filter { CloseCallChooser.weight(top, it.second, band) > 0.0 }.map { it.first }
        assertTrue(eligible.size >= 2 && eligible.any { items(it) == listOf("D12") }, "eligible: $eligible")
    }

    // --- scope ------------------------------------------------------------------------------------------------------

    @Test
    fun `scope - the router sends only an ordinary opening Buy to the reweighted delegate`() {
        val e = OpeningPositions.scenarioE()
        assertEquals(OpeningBuyRouter.Route.OPENING, OpeningBuyRouter.route(e, 5))
        assertEquals(OpeningBuyRouter.Route.OUTSIDE, OpeningBuyRouter.route(DecisionContext.EMPTY, 5))
        assertEquals(OpeningBuyRouter.Route.OUTSIDE, OpeningBuyRouter.route(e.copy(phase = RoundCardType.BATTLE), 5))
        val short = position(2, listOf(die(0, 6, 6), die(1, 6, 6)), listOf(4, 4), emptyList())
        assertEquals(OpeningBuyRouter.Route.SHORTAGE, OpeningBuyRouter.route(short, 5))
        // Short of dice: C exactly, including the shortage term and any below-average die.
        assertEquals(cPlans(short), plans(short, 1.3))
        // First Cultivation after Battle 1, later rounds and the final round: C exactly.
        listOf(position(5, TWELVE, START_SUPPLY, emptyList()), position(6, TWELVE, START_SUPPLY, four),
            position(9, TWELVE, START_SUPPLY, four, earnedPops = listOf(5))).forEach { context ->
            assertEquals(OpeningBuyRouter.Route.OUTSIDE, OpeningBuyRouter.route(context, 5))
            assertEquals(cPlans(context), plans(context, 1.3), "round ${context.progress.roundNumber}")
        }
        // Below 1.00 is the same axis: the D12 loses worth, Plants keep theirs.
        val low = plans(e, 0.85)
        assertEquals(54.0 * 0.85, worthOf(low, "D12"), ROUNDED)
        assertEquals(worthOf(cPlans(e), fourMore, awakening), worthOf(low, fourMore, awakening), ROUNDED)
    }

    // --- neutral -----------------------------------------------------------------------------------------------------

    /** 1.00 through the full v3 route reproduces C game for game in both seats: chronicles with reasoning, and scores. */
    @Test
    fun `neutral - weight 1·00 reproduces C's games in both seats, chronicle for chronicle`() {
        val c = PlayerDecisionFactory.humanBaseline()
        val neutral = OpeningProfileV3.decisionFactory(1.0)
        val growthFirst = OpeningProfile.load(OpeningV3Fixtures.root, "data/players/opening/growth-first.properties")
        val gf = OpeningProfile.decisionFactory(growthFirst.modifier)
        listOf(280_000L to 380_000L, 280_001L to 380_001L).forEach { (seed, strategy) ->
            listOf(listOf(c, gf) to listOf(neutral, gf), listOf(gf, c) to listOf(gf, neutral)).forEach { (reference, candidate) ->
                val r = OpeningV3Fixtures.play(reference, seed, strategy)
                val v = OpeningV3Fixtures.play(candidate, seed, strategy)
                assertEquals(r.chronicle, v.chronicle, "seeds $seed/$strategy")
                assertEquals(r.summary.toString(), v.summary.toString())
            }
        }
    }

    /** Counts strategy draws. */
    private class Counting(seed: Long) : StrategyRandomizer {
        private val inner = StrategyRandomizer.create(seed)
        var draws = 0
        override fun nextInt(until: Int): Int { draws++; return inner.nextInt(until) }
    }

    @Test
    fun `neutral - building a director draws nothing, and 1·00 draws exactly as C on the same Buys`() {
        val built = Counting(1)
        OpeningProfileV3.decisionFactory(1.15).create(built)
        assertEquals(0, built.draws, "construction consumes no strategy draws")
        val contexts = listOf(OpeningPositions.scenarioE(), OpeningPositions.scenarioA(),
            position(3, listOf(die(0, 6, 5), die(1, 4, 4)), listOf(4, 4, 6, 6), four))
        val a = Counting(7)
        val b = Counting(7)
        val cBuy = PlayerDecisionFactory.humanBaseline().create(a).buy
        val vBuy = OpeningProfileV3.decisionFactory(1.0).create(b).buy
        contexts.forEach { context ->
            assertEquals(cBuy.choosePurchase(OpeningV3Fixtures.request(context)), vBuy.choosePurchase(OpeningV3Fixtures.request(context)))
        }
        assertEquals(a.draws, b.draws)
        assertTrue(a.draws > 0, "the close-call band draws in these positions")
    }

    // --- isolation and sequence -----------------------------------------------------------------------------------------

    @Test
    fun `isolation - different weights side by side decide as they do alone, and settings never leak`() {
        val e = OpeningPositions.scenarioE()
        val alone115 = plans(e, 1.15)
        val alone085 = plans(e, 0.85)
        val one = OpeningProfileV3.decisionFactory(1.15).create(StrategyRandomizer { 0 })
        val two = OpeningProfileV3.decisionFactory(0.85).create(StrategyRandomizer { 0 })
        repeat(2) {
            one.buy.choosePurchase(OpeningV3Fixtures.request(e))
            two.buy.choosePurchase(OpeningV3Fixtures.request(e))
            assertSame(PipEquivalents.file(), PipEquivalents.current, "no seat's weights remain active after a decision")
        }
        assertEquals(alone115, plans(e, 1.15))
        assertEquals(alone085, plans(e, 0.85))
        // Non-Buy areas are C's own strategies.
        val c = DecisionDirector.humanBaseline()
        assertEquals(c.cultivation::class, one.cultivation::class)
        assertEquals(c.battle::class, one.battle::class)
        assertEquals(c.effect::class, one.effect::class)
        assertEquals(c.seat, one.seat)
        assertTrue(one.buy is OpeningBuyRouter)
    }

    @Test
    fun `isolation - an exception inside a seat's Buy restores the parent weights`() {
        val throwing = object : BuyStrategy {
            override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice {
                assertEquals(10.35, PipEquivalents.current[OpeningProfileV3.LIFT], 1e-12)
                error("boom")
            }
            override fun choosePayment(request: ChoosePaymentRequest): BuyPayment = error("boom")
        }
        val settings = HumanBaselineSettings.of(OpeningProfileV3.openingWeights(PipEquivalents.file(), 1.15))
        val scoped = settings.scope(DecisionDirector.humanBaseline().copy(buy = throwing)).buy
        val router = OpeningBuyRouter(DecisionDirector.humanBaseline().buy, scoped, 5)
        assertFailsWith<IllegalStateException> { router.choosePurchase(OpeningV3Fixtures.request(OpeningPositions.scenarioE())) }
        assertSame(PipEquivalents.file(), PipEquivalents.current)
    }

    @Test
    fun `isolation - swapped seats and repeated matches give identical games`() {
        val a = OpeningProfileV3.decisionFactory(1.2)
        val b = OpeningProfileV3.decisionFactory(0.85)
        val first = OpeningV3Fixtures.play(listOf(a, b), 280_002L, 380_002L)
        assertEquals(first.chronicle, OpeningV3Fixtures.play(listOf(a, b), 280_002L, 380_002L).chronicle, "repeated")
        val swapped = OpeningV3Fixtures.play(listOf(b, a), 280_002L, 380_002L)
        assertNotEquals(first.chronicle, swapped.chronicle)
        assertEquals(swapped.chronicle, OpeningV3Fixtures.play(listOf(b, a), 280_002L, 380_002L).chronicle)
    }

    /** A recording Buy: what it was asked, and a fixed reply. */
    private class Recording(val name: String, val log: MutableList<String>) : BuyStrategy {
        var reply: BuyChoice = BuyChoice.Done
        override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice { log += "$name purchase ${request.purchasesMadeThisBuy}"; return reply }
        override fun choosePayment(request: ChoosePaymentRequest): BuyPayment { log += "$name payment"; return BuyPayment() }
    }

    @Test
    fun `sequence - one delegate per Buy for continuations and payment, while Done, a new round or a stray call return to C`() {
        val log = mutableListOf<String>()
        val base = Recording("C", log)
        val opening = Recording("opening", log)
        val routes = mutableListOf<OpeningBuyRouter.Route>()
        val router = OpeningBuyRouter(base, opening, 5) { routes += it.route }
        val e = OpeningPositions.scenarioE()
        val item = OpeningV3Fixtures.request(e).options.first()
        opening.reply = BuyChoice.Purchase(item)
        router.choosePurchase(OpeningV3Fixtures.request(e))
        router.choosePayment(ChoosePaymentRequest(item, emptyList(), emptyList(), e))
        router.choosePurchase(OpeningV3Fixtures.request(e, purchasesMade = 1))
        router.choosePayment(ChoosePaymentRequest(item, emptyList(), emptyList(), e))
        opening.reply = BuyChoice.Done
        router.choosePurchase(OpeningV3Fixtures.request(e, purchasesMade = 2))
        // After Done: a stray continuation or payment goes to C.
        router.choosePurchase(OpeningV3Fixtures.request(e, purchasesMade = 1))
        router.choosePayment(ChoosePaymentRequest(item, emptyList(), emptyList(), e))
        // A new Buy re-selects; a continuation from another round does not inherit it.
        opening.reply = BuyChoice.Purchase(item)
        router.choosePurchase(OpeningV3Fixtures.request(e))
        val later = e.copy(progress = e.progress.copy(roundNumber = 3))
        router.choosePurchase(OpeningV3Fixtures.request(later, purchasesMade = 1))
        router.choosePayment(ChoosePaymentRequest(item, emptyList(), emptyList(), e))
        // A standalone payment (no Buy) uses C.
        router.choosePayment(ChoosePaymentRequest(item, emptyList(), emptyList(), DecisionContext.EMPTY))
        assertEquals(listOf(
            "opening purchase 0", "opening payment", "opening purchase 1", "opening payment", "opening purchase 2",
            "C purchase 1", "C payment",
            "opening purchase 0", "C purchase 1", "C payment",
            "C payment"
        ), log)
        assertEquals(listOf(OpeningBuyRouter.Route.OPENING, OpeningBuyRouter.Route.OPENING), routes)
    }

    /** A real two-purchase opening Buy: the planned second purchase and both payments come from the opening delegate. */
    @Test
    fun `sequence - a planned two-step opening Buy keeps its payment and second purchase`() {
        val context = position(2, TWELVE, START_SUPPLY, emptyList())
        val buy = OpeningProfileV3.decisionFactory(1.3).create(StrategyRandomizer { 0 }).buy
        val first = buy.choosePurchase(OpeningV3Fixtures.request(context)) as BuyChoice.Purchase
        val hand = context.self.board.hand.map { dugsolutions.leaf.v35.player.decision.buy.BuyDieResource(it.sides, it.value) }
        val payment = buy.choosePayment(ChoosePaymentRequest(first.item, hand, emptyList(), context))
        assertTrue(payment.total >= first.item.cost && payment.total < first.item.cost + 6, "planned payment: ${payment.dice}")
        val label = when (val item = first.item) {
            is dugsolutions.leaf.v35.player.decision.buy.BuyItem.Plant -> item.card.title
            is dugsolutions.leaf.v35.player.decision.buy.BuyItem.Die -> "D${item.sides.value}"
        }
        assertTrue(label in items(best(context, 1.3).chosenLabel), "first step $label of the opening plan")
    }

    // --- identity ----------------------------------------------------------------------------------------------------

    @Test
    fun `identity - a v3 file loads with no code change, and every defect is refused before play`() {
        val path = OpeningV3Fixtures.write("w085.properties", OpeningV3Fixtures.text("0.85", "opening-dice-085"))
        val profile = OpeningProfileV3.load(OpeningV3Fixtures.root, path)
        assertEquals(0.85, profile.diceDevelopmentWeight)
        assertEquals(9.0 * 0.85, profile.effectiveLift, 1e-12)
        fun refused(expected: String, content: String) {
            val bad = OpeningV3Fixtures.write("bad.properties", content)
            assertContains(assertFailsWith<IllegalStateException> { OpeningProfileV3.load(OpeningV3Fixtures.root, bad) }.message!!, expected)
        }
        val good = OpeningV3Fixtures.text("1.15")
        refused("is repeated", good + "dice_development_weight=1.30\n")
        refused("unknown field", good + "extra=1\n")
        refused("missing field", good.replace(Regex("(?m)^scope=.*\\n"), ""))
        refused("scope must be", good.replace("scope=cultivation-before-first-battle", "scope=whole-game"))
        refused("invalid rules", good.replace("rules=v39-02", "rules=latest"))
        refused("not a v3", good.replace("leaf-opening-profile-v3", "leaf-opening-profile-v2"))
        refused("id is blank", good.replace("id=opening-dice-test", "id= "))
        listOf("0", "-1", "NaN", "Infinity", "x").forEach { refused("dice_development_weight", good.replace("dice_development_weight=1.15", "dice_development_weight=$it")) }
        refused("source changed", good.replace(Regex("code_sha256=[0-9a-f]"), "code_sha256=0"))
        refused("code must be", good.replace(OpeningProfileV3.CODE.joinToString(","), OpeningProfileV3.CODE.reversed().joinToString(",")))
        refused("not key=value", good + "justtext\n")
        assertContains(assertFailsWith<IllegalStateException> { OpeningProfileV3.load(OpeningV3Fixtures.root, "../outside.properties") }.message!!,
            "inside the checkout")
    }

    @Test
    fun `identity - the first- and second-format profiles are untouched and still load`() {
        val registry = dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry()
        listOf("DF-v39-02-A", "GF-v39-02-A", "DF-v39-02-B").forEach { name ->
            val entry = registry.entries.getValue(name)
            assertEquals(entry.openingSha256, OpeningProfile.sha256(Files.readAllBytes(Path.of(entry.opening!!))))
            registry.resolve(name, 2, allowProvisional = true)
        }
    }

    @Test
    fun `designer decision 22 Dec - Dice First DF-v39-02-C is the swept 1_10 profile, on the competition roster`() {
        val registry = dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry()
        val entry = registry.entries.getValue("DF-v39-02-C")
        val profile = OpeningProfileV3.load(Path.of(""), entry.opening!!)
        assertEquals(1.10, profile.diceDevelopmentWeight)
        assertEquals("provisional", entry.status.label)
        val swept = Path.of("data/research/2p/results/PG-07b/dice-weight-sweep/files/profiles/opening-dice-110.properties")
        assertEquals(entry.openingSha256, OpeningProfile.sha256(Files.readAllBytes(swept)), "the profile measured in the sweep, byte for byte")
        val roster = dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster.load(
            Path.of("data/players/rosters/opening-competition-v39-02.properties"))
        assertEquals(setOf("HB-v39-02-C", "DF-v39-02-C", "GF-v39-02-A"), roster.members.map { it.name }.toSet())
    }
}
