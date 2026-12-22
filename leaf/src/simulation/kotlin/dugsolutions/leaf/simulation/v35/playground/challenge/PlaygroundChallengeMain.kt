package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.chronicle.ChronicleTextRenderer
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
 * - `observe` (PG-07a): replay every recorded game of `--out`, verify each against its row, and write observational
 *   diagnostics into `--into` (see [ChallengeObserver]). Exit 1 if any game disagreed or was missing.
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
    private const val USAGE = """playground_challenge dry-run|run [--roster PATH] [--registry DEV_REGISTRY] [--format round-robin|challenge] [--candidate NAME]
                     [--pairs N] [--seed N] [--strategy-seed N] [--mirrors] [--chunk N] [--out DIR] [--revision TEXT]
playground_challenge report --out DIR [--compare DIR]
playground_challenge replay --out DIR --game N [--chronicle FILE]
playground_challenge observe --out DIR --into DIR [--games N,N,...]"""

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
            "observe" -> {
                val out = File(options["out"] ?: throw ChallengeException("observe needs --out DIR"))
                val into = File(options["into"] ?: throw ChallengeException("observe needs --into DIR"))
                if (into.canonicalFile == out.canonicalFile) throw ChallengeException("--into must differ from --out")
                val only = options["games"]?.split(',')?.map { it.trim().toInt() }?.toSet()
                val result = ObserveCommand.run(out, into, only)
                if (result) 0 else 1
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
        val known = setOf("roster", "registry", "format", "candidate", "pairs", "seed", "strategy-seed", "mirrors", "chunk", "out", "into", "games",
            "revision", "compare", "game", "chronicle")
        (out.keys - known).takeIf { it.isNotEmpty() }?.let { throw ChallengeException("Unknown option(s) $it\n$USAGE") }
        return out
    }

    fun schedule(options: Map<String, String>): ChallengeSchedule {
        val registry = ReferencePlayerRegistry(development = options["registry"]?.let { Path.of(it) })
        val roster = ReferenceRoster.load(Path.of(options["roster"] ?: DEFAULT_ROSTER), registry)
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
        val schedule = recordedSchedule(directory, report)
        val game = schedule.games.getOrNull(index) ?: throw ChallengeException("No game $index in the schedule")
        val recorded = report.results[index] ?: throw ChallengeException("Game $index has no recorded result in $directory")
        ChallengeSession(schedule.roster).use { session ->
            val played = session.play(game)
            chronicle?.writeText(ChronicleTextRenderer.render(played.game.chronicle.entries, detail = true))
            val differences = ReplayCheck.differences(recorded, played.summary)
            val (one, two) = played.summary.players.sortedBy { it.seat }
            val label = "game $index ${game.matchup} pair ${game.pair} order ${game.order} (${game.seat1} vs ${game.seat2}, " +
                "seeds ${game.mechanicalSeed}/${game.strategySeed})"
            return if (differences.isEmpty()) Replay(true, "Replay matches $label: VP ${one.totalVp}-${two.totalVp}, " +
                "${played.summary.roundsCompleted} rounds" + (chronicle?.let { "; chronicle ${it.path}" } ?: ""))
            else Replay(false, "Replay DIFFERS for $label: " +
                differences.entries.joinToString { "${it.key} recorded ${it.value.first} replayed ${it.value.second}" })
        }
    }

    /**
     * The schedule a finished run in [directory] recorded, rebuilt from its identity on the current checkout and
     * checked to have the same roster, schedule and participants.
     */
    fun recordedSchedule(directory: File, report: ChallengeReport = ChallengeReport.load(directory)): ChallengeSchedule {
        val identity = report.identity
        // A standard roster file is named after its roster, so the recorded name finds it; a roster elsewhere, or one
        // resolved through a development registry, was recorded with its paths. The digest checks confirm them.
        val development = identity.getProperty("registry.development")?.let { Path.of(it) }
        val roster = ReferenceRoster.load(Path.of(identity.getProperty("roster.path") ?: rosterPathByName(identity.getProperty("roster.name"))),
            ReferencePlayerRegistry(development = development))
        val schedule = ChallengeSchedule.build(ChallengeSpec(
            format = ChallengeFormat.of(identity.getProperty("format")),
            candidate = identity.getProperty("candidate").takeIf { it != "-" },
            pairs = identity.getProperty("pairs").toInt(),
            mechanicalSeed = identity.getProperty("mechanical_seed").toLong(),
            strategySeed = identity.getProperty("strategy_seed").toLong(),
            mirrors = identity.getProperty("mirrors").toBoolean()
        ), roster)
        ChallengeRun(directory, schedule, identity.getProperty("chunk").toInt()).requireSameParticipants()
        return schedule
    }

    private fun rosterPathByName(name: String) = "${ReferenceRoster.DIRECTORY}/$name.properties"
}
