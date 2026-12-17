package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class VineCardScorersTest {
    @Test
    fun `on-scale Vines start from the Draw origin in both phases`() {
        // Vines A (R-13) and B (R-14) are on the one value scale: Battle differences come from Strike projections.
        for (scorer in listOf(VineAndPunishmentBaseline, LowAndBeholdBaseline, PartingThornBaseline, SaplinkTrellisBaseline, VineAndDineBaseline)) {
            assertEquals(PipScale.ORIGIN, scorer.cultivationPlayBase, scorer.cardNames.toString())
            assertEquals(PipScale.ORIGIN, scorer.battlePlayBase, scorer.cardNames.toString())
        }
    }
}
