package dugsolutions.leaf.v35.player.decision.baseline.card.wisp

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object WispquakeBaseline : ConfiguredCardScorer(
    cardNames = setOf("Wisp_Quake"),
    effect = GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE,
    cultivationPlayBase = 50,
    battlePlayBase = 50
)
