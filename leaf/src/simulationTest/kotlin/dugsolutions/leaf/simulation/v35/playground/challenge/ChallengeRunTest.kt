package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import java.io.File
import java.nio.file.Path
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.io.TempDir
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A small real challenge (Playground PG-07): a run interrupted mid-chunk resumes to exactly the games of an
 * uninterrupted run, the report reconciles scheduled and completed games, a changed participant or schedule refuses
 * to resume, and a recorded game replays to the same result.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ChallengeRunTest {
    companion object {
        /** One seed pair, three matchups: six games in chunks of two. */
        private val SPEC = ChallengeSpec(ChallengeFormat.ROUND_ROBIN, null, 1, 270_000, 370_000, mirrors = false)
        private const val CHUNK = 2
    }

    @TempDir
    lateinit var temp: Path

    private lateinit var schedule: ChallengeSchedule
    private lateinit var straight: File

    private class Interrupted : RuntimeException("interrupted for the test")

    @BeforeAll
    fun playUninterrupted(@TempDir dir: Path) {
        schedule = ChallengeSchedule.build(SPEC, ReferenceRoster.load(Path.of(PlaygroundChallenge.DEFAULT_ROSTER)))
        straight = dir.resolve("straight").toFile()
        assertEquals(6, ChallengeRun(straight, schedule, CHUNK).run())
    }

    private fun rows(directory: File) = ChallengeReport.load(directory).results.toSortedMap()

    @Test
    fun `an uninterrupted run completes and reconciles every scheduled game`() {
        val report = ChallengeReport.load(straight)
        assertTrue(report.complete, report.render())
        assertEquals(6, report.results.size)
        assertEquals(emptyList(), report.missing)
        assertEquals(emptyList(), report.mismatches)
        assertTrue(report.results.values.all { it["status"] == "ok" })
        assertEquals(3, report.matchups.size)
        assertTrue(report.matchups.all { it.completePairs == 1 && it.completed == 2 })
        assertEquals(setOf("human-baseline", "learned-buy"), report.families().keys)
        val text = report.render()
        assertContains(text, "Plumbing check only: no balance verdict.")
        assertContains(text, "Within-family matchups: `HB-v39-02-C-vs-HB-v39-02-D`")
    }

    @Test
    fun `an interrupted run reports the gap, then resumes to exactly the uninterrupted games`() {
        val dir = temp.resolve("interrupted").toFile()
        // Stop inside the second chunk: chunk 1 is committed, chunk 2 is left as an uncommitted temporary file.
        assertFailsWith<Interrupted> {
            ChallengeRun(dir, schedule, CHUNK).run { if (it.index == 2) throw Interrupted() }
        }
        val partial = ChallengeReport.load(dir)
        assertEquals(listOf(2, 3, 4, 5), partial.missing)
        assertFalse(partial.complete)
        assertEquals(4, ChallengeRun(dir, schedule, CHUNK).run(), "resume replays the interrupted chunk and the rest")
        assertEquals(rows(straight), rows(dir))
        val comparison = ChallengeReport.load(dir).compare(ChallengeReport.load(straight))
        assertContains(comparison, "games in both: 6; identical results: 6; different: 0")
        assertEquals(0, ChallengeRun(dir, schedule, CHUNK).run(), "a complete run plays nothing more")
    }

    @Test
    fun `a changed participant, schedule or chunk size refuses to resume`() {
        val dir = temp.resolve("changed").toFile()
        assertFailsWith<Interrupted> { ChallengeRun(dir, schedule, CHUNK).run { throw Interrupted() } }
        val other = ChallengeSchedule.build(SPEC.copy(pairs = 2), schedule.roster)
        assertContains(assertFailsWith<ChallengeException> { ChallengeRun(dir, other, CHUNK).run() }.message!!,
            "schedule.digest")
        assertContains(assertFailsWith<ChallengeException> { ChallengeRun(dir, schedule, 3).run() }.message!!, "chunk")
        val identity = File(dir, ChallengeRun.IDENTITY)
        identity.writeText(identity.readText().replace(Regex("(?m)^member\\.LB-v39-02-A=(\\S+) - (\\S+)"),
            "member.LB-v39-02-A=$1 - 1$2"))
        val refusal = assertFailsWith<ChallengeException> { ChallengeRun(dir, schedule, CHUNK).run() }.message!!
        assertContains(refusal, "member.LB-v39-02-A")
        assertContains(refusal, "A changed participant invalidates resume")
    }

    @Test
    fun `a recorded game replays to the same result`() {
        val chronicle = temp.resolve("game-5.txt").toFile()
        val replay = PlaygroundChallenge.replay(straight, 5, chronicle)
        assertTrue(replay.matches, replay.message)
        assertTrue(chronicle.length() > 0)
        val tampered = temp.resolve("tampered").toFile()
        straight.copyRecursively(tampered)
        // Change game 5's recorded VP: the chunk marker no longer validates, so the game counts as missing.
        val tsv = tampered.listFiles()!!.single { it.name == "sample-000004-000005.tsv" }
        tsv.writeText(tsv.readText().replaceFirst(Regex("(?m)^(5\\t(?:[^\\t]*\\t){11})(\\d+)"), "$1999"))
        assertEquals(listOf(4, 5), ChallengeReport.load(tampered).missing)
        assertContains(assertFailsWith<ChallengeException> { PlaygroundChallenge.replay(tampered, 5) }.message!!,
            "no recorded result")
    }
}
