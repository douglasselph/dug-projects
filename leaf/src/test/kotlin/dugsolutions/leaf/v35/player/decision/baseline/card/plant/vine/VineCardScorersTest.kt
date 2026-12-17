package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VineCardScorersTest {
    @Test
    fun `vine phase values preserve important Battle differences`() {
        assertEquals(68, LowAndBeholdBaseline.cultivationPlayBase)
        assertTrue(PartingThornBaseline.battlePlayBase > PartingThornBaseline.cultivationPlayBase)
        // Vine and Punishment is on the one value scale (R-13): Battle is its Strike-row projection.
        assertEquals(PipScale.ORIGIN, VineAndPunishmentBaseline.battlePlayBase)
    }
}
