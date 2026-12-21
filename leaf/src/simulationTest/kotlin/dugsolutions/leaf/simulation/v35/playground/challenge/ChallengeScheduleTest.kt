package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import java.nio.file.Path
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The dry-run schedule (Playground PG-07): pair counts, exclusions, seed separation, seat rotation and digests. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ChallengeScheduleTest {
    companion object {
        private val FROZEN = Path.of(PlaygroundChallenge.DEFAULT_ROSTER)
        private val EXPLORATORY = Path.of(ReferenceRoster.DIRECTORY, "learned-buy-v39-02.properties")
        private const val C = "HB-v39-02-C"
        private const val D = "HB-v39-02-D"
        private const val LB = "LB-v39-02-A"
    }

    private lateinit var roster: ReferenceRoster

    @BeforeAll
    fun loadRoster() { roster = ReferenceRoster.load(FROZEN) }

    private fun spec(
        format: ChallengeFormat = ChallengeFormat.ROUND_ROBIN, candidate: String? = null, pairs: Int = 4,
        seed: Long = 270_000, strategy: Long = 370_000, mirrors: Boolean = false
    ) = ChallengeSpec(format, candidate, pairs, seed, strategy, mirrors)

    private fun refused(expected: String, spec: ChallengeSpec, on: ReferenceRoster = roster) =
        assertContains(assertFailsWith<ChallengeException> { ChallengeSchedule.build(spec, on) }.message!!, expected)

    @Test
    fun `a round robin of three members has three matchups, each seed pair in both seat orders`() {
        val schedule = ChallengeSchedule.build(spec(), roster)
        assertTrue(schedule.passed, schedule.render())
        assertEquals(listOf("$C-vs-$D", "$C-vs-$LB", "$D-vs-$LB"), schedule.matchups.map { it.id })
        assertEquals(3 * 4 * 2, schedule.games.size)
        assertEquals((0 until 24).toList(), schedule.games.map { it.index })
        // Pair-major order: a partial run covers every matchup evenly.
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 1), schedule.games.take(7).map { it.pair })
        schedule.games.groupBy { it.matchup to it.pair }.values.forEach { pair ->
            assertEquals(listOf(pair[0].seat1, pair[0].seat2), listOf(pair[1].seat2, pair[1].seat1))
            assertEquals(pair[0].mechanicalSeed, pair[1].mechanicalSeed)
            assertEquals(pair[0].strategySeed, pair[1].strategySeed)
        }
        assertEquals(setOf(270_000L, 270_001L, 270_002L, 270_003L), schedule.games.map { it.mechanicalSeed }.toSet())
        assertEquals(mapOf("mechanical-control" to "diagnostic, outside competitive aggregates"), schedule.exclusions)
        assertTrue(schedule.games.none { it.seat1 == "mechanical-control" || it.seat2 == "mechanical-control" })
    }

    @Test
    fun `a challenge meets every other member once, and mirrors are added only on request`() {
        val schedule = ChallengeSchedule.build(spec(ChallengeFormat.CHALLENGE, LB, pairs = 2), roster)
        assertEquals(listOf("$LB-vs-$C", "$LB-vs-$D"), schedule.matchups.map { it.id })
        val mirrored = ChallengeSchedule.build(spec(ChallengeFormat.CHALLENGE, LB, pairs = 2, mirrors = true), roster)
        assertEquals(listOf(false, false, true), mirrored.matchups.map { it.mirror })
        assertEquals(12, mirrored.games.size)
        val robin = ChallengeSchedule.build(spec(mirrors = true), roster)
        assertEquals(3 + 3, robin.matchups.size)
    }

    @Test
    fun `the schedule digest is stable and changes with any seed, pair or format`() {
        val base = ChallengeSchedule.build(spec(), roster).digest
        assertEquals(base, ChallengeSchedule.build(spec(), roster).digest)
        listOf(spec(pairs = 5), spec(seed = 270_001), spec(strategy = 370_001), spec(mirrors = true),
            spec(ChallengeFormat.CHALLENGE, C)).forEach {
            assertTrue(ChallengeSchedule.build(it, roster).digest != base, "$it")
        }
    }

    @Test
    fun `the schedule refuses an unfrozen roster, overlapping or trained seeds and a bad candidate`() {
        refused("freeze the roster", spec(), ReferenceRoster.load(EXPLORATORY))
        refused("overlap strategy seeds", spec(seed = 370_002))
        refused("overlap LB-v39-02-A's mechanical training seeds 63000..63039", spec(seed = 63_030, strategy = 90_000))
        refused("overlap LB-v39-02-A's strategy training seeds 73000..73039", spec(strategy = 72_999))
        refused("needs a candidate", spec(ChallengeFormat.CHALLENGE, "HB-v39-02-X"))
        refused("needs a candidate", spec(ChallengeFormat.CHALLENGE, null))
        refused("takes no candidate", spec(candidate = C))
        refused("pairs must be at least 1", spec(pairs = 0))
    }
}
