package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.simulation.v35.experiment.baseline.BaselineChunkCheckpoint
import dugsolutions.leaf.simulation.v35.experiment.orchestration.ChunkCoordinator
import dugsolutions.leaf.simulation.v35.experiment.orchestration.ExperimentChunk
import dugsolutions.leaf.simulation.v35.experiment.orchestration.ExperimentConfig
import dugsolutions.leaf.simulation.v35.experiment.orchestration.ExperimentRunner
import dugsolutions.leaf.simulation.v35.learning.cultivation.loadCultivationResearchCards
import dugsolutions.leaf.v35.battle.StrikeScoring
import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.di.GameFactory
import org.koin.dsl.koinApplication
import java.io.File
import java.io.PrintWriter
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.Properties

/**
 * Plays a [ChallengeSchedule] into [directory] in one JVM, resumable chunk by chunk.
 *
 * - Reuses [ExperimentRunner] for chunking and progress, and [BaselineChunkCheckpoint] for crash-safe chunk files:
 *   `sample-XXXXXX-XXXXXX.tsv` (one row per scheduled game, under [HEADER]), a `.complete` marker written last, and
 *   a per-chunk `.log`. An interrupted chunk is replayed from its first game.
 * - [IDENTITY] records the roster and schedule digests, each member's identity and the fingerprint binding them to
 *   this runner's source. Resuming with any of them changed is refused: a changed participant needs a fresh run.
 * - A game that throws is recorded as an error row and the run continues; the report reconciles errors and gaps.
 */
class ChallengeRun(
    private val directory: File,
    private val schedule: ChallengeSchedule,
    private val chunkSize: Int,
    private val provenance: Map<String, String> = emptyMap()
) {
    companion object {
        const val IDENTITY = "challenge.properties"
        const val SCHEDULE = "schedule.tsv"
        const val HEADER = "game\tmatchup\tpair\torder\tseat1\tseat2\tmechanical_seed\tstrategy_seed\tstatus\twinner\t" +
            "seat1_win_share\tseat2_win_share\tseat1_vp\tseat2_vp\trounds\terror"

        /** Member identities as stored and compared on resume: name, candidate, personality, weights digest. */
        fun memberLines(schedule: ChallengeSchedule): Map<String, String> = schedule.roster.members.associate { m ->
            "member.${m.name}" to listOf(m.entry.candidate, m.entry.personality ?: "-", m.entry.weightsSha256 ?: "-",
                m.entry.family, m.entry.status.label).joinToString(" ")
        }

        fun fingerprint(schedule: ChallengeSchedule, chunkSize: Int): String {
            val mode = GameMode.valueOf(schedule.roster.mode)
            val signature = (listOf("playground-challenge-v1", StrikeScoring.VERSION, ResearchIdentity.key(mode),
                schedule.roster.digest, schedule.digest, chunkSize.toString(), runnerSourceHash()) +
                memberLines(schedule).map { "${it.key}=${it.value}" }).joinToString("\n")
            return sha256(signature.toByteArray())
        }

        /** The challenge code itself; `src/main` is already pinned by each member's candidate record. */
        private fun runnerSourceHash(): String {
            val dir = File("src/simulation/kotlin/dugsolutions/leaf/simulation/v35/playground")
            if (!dir.isDirectory) return "unversioned"
            val digest = MessageDigest.getInstance("SHA-256")
            dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.sortedBy { it.invariantSeparatorsPath }.forEach {
                digest.update(it.invariantSeparatorsPath.toByteArray())
                digest.update(it.readBytes())
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        private fun sha256(bytes: ByteArray) =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun chunks(games: Int, chunkSize: Int): List<ExperimentChunk> =
            ChunkCoordinator(ExperimentConfig(0, games, chunkSize)).chunks().toList()
    }

    val fingerprint: String = fingerprint(schedule, chunkSize)
    val checkpoint: BaselineChunkCheckpoint by lazy { BaselineChunkCheckpoint(directory, fingerprint, 1, HEADER) }

    /**
     * Plays every scheduled game not already in a valid chunk. [afterGame] runs after each newly played game (tests
     * use it to interrupt a run). Returns the number of games played now.
     */
    fun run(afterGame: (ScheduledGame) -> Unit = {}): Int {
        require(directory.isDirectory || directory.mkdirs()) { "Cannot create $directory" }
        FileChannel.open(File(directory, ".lock").toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            val lock = try { channel.tryLock() } catch (_: java.nio.channels.OverlappingFileLockException) { null }
                ?: throw ChallengeException("Another challenge holds the lock on $directory")
            lock.use { return runLocked(afterGame) }
        }
    }

    /** Writes the identity on first use; on resume, refuses anything that differs and says what. */
    fun requireResumable() {
        val file = File(directory, IDENTITY)
        if (!file.exists()) {
            if (directory.listFiles().orEmpty().any { it.name.startsWith("sample-") }) throw ChallengeException(
                "$directory holds games without a $IDENTITY; use a fresh directory")
            return
        }
        val stored = Properties().apply { file.inputStream().use(::load) }
        val expected = identity()
        val differences = listOf("roster.digest", "schedule.digest", "chunk").filter { stored.getProperty(it) != expected[it] } +
            (expected.keys.filter { it.startsWith("member.") } + stored.stringPropertyNames().filter { it.startsWith("member.") })
                .distinct().filter { stored.getProperty(it) != expected[it] } +
            listOf("fingerprint").filter { stored.getProperty(it) != expected[it] }
        if (differences.isNotEmpty()) throw ChallengeException(
            "$directory was started with a different roster, schedule, participant or runner " +
                "(${differences.joinToString { key -> "$key: ${stored.getProperty(key) ?: "-"} -> ${expected[key] ?: "-"}" }}). " +
                "A changed participant invalidates resume; use a fresh directory.")
    }

    private fun identity(): Map<String, String> = linkedMapOf(
        "roster.name" to schedule.roster.name,
        "roster.digest" to schedule.roster.digest,
        "schedule.digest" to schedule.digest,
        "format" to schedule.spec.format.label,
        "candidate" to (schedule.spec.candidate ?: "-"),
        "pairs" to schedule.spec.pairs.toString(),
        "mirrors" to schedule.spec.mirrors.toString(),
        "mechanical_seed" to schedule.spec.mechanicalSeed.toString(),
        "strategy_seed" to schedule.spec.strategySeed.toString(),
        "games" to schedule.games.size.toString(),
        "chunk" to chunkSize.toString(),
        "fingerprint" to fingerprint
    ) + memberLines(schedule)

    private fun runLocked(afterGame: (ScheduledGame) -> Unit): Int {
        requireResumable()
        val identityFile = File(directory, IDENTITY)
        if (!identityFile.exists()) {
            File(directory, SCHEDULE).writeText(schedule.tsv)
            val props = Properties().apply {
                identity().forEach { (k, v) -> setProperty(k, v) }
                provenance.forEach { (k, v) -> setProperty("provenance.$k", v) }
            }
            File(directory, "$IDENTITY.tmp").also { tmp ->
                tmp.outputStream().use { props.store(it, "Playground challenge identity; resume refuses any change") }
                check(tmp.renameTo(identityFile)) { "Cannot write $identityFile" }
            }
        }
        check(File(directory, SCHEDULE).readText() == schedule.tsv) { "$SCHEDULE differs from the schedule" }

        val mode = GameMode.valueOf(schedule.roster.mode)
        val profiles = schedule.roster.members.associate { it.name to it.profile.decisionFactory }
        val application = koinApplication { modules(appModules) }
        var writer: PrintWriter? = null
        var current: ExperimentChunk? = null
        var played = 0
        try {
            val koin = application.koin
            loadCultivationResearchCards(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
            val factory = koin.get<GameFactory>()
            val runner = koin.get<GameRunner>()
            ExperimentRunner(ExperimentConfig(0, schedule.games.size, chunkSize)).run(
                isComplete = { chunk ->
                    checkpoint.requireCompatibleMarker(chunk)
                    checkpoint.isComplete(chunk).also { if (it) checkpoint.logLine(chunk, "SKIP validated complete checkpoint") }
                },
                beginChunk = { chunk ->
                    current = chunk
                    checkpoint.marker(chunk).delete()
                    checkpoint.temporary(chunk).delete()
                    checkpoint.log(chunk).writeText("")
                    checkpoint.logLine(chunk, "BEGIN ${checkpoint.stem(chunk)} (${chunk.games} games) fingerprint=$fingerprint")
                    writer = checkpoint.temporary(chunk).printWriter().also { it.println(HEADER) }
                },
                runSample = { index ->
                    val game = schedule.games[index]
                    val row = try {
                        val config = GameConfig(
                            playerDecisionFactories = listOf(profiles.getValue(game.seat1), profiles.getValue(game.seat2)),
                            seed = game.mechanicalSeed,
                            strategySeed = game.strategySeed,
                            gameMode = mode
                        )
                        val played = factory(config)
                        val summary = GameSummaryExtractor.extract(played, runner.run(played))
                        val (one, two) = summary.players.sortedBy { it.seat }
                        val winner = when {
                            summary.winnerIds.size > 1 -> "tie"
                            one.won -> "seat1"
                            two.won -> "seat2"
                            else -> "none"
                        }
                        listOf("ok", winner, one.winShare, two.winShare, one.totalVp, two.totalVp, summary.roundsCompleted, "")
                    } catch (failure: Exception) {
                        checkpoint.logLine(checkNotNull(current), "ERROR game ${game.index}: ${failure.stackTraceToString()}")
                        listOf("error", "", "", "", "", "", "", (failure.message ?: failure.javaClass.simpleName)
                            .replace(Regex("[\\t\\r\\n]+"), " ").take(300))
                    }
                    checkNotNull(writer).println((listOf(game.index, game.matchup, game.pair, game.order, game.seat1,
                        game.seat2, game.mechanicalSeed, game.strategySeed) + row).joinToString("\t"))
                    played++
                    afterGame(game)
                },
                commitChunk = { chunk ->
                    val active = checkNotNull(writer)
                    active.flush()
                    check(!active.checkError()) { "Error writing chunk ${chunk.number}" }
                    active.close()
                    writer = null
                    checkpoint.commit(chunk)
                    checkpoint.logLine(chunk, "DONE ${checkpoint.stem(chunk)}")
                    current = null
                    println("DONE ${checkpoint.stem(chunk)} (${chunk.games} games)")
                    System.out.flush()
                }
            )
        } catch (failure: Throwable) {
            writer?.close()
            current?.let { chunk ->
                checkpoint.marker(chunk).delete()
                checkpoint.logLine(chunk, "FAILED: ${failure.stackTraceToString()}")
            }
            throw failure
        } finally {
            writer?.close()
            application.close()
        }
        return played
    }
}
