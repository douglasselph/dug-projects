package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.playground.observe.ChallengeObserver
import dugsolutions.leaf.simulation.v35.playground.observe.ObservationReport
import dugsolutions.leaf.simulation.v35.playground.observe.ObservationTables
import dugsolutions.leaf.simulation.v35.playground.observe.OpeningReport
import java.io.File

/** `playground_challenge observe`: replays and observes a finished challenge, and writes the diagnostics. */
object ObserveCommand {
    /** True when every selected game replayed to its recorded result. */
    fun run(challengeDir: File, into: File, only: Set<Int>?): Boolean {
        val started = System.currentTimeMillis()
        val result = ChallengeObserver(challengeDir, into, only).run()
        val report = ObservationReport(result)
        report.write(into)
        OpeningReport(result).write(into)
        val tables = ObservationTables(report, result)
        File(into, "examples.tsv").writeText("label\tgame\n" + tables.examples.joinToString("") { "${it.first}\t${it.second}\n" })
        File(into, "identical-games.csv").writeText("group,games\n" +
            tables.identicalGames.mapIndexed { i, g -> "${i + 1},${g.joinToString(" ")}\n" }.joinToString(""))
        val bad = result.verifications.filter { it.status == "mismatch" || it.status == "missing" }
        println("Observed ${result.observed.size} of ${result.verifications.size} games in " +
            "${(System.currentTimeMillis() - started) / 1000}s; ${bad.size} excluded; tables ${File(into, "measured-tables.md").path}")
        bad.forEach { println("  game ${it.game.index}: ${it.status} ${it.detail}") }
        return bad.isEmpty()
    }
}
