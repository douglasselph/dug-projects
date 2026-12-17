package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootAndScootBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_09_01"),
    effect = GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW,
    // R-12: on the one value scale (Draw origin plus measured pips and weights-file equivalents).
    cultivationPlayBase = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale.ORIGIN,
    battlePlayBase = 55
)
