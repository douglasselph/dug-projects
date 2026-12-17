package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootDoubleDownBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_05_01"),
    effect = GameEffect.DOUBLE_DIE_DRAW_IF_MAX,
    // R-12: on the one value scale (Draw origin plus measured pips and weights-file equivalents).
    cultivationPlayBase = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale.ORIGIN,
    battlePlayBase = 55
)
