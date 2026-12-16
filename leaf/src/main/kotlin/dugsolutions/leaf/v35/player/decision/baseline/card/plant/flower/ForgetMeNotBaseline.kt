package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object ForgetMeNotBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_17_02"),
    effect = GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE,
    cultivationPlayBase = 72,
    battlePlayBase = 82
)
