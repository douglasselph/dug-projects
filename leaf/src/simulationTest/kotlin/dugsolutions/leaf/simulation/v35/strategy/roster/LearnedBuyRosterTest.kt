package dugsolutions.leaf.simulation.v35.strategy.roster

import dugsolutions.leaf.simulation.v35.learning.interaction.modularFactory
import dugsolutions.leaf.simulation.v35.strategy.StrategyLevel
import dugsolutions.leaf.simulation.v35.strategy.StrategyProfile
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry.ReferencePlayerException
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.DecisionArea
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyCardCatalog
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyWeights
import dugsolutions.leaf.v35.plant.PlantCardRegistry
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
 * The roster with the learned Buy challenger (Playground PG-06): LB-v39-02-A is HB-v39-02-C's record with trained
 * Buy weights bound by digest, it plays exactly the seat the held-out evaluator measured, and it departs from
 * HB-v39-02-C only at Buy decisions.
 */
class LearnedBuyRosterTest {
    companion object {
        private val ROSTER = Path.of(ReferenceRoster.DIRECTORY, "learned-buy-v39-02.properties")
        private val FROZEN = Path.of(ReferenceRoster.DIRECTORY, "frozen-v39-02.properties")
        private val REGISTRY = Path.of(ReferencePlayerRegistry.REGISTRY)
        private const val REFERENCE = "HB-v39-02-C"
        private const val VARIANT = "HB-v39-02-D"
        private const val LEARNED = "LB-v39-02-A"
        private const val WEIGHTS = "data/ai/2p/buy-trained-against-HB-v39-02-C.weights"
        private val MATCHED_SEEDS = (20261261L..20261266L).toList()
        private val REPORT = Path.of("build/playground/pg06-learned-buy-matched.txt")
    }

    @TempDir
    lateinit var temp: Path

    private fun registryFile(transform: (String) -> String): Path =
        temp.resolve("registry.properties").also { Files.writeString(it, transform(Files.readString(REGISTRY))) }

    private fun refused(expected: String, transform: (String) -> String) =
        assertContains(assertFailsWith<ReferencePlayerException> {
            ReferencePlayerRegistry(registry = registryFile(transform)).resolve(LEARNED, 2, allowProvisional = true)
        }.message!!, expected)

    @Test
    fun `the roster adds the learned buyer as its own family beside the reference and its relative`() {
        val roster = ReferenceRoster.load(ROSTER)
        assertEquals("learned-buy-v39-02", roster.name)
        assertEquals(ReferenceRoster.Status.EXPLORATORY, roster.status)
        assertEquals(listOf(REFERENCE, VARIANT, LEARNED), roster.members.map { it.name })
        assertEquals(mapOf("human-baseline" to listOf(REFERENCE, VARIANT), "learned-buy" to listOf(LEARNED)),
            roster.families)
        assertEquals(emptyMap(), roster.gaps)
        assertEquals(listOf("mechanical-control"), roster.diagnostics.map { it.name })
        val learned = roster.members.single { it.name == LEARNED }.profile
        assertEquals(StrategyLevel.LEARNED_ADAPTIVE, learned.levels.getValue(DecisionArea.BUY))
        assertTrue(DecisionArea.entries.filter { it != DecisionArea.BUY }
            .all { learned.levels.getValue(it) == StrategyLevel.HUMAN_BASELINE })
        val pinnedElsewhere = temp.resolve("roster.properties").also {
            Files.writeString(it, Files.readString(ROSTER).replace("weights_sha256=0df9a31d", "weights_sha256=1df9a31d"))
        }
        assertContains(assertFailsWith<ReferencePlayerException> { ReferenceRoster.load(pinnedElsewhere) }.message!!,
            "roster pins weights_sha256")
    }

    @Test
    fun `LB-v39-02-A binds C's record and its weights file, published on the designer's approval`() {
        val entry = ReferencePlayerRegistry().entries.getValue(LEARNED)
        assertEquals(ReferencePlayerRegistry().entries.getValue(REFERENCE).candidate, entry.candidate)
        assertEquals(WEIGHTS, entry.weights)
        assertEquals(ReferencePlayerRegistry.Status.PUBLISHED, entry.status)
        assertContains(entry.approval!!, "Designer approved")
        assertEquals(LEARNED, StrategyProfile.named(LEARNED, 2).name)
    }

    @Test
    fun `the frozen roster holds the same members, all published, with no unfilled slot`() {
        val frozen = ReferenceRoster.load(FROZEN)
        val exploratory = ReferenceRoster.load(ROSTER)
        assertEquals("frozen-v39-02", frozen.name)
        assertEquals(ReferenceRoster.Status.FROZEN, frozen.status)
        assertEquals(exploratory.members.map { it.name to it.entry }, frozen.members.map { it.name to it.entry })
        assertEquals(exploratory.families, frozen.families)
        assertEquals(REFERENCE, frozen.members.single { it.name == VARIANT }.relative)
        assertEquals(listOf("mechanical-control"), frozen.diagnostics.map { it.name })
        assertEquals(emptyMap(), frozen.gaps)
        assertTrue(frozen.members.all { it.entry.status == ReferencePlayerRegistry.Status.PUBLISHED })
        // Frozen means fixed: any member returning to provisional, or an unfilled slot, is refused.
        val provisional = registryFile {
            it.replace("$LEARNED.status=published", "$LEARNED.status=provisional")
                .replace(Regex("(?m)^$LEARNED\\.approval=.*\\n"), "")
        }
        assertContains(assertFailsWith<ReferencePlayerException> {
            ReferenceRoster.load(FROZEN, ReferencePlayerRegistry(registry = provisional))
        }.message!!, "only an exploratory roster")
        val withGap = temp.resolve("gap.properties").also {
            Files.writeString(it, Files.readString(FROZEN) + "gap.extra=an unfilled slot\n")
        }
        assertContains(assertFailsWith<ReferencePlayerException> { ReferenceRoster.load(withGap) }.message!!,
            "unfilled slots is exploratory")
    }

    @Test
    fun `a learned buyer is refused when its weights change or its entry is malformed`() {
        // The weights file must be inside the checkout, so the changed copy lives under build/.
        val changed = Path.of("build/tmp/learned-buy-roster/changed.weights")
        Files.createDirectories(changed.parent)
        Files.writeString(changed, Files.readString(Path.of(WEIGHTS)) + "# one byte more\n")
        refused("changed weights") { it.replace("$LEARNED.weights=$WEIGHTS", "$LEARNED.weights=$changed") }
        refused("missing weights") { it.replace("$LEARNED.weights=$WEIGHTS", "$LEARNED.weights=build/tmp/none.weights") }
        refused("without 'weights'") { it.replace(Regex("(?m)^$LEARNED\\.weights_sha256=.*\\n"), "") }
        refused("a personality acts only on the baseline") { "$it\n$LEARNED.personality=water-keeper\n" }
        refused("binds weights but is not a learned buyer") {
            "$it\n$REFERENCE.weights=$WEIGHTS\n"
        }
    }

    /**
     * The registered player must be the seat the held-out evaluator measured: the same games, line for line, as a
     * seat built the evaluator's way from the same file. Against HB-v39-02-C, every first departure is at a Buy.
     */
    @Test
    fun `LB-v39-02-A plays the evaluated seat and departs from HB-v39-02-C only at Buy`() {
        val reference = StrategyProfile.named(REFERENCE, 2).decisionFactory
        val learned = StrategyProfile.named(LEARNED, 2).decisionFactory
        val plants = PlantCardRegistry().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST), CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
        }.getAllCards()
        val evaluated = modularFactory(LearnedBuyCardCatalog.prepare(LearnedBuyWeights.load(Path.of(WEIGHTS)), plants),
            null, null, null, null, null, null)
        val report = StringBuilder("LB-v39-02-A against HB-v39-02-C on matched seeds (2 players, Full)\n")
        MATCHED_SEEDS.forEach { seed ->
            val base = PlaygroundGames.play(listOf(reference, reference), seed).lines
            listOf(1, 2).forEach { seat ->
                fun seats(player: PlayerDecisionFactory) = if (seat == 1) listOf(player, reference) else listOf(reference, player)
                val other = PlaygroundGames.play(seats(learned), seed).lines
                assertEquals(PlaygroundGames.play(seats(evaluated), seed).lines, other,
                    "seed $seed seat $seat: the registered player differs from the evaluated seat")
                val index = base.indices.firstOrNull { it >= other.size || base[it] != other[it] }
                assertNotEquals(null, index, "seed $seed seat $seat: identical to HB-v39-02-C")
                val before = base[index!!]
                val after = other.getOrElse(index) { "<end>" }
                // The reference's line at the departure is its own Buy decision, or the learned seat's is a purchase.
                assertTrue(listOf(before, after).any { BUY.containsMatchIn(it) && it.contains("P$seat") },
                    "seed $seed seat $seat: first departure is not a Buy\n  C: $before\n  LB: $after")
                report.append("seed $seed seat $seat line ${index + 1}\n  C:  $before\n  LB: $after\n")
            }
        }
        Files.createDirectories(REPORT.parent)
        Files.writeString(REPORT, report.toString())
    }

    private val BUY = Regex("""\bBUY\b|\bbuys?\b|\bbought\b|\bpurchase""", RegexOption.IGNORE_CASE)
}
