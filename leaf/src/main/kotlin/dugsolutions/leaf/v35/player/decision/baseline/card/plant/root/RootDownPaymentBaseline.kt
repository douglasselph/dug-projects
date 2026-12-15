package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootTransplantBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_07_03"),
    effect = GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY,
    cultivationPlayBase = 45,
    battlePlayBase = 45
)
