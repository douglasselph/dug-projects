package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FlowerCardScorersTest {
    @Test
    fun `flower base values preserve high value and phase sensitive cards`() {
        assertEquals(85, OEdelweissBaseline.cultivationPlayBase)
        assertEquals(82, QueensBlossomBaseline.cultivationPlayBase)
        // Flowers A and B are on the one value scale: both bases at the origin, gains measured.
        assertEquals(PipScale.ORIGIN, SappingSnapdragonBaseline.battlePlayBase)
        assertEquals(PipScale.ORIGIN, SappingSnapdragonBaseline.cultivationPlayBase)
        assertEquals(PipScale.ORIGIN, BloomBackflipBaseline.battlePlayBase)
        assertEquals(PipScale.ORIGIN, BloomBackflipBaseline.cultivationPlayBase)
        assertTrue(QueensBlossomBaseline.battlePlayBase > QueensBlossomBaseline.cultivationPlayBase)
    }
}
