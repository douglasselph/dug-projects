package dugsolutions.leaf.v35.player.decision.baseline.card.wisp

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object BerryPatientBaseline : ConfiguredCardScorer(
    cardNames = setOf("Wisp_Award_VP2"),
    effect = GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR,
    cultivationPlayBase = 20,
    battlePlayBase = 20
)
