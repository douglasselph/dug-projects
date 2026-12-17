package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object SnipHappensBaseline : ConfiguredCardScorer(
    cardNames = setOf("Vine_07_01"),
    effect = GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
