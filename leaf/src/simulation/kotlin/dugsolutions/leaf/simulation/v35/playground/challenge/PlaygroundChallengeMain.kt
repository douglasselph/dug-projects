package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.simulation.v35.learning.cultivation.loadCultivationResearchCards
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.chronicle.ChronicleTextRenderer
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.di.GameFactory
import org.koin.dsl.koinApplication
import java.io.File
import java.nio.file.Path
import kotlin.system.exitProcess

/**
 * `bin/playground_challenge` (Playground PG-07):
 *
 * - `dry-run`: build and check the schedule; play nothing.
 * - `run`: play the schedule into `--out`, resuming any valid chunks there; writes `report.md` when done.
 * - `report`: reconcile and summarize `--out`, optionally `--compare` with another run on the identical roster.
 * - `replay`: replay one scheduled game and confirm it matches the recorded row; `--chronicle` writes its chronicle.
 */
fun main(args: Array<String>) {
    try {
        exitProcess(PlaygroundChallenge.main(args.toList()))
    } catch (failure: ChallengeException) {
        System.err.println(failure.message)
        exitProcess(2)
    }
}

object PlaygroundChallenge {
    const val DEFAULT_ROSTER = "data/players/rosters/frozen-v39-02.properties"
    const val DEFAULT_MECHANICAL_SEED = 270_000L
    const val DEFAULT_STRATEGY_SEED = 370_000L
    private const val USAGE = """playground_challenge dry-run|run [--roster PATH] [--format round-robin|challenge] [--candidate NAME]
                     [--pairs N] [--seed N] [--strategy-seed N] [--mirrors] [--chunk N] [--out DIR] [--revision TEXT]
playground_challenge report --out DIR [--compare DIR]
playground_challenge replay --out DIR --game N [--chronicle FILE]"""

    fun main(args: List<String>): Int {
        val command = args.firstOrNull() ?: return usage()
        val options = parse(args.drop(1))
        return when (command) {
            "dry-run" -> {
                val schedule = schedule(options)
                println(schedule.render())
                options["out"]?.let { File(it).also { d -> d.mkdirs() }.resolve("dry-run-schedule.tsv").writeText(schedule.tsv) }
                if (schedule.passed) 0 else 1
            }
            "run" -> {
                val schedule = schedule(options)
                println(schedule.render())
                if (!schedule.passed) return 1
                val out = File(options["out"] ?: throw ChallengeException("run needs --out DIR"))
                val provenance = listOfNotNull(options["revision"]?.let { "revision" to it }).toMap()
                val played = ChallengeRun(out, schedule, options["chunk"]?.toInt() ?: 10, provenance).run()
                val report = ChallengeReport.load(out)
                File(out, "report.md").writeText(report.render())
                println()
                println(report.render())
                println("Played $played new games; report: ${File(out, "report.md").path}")
                if (report.complete) 0 else 1
            }
            "report" -> {
                val out = File(options["out"] ?: throw ChallengeException("report needs --out DIR"))
                val report = ChallengeReport.load(out)
                val text = report.render() + (options["compare"]?.let { "\n## Identical-roster comparison\n\n" +
                    report.compare(ChallengeReport.load(File(it))) } ?: "")
                File(out, "report.md").writeText(text)
                println(text)
                0
            }
            "replay" -> {
                val out = File(options["out"] ?: throw ChallengeException("replay needs --out DIR"))
                val game = options["game"]?.toInt() ?: throw ChallengeException("replay needs --game N")
                val outcome = replay(out, game, options["chronicle"]?.let(::File))
                println(outcome.message)
                if (outcome.matches) 0 else 1
            }
            else -> usage()
        }
    }

    private fun usage(): Int { println(USAGE); return 2 }

    private fun parse(args: List<String>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        var i = 0
        while (i < args.size) {
            val arg = args[i]
            if (!arg.startsWith("--")) throw ChallengeException("Unexpected argument '$arg'\n$USAGE")
            val key = arg.removePrefix("--")
            if (key == "mirrors") { out[key] = "true"; i++; continue }
            out[key] = args.getOrNull(i + 1) ?: throw ChallengeException("$arg needs a value")
            i += 2
        }
        val known = setOf("roster", "format", "candidate", "pairs", "seed", "strategy-seed", "mirrors", "chunk", "out",
            "revision", "compare", "game", "chronicle")
        (out.keys - known).takeIf { it.isNotEmpty() }?.let { throw ChallengeException("Unknown option(s) $it\n$USAGE") }
        return out
    }

    fun schedule(options: Map<String, String>): ChallengeSchedule {
        val roster = ReferenceRoster.load(Path.of(options["roster"] ?: DEFAULT_ROSTER))
        return ChallengeSchedule.build(ChallengeSpec(
            format = ChallengeFormat.of(options["format"] ?: "round-robin"),
            candidate = options["candidate"],
            pairs = options["pairs"]?.toInt() ?: 10,
            mechanicalSeed = options["seed"]?.toLong() ?: DEFAULT_MECHANICAL_SEED,
            strategySeed = options["strategy-seed"]?.toLong() ?: DEFAULT_STRATEGY_SEED,
            mirrors = options["mirrors"] == "true"
        ), roster)
    }

    class Replay(val matches: Boolean, val message: String)

    /**
     * Replays game [index] of the run in [directory] with the roster and schedule it recorded, after checking the
     * checkout still holds the same participants, and compares the result with the recorded row.
     */
    fun replay(directory: File, index: Int, chronicle: File? = null): Replay {
        val report = ChallengeReport.load(directory)
        val identity = report.identity
        // A roster file is named after its roster, so the recorded name finds it; the digest check below confirms it.
        val roster = ReferenceRoster.load(Path.of(rosterPathByName(identity.getProperty("roster.name"))))
        val schedule = ChallengeSchedule.build(ChallengeSpec(
            format = ChallengeFormat.of(identity.getProperty("format")),
            candidate = identity.getProperty("candidate").takeIf { it != "-" },
            pairs = identity.getProperty("pairs").toInt(),
            mechanicalSeed = identity.getProperty("mechanical_seed").toLong(),
            strategySeed = identity.getProperty("strategy_seed").toLong(),
            mirrors = identity.getProperty("mirrors").toBoolean()
        ), roster)
        ChallengeRun(directory, schedule, identity.getProperty("chunk").toInt()).requireResumable()
        val game = schedule.games.getOrNull(index) ?: throw ChallengeException("No game $index in the schedule")
        val recorded = report.results[index] ?: throw ChallengeException("Game $index has no recorded result in $directory")
        val profiles = roster.members.associate { it.name to it.profile.decisionFactory }
        val application = koinApplication { modules(appModules) }
        try {
            val koin = application.koin
            loadCultivationResearchCards(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
            val played = koin.get<GameFactory>()(GameConfig(
                playerDecisionFactories = listOf(profiles.getValue(game.seat1), profiles.getValue(game.seat2)),
                seed = game.mechanicalSeed, strategySeed = game.strategySeed, gameMode = GameMode.valueOf(roster.mode)
            ))
            val summary = GameSummaryExtractor.extract(played, koin.get<GameRunner>().run(played))
            chronicle?.writeText(ChronicleTextRenderer.render(played.chronicle.entries, detail = true))
            val (one, two) = summary.players.sortedBy { it.seat }
            val replayed = mapOf("seat1_vp" to one.totalVp.toString(), "seat2_vp" to two.totalVp.toString(),
                "seat1_win_share" to one.winShare.toString(), "seat2_win_share" to two.winShare.toString(),
                "rounds" to summary.roundsCompleted.toString())
            val differences = replayed.filter { (k, v) -> recorded[k] != v }
            val label = "game $index ${game.matchup} pair ${game.pair} order ${game.order} (${game.seat1} vs ${game.seat2}, " +
                "seeds ${game.mechanicalSeed}/${game.strategySeed})"
            return if (differences.isEmpty()) Replay(true, "Replay matches $label: VP ${one.totalVp}-${two.totalVp}, " +
                "${summary.roundsCompleted} rounds" + (chronicle?.let { "; chronicle ${it.path}" } ?: ""))
            else Replay(false, "Replay DIFFERS for $label: " +
                differences.entries.joinToString { "${it.key} recorded ${recorded[it.key]} replayed ${it.value}" })
        } finally {
            application.close()
        }
    }

    private fun rosterPathByName(name: String) = "${ReferenceRoster.DIRECTORY}/$name.properties"
}
