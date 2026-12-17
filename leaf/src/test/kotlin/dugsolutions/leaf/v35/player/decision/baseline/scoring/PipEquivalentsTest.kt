package dugsolutions.leaf.v35.player.decision.baseline.scoring

import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** R-12: the weights file is the one place the Human Baseline's pip equivalents live. */
class PipEquivalentsTest {
    @Test
    fun `the committed weights file has exactly the weights the code uses`() {
        val weights = PipEquivalents.load(Path.of(PipEquivalents.FILE))
        PipEquivalents.KEYS.forEach { assertTrue(weights[it].isFinite(), it) }
    }

    @Test
    fun `a missing or unknown weight is an error`() {
        val all = PipEquivalents.KEYS.associateWith { "1.0" }
        assertFailsWith<IllegalArgumentException> { PipEquivalents.parse(all - "vp") }
        assertFailsWith<IllegalArgumentException> { PipEquivalents.parse(all + ("vpp" to "5")) }
        assertFailsWith<IllegalArgumentException> { PipEquivalents.parse(all + ("vp" to "five")) }
    }

    @Test
    fun `a weight converts to Cultivation points at the Draw rate`() {
        val weights = PipEquivalents.parse(PipEquivalents.KEYS.associateWith { "1.0" } + ("vp" to "5"))
        assertEquals(20, weights.points("vp"))
        assertEquals(PipScale.ORIGIN + 14, PipScale.ORIGIN + PipScale.points(3.5), "a D6 Draw is 49")
    }
}
