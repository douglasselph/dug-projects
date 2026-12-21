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
        /** The published reference. */
        private const val CANDIDATE = "HB-v39-02-C"
        /** The reference it replaced (archive-only since 21 Dec 2026). */
        private const val PREVIOUS = "HB-v39-02-B"
        private const val ORIGINAL = "HB-v39-02-A"
        /** A test name for a stand-in record of the current checkout. */
        private const val CHECKOUT = "HB-v39-02-T"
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

    /**
     * A stand-in record of the current checkout: the published candidate's identity with every input hash and the
     * code list brought up to date, plus a marker key. It lets these tests exercise loading whether or not the checkout still matches a
     * registered candidate.
     */
    private fun checkoutIdentity(): String {
        val entry = ReferencePlayerRegistry().entries.getValue(CANDIDATE)
        val hashed = Regex("""^( {6}"([^"]+)": ")([0-9a-f]{64})(",?)$""", RegexOption.MULTILINE)
        val updated = hashed.replace(Files.readString(Path.of(entry.record, "identity.json"))) { m ->
            val file = Path.of(m.groupValues[2])
            if (Files.isRegularFile(file)) m.groupValues[1] + sha256(Files.readAllBytes(file)) + m.groupValues[4]
            else m.value
        }
        val code = Files.walk(Path.of("src/main")).use { paths ->
            paths.iterator().asSequence().filter { Files.isRegularFile(it) }
                .map { it.toString().replace('\\', '/') }.sorted().toList()
        }.joinToString(",\n") { "      \"$it\": \"${sha256(Files.readAllBytes(Path.of(it)))}\"" }
        val start = updated.indexOf("    \"code\": {\n") + "    \"code\": {\n".length
        val end = updated.indexOf("\n    }", start)
        check(start > 20 && end > start) { "No code inputs in the record" }
        // Marked so it is never byte-identical to a registered record (one candidate cannot carry two names).
        return "{\n  \"test_stand_in\": \"current checkout\",\n" +
            (updated.substring(0, start) + code + updated.substring(end)).removePrefix("{\n")
    }

    /** Writes [identity] as a record folder named by its ID. */
    private fun writeRecord(identity: String): Path {
        val folder = Path.of("build/tmp/reference-players").resolve(sha256(identity.toByteArray()))
        Files.createDirectories(folder)
        Files.writeString(folder.resolve("identity.json"), identity)
        return folder
    }

    /** A record of the current checkout with one recorded input hash altered. */
    private fun alteredRecord(path: String): Path {
        val original = checkoutIdentity()
        val marker = "\"$path\": \""
        val start = original.indexOf(marker) + marker.length
        check(start >= marker.length) { "No $path in the record" }
        return writeRecord(original.substring(0, start) + "0".repeat(64) + original.substring(start + 64))
    }

    /** A registry holding the real entries plus [CHECKOUT], a provisional name for the current checkout. */
    private fun checkoutRegistry(vararg extra: String): ReferencePlayerRegistry =
        registryWith(*entryLines(CHECKOUT, writeRecord(checkoutIdentity())), *extra)

    private fun entryLines(name: String, folder: Path, status: String = "provisional") = arrayOf(
        "$name.candidate=${folder.fileName}", "$name.record=$folder", "$name.revision=d416d41a",
        "$name.family=human-baseline", "$name.implementation=human-baseline", "$name.status=$status",
        "$name.rules=v39-02", "$name.players=2", "$name.purpose=test descendant")

    // Resolution

    @Test
    fun `a name whose record matches the checkout resolves and builds a fresh director per seat`() {
        val profile = checkoutRegistry().resolve(CHECKOUT, players = 2, allowProvisional = true)
        assertEquals(CHECKOUT, profile.name)
        assertNotSame(profile.createDirector(), profile.createDirector())
    }

    @Test
    fun `the published reference HB-v39-02-C loads by name in this checkout`() {
        val profile = StrategyProfile.named(CANDIDATE, players = 2)
        assertEquals(CANDIDATE, profile.name)
        assertNotSame(profile.createDirector(), profile.createDirector())
        assertEquals(PREVIOUS, ReferencePlayerRegistry().entries.getValue(CANDIDATE).parent)
    }

    @Test
    fun `HB-v39-02-B is archive-only and points at its own revision`() {
        // Per-seat settings (21 Dec 2026) changed Human Baseline code without changing play; B was superseded by C.
        val entry = ReferencePlayerRegistry().entries.getValue(PREVIOUS)
        assertEquals(ReferencePlayerRegistry.Status.ARCHIVE_ONLY, entry.status)
        val error = assertFailsWith<ReferencePlayerException> {
            StrategyProfile.named(PREVIOUS, players = 2, allowProvisional = true)
        }
        assertContains(error.message!!, "archive-only")
        assertContains(error.message!!, "d416d41a")
    }

    @Test
    fun `the reference is published with the designer's recorded approval`() {
        val entry = ReferencePlayerRegistry().entries.getValue(CANDIDATE)
        assertEquals(ReferencePlayerRegistry.Status.PUBLISHED, entry.status)
        assertContains(entry.approval!!, "Designer approved")
        val record = alteredRecord("data/ai/human-baseline-pip-equivalents.properties")
        val unapproved = registryWith(*entryLines("HB-v39-02-U", record, status = "published"))
        assertContains(assertFailsWith<ReferencePlayerException> { unapproved.entries }.message!!,
            "published without a recorded approval")
    }

    @Test
    fun `a provisional name is not published until the designer approves it`() {
        val record = alteredRecord("data/ai/human-baseline-pip-equivalents.properties")
        val error = assertFailsWith<ReferencePlayerException> {
            registryWith(*entryLines("HB-v39-02-V", record)).resolve("HB-v39-02-V", players = 2)
        }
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
            StrategyProfile.named(CANDIDATE, players = 4)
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
        val registry = registryWith(*entryLines("HB-v39-02-L", Path.of(entry.record)))
        assertContains(assertFailsWith<ReferencePlayerException> { registry.entries }.message!!, "registered as")
    }

    @Test
    fun `designer naming rule - a reference name carries its rules version and a letter`() {
        val record = alteredRecord("data/ai/human-baseline-pip-equivalents.properties")
        listOf("HB-2026-12-20-C", "HB-v39-01-C", "HB-v39-02").forEach { name ->
            assertContains(assertFailsWith<ReferencePlayerException> {
                registryWith(*entryLines(name, record)).entries
            }.message!!, "must carry its rules version")
        }
    }

    // Incompatible loading

    @Test
    fun `loading is refused when a recorded input differs from the checkout`() {
        val weights = alteredRecord("data/ai/human-baseline-pip-equivalents.properties")
        val registry = registryWith(*entryLines("HB-v39-02-W", weights))
        val error = assertFailsWith<ReferencePlayerException> {
            registry.resolve("HB-v39-02-W", players = 2, allowProvisional = true)
        }
        assertContains(error.message!!, "incompatible loading")
        assertContains(error.message!!, "changed data/ai/human-baseline-pip-equivalents.properties")
        val policy = alteredRecord("src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline/HumanBaselinePolicy.kt")
        val error2 = assertFailsWith<ReferencePlayerException> {
            registryWith(*entryLines("HB-v39-02-P", policy)).resolve("HB-v39-02-P", 2, allowProvisional = true)
        }
        assertContains(error2.message!!, "HumanBaselinePolicy.kt")
    }

    @Test
    fun `a record that does not hash to its candidate ID is refused`() {
        val entry = ReferencePlayerRegistry().entries.getValue(CANDIDATE)
        val registry = registryWith(*entryLines("HB-v39-02-I", Path.of(entry.record)).map {
            if (it.startsWith("HB-v39-02-I.candidate=")) "HB-v39-02-I.candidate=${"2".repeat(64)}" else it
        }.toTypedArray())
        val error = assertFailsWith<ReferencePlayerException> {
            registry.resolve("HB-v39-02-I", players = 2, allowProvisional = true)
        }
        assertContains(error.message!!, "does not hash")
    }

    // Parity and stability

    @Test
    fun `the named reference plays the same games as the unmodified Human Baseline`() {
        val named = checkoutRegistry().resolve(CHECKOUT, players = 2, allowProvisional = true).decisionFactory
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
        val before = checkoutRegistry().resolve(CHECKOUT, players = 2, allowProvisional = true)
        val first = play(before.decisionFactory, GameMode.FULL, 20261224L)
        val descendant = alteredRecord("data/ai/human-baseline-pip-equivalents.properties")
        val after = checkoutRegistry(*entryLines("HB-v39-02-D", descendant))
        val again = play(after.resolve(CHECKOUT, players = 2, allowProvisional = true).decisionFactory,
            GameMode.FULL, 20261224L)
        assertEquals(first.chronicle, again.chronicle)
        assertEquals(after.entries.getValue(CHECKOUT), checkoutRegistry().entries.getValue(CHECKOUT))
        assertEquals(after.entries.getValue(CANDIDATE), registryWith().entries.getValue(CANDIDATE))
        assertFailsWith<ReferencePlayerException> { after.resolve("HB-v39-02-D", 2, allowProvisional = true) }
    }
}
