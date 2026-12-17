package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootOnARollBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_05_03"),
    effect = GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS,
    // Roots C (17 Dec): the Cultivation Draw origin; the card's score is its expected pips gained.
    cultivationPlayBase = dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay.ORIGIN,
    battlePlayBase = 45
)
