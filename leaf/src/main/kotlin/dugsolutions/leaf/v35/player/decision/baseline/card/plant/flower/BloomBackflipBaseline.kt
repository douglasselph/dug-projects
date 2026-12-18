package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale

object BloomBackflipBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_14_02"),
    effect = GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
