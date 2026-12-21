package dugsolutions.leaf.simulation.v35.strategy

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.v35.chronicle.ChronicleTextRenderer
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineSettings
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionExperimentConfiguration
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import java.nio.file.Path
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Per-seat Human Baseline settings (Playground PG-05). Setting B differs from the defaults in one policy value and
 * one weight, each with a known local effect that the chronicle prints for the deciding seat:
 * - the Cultivation Done score (policy): `DECISION Done score=… (base=35)` by default, `base=50` for B;
 * - the Water weight (pips): 7.0 by default, so `+28` in Cultivation and `+7` in Battle for "Gain a Water, worth a
 *   kept Water"; 10.0 for B, so `+40` and `+10`.
 * Games run inside [HumanBaselineSettings.isolatedMatch], which refuses any settings read made outside a seat.
 */
class HumanBaselineSettingsIsolationTest {
    companion object {
        private const val DONE_B = 50
        private val SEEDS = listOf(20261231L, 20261232L, 20261233L)
        private val DONE = Regex("""P(\d) DECISION Done score=-?\d+ \(base=(\d+)""")
        private val WATER = Regex("""P(\d) DECISION .*?\+(\d+) Gain a Water, worth a kept Water""")

        private fun settingsB(): HumanBaselineSettings =
            HumanBaselineSettings.of(PipEquivalents.file().with("water" to 10.0)) {
                HumanBaselinePolicy(cultivationDoneScoreValue = DONE_B)
            }
    }

    private data class Played(val chronicle: String, val summary: GameSummary)

    /** What one seat (1-based) showed: Done bases and Water credits. */
    private data class Seen(val done: Set<Int>, val water: Set<Int>)

    private fun Played.seat(seat: Int): Seen = Seen(
        DONE.findAll(chronicle).filter { it.groupValues[1] == "$seat" }.map { it.groupValues[2].toInt() }.toSet(),
        WATER.findAll(chronicle).filter { it.groupValues[1] == "$seat" }.map { it.groupValues[2].toInt() }.toSet()
    )

    /** One game with one factory per seat, in a fresh application. */
    private fun play(
        seats: List<PlayerDecisionFactory>,
        seed: Long,
        mode: GameMode = GameMode.FULL,
        experiment: DecisionExperimentConfiguration? = null
    ): Played {
        val application = koinApplication { modules(appModules) }
        try {
            val koin = application.koin
            val plants = koin.get<PlantCardRegistry>().apply {
                loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
                    CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
            }
            val wisps = koin.get<WispCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST)) }
            val rounds = koin.get<RoundCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)) }
            koin.get<PlantCardManager>().loadCards(plants)
            koin.get<WispCardManager>().loadCards(wisps)
            koin.get<RoundCardManager>().loadCards(rounds)
            val config = GameConfig(
                playerDecisionFactories = seats,
                roundSetup = GameRoundSetup.standard(),
                battleStructure = BattleStructure.THREE_ENGAGEMENTS,
                seed = seed,
                strategySeed = seed + 10_000L,
                gameMode = mode,
                recordDecisionReasoning = true,
                decisionExperiment = experiment
            )
            val game = koin.get<GameFactory>()(config)
            val result = koin.get<GameRunner>().run(game)
            return Played(ChronicleTextRenderer.render(game.chronicle.entries, detail = true),
                GameSummaryExtractor.extract(game, result))
        } finally {
            application.close()
        }
    }

    private fun isolated(seats: List<HumanBaselineSettings>, seed: Long, mode: GameMode = GameMode.FULL): Played =
        HumanBaselineSettings.isolatedMatch { play(seats.map { PlayerDecisionFactory.humanBaseline(it) }, seed, mode) }

    private fun assertDefault(seen: Seen, label: String) {
        assertTrue(seen.done.all { it == HumanBaselinePolicy.DEFAULT_CULTIVATION_DONE_SCORE }, "$label Done: ${seen.done}")
        assertTrue(seen.water.all { it == 28 || it == 7 }, "$label Water: ${seen.water}")
    }

    private fun assertB(seen: Seen, label: String) {
        assertTrue(seen.done.all { it == DONE_B }, "$label Done: ${seen.done}")
        assertTrue(seen.water.all { it == 40 || it == 10 }, "$label Water: ${seen.water}")
    }

    @Test
    fun `explicit default settings play exactly as the unmodified Human Baseline`() {
        listOf(GameMode.FULL, GameMode.TRAINING).forEach { mode ->
            val seed = SEEDS.first()
            val plain = play(List(2) { PlayerDecisionFactory.humanBaseline() }, seed, mode)
            val explicit = isolated(List(2) { HumanBaselineSettings.defaults() }, seed, mode)
            assertEquals(plain.summary, explicit.summary, "$mode summaries differ")
            assertEquals(plain.chronicle, explicit.chronicle, "$mode chronicles differ")
            assertTrue(explicit.seat(1).done.isNotEmpty() && explicit.seat(2).done.isNotEmpty(), "$mode: no Done seen")
            assertDefault(explicit.seat(1), "$mode A/A seat 1")
            assertDefault(explicit.seat(2), "$mode A/A seat 2")
        }
    }

    @Test
    fun `in A-B and B-A games each seat plays only with its own settings`() {
        val a = HumanBaselineSettings.defaults()
        val b = settingsB()
        val seenA = mutableListOf<Seen>()
        val seenB = mutableListOf<Seen>()
        SEEDS.forEach { seed ->
            val ab = isolated(listOf(a, b), seed)
            assertDefault(ab.seat(1), "A/B seed $seed seat 1").also { seenA += ab.seat(1) }
            assertB(ab.seat(2), "A/B seed $seed seat 2").also { seenB += ab.seat(2) }
            val ba = isolated(listOf(b, a), seed)
            assertB(ba.seat(1), "B/A seed $seed seat 1").also { seenB += ba.seat(1) }
            assertDefault(ba.seat(2), "B/A seed $seed seat 2").also { seenA += ba.seat(2) }
            println("PG05_AB,seed=$seed,ab=${ab.summary.players.map { it.totalVp }},ba=${ba.summary.players.map { it.totalVp }}," +
                "abSeat2=${ab.seat(2)},baSeat1=${ba.seat(1)}")
        }
        // The probes were actually exercised, so the checks above are not vacuous.
        assertEquals(setOf(HumanBaselinePolicy.DEFAULT_CULTIVATION_DONE_SCORE), seenA.flatMap { it.done }.toSet())
        assertEquals(setOf(DONE_B), seenB.flatMap { it.done }.toSet())
        assertTrue(seenA.flatMap { it.water }.isNotEmpty() && seenB.flatMap { it.water }.isNotEmpty(),
            "No Water credit seen: A ${seenA.flatMap { it.water }}, B ${seenB.flatMap { it.water }}")
    }

    @Test
    fun `reversed construction order and a reused JVM leave no residue`() {
        val seed = SEEDS.last()
        val plainBefore = play(List(2) { PlayerDecisionFactory.humanBaseline() }, seed)
        // B is built first and plays first; A is built afterwards.
        val b = settingsB()
        val bbFirst = isolated(listOf(b, b), seed)
        val a = HumanBaselineSettings.defaults()
        val abFirst = isolated(listOf(a, b), seed)
        val ba = isolated(listOf(b, a), seed)
        val abAgain = isolated(listOf(a, b), seed)
        val bbAgain = isolated(listOf(b, b), seed)
        val aa = isolated(listOf(a, a), seed)
        val plainAfter = play(List(2) { PlayerDecisionFactory.humanBaseline() }, seed)
        assertEquals(abFirst.chronicle, abAgain.chronicle, "A/B changed after B/A ran in the same JVM")
        assertEquals(bbFirst.chronicle, bbAgain.chronicle, "B/B changed after mixed games")
        assertEquals(plainBefore.chronicle, aa.chronicle, "explicit A/A differs from the unmodified Human Baseline")
        assertEquals(plainBefore.chronicle, plainAfter.chronicle, "the unmodified Human Baseline inherited B's settings")
        assertB(bbFirst.seat(1), "B/B seat 1")
        assertB(bbFirst.seat(2), "B/B seat 2")
        assertDefault(ba.seat(2), "B/A seat 2")
        assertSame(PipEquivalents.file(), PipEquivalents.current, "B's weights leaked into the process default")
    }

    @Test
    fun `in a three-player A-B-A game only the middle seat plays with B`() {
        val a = HumanBaselineSettings.defaults()
        val played = isolated(listOf(a, settingsB(), a), SEEDS.first())
        assertDefault(played.seat(1), "A/B/A seat 1")
        assertB(played.seat(2), "A/B/A seat 2")
        assertDefault(played.seat(3), "A/B/A seat 3")
        assertEquals(setOf(DONE_B), played.seat(2).done)
    }

    @Test
    fun `a decision experiment cannot be applied to a seat with its own settings`() {
        val experiment = DecisionExperimentConfiguration.load(Path.of("data/ai/decision-experiment.properties"))
        val error = assertFailsWith<IllegalStateException> {
            play(listOf(PlayerDecisionFactory.humanBaseline(), PlayerDecisionFactory.humanBaseline(settingsB())),
                SEEDS.first(), experiment = experiment)
        }
        assertContains(error.message!!, "cannot be isolated")
    }

    @Test
    fun `an isolated match refuses a seat without explicit settings`() {
        val error = assertFailsWith<IllegalStateException> {
            HumanBaselineSettings.isolatedMatch {
                play(listOf(PlayerDecisionFactory.humanBaseline(), PlayerDecisionFactory.humanBaseline(settingsB())),
                    SEEDS.first())
            }
        }
        assertContains(error.message!!, "outside any seat")
        assertFailsWith<IllegalStateException> { HumanBaselineSettings.isolatedMatch { PipEquivalents.current } }
        assertFailsWith<IllegalStateException> { HumanBaselineSettings.isolatedMatch { HumanBaselinePolicy.active() } }
        assertSame(PipEquivalents.file(), PipEquivalents.current, "outside an isolated match the file weights apply")
    }

    @Test
    fun `a seat's policy is built under its own weights and the settings never change the file weights`() {
        val weights = PipEquivalents.file().with("hold_for_battle.max" to 9.0)
        var seenWhileBuilding: PipEquivalents? = null
        val settings = HumanBaselineSettings.of(weights) {
            seenWhileBuilding = PipEquivalents.current
            HumanBaselinePolicy()
        }
        assertSame(weights, seenWhileBuilding)
        assertSame(weights, settings.run { PipEquivalents.current })
        assertSame(settings.policy, settings.run { HumanBaselinePolicy.active() })
        assertEquals(7.0, PipEquivalents.file()["water"])
        assertEquals(PipEquivalents.file()["hold_for_battle.max"], PipEquivalents.current["hold_for_battle.max"])
    }
}
