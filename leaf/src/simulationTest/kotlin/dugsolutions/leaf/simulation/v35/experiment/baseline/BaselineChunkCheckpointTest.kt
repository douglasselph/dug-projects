package dugsolutions.leaf.simulation.v35.experiment.baseline

import dugsolutions.leaf.simulation.v35.experiment.orchestration.ExperimentChunk
import dugsolutions.leaf.v35.game.GameMode
import java.nio.file.Files
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class BaselineChunkCheckpointTest {
    @Test fun gameModeChangesCheckpointIdentityEvenWithIdenticalSeeds() {
        val full = BaselineResyncCardBalanceOptions.parse(emptyArray())
        val training = BaselineResyncCardBalanceOptions.parse(arrayOf("--game-mode=training"))
        assertEquals(GameMode.FULL, full.gameMode)
        assertEquals(full.copy(gameMode = GameMode.TRAINING), training)
        fun key(options: BaselineResyncCardBalanceOptions) =
            BaselineChunkCheckpoint.fingerprint(options, 100, "fixed-test-source")
        assertEquals(key(full), key(full.copy()))
        assertNotEquals(key(full), key(training))
        assertThrows(IllegalArgumentException::class.java) {
            BaselineResyncCardBalanceOptions.parse(arrayOf("--game-mode=bogus"))
        }
    }

    @Test fun historicalOutputCannotBeSilentlyRecomputed() {
        val dir = Files.createTempDirectory("old-checkpoint").toFile()
        try {
            val options = BaselineResyncCardBalanceOptions.parse(emptyArray())
            val old = dir.resolve("sample-000000-000099.tsv").apply { writeText("prior evidence") }
            fun reject() {
                val error = assertThrows(IllegalArgumentException::class.java) {
                    BaselineResyncCardBalanceChunkedExperiment().execute(options, 100, dir, "fixed-source")
                }
                assertTrue(error.message.orEmpty().contains("checkpoint"))
                assertEquals("prior evidence", old.readText())
            }
            reject()
            dir.resolve("checkpoint-identity.txt").writeText("rules=v38")
            reject()
        } finally {
            dir.deleteRecursively()
        }
    }

    private val header = "sample\tplayers\tcard"

    @Test fun `only fully validated chunks may be skipped`() {
        val dir = Files.createTempDirectory("checkpoint-test-").toFile()
        try {
            val chunk = ExperimentChunk(1, 7, 9)
            val state = BaselineChunkCheckpoint(dir, "fingerprint-1", 2, header)
            assertFalse(state.isComplete(chunk))
            state.temporary(chunk).writeText("$header\n7\t4\tA\n7\t4\tB\n8\t4\tA\n8\t4\tB\n")
            assertFalse(state.isComplete(chunk))
            state.commit(chunk)
            assertTrue(state.isComplete(chunk))
            val different = BaselineChunkCheckpoint(dir, "other-inputs", 2, header)
            assertFalse(different.isComplete(chunk))
            assertThrows(IllegalArgumentException::class.java) { different.requireCompatibleMarker(chunk) }
            state.requireCompatibleMarker(chunk)
            state.tsv(chunk).appendText("corrupted\n")
            assertFalse(state.isComplete(chunk))
        } finally { dir.deleteRecursively() }
    }

    @Test fun `partial output cannot publish completion`() {
        val dir = Files.createTempDirectory("checkpoint-partial-").toFile()
        try {
            val chunk = ExperimentChunk(1, 0, 2)
            val state = BaselineChunkCheckpoint(dir, "fingerprint", 2, header)
            state.temporary(chunk).writeText("$header\n0\t4\tA\n0\t4\tB\n")
            assertThrows(IllegalArgumentException::class.java) { state.commit(chunk) }
            assertFalse(state.marker(chunk).exists())
            assertTrue(state.temporary(chunk).exists())
        } finally { dir.deleteRecursively() }
    }

    @Test fun `all samples must be in order`() {
        val dir = Files.createTempDirectory("checkpoint-order-").toFile()
        try {
            val chunk = ExperimentChunk(1, 10, 12)
            val state = BaselineChunkCheckpoint(dir, "fingerprint", 2, header)
            state.temporary(chunk).writeText("$header\n10\t4\tA\n11\t4\tA\n10\t4\tB\n11\t4\tB\n")
            assertFalse(state.validTsv(state.temporary(chunk), chunk))
        } finally { dir.deleteRecursively() }
    }
}
