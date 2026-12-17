package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object VineAndAgainBaseline : ConfiguredCardScorer(
    cardNames = setOf("Vine_07_02"),
    effect = GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
