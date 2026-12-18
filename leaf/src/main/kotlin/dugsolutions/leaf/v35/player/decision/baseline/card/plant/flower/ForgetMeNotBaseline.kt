package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale

object ForgetMeNotBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_17_02"),
    effect = GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
