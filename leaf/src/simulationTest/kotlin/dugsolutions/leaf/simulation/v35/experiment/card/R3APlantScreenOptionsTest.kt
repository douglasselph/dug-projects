package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class R3APlantScreenOptionsTest {
    private val grove = listOf("Root_05_02", "Root_07_04", "Root_09_03", "Vine_07_01",
        "Vine_09_01", "Vine_11_04", "Flower_11_03", "Flower_14_01", "Flower_17_04")

    private fun args(phase: String = "train", objective: String = "targeted", target: String = "Flower_14_01") = arrayOf(
        "--phase=$phase", "--objective=$objective", "--target-id=$target", "--generations=2",
        "--population=4", "--elites=1", "--games=3", "--sigma=0.6", "--mutations=12",
        "--evolution-seed=620000", "--seed=720000", "--strategy-seed=820000", "--holdout-games=10",
        "--target-boost=15.0", "--target-min-purchase-rate=0.15", "--target-purchase-bonus=0.2", "--flower-enabler-boost=8.0",
        "--grove=${grove.joinToString(",")}", "--output-dir=output/experiments/r3a-test",
        "--fingerprint=${"b".repeat(64)}"
    )

    @Test fun `R3A defaults to current Three Engagements rules and runs legacy only when named`() {
        assertEquals(BattleStructure.THREE_ENGAGEMENTS, R3APlantScreenMain.Options.parse(args()).battleStructure)
        val historical = R3APlantScreenMain.Options.parse(args() + "--battle-structure=LEGACY_WHOLE_BATTLE")
        assertEquals(BattleStructure.LEGACY_WHOLE_BATTLE, historical.battleStructure)
    }

    @Test fun `run identity names edition, Full mode, approved catalog and Battle structure`() {
        assertEquals(GameMode.FULL, R3APlantScreenMain.MODE)
        assertEquals(
            "rules=${ResearchIdentity.EDITION} mode=FULL catalog=${ResearchIdentity.catalogDigest} battle=THREE_ENGAGEMENTS",
            R3APlantScreenMain.runIdentity(BattleStructure.THREE_ENGAGEMENTS)
        )
    }

    @Test fun `output folder records its identity and refuses a different one`(@TempDir dir: File) {
        R3APlantScreenMain.requireRunIdentity(dir, BattleStructure.THREE_ENGAGEMENTS)
        val file = File(dir, R3APlantScreenMain.IDENTITY_FILE)
        assertEquals(R3APlantScreenMain.runIdentity(BattleStructure.THREE_ENGAGEMENTS), file.readText().trim())
        // Same identity: reuse is allowed (resume).
        R3APlantScreenMain.requireRunIdentity(dir, BattleStructure.THREE_ENGAGEMENTS)
        assertThrows(IllegalArgumentException::class.java) {
            R3APlantScreenMain.requireRunIdentity(dir, BattleStructure.LEGACY_WHOLE_BATTLE)
        }
        file.writeText("rules=v39-01 mode=FULL catalog=old battle=THREE_ENGAGEMENTS\n")
        assertThrows(IllegalArgumentException::class.java) {
            R3APlantScreenMain.requireRunIdentity(dir, BattleStructure.THREE_ENGAGEMENTS)
        }
    }

    @Test fun `R3A rejects old CANONICAL ruleset alias`() {
        assertThrows(IllegalArgumentException::class.java) {
            R3APlantScreenMain.Options.parse(args() + "--battle-structure=CANONICAL")
        }
    }

    @Test fun `Bee-loved Bloom is a valid focus for a generic Grove`() {
        val options = R3APlantScreenMain.Options.parse(args())
        assertEquals("Flower_14_01", options.targetId)
        assertEquals(grove, options.grove)
    }

    @Test fun `Sapping works with same generic research policy`() {
        val options = R3APlantScreenMain.Options.parse(args(target="Flower_11_03", objective="unrestricted"))
        assertEquals("Flower_11_03", options.targetId)
        assertEquals("unrestricted", options.objective)
    }

    @Test fun `rejects malformed card ID`() {
        assertThrows(IllegalArgumentException::class.java) {
            R3APlantScreenMain.Options.parse(args(target="Not_A_Plant"))
        }
    }

    @Test fun `rejects zero training games`() {
        val bad = args().map { if (it.startsWith("--games=")) "--games=0" else it }
        assertThrows(IllegalArgumentException::class.java) { R3APlantScreenMain.Options.parse(bad.toTypedArray()) }
    }

    @Test fun `evaluation requires both frozen policies`() {
        assertThrows(IllegalArgumentException::class.java) {
            R3APlantScreenMain.Options.parse(args(phase="evaluate"))
        }
    }

    @Test fun `rejects invalid target exploration threshold`() {
        val bad = args().map { if (it.startsWith("--target-min-purchase-rate=")) "--target-min-purchase-rate=2.0" else it }
        assertThrows(IllegalArgumentException::class.java) { R3APlantScreenMain.Options.parse(bad.toTypedArray()) }
    }
}
