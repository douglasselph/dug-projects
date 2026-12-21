package dugsolutions.leaf.simulation.v35.strategy.registry

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.simulation.v35.strategy.StrategyProfile
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry.ReferencePlayerException
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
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
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.koin.dsl.koinApplication
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame

/**
 * Named reference players (Playground PG-04): resolution through the profile boundary, refusal of unpublished,
 * archive-only, reused and incompatible names, and parity with the unmodified Human Baseline under identical
 * conditions. Runs from `leaf/` against the real registry and candidate records.
 */
class ReferencePlayerRegistryTest {
    companion object {
        private const val CANDIDATE = "HB-2026-12-20-A"
        private const val ORIGINAL = "HB-2026-12-19-A"
        private val REGISTRY = Path.of(ReferencePlayerRegistry.REGISTRY)

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    @TempDir
    lateinit var temp: Path

    private data class Played(val chronicle: List<GameEntry>, val summary: GameSummary)

    /** One game, every seat built by [factory], in a fresh application. */
    private fun play(factory: PlayerDecisionFactory, mode: GameMode, seed: Long, players: Int = 2): Played {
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
                playerDecisionFactories = List(players) { factory },
                roundSetup = GameRoundSetup.standard(),
                battleStructure = BattleStructure.THREE_ENGAGEMENTS,
                seed = seed,
                strategySeed = seed + 10_000L,
                gameMode = mode
            )
            val game = koin.get<GameFactory>()(config)
            val result = koin.get<GameRunner>().run(game)
            return Played(game.chronicle.entries.toList(), GameSummaryExtractor.extract(game, result))
        } finally {
            application.close()
        }
    }

    /** A registry in [temp] holding the real entries plus [extra] lines. */
    private fun registryWith(vararg extra: String): ReferencePlayerRegistry {
        val file = temp.resolve("registry.properties")
        Files.writeString(file, Files.readString(REGISTRY) + extra.joinToString("\n", prefix = "\n", postfix = "\n"))
        return ReferencePlayerRegistry(registry = file)
    }

    /** A copy of the candidate's record with one recorded input hash altered; returns its new folder (named by ID). */
    private fun alteredRecord(path: String): Path {
        val entry = ReferencePlayerRegistry().entries.getValue(CANDIDATE)
        val original = Files.readString(Path.of(entry.record, "identity.json"))
        val marker = "\"$path\": \""
        val start = original.indexOf(marker) + marker.length
        check(start >= marker.length) { "No $path in the record" }
        val altered = original.substring(0, start) + "0".repeat(64) + original.substring(start + 64)
        val folder = Path.of("build/tmp/reference-players").resolve(sha256(altered.toByteArray()))
        Files.createDirectories(folder)
        Files.writeString(folder.resolve("identity.json"), altered)
        return folder
    }

    private fun entryLines(name: String, folder: Path, status: String = "provisional") = arrayOf(
        "$name.candidate=${folder.fileName}", "$name.record=$folder", "$name.revision=d416d41a",
        "$name.family=human-baseline", "$name.implementation=human-baseline", "$name.status=$status",
        "$name.rules=v39-02", "$name.players=2", "$name.purpose=test descendant")

    // Resolution

    @Test
    fun `the corrected player resolves by name and builds a fresh director per seat`() {
        val profile = StrategyProfile.named(CANDIDATE, players = 2, allowProvisional = true)
        assertEquals(CANDIDATE, profile.name)
        assertNotSame(profile.createDirector(), profile.createDirector())
    }

    @Test
    fun `a provisional name is not published until the designer approves it`() {
        val error = assertFailsWith<ReferencePlayerException> { StrategyProfile.named(CANDIDATE, players = 2) }
        assertContains(error.message!!, "provisional")
    }

    @Test
    fun `the December original is archive-only and points at its own revision`() {
        val error = assertFailsWith<ReferencePlayerException> {
            StrategyProfile.named(ORIGINAL, players = 2, allowProvisional = true)
        }
        assertContains(error.message!!, "archive-only")
        assertContains(error.message!!, "b1fe338c")
    }

    @Test
    fun `an unknown name or an unsupported player count is refused`() {
        assertContains(assertFailsWith<ReferencePlayerException> { StrategyProfile.named("HB-nope", 2) }.message!!,
            "Unknown reference player")
        assertContains(assertFailsWith<ReferencePlayerException> {
            StrategyProfile.named(CANDIDATE, players = 4, allowProvisional = true)
        }.message!!, "evidence for [2] players")
    }

    // Name reuse

    @Test
    fun `a name is never reused for different contents`() {
        val registry = registryWith("$CANDIDATE.candidate=${"1".repeat(64)}")
        assertContains(assertFailsWith<ReferencePlayerException> { registry.entries }.message!!, "is repeated")
    }

    @Test
    fun `one candidate cannot carry two names`() {
        val entry = ReferencePlayerRegistry().entries.getValue(CANDIDATE)
        val registry = registryWith(*entryLines("HB-alias", Path.of(entry.record)))
        assertContains(assertFailsWith<ReferencePlayerException> { registry.entries }.message!!, "registered as")
    }

    // Incompatible loading

    @Test
    fun `loading is refused when a recorded input differs from the checkout`() {
        val weights = alteredRecord("data/ai/human-baseline-pip-equivalents.properties")
        val registry = registryWith(*entryLines("HB-test-weights", weights))
        val error = assertFailsWith<ReferencePlayerException> {
            registry.resolve("HB-test-weights", players = 2, allowProvisional = true)
        }
        assertContains(error.message!!, "incompatible loading")
        assertContains(error.message!!, "changed data/ai/human-baseline-pip-equivalents.properties")
        val policy = alteredRecord("src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/HumanBaselinePolicy.kt")
        val error2 = assertFailsWith<ReferencePlayerException> {
            registryWith(*entryLines("HB-test-policy", policy)).resolve("HB-test-policy", 2, allowProvisional = true)
        }
        assertContains(error2.message!!, "HumanBaselinePolicy.kt")
    }

    @Test
    fun `a record that does not hash to its candidate ID is refused`() {
        val entry = ReferencePlayerRegistry().entries.getValue(CANDIDATE)
        val registry = registryWith(*entryLines("HB-test-id", Path.of(entry.record)).map {
            if (it.startsWith("HB-test-id.candidate=")) "HB-test-id.candidate=${"2".repeat(64)}" else it
        }.toTypedArray())
        val error = assertFailsWith<ReferencePlayerException> {
            registry.resolve("HB-test-id", players = 2, allowProvisional = true)
        }
        assertContains(error.message!!, "does not hash")
    }

    // Parity and stability

    @Test
    fun `the named reference plays the same games as the unmodified Human Baseline`() {
        val named = StrategyProfile.named(CANDIDATE, players = 2, allowProvisional = true).decisionFactory
        listOf(GameMode.FULL, GameMode.TRAINING).forEach { mode ->
            listOf(20261221L, 20261222L, 20261223L).forEach { seed ->
                val reference = play(PlayerDecisionFactory.humanBaseline(), mode, seed)
                val candidate = play(named, mode, seed)
                assertEquals(reference.summary, candidate.summary, "$mode seed $seed: summaries differ")
                assertEquals(reference.chronicle, candidate.chronicle, "$mode seed $seed: decision traces differ")
                println("PG04_PARITY,mode=$mode,seed=$seed,events=${reference.chronicle.size}," +
                    "scores=${reference.summary.players.joinToString("|") { it.totalVp.toString() }}")
            }
        }
    }

    @Test
    fun `a registered player replays unchanged after another candidate is added`() {
        val before = registryWith().resolve(CANDIDATE, players = 2, allowProvisional = true)
        val first = play(before.decisionFactory, GameMode.FULL, 20261224L)
        val descendant = alteredRecord("data/ai/human-baseline-pip-equivalents.properties")
        val after = registryWith(*entryLines("HB-test-descendant", descendant))
        val again = play(after.resolve(CANDIDATE, players = 2, allowProvisional = true).decisionFactory,
            GameMode.FULL, 20261224L)
        assertEquals(first.chronicle, again.chronicle)
        assertEquals(after.entries.getValue(CANDIDATE), registryWith().entries.getValue(CANDIDATE))
        assertFailsWith<ReferencePlayerException> { after.resolve("HB-test-descendant", 2, allowProvisional = true) }
    }
}
