package dugsolutions.leaf.simulation.v35.experiment

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.v35.game.GameMode
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GameModeReportTest {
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
