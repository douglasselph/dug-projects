package dugsolutions.leaf.v35.playground

import dugsolutions.leaf.v35.cardplay.CardPlayTable
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.buy.HumanBaselineBuyPlanner
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseScoreModifier
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseWorth
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.scoring.BaselineScoreEngine
import dugsolutions.leaf.v35.player.decision.baseline.scoring.CloseCallChooser
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.PlantStackView
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoning
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

/**
 * Playground characterization (19 Dec 2026): records what the unmodified Human Baseline Buy planner decides at
 * fixed positions, with its legal plans, worths, score parts, payments and strategy-RNG draws. Two captures must
 * match each other and the stored 19 Dec reference. The trace goes to build/playground/ for review and for
 * turning into reference fixtures. Positions use the first-game Grove of the pilot contract. The Growth Pop positions
 * (20 Dec 2026) turn the switch on, as in Full games, and show the credit on the step that reaches five or eight.
 */
class BaselineCharacterizationCaptureTest {
    companion object {
        private val SCORERS = HumanBaselineCardScorerRegistry()
        private val GROVE_IDS = listOf("Root_05_02", "Root_07_01", "Root_09_03", "Vine_07_04", "Vine_09_01",
            "Vine_11_04", "Flower_11_03", "Flower_14_02", "Flower_17_04")
        private val CARDS = GROVE_IDS.map { checkNotNull(CardPlayTable.REGISTRY.getCard(it)) }
        private val MARKET: List<BuyItem> = CARDS.map { BuyItem.Plant(it) } + DieSides.entries.map { BuyItem.Die(it) }
        private val OUT: Path = Path.of("build/playground/pg01-buy-fixture-traces.txt")
        /** The approved recording (designer, 23 Dec 2026). Earlier ones stay in evidence/pg01 and, for HB-v39-02-C, evidence/pg02-candidate. */
        private val REFERENCE: Path = Path.of("doc/playground/evidence/dec23-scoring/buy-fixture-traces.txt")

        /** Round chart: 1-3 Cultivation, 4 Battle, 5-6 Cultivation, 7 Battle, 8-9 Cultivation, 10 Battle. */
        private fun remaining(round: Int): Pair<Int, Int> = when (round) {
            2 -> 6 to 3; 5 -> 4 to 2; 8 -> 2 to 1; 9 -> 1 to 1; else -> error("round $round")
        }
    }

    private data class Fixture(
        val name: String,
        val round: Int,
        val hand: List<Pair<Int, Int>>,
        val owned: List<Int>,
        val creature: List<String> = emptyList(),
        val bees: Int = 0,
        val worms: Int = 0,
        /** Full games play with Growth Pops on; the earlier fixtures leave the switch off, as captured on 19 Dec. */
        val growthPops: Boolean = false,
        /** Growth Pop thresholds already earned; each is also held (not yet spent). */
        val earnedPops: List<Int> = emptyList()
    )

    private val fixtures = listOf(
        Fixture("toss-up: round 5, 7 and 5 spendable, D6 D6 D8 D8 D10 D10, no Plants", 5,
            hand = listOf(8 to 7, 6 to 5), owned = listOf(6, 6, 8, 8, 10, 10)),
        Fixture("toss-up variant: round 5, same dice, hand of three (D10 4, D8 4, D6 4)", 5,
            hand = listOf(10 to 4, 8 to 4, 6 to 4), owned = listOf(6, 6, 8, 8, 10, 10)),
        Fixture("three Plants: Four More, Low & Behold, Awakening; round 5, 7 and 5", 5,
            hand = listOf(8 to 7, 6 to 5), owned = listOf(6, 6, 8, 8, 10, 10),
            creature = listOf("Root_05_02", "Vine_09_01", "Root_07_01")),
        Fixture("four Plants: plus Vine Yield; round 5, 7 and 5", 5,
            hand = listOf(8 to 7, 6 to 5), owned = listOf(6, 6, 8, 8, 10, 10),
            creature = listOf("Root_05_02", "Vine_09_01", "Root_07_01", "Vine_07_04")),
        Fixture("seven-die hand (one-step planning): round 5", 5,
            hand = listOf(4 to 2, 4 to 3, 6 to 2, 6 to 4, 8 to 3, 8 to 5, 10 to 6), owned = listOf(4, 4, 6, 6, 8, 8, 10, 10)),
        Fixture("last Cultivation round: round 9, 12 to spend, strong dice", 9,
            hand = listOf(10 to 6, 12 to 6), owned = listOf(6, 8, 8, 10, 10, 12)),
        Fixture("nonpositive plan: round 9, strong dice, 4 to spend", 9,
            hand = listOf(4 to 2, 6 to 2), owned = listOf(10, 10, 12, 12, 8, 8)),
        Fixture("Critter top-up: round 5, 10 in dice plus 2 Bees and a Worm", 5,
            hand = listOf(10 to 6, 8 to 4), owned = listOf(6, 6, 8, 8, 10, 10), bees = 2, worms = 1),
        Fixture("early: round 2, starting dice, 12 to spend, no Plants", 2,
            hand = listOf(6 to 6, 6 to 6), owned = listOf(4, 4, 4, 6, 6, 6)),
        Fixture("Growth Pops on, four Plants, none earned: every Plant purchase reaches five; round 5, 7 and 5", 5,
            hand = listOf(8 to 7, 6 to 5), owned = listOf(6, 6, 8, 8, 10, 10),
            creature = listOf("Root_05_02", "Vine_09_01", "Root_07_01", "Vine_07_04"), growthPops = true),
        Fixture("Growth Pops on, three Plants: only a pair's second purchase reaches five; round 5, 7 and 5", 5,
            hand = listOf(8 to 7, 6 to 5), owned = listOf(6, 6, 8, 8, 10, 10),
            creature = listOf("Root_05_02", "Vine_09_01", "Root_07_01"), growthPops = true),
        Fixture("Growth Pops on, four Plants, the Growth Pop at five already earned and held; round 5, 7 and 5", 5,
            hand = listOf(8 to 7, 6 to 5), owned = listOf(6, 6, 8, 8, 10, 10),
            creature = listOf("Root_05_02", "Vine_09_01", "Root_07_01", "Vine_07_04"), growthPops = true,
            earnedPops = listOf(5)),
        Fixture("Growth Pops on, seven Plants, five already earned and held: a purchase reaches eight; round 8, 12 to spend", 8,
            hand = listOf(10 to 6, 12 to 6), owned = listOf(6, 8, 8, 10, 10, 12),
            creature = listOf("Root_05_02", "Vine_09_01", "Root_07_01", "Vine_07_04", "Root_09_03", "Vine_11_04", "Flower_11_03"),
            growthPops = true, earnedPops = listOf(5))
    )

    @Test
    fun `capture original Buy decisions at fixed positions`() {
        val first = capture()
        val second = capture()
        assertEquals(first, second, "Two captures of the same positions differ: the planner is not repeatable")
        Files.createDirectories(OUT.parent)
        Files.writeString(OUT, first)
        assertEquals(Files.readString(REFERENCE), first,
            "Human Baseline Buy decisions differ from the candidate reference ($REFERENCE); new trace in $OUT. " +
                "A deliberate change needs the designer's approval and a separately identified candidate.")
    }

    private fun capture(): String = buildString {
        appendLine("# Human Baseline Buy fixture traces (characterization only; no choice is asserted)")
        appendLine("# weights=${PipEquivalents.FILE} band=${PipEquivalents.current["buy.close_call_band"]}")
        appendLine()
        appendLine("## twelve-hand measure: the same dice in a different zone order (round 5, no Plants, empty hand)")
        listOf(listOf(6, 6, 8, 8, 10, 10), listOf(10, 10, 8, 8, 6, 6), listOf(8, 6, 10, 8, 6, 10)).forEach { order ->
            val context = position(Fixture("order", 5, hand = emptyList(), owned = order))
            val worth = PurchaseWorth(context, SCORERS, HumanBaselinePolicy())
            val awakening = worth.plant(context, emptyList(), grafted("Root_07_01", 1)).sumOf { it.pips }
            val fourMore = worth.plant(context, emptyList(), grafted("Root_05_02", 1)).sumOf { it.pips }
            val vine = worth.plant(context, emptyList(), grafted("Vine_11_04", 1)).sumOf { it.pips }
            appendLine("supply order ${order.joinToString(" ") { "D$it" }}: Root Awakening=${"%.2f".format(awakening)}" +
                " Root Four More=${"%.2f".format(fourMore)} Vine's the Limit=${"%.2f".format(vine)}")
        }
        fixtures.forEach { fixture ->
            appendLine()
            appendLine("## ${fixture.name}")
            val context = position(fixture)
            appendLine("hand=${fixture.hand.joinToString(" ") { "D${it.first}:${it.second}" }} owned=${fixture.owned.joinToString(" ") { "D$it" }}" +
                " creature=${fixture.creature} bees=${fixture.bees} worms=${fixture.worms}" +
                " cultivationLeft=${context.progress.cultivationRoundsRemaining} battleLeft=${context.progress.battleRoundsRemaining}" +
                " final=${context.progress.isFinalCultivationRound}" +
                if (fixture.growthPops) " growthPops=on earned=${fixture.earnedPops} held=${fixture.earnedPops}" else "")
            val worth = PurchaseWorth(context, SCORERS, HumanBaselinePolicy())
            appendLine("roundsLeft=${"%.2f".format(worth.roundsLeft(context))}")
            listOf(0.0, null).forEach { band ->
                val draws = mutableListOf<String>()
                val rng = Random(20261219L)
                val randomizer = StrategyRandomizer { until -> rng.nextInt(until).also { draws += "$it/$until" } }
                val reasons = mutableListOf<DecisionReasoning>()
                val policy = if (band == null) HumanBaselinePolicy() else HumanBaselinePolicy(buyCloseCallBandValue = band)
                val planner = HumanBaselineBuyPlanner(policy, SCORERS, PurchaseScoreModifier.NONE, randomizer,
                    BaselineScoreEngine(randomizer, DecisionReasoningSink { reasons += it }))
                val power = context.self.board.hand.sumOf { it.value } +
                    context.self.board.bees * context.self.board.beeValue + context.self.board.worms * context.self.board.wormValue
                val steps = planner.plan(ChoosePurchaseRequest(MARKET.filter { it.cost <= power }, context, marketOptions = MARKET))
                val label = if (band == null) "policy band ${policy.buyCloseCallBand(context)} (rng seed 20261219)" else "band 0"
                appendLine("[$label] chosen=" + steps.joinToString(" + ") { step ->
                    val item = when (val i = step.item) { is BuyItem.Plant -> i.card.title; is BuyItem.Die -> "D${i.sides.value}" }
                    val dice = step.payment.dice.joinToString(",") { "D${it.sides}:${it.value}" }
                    val critters = step.payment.critters.joinToString(",") { "${it.critter}:${it.value}" }
                    "$item paid[$dice${if (critters.isEmpty()) "" else " | $critters"}]"
                }.ifEmpty { "nothing" } + " rngDraws=$draws")
                if (band == null) return@forEach
                reasons.singleOrNull()?.let { reasoning ->
                    val best = reasoning.alternatives.maxOf { it.observations["worthPips"]!!.toDouble() }
                    reasoning.alternatives.forEach { alt ->
                        val w = alt.observations["worthPips"]!!.toDouble()
                        val weight = CloseCallChooser.weight(best, w, PipEquivalents.current["buy.close_call_band"])
                        appendLine("  plan ${alt.choiceLabel.removePrefix("Buy ")} worth=${alt.observations["worthPips"]}" +
                            " closeCallWeight=${"%.3f".format(weight)}${if (alt.selected) " SELECTED" else ""}")
                        alt.adjustments.forEach { appendLine("      ${"%+d".format(it.amount)} pts  ${it.reason}") }
                    }
                } ?: appendLine("  (no plan recorded: nothing worth buying)")
            }
        }
    }

    private fun position(fixture: Fixture): DecisionContext {
        val (cultivation, battles) = remaining(fixture.round)
        val base = DecisionContext.EMPTY
        val hand = fixture.hand.mapIndexed { i, (sides, value) -> DieView(i, sides, value) }
        val handSides = fixture.hand.map { it.first }.toMutableList()
        val rest = fixture.owned.filter { !handSides.remove(it) }
        return base.copy(
            phase = RoundCardType.CULTIVATION,
            progress = base.progress.copy(cultivationRoundsRemaining = cultivation, battleRoundsRemaining = battles,
                isFinalCultivationRound = cultivation == 1),
            grove = base.grove.copy(
                plantStacks = CARDS.map { PlantStackView(it.name, it.title, it.type, it.cost, it.effect, it.scoringRule, 4) },
                graftBed = DieSides.entries.associateWith { 4 },
                growthPopsEnabled = fixture.growthPops
            ),
            self = base.self.copy(board = base.self.board.copy(
                hand = hand,
                supply = rest.mapIndexed { i, sides -> DieView(hand.size + i, sides, 1) },
                creature = fixture.creature.mapIndexed { i, id -> grafted(id, i + 1) },
                bees = fixture.bees,
                worms = fixture.worms,
                earnedGrowthPops = fixture.earnedPops,
                availableGrowthPops = fixture.earnedPops
            ))
        )
    }

    private fun grafted(id: String, slot: Int): CreatureCardView {
        val card = checkNotNull(CardPlayTable.REGISTRY.getCard(id))
        return CreatureCardView(CreatureCardId(slot), card.name, card.title, card.type, card.cost, card.effect,
            card.scoringRule, CreatureSide.LEFT, CreaturePosition(-slot, 0), CreatureCard.Facing.FACE_DOWN, true)
    }
}
