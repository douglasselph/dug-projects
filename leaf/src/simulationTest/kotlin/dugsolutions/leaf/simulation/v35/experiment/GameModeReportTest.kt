package dugsolutions.leaf.simulation.v35.experiment

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.simulation.v35.replay.RecordedReplayGame
import dugsolutions.leaf.v35.battle.StrikeScoring
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GameModeReportTest {
    @Test
    fun historicalStrikeScoringCannotBeReplayedOrPooledWithCurrentGames() {
        val unknown = GameSummary(17L, 39L, 10, emptyList(), emptyList())
        val current = unknown.copy(strikeScoringVersion = StrikeScoring.VERSION)
        val replay = RecordedReplayGame(current, emptyList(), emptyList(), false, 0)
        val batch = BatchRunResult("current", listOf(current))
        assertTrue(StrikeScoring.VERSION in BatchReport.render(batch))
        assertTrue("strike_scoring_version,game_mode" in BatchReport.renderCsv(batch))
        for (old in listOf(unknown, unknown.copy(strikeScoringVersion = "v38-01"))) {
            assertFailsWith<IllegalArgumentException> { replay.copy(summary = old) }
            assertFailsWith<IllegalArgumentException> { BatchRunResult("mixed", listOf(old, current)) }
        }
    }

    @Test
    fun modeIsRecordedAndMixedResultsAreRejected() {
        assertEquals(GameMode.FULL, ExperimentConfig(games = 1).gameMode)
        val full = GameSummary(17L, 39L, 10, emptyList(), emptyList())
        val training = full.copy(gameMode = GameMode.TRAINING)
        val batch = BatchRunResult("example", listOf(training))
        assertTrue("Mode: TRAINING" in BatchReport.render(batch))
        assertTrue(BatchReport.renderCsv(batch).trimEnd().endsWith(",game_mode"))
        assertFailsWith<IllegalArgumentException> { BatchRunResult("mixed", listOf(full, training)) }
    }
}
