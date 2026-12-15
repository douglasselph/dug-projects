package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootRecallBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_09_04"),
    effect = GameEffect.MULCH_CHOSEN_DISCARD_DIE,
    cultivationPlayBase = 55,
    battlePlayBase = 55
)
