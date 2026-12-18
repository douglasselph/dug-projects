package dugsolutions.leaf.v35.player.decision.baseline.card.wisp

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WispCardScorersTest {
    @Test
    fun `pollinating scorer covers all colors and every scored Wisp starts from the origin in both phases`() {
        assertEquals(4, PollinatingWispBaseline.cardNames.size)
        listOf(PollinatingWispBaseline, PollenTheftBaseline, WispsLastWordBaseline).forEach {
            assertEquals(PipScale.ORIGIN, it.cultivationPlayBase)
            assertEquals(PipScale.ORIGIN, it.battlePlayBase)
        }
    }
}
