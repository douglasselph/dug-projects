package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootAndScootBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_09_01"),
    effect = GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW,
    cultivationPlayBase = 40,
    battlePlayBase = 55
)
