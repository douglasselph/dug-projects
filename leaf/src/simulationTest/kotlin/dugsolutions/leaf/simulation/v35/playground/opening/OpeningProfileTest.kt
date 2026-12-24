package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeFormat
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSchedule
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSession
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSpec
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.AWAKENING
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.FOUR_MORE
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.TWELVE
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.START_SUPPLY
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.decide
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.die
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningPositions.position
import dugsolutions.leaf.simulation.v35.strategy.StrategyLevel
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry.ReferencePlayerException
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.DecisionArea
import dugsolutions.leaf.v35.player.decision.buy.BuyChoice
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoning
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The opening profiles of Playground PG-07b.2: Dice First and Growth First are HB-v39-02-C with a soft Buy preference
 * before Battle 1, and C itself is Balanced. Each test sets up one legal Buy and states every profile's choice and
 * why; the Close-call band is 0 so each shows the best plan (the profiles share C's band in play).
 *
 * Positions follow the designer's value-based Buy scenarios (OpeningPositions): round 2 or 3 is before Battle 1;
 * round 5 and later come after it.
 */
class OpeningProfileTest {
    companion object {
        private val ROSTER = Path.of(ReferenceRoster.DIRECTORY, "opening-v39-02.properties")
        private val FROZEN = Path.of(ReferenceRoster.DIRECTORY, "frozen-v39-02.properties")
        private const val FROZEN_DIGEST = "e8b10fd99196"
        private const val BALANCED = "HB-v39-02-C"
        private const val DICE_FIRST = "DF-v39-02-A"
        private const val GROWTH_FIRST = "GF-v39-02-A"
        private const val VINE_LIMIT = "Vine's the Limit"
        private val root = Path.of("")
        private val df: OpeningPreferenceModifier by lazy { OpeningProfile.load(root, "data/players/opening/dice-first.properties").modifier }
        private val gf: OpeningPreferenceModifier by lazy { OpeningProfile.load(root, "data/players/opening/growth-first.properties").modifier }
        /** Growth First recalibrated on 23 Dec 2026; [gf] stays the profile of GF-v39-02-A. */
        private val gf14: OpeningPreferenceModifier by lazy { OpeningProfile.load(root, "data/players/opening/growth-first-14.properties").modifier }
    }

    @TempDir
    lateinit var temp: Path

    private fun items(label: String) = label.split(" + ").sorted()
    private fun OpeningPositions.Decision.worthOf(vararg titles: String): Double =
        plans.firstOrNull { items(it.first) == titles.sorted() }?.second
            ?: error("no plan ${titles.toList()} in $this")
    private fun OpeningPositions.Decision.chose(vararg titles: String) =
        assertEquals(titles.sorted(), items(chosenLabel), toString())
    private fun OpeningPositions.Decision.choseOnlyDice() =
        assertTrue(items(chosenLabel).all { it.matches(Regex("D\\d+")) }, toString())

    // --- calibration (designer, 21 Dec 2026: the smallest whole-pip nudge that flips the designer's scenario) --------

    @Test
    fun `designer scenario E - Dice First's 19 pips is the smallest nudge that makes a D12 worth more than Root Awakening plus Root Four More`() {
        val e = OpeningPositions.scenarioE()
        assertEquals(19, df.nudgePips)
        fun margin(nudge: Int) = decide(e, OpeningPreferenceModifier(OpeningPreference.DICE_FIRST, nudge))
            .let { it.worthOf("D12") - it.worthOf(FOUR_MORE_TITLE, AWAKENING_TITLE) }
        assertTrue(margin(19) > 0.0, "19 pips: ${margin(19)}")
        assertTrue(margin(18) < 0.0, "18 pips: ${margin(18)}")
    }

    @Test
    fun `designer scenario A - Growth First's 14 pips is the smallest nudge that makes Vine's the Limit worth more than a D12`() {
        val a = OpeningPositions.scenarioA()
        assertEquals(14, gf14.nudgePips)
        fun margin(nudge: Int) = decide(a, OpeningPreferenceModifier(OpeningPreference.GROWTH_FIRST, nudge))
            .let { it.worthOf(VINE_LIMIT) - it.worthOf("D12") }
        assertTrue(margin(14) > 0.0, "14 pips: ${margin(14)}")
        assertTrue(margin(13) < 0.0, "13 pips: ${margin(13)}")
    }

    // --- identical legal choices ---------------------------------------------------------------------------------------

    /**
     * Scenario A, 12 to spend (D6:6 D6:5 D4:1), Root Four More and Low & Behold grafted. C buys Root Four More + Root
     * Awakening (72.8) over Vine's the Limit (45.9). Growth First adds 9 per Plant: the two Roots (90.8) still beat
     * Vine's the Limit (54.9). Dice First adds 19 to each die that raises its dice average (3.0): two D6 (3.5 each)
     * take 52.7 + 38 = 90.7, ahead of the two Roots (72.8, no penalty: they make four Plants, not five) and a D12 (73.0).
     */
    @Test
    fun `the 12-spend Vine against two Roots - C and Growth First take the two Roots, Dice First takes two raising dice`() {
        val a = OpeningPositions.scenarioA()
        val c = decide(a)
        val g = decide(a, gf)
        val d = decide(a, df)
        c.chose(FOUR_MORE_TITLE, AWAKENING_TITLE)
        g.chose(FOUR_MORE_TITLE, AWAKENING_TITLE)
        d.choseOnlyDice()
        assertEquals(c.worthOf(VINE_LIMIT) + 9, g.worthOf(VINE_LIMIT), 0.01)
        assertEquals(c.worthOf(FOUR_MORE_TITLE, AWAKENING_TITLE) + 18, g.worthOf(FOUR_MORE_TITLE, AWAKENING_TITLE), 0.01)
        assertEquals(c.worthOf(FOUR_MORE_TITLE, AWAKENING_TITLE), d.worthOf(FOUR_MORE_TITLE, AWAKENING_TITLE), 0.01)
        assertEquals(c.worthOf("D12") + 19, d.worthOf("D12"), 0.01)
    }

    private val fourPlants = listOf(FOUR_MORE, AWAKENING, "Vine_09_01", "Vine_07_04")
    private fun milestone(soldOutDie: Int? = null, grove: List<String> = OpeningPositions.GROVE): DecisionContext =
        position(3, listOf(die(0, 6, 5), die(1, 4, 4)), listOf(4, 4, 6, 6), fourPlants, grove = grove).let { p ->
            if (soldOutDie == null) p
            else p.copy(grove = p.grove.copy(graftBed = p.grove.graftBed + (DieSides.entries.single { it.value == soldOutDie } to 0)))
        }

    /**
     * Round 3, four Plants, 9 to spend: a fifth Plant earns the first Growth Pop before Battle 1. C and Growth First
     * buy Root Awakening (the fifth Plant with its Pop; C 64.4, Growth First +9). Dice First takes 19 off that Plant
     * and adds 19 to a D8: the D8 (55.0) beats Root Awakening (45.4).
     */
    @Test
    fun `a real choice between a die and the first Growth Pop - Dice First takes the D8, C and Growth First the fifth Plant`() {
        val context = milestone()
        val c = decide(context)
        val g = decide(context, gf)
        val d = decide(context, df)
        c.chose(AWAKENING_TITLE)
        g.chose(AWAKENING_TITLE)
        d.chose("D8")
        assertEquals(c.worthOf(AWAKENING_TITLE) - 19, d.worthOf(AWAKENING_TITLE), 0.01)
        assertEquals(c.worthOf("D8") + 19, d.worthOf("D8"), 0.01)
        assertEquals(c.worthOf(AWAKENING_TITLE) + 9, g.worthOf(AWAKENING_TITLE), 0.01)
        assertTrue(c.worthOf(AWAKENING_TITLE) > c.worthOf("D8") + 19, "C values the Pop's Plant well above the die")
    }

    /**
     * Scenario E with every dice stack empty. Dice First has nothing to prefer and no fifth Plant in reach, so it weighs
     * exactly C's plans and buys what C buys (two Root Four More). Growth First adds 9 per Plant and buys the same.
     */
    @Test
    fun `a depleted dice pool - Dice First weighs exactly C's plans and buys what C buys`() {
        val context = position(2, TWELVE, START_SUPPLY, emptyList(), dieStock = 0)
        val c = decide(context)
        val d = decide(context, df)
        val g = decide(context, gf)
        assertEquals(c.plans, d.plans)
        assertEquals(c.chosenLabel, d.chosenLabel)
        assertEquals(c.chosenLabel, g.chosenLabel)
        assertTrue(c.plans.none { OpeningPositions.isDicePlan(it.first) }, c.toString())
    }

    /**
     * Exceptions. Dice First with strong dice already (D6 D8 D8 D10 D10 D12, average 5.25) still buys Root Awakening +
     * Root Four More (72.5): a D12 raises the average and gets its 19 pips, but it is worth only 37.0 even so. Growth
     * First with only three dice (D4 D6 D6) still buys a D12 (103.0): C counts a die as urgent below five dice, and two
     * Roots with Growth First's 18 pips reach only 89.6.
     */
    @Test
    fun `an exceptional purchase overrides each preference - Dice First buys Plants with strong dice, Growth First a die when short of dice`() {
        val strong = position(2, listOf(die(0, 10, 7), die(1, 8, 5)), listOf(8, 10, 12, 6), emptyList())
        val c = decide(strong)
        val d = decide(strong, df)
        c.chose(FOUR_MORE_TITLE, AWAKENING_TITLE)
        d.chose(FOUR_MORE_TITLE, AWAKENING_TITLE)
        assertEquals(c.worthOf("D12") + 19, d.worthOf("D12"), 0.01)

        val short = position(2, listOf(die(0, 6, 6), die(1, 6, 5), die(2, 4, 1)), emptyList(), listOf(FOUR_MORE))
        decide(short).chose("D12")
        decide(short, gf).chose("D12")
    }

    /**
     * The milestone position with the preferred purchase gone. Dice First's D8 stack is empty. The next die that raises
     * its average, a D6, is worth 46.0 with the nudge; Root Awakening (Upgrade 1 die by 2 steps), measured by C against
     * the dice left in the Grove, is worth 67.1 without the D8 and 48.1 after Dice First's 19-pip penalty. So Dice First
     * falls back to the fifth Plant and its Pop: the preference is soft. Growth First's Root Awakening is not in the
     * Grove: it buys the next best Plant, as C does, which still makes the fifth. Both choices are in the legal market.
     */
    @Test
    fun `an unavailable preferred purchase - each profile falls back to its next legal choice`() {
        val noD8 = milestone(soldOutDie = 8)
        val d = decide(noD8, df)
        val cNoD8 = decide(noD8)
        d.chose(AWAKENING_TITLE)
        assertTrue(d.plans.none { "D8" in items(it.first) }, d.toString())
        assertEquals(cNoD8.worthOf("D6") + 19, d.worthOf("D6"), 0.01)
        assertEquals(cNoD8.worthOf(AWAKENING_TITLE) - 19, d.worthOf(AWAKENING_TITLE), 0.01)
        assertTrue(d.worthOf(AWAKENING_TITLE) - d.worthOf("D6") in 0.0..5.0, "a narrow fallback: $d")

        val noAwakening = milestone(grove = OpeningPositions.GROVE - AWAKENING)
        val g = decide(noAwakening, gf)
        val c = decide(noAwakening)
        assertEquals(c.chosenLabel, g.chosenLabel)
        assertTrue(OpeningPositions.isPlantsOnly(g.chosenLabel) && AWAKENING_TITLE !in items(g.chosenLabel), g.toString())
        val market = noAwakening.grove.plantStacks.map { OpeningPositions.card(it.name).title }
        assertTrue(items(g.chosenLabel).all { it in market }, "legal: ${g.chosenLabel} in $market")
    }

    // --- parity, isolation, determinism -----------------------------------------------------------------------------

    /** From Battle 1 on (rounds 5-9) every profile weighs the identical plans and makes C's choice. */
    @Test
    fun `post-opening parity - after Battle 1 both profiles weigh exactly C's plans on identical states`() {
        val positions = listOf(
            position(5, TWELVE, START_SUPPLY, emptyList()),
            position(5, listOf(die(0, 6, 5), die(1, 4, 4)), listOf(4, 4, 6, 6), fourPlants),
            position(6, TWELVE, START_SUPPLY, listOf(FOUR_MORE, "Vine_09_01")),
            position(8, listOf(die(0, 10, 7), die(1, 8, 5)), listOf(8, 10, 12, 6), fourPlants),
            position(9, TWELVE, START_SUPPLY, fourPlants, earnedPops = listOf(5))
        )
        positions.forEach { context ->
            val c = decide(context)
            assertEquals(c.plans, decide(context, df).plans, "Dice First, round ${context.progress.roundNumber}")
            assertEquals(c.plans, decide(context, gf).plans, "Growth First, round ${context.progress.roundNumber}")
        }
        // The same position before Battle 1 differs, so the parity above is the timing, not an idle modifier.
        assertNotEquals(decide(position(2, TWELVE, START_SUPPLY, emptyList())).plans,
            decide(position(2, TWELVE, START_SUPPLY, emptyList()), df).plans)
        // Outside Cultivation the modifier adds nothing either.
        val battle = position(2, TWELVE, START_SUPPLY, emptyList()).copy(phase = RoundCardType.BATTLE)
        assertTrue(!OpeningPreferenceModifier.isOpening(battle))
    }

    private fun buy(factory: PlayerDecisionFactory, context: DecisionContext): BuyItem? {
        val total = context.self.board.hand.sumOf { it.value }
        val market = context.grove.plantStacks.map { BuyItem.Plant(OpeningPositions.card(it.name)) } +
            DieSides.entries.map { BuyItem.Die(it) }
        val choice = factory.create(StrategyRandomizer { 0 }).buy
            .choosePurchase(ChoosePurchaseRequest(market.filter { it.cost <= total }, context, marketOptions = market))
        return (choice as? BuyChoice.Purchase)?.item
    }

    /**
     * Seat isolation: the profiles' directors live beside C's in one game without changing it. C's registry seat buys
     * what the plain Human Baseline buys, before and after the profiles' seats decide; the profiles' seats differ.
     */
    @Test
    fun `seat isolation - C's seat decides as the plain Human Baseline whatever the other seats are`() {
        val registry = ReferencePlayerRegistry()
        val balanced = registry.resolve(BALANCED, 2).decisionFactory
        val diceFirst = registry.resolve(DICE_FIRST, 2, allowProvisional = true).decisionFactory
        val growthFirst = registry.resolve(GROWTH_FIRST, 2, allowProvisional = true).decisionFactory
        val plain = PlayerDecisionFactory.humanBaseline()
        listOf(OpeningPositions.scenarioA(), OpeningPositions.scenarioE(), milestone()).forEach { context ->
            val expected = buy(plain, context)
            assertEquals(expected, buy(balanced, context))
            val df = buy(diceFirst, context)
            val gf = buy(growthFirst, context)
            assertEquals(expected, buy(balanced, context), "C after the profiles decided")
            assertEquals(df, buy(diceFirst, context), "Dice First's own seat is repeatable")
            assertEquals(gf, buy(growthFirst, context), "Growth First's own seat is repeatable")
        }
        // Each seat's reasoning carries only its own preference: C's none, the profiles' their own.
        fun reasons(factory: PlayerDecisionFactory): String {
            val recorded = mutableListOf<DecisionReasoning>()
            val context = milestone()
            val total = context.self.board.hand.sumOf { it.value }
            val market = context.grove.plantStacks.map { BuyItem.Plant(OpeningPositions.card(it.name)) } + DieSides.entries.map { BuyItem.Die(it) }
            factory.create(StrategyRandomizer { 0 }, DecisionReasoningSink { recorded += it }).buy
                .choosePurchase(ChoosePurchaseRequest(market.filter { it.cost <= total }, context, marketOptions = market))
            return recorded.flatMap { r -> r.alternatives.flatMap { it.adjustments } + r.adjustments }.joinToString("\n") { it.reason }
        }
        val cReasons = reasons(balanced)
        val dfReasons = reasons(diceFirst)
        val gfReasons = reasons(growthFirst)
        assertTrue("Dice First" !in cReasons && "Growth First" !in cReasons, cReasons)
        assertTrue("Dice First" in dfReasons && "Growth First" !in dfReasons, dfReasons)
        assertTrue("Growth First" in gfReasons && "Dice First" !in gfReasons, gfReasons)
    }

    /**
     * Repeatability: a scheduled game of the experimental roster gives the identical summary when played again, also
     * after another game in the same session and in a fresh session (no state carried between games or seats).
     */
    @Test
    fun `deterministic repeatability - a Dice First against Growth First game replays identically`() {
        val roster = ReferenceRoster.load(ROSTER)
        val schedule = ChallengeSchedule.build(ChallengeSpec(ChallengeFormat.ROUND_ROBIN, null, 1, 280_900L, 380_900L, false), roster)
        val game = schedule.games.first { it.matchup == "$DICE_FIRST-vs-$GROWTH_FIRST" }
        val other = schedule.games.first { it.matchup == "$DICE_FIRST-vs-$BALANCED" }
        fun key(s: ChallengeSession.Played) = s.summary.toString()
        val first = ChallengeSession(roster).use { session ->
            val a = key(session.play(game))
            session.play(other)
            assertEquals(a, key(session.play(game)), "same session, after another game")
            a
        }
        assertEquals(first, ChallengeSession(roster).use { key(it.play(game)) }, "fresh session")
    }

    // --- identity: registry, profile files, experimental roster ------------------------------------------------------

    @Test
    fun `the experimental roster holds Balanced and the two provisional profiles, one family, frozen-v39-02 untouched`() {
        val roster = ReferenceRoster.load(ROSTER)
        assertEquals("opening-v39-02", roster.name)
        assertEquals(ReferenceRoster.Status.EXPERIMENTAL, roster.status)
        // Members load in name order.
        assertEquals(listOf(DICE_FIRST, GROWTH_FIRST, BALANCED), roster.members.map { it.name })
        assertEquals(mapOf("human-baseline" to listOf(DICE_FIRST, GROWTH_FIRST, BALANCED)), roster.families)
        assertEquals(BALANCED, roster.members.single { it.name == DICE_FIRST }.relative)
        assertEquals(BALANCED, roster.members.single { it.name == GROWTH_FIRST }.relative)
        assertEquals(emptyMap(), roster.gaps)
        val entries = ReferencePlayerRegistry().entries
        assertEquals(ReferencePlayerRegistry.Status.PUBLISHED, entries.getValue(BALANCED).status)
        listOf(DICE_FIRST, GROWTH_FIRST).forEach { name ->
            val entry = entries.getValue(name)
            assertEquals(ReferencePlayerRegistry.Status.PROVISIONAL, entry.status)
            assertEquals(entries.getValue(BALANCED).candidate, entry.candidate)
            assertEquals("opening-profile", entry.implementation)
            val profile = roster.members.single { it.name == name }.profile
            assertTrue(DecisionArea.entries.all { profile.levels.getValue(it) == StrategyLevel.HUMAN_BASELINE })
        }
        val frozen = ReferenceRoster.load(FROZEN)
        assertTrue(frozen.digest.startsWith(FROZEN_DIGEST), frozen.digest)
        assertEquals(listOf(BALANCED, "HB-v39-02-D", "LB-v39-02-A"), frozen.members.map { it.name })
        // A provisional profile is never published by being in this roster, and a frozen roster still refuses it.
        val asFrozen = temp.resolve("as-frozen.properties").also {
            Files.writeString(it, Files.readString(ROSTER).replace("roster.status=experimental", "roster.status=frozen"))
        }
        assertContains(assertFailsWith<ReferencePlayerException> { ReferenceRoster.load(asFrozen) }.message!!, "only an exploratory roster")
        val withGap = temp.resolve("gap.properties").also { Files.writeString(it, Files.readString(ROSTER) + "gap.extra=unfilled\n") }
        assertContains(assertFailsWith<ReferencePlayerException> { ReferenceRoster.load(withGap) }.message!!, "unfilled slots is exploratory")
        val pinnedElsewhere = temp.resolve("pinned.properties").also {
            Files.writeString(it, Files.readString(ROSTER).replace("opening_sha256=6318", "opening_sha256=7318"))
        }
        assertContains(assertFailsWith<ReferencePlayerException> { ReferenceRoster.load(pinnedElsewhere) }.message!!, "roster pins opening_sha256")
    }

    @Test
    fun `the challenge runner accepts the experimental roster and still refuses an exploratory one`() {
        val spec = ChallengeSpec(ChallengeFormat.ROUND_ROBIN, null, 2, 280_000L, 380_000L, false)
        val schedule = ChallengeSchedule.build(spec, ReferenceRoster.load(ROSTER))
        assertEquals(listOf("$DICE_FIRST-vs-$GROWTH_FIRST", "$DICE_FIRST-vs-$BALANCED", "$GROWTH_FIRST-vs-$BALANCED"),
            schedule.matchups.map { it.id })
        assertEquals(12, schedule.games.size)
        val exploratory = temp.resolve("exploratory.properties").also {
            Files.writeString(it, Files.readString(ROSTER).replace("roster.status=experimental", "roster.status=exploratory"))
        }
        assertContains(assertFailsWith<Exception> { ChallengeSchedule.build(spec, ReferenceRoster.load(exploratory)) }.message!!,
            "is exploratory")
    }

    @Test
    fun `an opening profile is refused when its file, its source or its entry changes`() {
        val registryText = Files.readString(Path.of(ReferencePlayerRegistry.REGISTRY))
        fun refused(expected: String, transform: (String) -> String) {
            val file = temp.resolve("registry.properties").also { Files.writeString(it, transform(registryText)) }
            assertContains(assertFailsWith<ReferencePlayerException> {
                ReferencePlayerRegistry(registry = file).resolve(DICE_FIRST, 2, allowProvisional = true)
            }.message!!, expected)
        }
        // Copies must live inside the checkout, so they go under build/.
        val dir = Path.of("build/tmp/opening-profile-test").also { Files.createDirectories(it) }
        val original = Files.readString(Path.of("data/players/opening/dice-first.properties"))
        val changed = dir.resolve("changed.properties").also { Files.writeString(it, original.replace("nudge_pips=19", "nudge_pips=20")) }
        refused("changed opening profile") { it.replace("$DICE_FIRST.opening=data/players/opening/dice-first.properties", "$DICE_FIRST.opening=$changed") }
        refused("without 'opening'") { it.replace(Regex("(?m)^$DICE_FIRST\\.opening_sha256=.*\\n"), "") }
        refused("takes no personality") { it.replace("$DICE_FIRST.opening=", "$DICE_FIRST.personality=water-keeper\n$DICE_FIRST.opening=") }
        refused("not an opening-profile entry") { it.replace("$DICE_FIRST.implementation=opening-profile", "$DICE_FIRST.implementation=human-baseline") }
        // The profile file binds its source: a changed hash (as after an edit of the modifier) is refused on load.
        val staleSource = dir.resolve("stale.properties").also {
            Files.writeString(it, original.replace(Regex("code_sha256=[0-9a-f]"), "code_sha256=0"))
        }
        assertContains(assertFailsWith<IllegalStateException> { OpeningProfile.load(root, staleSource.toString()) }.message!!, "source changed")
        val noHeader = dir.resolve("no-header.properties").also { Files.writeString(it, original.lines().drop(1).joinToString("\n")) }
        assertContains(assertFailsWith<IllegalStateException> { OpeningProfile.load(root, noHeader.toString()) }.message!!, "not an opening profile")
    }
}

private val FOUR_MORE_TITLE = OpeningPositions.card(FOUR_MORE).title
private val AWAKENING_TITLE = OpeningPositions.card(AWAKENING).title
