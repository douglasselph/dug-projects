package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeFormat
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeRun
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSchedule
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSession
import dugsolutions.leaf.simulation.v35.playground.challenge.ChallengeSpec
import dugsolutions.leaf.simulation.v35.playground.challenge.PlaygroundChallenge
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import java.io.File
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.io.TempDir
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Observation of a small real challenge (Playground PG-07a): every game replays to its recorded row, a game whose
 * recorded row disagrees is reported and excluded rather than replaced, observation leaves play unchanged, and the
 * written tables carry the right denominators.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ChallengeObserverTest {
    companion object {
        /** One seed pair, three matchups: six games. */
        private val SPEC = ChallengeSpec(ChallengeFormat.ROUND_ROBIN, null, 1, 270_000, 370_000, mirrors = false)
    }

    private lateinit var schedule: ChallengeSchedule
    private lateinit var run: File

    @BeforeAll
    fun play(@TempDir dir: Path) {
        schedule = ChallengeSchedule.build(SPEC, ReferenceRoster.load(Path.of(PlaygroundChallenge.DEFAULT_ROSTER)))
        run = dir.resolve("run").toFile()
        assertEquals(6, ChallengeRun(run, schedule, 6).run())
    }

    @Test
    fun `every game replays to its row and the tables count players, games and matchups`(@TempDir into: Path) {
        val result = ChallengeObserver(run, into.toFile(), log = {}).run()
        assertEquals(6, result.observed.size)
        assertTrue(result.verifications.all { it.status.startsWith("match") }, result.verifications.joinToString { it.detail })
        val report = ObservationReport(result)
        report.write(into.toFile())
        val games = report.gamePlayerRows()
        assertEquals(12, games.size)
        // Seat attribution: each row's player is the scheduled seat's player.
        games.forEach { row ->
            val scheduled = schedule.games[row["game"] as Int]
            assertEquals(if (row["seat"] == 1) scheduled.seat1 else scheduled.seat2, row["player"])
        }
        val players = report.playerSummary().associateBy { it["player"] }
        assertEquals(3, players.size)
        assertTrue(players.values.all { it["player_games"] == 4 })
        assertEquals(6.0, players.values.sumOf { it["wins"] as Int + (it["ties"] as Int) * 0.5 }, "one win per game")
        assertTrue(report.matchupSummary().all { it["player_games"] == 2 })
        listOf("measured-tables.md", "game-player-results.csv", "round-player-results.csv", "growth-pop-events.csv",
            "plant-purchases.csv", "plant-activations.csv", "battle-summary.csv", "replay-verification.csv",
            "player-summary.csv", "matchup-summary.csv", "measurement-definitions.md")
            .forEach { assertTrue(File(into.toFile(), it).length() > 0, it) }
        assertEquals(7, File(into.toFile(), "replay-verification.csv").readLines().size)
        assertEquals(emptyList(), ObservationTables(report, result).identicalGames)

        // Every award in real games is matched to the Graft that reached its milestone, and Strike VP agrees with the summary.
        val awards = result.observed.flatMap { it.observation.awards }
        assertTrue(awards.isNotEmpty())
        assertTrue(awards.all { it.status == "resolved" && it.sizeAfter == it.milestone && it.sizeBefore == it.milestone - 1 }, awards.toString())
        result.observed.forEach { o ->
            o.observation.players.forEach { pl ->
                assertEquals(o.summary.players.first { it.seat == pl.seat - 1 }.battleStrikeVp, pl.rounds.sumOf { it.strikeVp })
            }
        }
        val opening = OpeningReport(result)
        opening.write(into.toFile())
        assertEquals(12, opening.playerRows().size)
        assertEquals(36, opening.openingRows().size, "three Battles, two players, six games")
        listOf("awards.csv", "strike-vp-reconciliation.csv", "opening-player-results.csv", "battle-openings.csv",
            "dice-events.csv", "round-dice.csv", "battle-dice.csv", "groves.csv", "opening-tables.md").forEach { assertTrue(File(into.toFile(), it).length() > 0, it) }

        // Battle dice agree with the opening rows and the Battle Strikes, and each seed pair has one legal Grove.
        val battleDice = opening.battleDiceRows()
        assertEquals(36, battleDice.size)
        battleDice.zip(opening.openingRows().sortedWith(compareBy({ it["game"] as Int }, { it["battle"] as Int }, { it["seat"] as Int }))).forEach { (all, first) ->
            assertEquals(listOf(first["game"], first["battle"], first["seat"]), listOf(all["game"], all["battle"], all["seat"]))
            assertEquals(first["drawn"], all["opening_drawn"])
            assertEquals(all["all_count"] as Int, (all["opening_count"] as Int) + (all["later_count"] as Int))
            assertEquals(all["owned_count"] as Int, listOf("supply_count", "discard_count", "mulch_count").sumOf { all[it] as Int })
            assertEquals(3, all["strikes_resolved"])
        }
        val groves = opening.groveRows()
        assertEquals(6, groves.size)
        assertEquals(1, groves.map { row -> row.filterKeys { it.contains("root_") || it.contains("vine_") || it.contains("flower_") } }.distinct().size)
        assertEquals(9, groves.first().keys.count { it.startsWith("root_") || it.startsWith("vine_") || it.startsWith("flower_") })

        // The same game listed again under another player's name in seat 1 is found as identical play.
        val original = result.observed.first()
        val renamed = original.game.copy(index = 99, seat1 = "HB-v39-02-Z")
        val twin = ChallengeObserver.Observed(renamed, original.observation, original.summary,
            original.chronicle.replace(original.game.seat1, "HB-v39-02-Z"))
        val withTwin = ChallengeObserver.Result(result.observed + twin, result.verifications, result.families,
            result.relatives, result.identity)
        assertEquals(listOf(listOf(original.game.index, 99)), ObservationTables(ObservationReport(withTwin), withTwin).identicalGames)
    }

    @Test
    fun `a game whose recorded row disagrees is reported and excluded, not replaced`(@TempDir dir: Path) {
        val copy = dir.resolve("copy").toFile()
        run.copyRecursively(copy)
        val tsv = copy.listFiles()!!.single { it.name.startsWith("sample-") && it.name.endsWith(".tsv") }
        val lines = tsv.readLines().toMutableList()
        val header = lines[0].split('\t')
        val index = lines.indexOfFirst { it.startsWith("1\t") }
        val cells = lines[index].split('\t').toMutableList()
        val vp = header.indexOf("seat1_vp")
        cells[vp] = (cells[vp].toInt() + 1).toString()
        lines[index] = cells.joinToString("\t")
        tsv.writeText(lines.joinToString("\n", postfix = "\n"))
        // Re-seal the chunk so the run still loads; only the replay can catch the change.
        val marker = File(copy, tsv.name.removeSuffix(".tsv") + ".complete")
        val sha = MessageDigest.getInstance("SHA-256").digest(tsv.readBytes()).joinToString("") { "%02x".format(it) }
        marker.writeText(marker.readText().replace(Regex("sha256=\\w+"), "sha256=$sha"))

        val result = ChallengeObserver(copy, dir.resolve("into").toFile(), log = {}).run()
        val bad = result.verifications.single { it.status == "mismatch" }
        assertEquals(1, bad.game.index)
        assertTrue(bad.detail.startsWith("seat1_vp recorded"), bad.detail)
        assertEquals(listOf(0, 2, 3, 4, 5), result.observed.map { it.game.index })
        assertEquals(10, ObservationReport(result).gamePlayerRows().size)
    }

    @Test
    fun `observing a game leaves its play unchanged`() {
        ChallengeSession(schedule.roster).use { session ->
            val game = schedule.games[3]
            val played = session.play(game)
            val first = played.game.chronicle.entries.toList()
            val observation = GameObservation.extract(first, played.game.players.map { it.id }, listOf(game.seat1, game.seat2)) {
                GameObservation.PlantInfo(it.substringBefore('_'), it, null)
            }
            assertEquals(first, played.game.chronicle.entries, "reading the chronicle does not change it")
            val again = session.play(game)
            assertEquals(first, again.game.chronicle.entries, "the next game in the same session plays identically")
            assertEquals(played.summary, again.summary)
            assertEquals(observation.players.map { it.final?.totalVp }, again.summary.players.sortedBy { it.seat }.map { it.totalVp })
        }
    }
}
