package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale

object OEdelweissBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_17_03"),
    effect = GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE,
    cultivationPlayBase = PipScale.ORIGIN,
    battlePlayBase = PipScale.ORIGIN
)
