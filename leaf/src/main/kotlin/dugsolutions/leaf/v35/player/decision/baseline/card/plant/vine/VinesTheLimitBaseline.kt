package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object VinesTheLimitBaseline : ConfiguredCardScorer(
    cardNames = setOf("Vine_11_04"),
    effect = GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
