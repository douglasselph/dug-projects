package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry.ReferencePlayerException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/** Schema v2 roles (Playground PG-08): what the runner refuses before a game can start. */
class QuestionRosterTest {
    companion object {
        private val FROZEN = Path.of("data/players/rosters/frozen-v39-02.properties")
        private const val COMPANION = "HB-v39-02-C"
        private val GROVE = listOf("Root_05_02", "Root_07_01", "Root_09_03", "Vine_07_04", "Vine_09_01", "Vine_11_04",
            "Flower_11_03", "Flower_14_02", "Flower_17_04")
    }

    private fun digest(path: Path) = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))
        .joinToString("") { "%02x".format(it) }

    private fun load(companion: String = COMPANION, heldOut: List<String> = listOf("HB-v39-02-D", "LB-v39-02-A"),
                     path: Path = FROZEN, sha: String = digest(path)) = QuestionRoster.load(path, sha, companion, heldOut)

    private fun refused(expected: String, block: () -> Unit) {
        val message = assertThrows(IllegalArgumentException::class.java, block).message.orEmpty()
        assertTrue(expected in message, message)
    }

    private fun options(outputDir: File, companion: String) = arrayOf(
        "--phase=train", "--objective=targeted", "--target-id=Root_05_02", "--generations=1", "--population=3",
        "--elites=1", "--games=1", "--sigma=0.6", "--mutations=12", "--evolution-seed=1", "--seed=2",
        "--strategy-seed=3", "--holdout-games=1", "--target-boost=15.0", "--target-min-purchase-rate=0.15",
        "--target-purchase-bonus=0.2", "--flower-enabler-boost=8.0", "--grove=${GROVE.joinToString(",")}",
        "--output-dir=$outputDir", "--fingerprint=${"b".repeat(64)}", "--roster=$FROZEN",
        "--roster-sha256=${digest(FROZEN)}", "--companion=$companion", "--held-out=LB-v39-02-A")

    @Test fun `the frozen roster supplies a companion and held-out opponents`() {
        val roles = load()
        assertEquals(COMPANION, roles.companion.name)
        assertEquals(listOf("HB-v39-02-D", "LB-v39-02-A"), roles.heldOut.map { it.name })
        assertTrue(digest(FROZEN) in roles.identity && "companion=$COMPANION" in roles.identity)
    }

    @Test fun `a player that is not the plain Human Baseline cannot be the companion`() {
        refused("cannot be the companion") { load(companion = "HB-v39-02-D", heldOut = listOf("LB-v39-02-A")) }
        refused("cannot be the companion") { load(companion = "LB-v39-02-A", heldOut = listOf("HB-v39-02-D")) }
    }

    @Test fun `held-out opponents must be members, competitive, distinct and unseen in training`() {
        refused("not held out") { load(heldOut = listOf(COMPANION)) }
        refused("diagnostic player") { load(heldOut = listOf("mechanical-control")) }
        refused("not a member") { load(heldOut = listOf("GF-v39-02-A")) }
        refused("at least one") { load(heldOut = emptyList()) }
        refused("each once") { load(heldOut = listOf("LB-v39-02-A", "LB-v39-02-A")) }
    }

    @Test fun `an experimental or changed roster is refused`() {
        val experimental = Path.of("data/players/rosters/opening-competition-v39-02.properties")
        refused("needs a frozen roster") { load(heldOut = listOf("GF-v39-02-A"), path = experimental) }
        refused("the question pins") { load(sha = "0".repeat(64)) }
        assertThrows(ReferencePlayerException::class.java) {
            val changed = Files.createTempFile("roster", ".properties")
            try {
                Files.writeString(changed, Files.readString(FROZEN).replace("0df9a31d", "00000000"))
                load(path = changed)
            } finally {
                Files.delete(changed)
            }
        }
    }

    @Test fun `game seeds a learned opponent trained on are refused`() {
        val roles = load()
        roles.requireUnseenSeeds(1_000_000L..1_000_010L, 2_000_000L..2_000_010L)
        refused("overlap") { roles.requireUnseenSeeds(63_039L..63_050L, 2_000_000L..2_000_010L) }
    }

    @Test fun `an incompatible companion stops the run before any output is written`(@TempDir dir: File) {
        val output = File(dir, "run")
        refused("cannot be the companion") {
            R3APlantScreenMain.run(R3APlantScreenMain.Options.parse(options(output, "HB-v39-02-D")))
        }
        assertTrue(!output.exists())
    }

    @Test fun `roster options go together`(@TempDir dir: File) {
        val partial = options(dir, COMPANION).filterNot { it.startsWith("--held-out=") }.toTypedArray()
        assertThrows(IllegalArgumentException::class.java) { R3APlantScreenMain.Options.parse(partial) }
    }

    @Test fun `held-out opponents add matchups after the three of schema v1`() {
        val v1 = R3APlantScreenMain.pairings(emptyList()).map { it.first }
        assertEquals(listOf("targeted_vs_unrestricted", "targeted_vs_baseline", "unrestricted_vs_baseline"), v1)
        assertEquals(v1 + listOf("targeted_vs_X", "unrestricted_vs_X"), R3APlantScreenMain.pairings(listOf("X")).map { it.first })
    }
}
