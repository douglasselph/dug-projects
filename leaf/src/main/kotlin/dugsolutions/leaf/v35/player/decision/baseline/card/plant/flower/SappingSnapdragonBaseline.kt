package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object SappingSnapdragonBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_11_03"),
    effect = GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
