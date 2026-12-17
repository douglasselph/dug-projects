package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RootCardScorersTest {
    @Test
    fun `root base priorities match Human Baseline calibration`() {
        // R-12: every Root is scored on the one value scale, so its base is the Draw origin.
        assertEquals(dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay.ORIGIN, RootDoubleDownBaseline.cultivationPlayBase)
        assertEquals(dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay.ORIGIN, RootAwakeningBaseline.cultivationPlayBase)
        assertTrue(RootWellBaseline.battlePlayBase > RootWellBaseline.cultivationPlayBase)
    }
}
