package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale

object BurstingBlossomBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_17_01"),
    effect = GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
