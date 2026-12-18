package dugsolutions.leaf.simulation.v35.experiment.acceptance

import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.ResearchEffectOutput
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.TestInstance
import org.koin.core.KoinApplication
import org.koin.dsl.koinApplication
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * R-05: research controls in full v39-02 Full games (Three Engagements, Human Baseline, two players).
 *
 * For one Root, one Vine and one Flower, each control replaces the target Plant's effect for one
 * seat only. A control is detected when the treated seat's resolutions carry the control effect and
 * its expected measured output, the other seat's resolutions of the same Plant stay official, and
 * the untreated matched games are identical event by event. An undetected control is a failure
 * marked Investigate, never a pass. Not balance evidence.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class V39ResearchControlTest {
    companion object {
        /** Root Four More, Vine Yield, Sapping Snapdragon. */
        private val CARDS = listOf("Root_05_02", "Vine_07_04", "zFlower_11_03")
        private val CONTROLS = listOf(
            GameEffect.RESEARCH_NO_EFFECT,
            GameEffect.RESEARCH_GAIN_TWENTY_VP,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20,
            GameEffect.RESEARCH_DRAW_FOUR_DICE
        )
        private const val SAMPLES = 3
        private const val UNTREATED_SAMPLES = 6
        /**
         * Cards bought too rarely for 6 games. Sapping Snapdragon (cost 11) is bought about once in three games:
         * 9 purchases in 30 before the Roots B card play and 11 after (17 Dec 2026), but none in some 6-game windows.
         */
        private val UNTREATED_SAMPLES_FOR = mapOf("Flower_11_03" to 30, "Vine_07_04" to 30)
        /**
         * Control games for the same rarely-bought cards; the treated seat must graft and use the card.
         * Sapping Snapdragon went unresolved in 3 control games after the R-13 change and in 12 after R-16 (it arrives
         * Spent and is rarely Ready); Vine Yield is used in about 1 game in 10.
         */
        private val SAMPLES_FOR = mapOf("Flower_11_03" to 30, "Vine_07_04" to 30)
        /**
         * Official effects the Human Baseline never resolves in the untreated games, so the full-game official
         * comparison is empty; their official effect is covered by forced-state unit tests. Handed to the named
         * card-play task and pinned so a fix cannot pass unnoticed. None at present: Vine Yield, pinned from R-05
         * to R-13, now resolves (3 times in 30 games; it arrives Spent and is often Transplanted before it is Ready).
         */
        private val KNOWN_UNRESOLVED = mapOf<String, String>()
        /**
         * Controls the treated seat never resolves, pinned like KNOWN_UNRESOLVED and handed to the named task.
         * Fails once the control is detected; then remove it. None at present (Vine Yield's three, pinned at
         * R-12, are detected in 30 control games since R-13).
         */
        private val KNOWN_UNDETECTED = mapOf<String, String>()
        private const val SEED = 20261216500L
    }

    private lateinit var application: KoinApplication
    private lateinit var factory: GameFactory
    private lateinit var runner: GameRunner
    private lateinit var plants: PlantCardRegistry

    @BeforeAll
    fun load() {
        application = koinApplication { modules(appModules) }
        val koin = application.koin
        plants = koin.get<PlantCardRegistry>().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST), CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
        }
        val wisps = koin.get<WispCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST)) }
        val rounds = koin.get<RoundCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)) }
        koin.get<PlantCardManager>().loadCards(plants)
        koin.get<WispCardManager>().loadCards(wisps)
        koin.get<RoundCardManager>().loadCards(rounds)
        factory = koin.get()
        runner = koin.get()
    }

    @AfterAll
    fun close() = application.close()

    private fun card(id: String): PlantCard = requireNotNull(plants.getCard(id)) { "Missing official Plant: $id" }

    private fun config(target: PlantCard, sample: Int, seatEffects: Map<Int, Map<String, GameEffect>> = emptyMap(),
                       record: Boolean = true) = GameConfig(
        selectedPlantCards = listOf(target),
        playerDecisionFactories = List(2) { PlayerDecisionFactory.humanBaseline() },
        roundSetup = GameRoundSetup.standard(),
        battleStructure = BattleStructure.THREE_ENGAGEMENTS,
        gameMode = GameMode.FULL,
        seed = SEED + 37L * CARDS.indexOf(target.name) + sample,
        strategySeed = SEED + 1_000L + 37L * CARDS.indexOf(target.name) + sample,
        recordResearchEffectOutputs = record,
        researchPlantEffectsBySeat = seatEffects
    )

    private fun play(config: GameConfig): Pair<Game, Int> {
        val game = factory(config)
        val result = runner.run(game)
        assertTrue(game.isComplete)
        return game to GameSummaryExtractor.extract(game, result).players.size
    }

    @TestFactory
    fun controlsAreRoutedExecutedAndDetected(): List<DynamicTest> = CARDS.flatMap { id ->
        CONTROLS.map { control -> DynamicTest.dynamicTest("$id / $control") { checkControl(card(id), control) } }
    }

    @TestFactory
    fun untreatedMatchedGamesStayIdentical(): List<DynamicTest> = CARDS.map { id ->
        DynamicTest.dynamicTest(id) {
            val target = card(id)
            val official = target.effect
            val (base, _) = play(config(target, 0))
            val variants = mapOf(
                "unrecorded" to config(target, 0, record = false),
                "official override on seat 0" to config(target, 0, mapOf(0 to mapOf(id to official))),
                "control on a Plant outside the Grove" to config(target, 0,
                    mapOf(0 to mapOf(card(CARDS.first { it != id }).name to GameEffect.RESEARCH_GAIN_TWENTY_VP)))
            )
            for ((name, variant) in variants) {
                val (game, _) = play(variant)
                assertEquals(base.chronicle.entries, game.chronicle.entries, "$id: untreated game changed with $name")
                assertEquals(base.players.map { it.vp }, game.players.map { it.vp }, "$id: VP changed with $name")
            }
        }
    }

    /** The comparison side: untreated games resolve the official effect and measure it for either seat. */
    @TestFactory
    fun officialEffectResolvesInUntreatedGames(): List<DynamicTest> = CARDS.map { id ->
        DynamicTest.dynamicTest(id) {
            val target = card(id)
            var bought = 0
            val samples = UNTREATED_SAMPLES_FOR[id.removePrefix("z")] ?: UNTREATED_SAMPLES
            val outputs = (0 until samples).flatMap { sample ->
                val (game, _) = play(config(target, 100 + sample))
                bought += game.chronicle.entries.filterIsInstance<GameEntry.Purchase>().count { it.itemName == target.name }
                game.researchEffectOutputs.filter { it.plantId == target.name }
            }
            println("V39_RESEARCH_OFFICIAL,card=${target.name},effect=${target.effect},games=$samples,bought=$bought," +
                "outputs=${outputs.size},bySeat=${outputs.groupingBy { it.playerSeat }.eachCount().toSortedMap()}," +
                "vp=${outputs.sumOf { it.immediateVpDelta }},raise=${outputs.sumOf { it.existingHandDieValueDelta }}," +
                "drawn=${outputs.sumOf { it.newHandDice }}")
            assertTrue(outputs.all { it.effect == target.effect }, "${target.name}: untreated game resolved a research effect")
            KNOWN_UNRESOLVED[id]?.let { task ->
                assertTrue(outputs.isEmpty(), "${target.name} now resolves at official strength: remove it from " +
                    "KNOWN_UNRESOLVED and restore the official comparison ($task)")
                return@dynamicTest
            }
            assertTrue(outputs.isNotEmpty(),
                "Investigate: official ${target.name} never resolved in $samples untreated games")
        }
    }

    private fun checkControl(target: PlantCard, control: GameEffect) {
        val official = target.effect
        val treated = mutableListOf<ResearchEffectOutput>()
        val untreated = mutableListOf<ResearchEffectOutput>()
        var resolvedByTreated = 0
        var bought = 0
        val samples = SAMPLES_FOR[target.name] ?: SAMPLES
        repeat(samples) { sample ->
            val seat = sample % 2
            val (game, _) = play(config(target, sample, mapOf(seat to mapOf(target.name to control))))
            val outputs = game.researchEffectOutputs.filter { it.plantId == target.name }
            val mine = outputs.filter { it.playerSeat == seat }
            treated += mine
            untreated += outputs.filter { it.playerSeat != seat }
            val treatedId = game.players[seat].id
            resolvedByTreated += game.chronicle.entries.count {
                it is GameEntry.EffectResolved && it.playerId == treatedId &&
                    it.sourceKind == EffectSourceKind.PLANT && it.sourceName == target.name
            }
            bought += game.players[seat].creature.cards.count { it.card.name == target.name }
            if (control == GameEffect.RESEARCH_GAIN_TWENTY_VP) {
                assertTrue(game.players[seat].vp >= 20 * mine.size,
                    "${target.name}: treated final VP ${game.players[seat].vp} misses ${mine.size} x 20")
            }
        }
        println("V39_RESEARCH_CONTROL,card=${target.name},control=$control,treatedGrafted=$bought," +
            "treatedResolutions=$resolvedByTreated,treatedOutputs=${treated.size},untreatedOutputs=${untreated.size}," +
            "vp=${treated.sumOf { it.immediateVpDelta }},raise=${treated.sumOf { it.existingHandDieValueDelta }}," +
            "drawn=${treated.sumOf { it.newHandDice }},drawnPips=${treated.sumOf { it.newHandDicePips }}")

        assertTrue(treated.all { it.effect == control }, "${target.name}: treated seat resolved a non-control effect")
        assertTrue(untreated.all { it.effect == official }, "${target.name}: control leaked to the untreated seat")
        assertEquals(resolvedByTreated, treated.size, "${target.name}: a treated resolution was not measured")
        val pinned = KNOWN_UNDETECTED["${target.name}/$control"]
        if (pinned != null) {
            assertTrue(treated.isEmpty(), "${target.name} $control is now detected: remove it from KNOWN_UNDETECTED ($pinned)")
            return
        }
        if (treated.isEmpty()) {
            if (control == GameEffect.RESEARCH_NO_EFFECT) return
            fail("Investigate: ${target.name} $control never resolved for the treated seat in $samples games")
        }
        when (control) {
            GameEffect.RESEARCH_NO_EFFECT -> assertTrue(treated.all {
                it.immediateVpDelta == 0 && it.existingHandDieValueDelta == 0 && it.newHandDice == 0
            }, "${target.name}: negative control produced output")
            GameEffect.RESEARCH_GAIN_TWENTY_VP -> assertTrue(treated.all { it.immediateVpDelta == 20 },
                "${target.name}: VP control did not give exactly 20 VP each time")
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20 -> {
                assertTrue(treated.all { it.immediateVpDelta == 0 && it.newHandDice == 0 && it.existingHandDieValueDelta >= 0 })
                assertTrue(treated.sumOf { it.existingHandDieValueDelta } > 0,
                    "Investigate: ${target.name} raise control resolved but raised nothing")
            }
            GameEffect.RESEARCH_DRAW_FOUR_DICE -> {
                assertTrue(treated.all { it.immediateVpDelta == 0 && it.existingHandDieValueDelta == 0 && it.newHandDice in 0..4 })
                assertTrue(treated.sumOf { it.newHandDice } > 0,
                    "Investigate: ${target.name} draw control resolved but drew nothing")
            }
            else -> fail("Unexpected control $control")
        }
    }
}
