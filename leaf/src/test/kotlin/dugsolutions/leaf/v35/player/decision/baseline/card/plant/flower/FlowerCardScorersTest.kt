package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class FlowerCardScorersTest {
    @Test
    fun `every Flower is on the one value scale, both bases at the origin`() {
        for (scorer in listOf(AlluringNectarBaseline, BloomBackboneBaseline, SappingSnapdragonBaseline, BeeLovedBloomBaseline,
            BloomBackflipBaseline, GustOfPetalsBaseline, PetalToDie4Baseline, BurstingBlossomBaseline, ForgetMeNotBaseline,
            OEdelweissBaseline, QueensBlossomBaseline)) {
            assertEquals(PipScale.ORIGIN, scorer.cultivationPlayBase, "${scorer.cardNames}")
            assertEquals(PipScale.ORIGIN, scorer.battlePlayBase, "${scorer.cardNames}")
        }
    }
}
