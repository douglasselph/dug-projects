package dugsolutions.leaf.v35.player.decision.baseline.card.plant.vine

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

/** Its +10 Buy nudge for Roots and Vines was removed (designer, 18 Dec): Buy now measures the change a new Plant makes to this card's gain. */
object SaplinkTrellisBaseline : ConfiguredCardScorer(
    cardNames = setOf("Vine_09_03"),
    effect = GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
