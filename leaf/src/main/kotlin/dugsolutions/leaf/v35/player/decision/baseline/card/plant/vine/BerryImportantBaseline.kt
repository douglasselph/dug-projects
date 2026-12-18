package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object BerryImportantBaseline : ConfiguredCardScorer(
    cardNames = setOf("Vine_11_02"),
    effect = GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
