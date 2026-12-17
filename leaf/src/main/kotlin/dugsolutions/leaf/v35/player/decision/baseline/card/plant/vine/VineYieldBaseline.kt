package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object VineYieldBaseline : ConfiguredCardScorer(
    cardNames = setOf("Vine_07_04"),
    effect = GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
