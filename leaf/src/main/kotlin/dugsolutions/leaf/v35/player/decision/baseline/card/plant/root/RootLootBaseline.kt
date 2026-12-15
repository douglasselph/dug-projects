package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootLootBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_09_03"),
    effect = GameEffect.DRAW_CHOSEN_SUPPLY_DIE,
    cultivationPlayBase = 65,
    battlePlayBase = 65
)
