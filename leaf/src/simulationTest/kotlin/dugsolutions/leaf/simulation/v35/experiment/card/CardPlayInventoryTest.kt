package dugsolutions.leaf.simulation.v35.experiment.card

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** R-07: the committed inventory matches the live registries and Human Baseline source. */
class CardPlayInventoryTest {
    private val rows by lazy { CardPlayInventory.build() }

    @Test
    fun `committed inventory is current`() {
        assertEquals(CardPlayInventory.markdown(rows), File(CardPlayInventory.OUTPUT).readText(),
            "Stale ${CardPlayInventory.OUTPUT}: run ./gradlew runCardPlayInventory and review the diff")
    }

    @Test
    fun `committed calibration table is current`() {
        assertEquals(CardCalibrationTable.markdown(CardCalibrationTable.build()), File(CardCalibrationTable.OUTPUT).readText(),
            "Stale ${CardCalibrationTable.OUTPUT}: run ./gradlew runCardPlayInventory and review the diff")
    }

    @Test
    fun `covers every official card and every Plant has a batch`() {
        assertEquals(36, rows.count { it.kind in setOf("Root", "Vine", "Flower") })
        assertEquals(12, rows.count { it.kind.startsWith("Wisp") })
        assertEquals(12, rows.count { it.kind.startsWith("Round") })
        assertTrue(rows.none { it.batch == "?" }, "Plant without a batch: ${rows.filter { it.batch == "?" }.map { it.title }}")
        assertEquals(36, CardPlayInventory.BATCHES.values.sumOf { it.split('|').size })
    }

    @Test
    fun `first-legal fallbacks are detected and overrides clear them`() {
        val firstLegal = rows.filter { it.status == "first legal" }.map { it.title }.toSet()
        // Queen's Blossom's draw-or-Vine choice is open until R-18; R-08 gave Root Transplant its own choice.
        assertEquals(setOf("Queen's Blossom"), firstLegal)
    }
}
