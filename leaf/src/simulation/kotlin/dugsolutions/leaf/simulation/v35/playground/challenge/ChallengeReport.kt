package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.experiment.baseline.BaselineChunkCheckpoint
import java.io.File
import java.util.Properties
import kotlin.math.sqrt

/**
 * Reads a challenge directory and reconciles what was scheduled with what was played (Playground PG-07): completed
 * games, errors, missing games and any row that disagrees with the schedule. Then summarizes each matchup, mirrors
 * separately, and each family against other families, and optionally compares the results game by game with another
 * run on the identical roster.
 *
 * Only chunks with a valid completion marker count. Win share counts a tie as half to each player. Uncertainty uses
 * the seed pair (both seat orders) as the unit, because the two games of a pair share their seeds. This is a
 * plumbing report: it gives no balance verdict.
 */
class ChallengeReport private constructor(
    val directory: File,
    val identity: Properties,
    val scheduled: List<Map<String, String>>,
    val results: Map<Int, Map<String, String>>,
    val members: Map<String, Member>
) {
    companion object {
        private val RESULT_KEYS = listOf("status", "winner", "seat1_win_share", "seat2_win_share", "seat1_vp", "seat2_vp", "rounds")
        private val SCHEDULE_KEYS = listOf("matchup", "pair", "order", "seat1", "seat2", "mechanical_seed", "strategy_seed")

        fun load(directory: File): ChallengeReport {
            val identityFile = File(directory, ChallengeRun.IDENTITY)
            if (!identityFile.isFile) throw ChallengeException("$directory has no ${ChallengeRun.IDENTITY}")
            val identity = Properties().apply { identityFile.inputStream().use(::load) }
            val scheduled = rows(File(directory, ChallengeRun.SCHEDULE).readLines())
            val games = identity.getProperty("games").toInt()
            val checkpoint = BaselineChunkCheckpoint(directory, identity.getProperty("fingerprint"), 1, ChallengeRun.HEADER)
            val results = ChallengeRun.chunks(games, identity.getProperty("chunk").toInt())
                .filter { checkpoint.isComplete(it) }
                .flatMap { rows(checkpoint.tsv(it).readLines()) }
                .associateBy { it.getValue("game").toInt() }
            val members = identity.stringPropertyNames().filter { it.startsWith("member.") }.associate { key ->
                val name = key.removePrefix("member.")
                val parts = identity.getProperty(key).split(' ')
                name to Member(name, family = parts.getOrElse(3) { "?" })
            }
            return ChallengeReport(directory, identity, scheduled, results, members)
        }

        private fun rows(lines: List<String>): List<Map<String, String>> {
            val header = lines.first().split('\t')
            return lines.drop(1).filter { it.isNotEmpty() }.map { line -> header.zip(line.split('\t')).toMap() }
        }

        private fun pct(x: Double) = "%.1f%%".format(100 * x)
        private fun num(x: Double) = "%.2f".format(x)
    }

    data class Member(val name: String, val family: String)

    /** Per matchup: the first member's results over complete seed pairs. */
    data class MatchupResult(
        val id: String, val first: String, val second: String, val mirror: Boolean,
        val scheduled: Int, val completed: Int, val errors: Int, val ties: Int, val completePairs: Int,
        val firstWinShare: Double, val halfWidth: Double, val firstVp: Double, val secondVp: Double,
        val firstSeat1Share: Double, val firstSeat2Share: Double, val seat1Share: Double
    )

    val missing: List<Int> get() = scheduled.map { it.getValue("game").toInt() }.filter { it !in results }
    val errors: List<Map<String, String>> get() = results.values.filter { it["status"] == "error" }.sortedBy { it.getValue("game").toInt() }

    /** Rows whose schedule fields disagree with the schedule, or that the schedule does not contain. */
    val mismatches: List<String> get() {
        val byGame = scheduled.associateBy { it.getValue("game").toInt() }
        return results.values.mapNotNull { row ->
            val game = row.getValue("game").toInt()
            val plan = byGame[game] ?: return@mapNotNull "game $game is not in the schedule"
            SCHEDULE_KEYS.firstOrNull { plan[it] != row[it] }?.let { "game $game: $it ${row[it]} but scheduled ${plan[it]}" }
        }
    }

    val matchups: List<MatchupResult> by lazy {
        scheduled.groupBy { it.getValue("matchup") }.map { (id, plan) ->
            val firstRow = plan.first { it.getValue("order") == "0" }
            val first = firstRow.getValue("seat1")
            val second = firstRow.getValue("seat2")
            val done = plan.mapNotNull { results[it.getValue("game").toInt()] }
            val ok = done.filter { it["status"] == "ok" }
            // The first-named player sits in seat 1 in order 0 and in seat 2 in order 1; this holds for mirrors too.
            fun seatOfFirst(row: Map<String, String>) = if (row["order"] == "0") 1 else 2
            fun firstShare(row: Map<String, String>) = row.getValue("seat${seatOfFirst(row)}_win_share").toDouble()
            fun vp(row: Map<String, String>, wantFirst: Boolean): Double {
                val seat = if (wantFirst) seatOfFirst(row) else 3 - seatOfFirst(row)
                return row.getValue("seat${seat}_vp").toDouble()
            }
            val pairs = ok.groupBy { it.getValue("pair") }.values.filter { it.size == 2 }
            val pairShares = pairs.map { p -> p.sumOf(::firstShare) / 2 }
            val mean = pairShares.average().takeIf { !it.isNaN() } ?: 0.0
            val sd = if (pairShares.size > 1) sqrt(pairShares.sumOf { (it - mean) * (it - mean) } / (pairShares.size - 1)) else 0.0
            val inPairs = pairs.flatten()
            fun avg(rows: List<Map<String, String>>, f: (Map<String, String>) -> Double) =
                rows.map(f).average().takeIf { !it.isNaN() } ?: 0.0
            MatchupResult(
                id = id, first = first, second = second, mirror = first == second,
                scheduled = plan.size, completed = done.size, errors = done.count { it["status"] == "error" },
                ties = ok.count { it["winner"] == "tie" }, completePairs = pairs.size,
                firstWinShare = mean, halfWidth = if (pairShares.size > 1) 1.96 * sd / sqrt(pairShares.size.toDouble()) else Double.NaN,
                firstVp = avg(inPairs) { vp(it, true) },
                secondVp = avg(inPairs) { vp(it, false) },
                firstSeat1Share = avg(inPairs.filter { seatOfFirst(it) == 1 }) { it.getValue("seat1_win_share").toDouble() },
                firstSeat2Share = avg(inPairs.filter { seatOfFirst(it) == 2 }) { it.getValue("seat2_win_share").toDouble() },
                seat1Share = avg(inPairs) { it.getValue("seat1_win_share").toDouble() }
            )
        }
    }

    /** Per family: equal-weight mean win share over its matchups against other families; same-family matchups listed. */
    fun families(): Map<String, Pair<Double, List<String>>> {
        val competitive = matchups.filter { !it.mirror && it.completePairs > 0 }
        return members.values.map { it.family }.distinct().sorted().associateWith { family ->
            val shares = competitive.mapNotNull { m ->
                val f1 = members[m.first]?.family
                val f2 = members[m.second]?.family
                when {
                    f1 == f2 -> null
                    f1 == family -> m.firstWinShare to m.id
                    f2 == family -> (1 - m.firstWinShare) to m.id
                    else -> null
                }
            }
            (shares.map { it.first }.average().takeIf { !it.isNaN() } ?: Double.NaN) to shares.map { it.second }
        }
    }

    /** Game-by-game comparison with [other] on the same roster: identical results for every game both completed. */
    fun compare(other: ChallengeReport): String = buildString {
        if (identity.getProperty("roster.digest") != other.identity.getProperty("roster.digest")) {
            appendLine("Not comparable: different rosters (${identity.getProperty("roster.digest").take(12)} vs " +
                "${other.identity.getProperty("roster.digest").take(12)}); report new opposition separately.")
            return@buildString
        }
        fun key(row: Map<String, String>) = SCHEDULE_KEYS.joinToString("|") { row.getValue(it) }
        val mine = results.values.associateBy(::key)
        val theirs = other.results.values.associateBy(::key)
        val shared = mine.keys.intersect(theirs.keys)
        val different = shared.filter { k -> RESULT_KEYS.any { mine.getValue(k)[it] != theirs.getValue(k)[it] } }
        appendLine("Identical-roster comparison with ${other.directory}: roster ${identity.getProperty("roster.name")} " +
            "(${identity.getProperty("roster.digest").take(12)}), schedules " +
            if (identity.getProperty("schedule.digest") == other.identity.getProperty("schedule.digest")) "identical" else "different")
        appendLine("  games in both: ${shared.size}; identical results: ${shared.size - different.size}; different: ${different.size}")
        different.take(10).forEach { k ->
            appendLine("  differs: game ${mine.getValue(k)["game"]} ${mine.getValue(k)["matchup"]} pair ${mine.getValue(k)["pair"]} " +
                "order ${mine.getValue(k)["order"]}: ${RESULT_KEYS.joinToString(" ") { "$it=${mine.getValue(k)[it]}/${theirs.getValue(k)[it]}" }}")
        }
    }

    val complete: Boolean get() = missing.isEmpty() && errors.isEmpty() && mismatches.isEmpty()

    fun render(): String = buildString {
        appendLine("# Playground challenge report")
        appendLine()
        appendLine("Plumbing check only: no balance verdict.")
        appendLine()
        appendLine("- Directory: `${directory.path}`")
        appendLine("- Roster: `${identity.getProperty("roster.name")}` `${identity.getProperty("roster.digest")}`")
        appendLine("- Schedule: ${identity.getProperty("format")}" +
            identity.getProperty("candidate").takeIf { it != "-" }?.let { " candidate `$it`" }.orEmpty() +
            ", ${identity.getProperty("pairs")} seed pairs, mirrors=${identity.getProperty("mirrors")}, `${identity.getProperty("schedule.digest")}`")
        appendLine("- Seeds: mechanical from ${identity.getProperty("mechanical_seed")}, strategy from ${identity.getProperty("strategy_seed")}; pairing unit: one seed pair in both seat orders")
        identity.stringPropertyNames().filter { it.startsWith("provenance.") }.sorted().forEach {
            appendLine("- ${it.removePrefix("provenance.")}: ${identity.getProperty(it)}")
        }
        appendLine()
        appendLine("## Reconciliation")
        appendLine()
        val ok = results.values.count { it["status"] == "ok" }
        appendLine("| Scheduled | Completed | OK | Ties | Errors | Missing | Disagree with schedule |")
        appendLine("|---:|---:|---:|---:|---:|---:|---:|")
        appendLine("| ${scheduled.size} | ${results.size} | $ok | ${results.values.count { it["winner"] == "tie" }} | ${errors.size} | ${missing.size} | ${mismatches.size} |")
        if (missing.isNotEmpty()) appendLine("\nMissing games: ${missing.take(20).joinToString()}${if (missing.size > 20) ", ..." else ""}")
        errors.take(10).forEach { appendLine("\nError in game ${it["game"]} (${it["matchup"]}): ${it["error"]}") }
        mismatches.take(10).forEach { appendLine("\nMismatch: $it") }
        appendLine()
        appendLine("## Matchups")
        appendLine()
        appendLine("Win share of the first-named player over complete seed pairs; ± is a 95% interval with the seed pair as the unit.")
        appendLine()
        appendLine("| Matchup | Games | Pairs | First's win share | ± | VP first / second | First in seat 1 / seat 2 | Ties | Errors |")
        appendLine("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
        matchups.filter { !it.mirror }.forEach { m ->
            appendLine("| `${m.first}` vs `${m.second}` | ${m.completed}/${m.scheduled} | ${m.completePairs} | ${pct(m.firstWinShare)} | " +
                "${if (m.halfWidth.isNaN()) "n/a" else pct(m.halfWidth)} | ${num(m.firstVp)} / ${num(m.secondVp)} | " +
                "${pct(m.firstSeat1Share)} / ${pct(m.firstSeat2Share)} | ${m.ties} | ${m.errors} |")
        }
        val mirrors = matchups.filter { it.mirror }
        if (mirrors.isNotEmpty()) {
            appendLine()
            appendLine("## Mirrors (reported separately)")
            appendLine()
            appendLine("| Mirror | Games | Seat 1 win share | Ties | Errors |")
            appendLine("|---|---:|---:|---:|---:|")
            mirrors.forEach { m -> appendLine("| `${m.first}` | ${m.completed}/${m.scheduled} | ${pct(m.seat1Share)} | ${m.ties} | ${m.errors} |") }
        }
        appendLine()
        appendLine("## Families")
        appendLine()
        appendLine("Equal weight per matchup against other families. Matchups within a family are relatives and are not counted as independent confirmation.")
        appendLine()
        appendLine("| Family | Members | Win share vs other families | From matchups |")
        appendLine("|---|---|---:|---|")
        families().forEach { (family, value) ->
            val names = members.values.filter { it.family == family }.joinToString { "`${it.name}`" }
            appendLine("| $family | $names | ${if (value.first.isNaN()) "n/a" else pct(value.first)} | ${value.second.joinToString()} |")
        }
        val within = matchups.filter { !it.mirror && members[it.first]?.family == members[it.second]?.family }
        if (within.isNotEmpty()) appendLine("\nWithin-family matchups: ${within.joinToString { "`${it.id}`" }}")
    }
}
