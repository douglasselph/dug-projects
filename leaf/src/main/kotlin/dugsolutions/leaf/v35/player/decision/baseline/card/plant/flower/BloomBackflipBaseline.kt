package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object BloomBackflipBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_14_02"),
    effect = GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
    cultivationPlayBase = 35,
    battlePlayBase = 78
)
