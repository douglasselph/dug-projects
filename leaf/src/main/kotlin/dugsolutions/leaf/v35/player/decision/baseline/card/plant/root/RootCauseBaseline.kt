package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootCauseBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_09_02"),
    effect = GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE,
    // Roots C (17 Dec): the Cultivation Draw origin; the card's score is its expected pips gained.
    cultivationPlayBase = dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay.ORIGIN,
    battlePlayBase = 75
)
