package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

/** Its +10 Buy nudge for Flowers was removed (designer, 18 Dec): Buy now measures the change a new Plant makes to this card's gain. */
object BloomBackboneBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_11_02"),
    effect = GameEffect.RAISE_ALL_TWO_PER_FLOWER,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
