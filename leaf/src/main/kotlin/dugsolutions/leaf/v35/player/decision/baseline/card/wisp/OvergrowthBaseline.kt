package dugsolutions.leaf.v35.player.decision.baseline.card.wisp

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale

object OvergrowthBaseline : ConfiguredCardScorer(
    cardNames = setOf("Wisp_Upgrade_Die"),
    effect = GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
