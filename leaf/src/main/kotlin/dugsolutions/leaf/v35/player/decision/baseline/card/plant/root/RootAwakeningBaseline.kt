package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootAwakeningBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_07_01"),
    effect = GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
    // Roots C (17 Dec): the Cultivation Draw origin; the card's score is its expected pips gained.
    cultivationPlayBase = dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay.ORIGIN,
    battlePlayBase = 75
)
