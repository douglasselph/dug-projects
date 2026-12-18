package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

class RootWellBaselineTest {
    @Test
    fun `Root Well adds nothing to gaining Water, whose worth is the water weight`() {
        assertTrue(RootWellBaseline.influencers.isEmpty())
    }
}
