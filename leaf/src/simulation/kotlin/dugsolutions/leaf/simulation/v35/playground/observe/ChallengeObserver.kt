package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeReport
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSession
import dugsolutions.leaf.simulation.v35.playground.challenge.PlaygroundChallenge
import dugsolutions.leaf.simulation.v35.playground.challenge.ReplayCheck
import dugsolutions.leaf.simulation.v35.playground.challenge.ScheduledGame
import dugsolutions.leaf.v35.chronicle.ChronicleTextRenderer
import dugsolutions.leaf.v35.plant.domain.PlantCard
import java.io.File

/**
 * Observational diagnostics of a finished challenge (Playground PG-07a): replays every recorded game in one JVM with
 * the roster, schedule and participants the run recorded, verifies each replay against its recorded result, and reads
 * the replayed game's chronicle into [GameObservation]s. A game whose replay disagrees is reported and left out of
 * every analysis. Reads the challenge directory only; writes into [outDir].
 */
class ChallengeObserver(
    private val challengeDir: File,
    private val outDir: File,
    private val only: Set<Int>? = null,
    private val log: (String) -> Unit = ::println
) {
    /** [grove] is the game's nine Plant stacks, the Grove its mechanical seed drew. */
    class Observed(
        val game: ScheduledGame, val observation: GameObservation, val summary: GameSummary, val chronicle: String,
        val grove: List<PlantCard> = emptyList()
    )

    class Verification(
        val game: ScheduledGame, val status: String, val recorded: Map<String, String>?, val replayed: GameSummary?,
        val detail: String
    )

    class Result(
        val observed: List<Observed>,
        val verifications: List<Verification>,
        val families: Map<String, String>,
        val relatives: Map<String, String>,
        val identity: java.util.Properties
    )

    fun run(): Result {
        val report = ChallengeReport.load(challengeDir)
        val schedule = PlaygroundChallenge.recordedSchedule(challengeDir, report)
        val chronicles = File(outDir, "chronicles").also { it.mkdirs() }
        val observed = mutableListOf<Observed>()
        val verifications = mutableListOf<Verification>()
        ChallengeSession(schedule.roster).use { session ->
            val plantInfo: (String) -> GameObservation.PlantInfo = { name ->
                session.plants[name]?.let { GameObservation.PlantInfo(it.type.match, it.title, it.cost) }
                    ?: GameObservation.PlantInfo(name.substringBefore('_'), name, null)
            }
            val games = schedule.games.filter { only == null || it.index in only }
            games.forEachIndexed { n, game ->
                val recorded = report.results[game.index]
                if (recorded == null) {
                    verifications += Verification(game, "missing", null, null, "no recorded result in a valid chunk")
                    return@forEachIndexed
                }
                val identityProblems = listOf("seat1" to game.seat1, "seat2" to game.seat2,
                    "mechanical_seed" to game.mechanicalSeed.toString(), "strategy_seed" to game.strategySeed.toString())
                    .filter { (k, v) -> recorded[k] != v }.map { (k, v) -> "$k recorded ${recorded[k]} scheduled $v" }
                val played = session.play(game)
                val differences = ReplayCheck.differences(recorded, played.summary)
                    .map { (k, v) -> "$k recorded ${v.first} replayed ${v.second}" }
                val text = ChronicleTextRenderer.render(played.game.chronicle.entries, detail = true)
                File(chronicles, "game-%03d.txt".format(game.index)).writeText(text)
                val problems = identityProblems + differences
                if (problems.isNotEmpty()) {
                    verifications += Verification(game, "mismatch", recorded, played.summary, problems.joinToString("; "))
                    log("game ${game.index}: replay DISAGREES (${problems.joinToString("; ")}); excluded")
                    return@forEachIndexed
                }
                val observation = GameObservation.extract(played.game.chronicle.entries,
                    played.game.players.map { it.id }, listOf(game.seat1, game.seat2), plantInfo)
                val consistency = observation.players.mapNotNull { pl ->
                    val summary = played.summary.players.first { it.seat == pl.seat - 1 }
                    when {
                        pl.final?.totalVp != summary.totalVp -> "seat ${pl.seat} chronicle VP ${pl.final?.totalVp} vs summary ${summary.totalVp}"
                        pl.won != summary.won -> "seat ${pl.seat} chronicle winner ${pl.won} vs summary ${summary.won}"
                        else -> null
                    }
                } + observation.creatureMismatches.map { "Plant count: $it" }
                verifications += Verification(game, if (consistency.isEmpty()) "match" else "match-with-notes", recorded,
                    played.summary, consistency.joinToString("; "))
                observed += Observed(game, observation, played.summary, text,
                    played.game.grove.plantMarket.stacks.map { it.card })
                if ((n + 1) % 10 == 0 || n + 1 == games.size) log("observed ${n + 1}/${games.size} games")
            }
        }
        return Result(observed, verifications,
            schedule.roster.members.associate { it.name to it.entry.family },
            schedule.roster.members.mapNotNull { m -> m.relative?.let { m.name to it } }.toMap(),
            report.identity)
    }
}
