package dugsolutions.leaf.v35.player.decision.baseline.card.plant.flower

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object GustOfPetalsBaseline : ConfiguredCardScorer(
    cardNames = setOf("Flower_14_03"),
    effect = GameEffect.REROLL_PER_DISTINCT_SIZE,
    cultivationPlayBase = 48,
    battlePlayBase = 72
)
