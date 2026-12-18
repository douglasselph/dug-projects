package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object ReapWhatYouRollBaseline : ConfiguredCardScorer(
    cardNames = setOf("Vine_11_01"),
    effect = GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
