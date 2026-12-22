package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyWeights
import java.nio.file.Path
import java.security.MessageDigest

/**
 * The game list of a two-player challenge on a frozen roster (Playground PG-07), or an experimental one (PG-07b.2:
 * digest-pinned with provisional members), built and checked before any game is played. An exploratory roster is refused.
 *
 * - **Matchups.** A round robin pairs every two competitive members; a challenge pairs one candidate with every other
 *   member. Mirrors (a member against itself) are added only on request and reported separately. Diagnostics and
 *   unfilled slots never enter the schedule; they are listed as exclusions.
 * - **Pairing unit.** One seed pair (mechanical and strategy seed) played twice with the seats swapped. Every matchup
 *   uses the same seed pairs, so matchups face matched opportunities. Games are ordered pair by pair across matchups,
 *   so a partial run covers every matchup evenly.
 * - **Seed separation.** The mechanical and strategy ranges must not overlap each other, nor the training seeds a
 *   learned member records in its weights file.
 * - **Identity.** [digest] is the SHA-256 of [tsv]; together with the roster digest it fixes what a run plays.
 */
class ChallengeSchedule private constructor(
    val spec: ChallengeSpec,
    val roster: ReferenceRoster,
    val matchups: List<Matchup>,
    val games: List<ScheduledGame>,
    val exclusions: Map<String, String>,
    val checks: List<Check>
) {
    companion object {
        const val HEADER = "game\tmatchup\tmirror\tpair\torder\tseat1\tseat2\tmechanical_seed\tstrategy_seed"

        /** Builds the schedule for [spec] on [roster], or throws listing every failed check. */
        fun build(spec: ChallengeSpec, roster: ReferenceRoster): ChallengeSchedule {
            val problems = mutableListOf<String>()
            if (roster.status == ReferenceRoster.Status.EXPLORATORY) problems +=
                "roster ${roster.name} is ${roster.status.label}; freeze the roster (or fix an experimental one) before a challenge"
            if (roster.players != 2) problems += "roster ${roster.name} is for ${roster.players} players; challenges are two-player"
            if (spec.pairs < 1) problems += "pairs must be at least 1"
            val names = roster.members.map { it.name }
            val matchups = when (spec.format) {
                ChallengeFormat.ROUND_ROBIN -> {
                    if (spec.candidate != null) problems += "a round robin takes no candidate"
                    names.flatMapIndexed { i, a -> names.drop(i + 1).map { b -> Matchup(a, b, mirror = false) } } +
                        if (spec.mirrors) names.map { Matchup(it, it, mirror = true) } else emptyList()
                }
                ChallengeFormat.CHALLENGE -> {
                    val candidate = spec.candidate
                    if (candidate == null || candidate !in names) {
                        problems += "a challenge needs a candidate from the roster ${names}, not $candidate"
                        emptyList()
                    } else names.filter { it != candidate }.map { Matchup(candidate, it, mirror = false) } +
                        if (spec.mirrors) listOf(Matchup(candidate, candidate, mirror = true)) else emptyList()
                }
            }
            val mechanical = spec.mechanicalSeed until spec.mechanicalSeed + spec.pairs
            val strategy = spec.strategySeed until spec.strategySeed + spec.pairs
            if (overlaps(mechanical, strategy)) problems +=
                "mechanical seeds $mechanical overlap strategy seeds $strategy; keep the two streams apart"
            roster.members.forEach { member ->
                val path = member.entry.weights ?: return@forEach
                val provenance = LearnedBuyWeights.load(Path.of(path)).provenance
                val games = provenance.gamesPerPolicy?.toLong() ?: return@forEach
                listOf("mechanical" to provenance.mechanicalSeedStart, "strategy" to provenance.strategySeedStart)
                    .forEach { (stream, start) ->
                        val trained = (start ?: return@forEach) until start + games
                        listOf("mechanical" to mechanical, "strategy" to strategy).forEach { (ours, range) ->
                            if (overlaps(range, trained)) problems += "$ours seeds $range overlap ${member.name}'s " +
                                "$stream training seeds $trained; choose held-out seeds"
                        }
                    }
            }
            if (problems.isNotEmpty()) throw ChallengeException("Schedule refused:\n  " + problems.joinToString("\n  "))

            val games = (0 until spec.pairs).flatMap { pair ->
                matchups.flatMap { matchup ->
                    listOf(0, 1).map { order ->
                        val (seat1, seat2) = if (order == 0) matchup.first to matchup.second else matchup.second to matchup.first
                        Triple(matchup, pair, order) to listOf(seat1, seat2)
                    }
                }
            }.mapIndexed { index, (key, seats) ->
                ScheduledGame(index, key.first.id, key.first.mirror, key.second, key.third, seats[0], seats[1],
                    spec.mechanicalSeed + key.second, spec.strategySeed + key.second)
            }
            val exclusions = roster.diagnostics.associate { it.name to "diagnostic, outside competitive aggregates" } +
                roster.gaps.mapValues { "unfilled slot: ${it.value}" }
            val schedule = ChallengeSchedule(spec, roster, matchups, games, exclusions, emptyList())
            return ChallengeSchedule(spec, roster, matchups, games, exclusions, schedule.verify())
        }

        private fun overlaps(a: LongRange, b: LongRange) = a.first <= b.last && b.first <= a.last
    }

    /** The schedule as tab-separated rows under [HEADER]; its SHA-256 is [digest]. */
    val tsv: String by lazy {
        (listOf(HEADER) + games.map { it.row() }).joinToString("\n", postfix = "\n")
    }

    val digest: String by lazy {
        MessageDigest.getInstance("SHA-256").digest(tsv.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** Structural checks on the built list; each must pass, and the dry run prints them all. */
    private fun verify(): List<Check> {
        val m = roster.members.size
        val competitive = matchups.count { !it.mirror }
        val expected = when (spec.format) {
            ChallengeFormat.ROUND_ROBIN -> m * (m - 1) / 2
            ChallengeFormat.CHALLENGE -> m - 1
        }
        val byMatchup = games.groupBy { it.matchup }
        val checks = listOf(
            Check("pair count", competitive == expected,
                "$competitive matchups for ${spec.format.label} of $m members (expected $expected)" +
                    if (spec.mirrors) "; ${matchups.count { it.mirror }} mirrors reported separately" else ""),
            Check("games", games.size == matchups.size * spec.pairs * 2,
                "${games.size} = ${matchups.size} matchups x ${spec.pairs} seed pairs x 2 seat orders"),
            Check("seat rotation", byMatchup.values.all { list ->
                val first = list.first().let { matchups.first { m -> m.id == it.matchup }.first }
                list.count { it.seat1 == first } == list.count { it.seat2 == first }
            }, "every matchup plays each seed pair once in each seat order"),
            Check("matched seeds", byMatchup.values.all { list ->
                list.groupBy { it.pair }.values.all { g -> g.size == 2 && g.map { it.order }.toSet() == setOf(0, 1) &&
                    g.map { it.mechanicalSeed to it.strategySeed }.toSet().size == 1 }
            } && byMatchup.values.map { list -> list.map { it.mechanicalSeed }.toSet() }.toSet().size == 1,
                "every matchup uses the same ${spec.pairs} seed pairs: mechanical ${spec.mechanicalSeed}..${spec.mechanicalSeed + spec.pairs - 1}, " +
                    "strategy ${spec.strategySeed}..${spec.strategySeed + spec.pairs - 1}"),
            Check("exclusions", games.none { g -> g.seat1 in exclusions || g.seat2 in exclusions },
                if (exclusions.isEmpty()) "none" else exclusions.entries.joinToString("; ") { "${it.key}: ${it.value}" }),
            Check("roster digest", roster.digest.isNotBlank(), "${roster.name} ${roster.digest}")
        )
        return checks
    }

    /** The dry-run report: matchups, seats, seeds, exclusions and every check. */
    fun render(): String = buildString {
        appendLine("Playground challenge schedule (dry run: no games played)")
        appendLine("roster=${roster.name} status=${roster.status.label} digest=${roster.digest}")
        appendLine("format=${spec.format.label}${spec.candidate?.let { " candidate=$it" } ?: ""} players=2 mode=${roster.mode}")
        appendLine("seed pairs=${spec.pairs} games=${games.size} schedule digest=$digest")
        appendLine()
        appendLine("Members:")
        roster.members.forEach { appendLine("  ${it.name} family=${it.entry.family}${it.relative?.let { r -> " relative of $r" } ?: ""}") }
        appendLine("Matchups:")
        matchups.forEach { m ->
            val list = games.filter { it.matchup == m.id }
            appendLine("  ${m.id}${if (m.mirror) " (mirror, reported separately)" else ""}: ${list.size} games, " +
                "${m.first} in seat 1 ${list.count { it.seat1 == m.first && it.order == 0 }}x and seat 2 ${list.count { it.seat2 == m.first && it.order == 1 }}x")
        }
        appendLine("Exclusions: ${if (exclusions.isEmpty()) "none" else ""}")
        exclusions.forEach { (name, why) -> appendLine("  $name: $why") }
        appendLine("Checks:")
        checks.forEach { appendLine("  [${if (it.passed) "ok" else "FAILED"}] ${it.name}: ${it.detail}") }
    }

    val passed: Boolean get() = checks.all { it.passed }
}

enum class ChallengeFormat(val label: String) {
    ROUND_ROBIN("round-robin"), CHALLENGE("challenge");

    companion object {
        fun of(label: String) = entries.firstOrNull { it.label == label }
            ?: throw ChallengeException("Unknown format '$label'; use round-robin or challenge")
    }
}

/** What to schedule: everything that, with the roster, decides the game list. */
data class ChallengeSpec(
    val format: ChallengeFormat,
    val candidate: String?,
    val pairs: Int,
    val mechanicalSeed: Long,
    val strategySeed: Long,
    val mirrors: Boolean
)

/** Two members who meet; `first` is the candidate in a challenge and the earlier roster member in a round robin. */
data class Matchup(val first: String, val second: String, val mirror: Boolean) {
    val id: String get() = "$first-vs-$second"
}

data class ScheduledGame(
    val index: Int,
    val matchup: String,
    val mirror: Boolean,
    val pair: Int,
    /** 0: the matchup's first member in seat 1; 1: seats swapped. */
    val order: Int,
    val seat1: String,
    val seat2: String,
    val mechanicalSeed: Long,
    val strategySeed: Long
) {
    fun row() = listOf(index, matchup, mirror, pair, order, seat1, seat2, mechanicalSeed, strategySeed).joinToString("\t")
}

data class Check(val name: String, val passed: Boolean, val detail: String)

class ChallengeException(message: String) : IllegalStateException(message)
