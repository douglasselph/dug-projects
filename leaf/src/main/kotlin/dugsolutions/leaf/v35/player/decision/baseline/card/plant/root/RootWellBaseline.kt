package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer

object RootWellBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_05_04"),
    effect = GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT,
    // R-12: on the one value scale (Draw origin plus measured pips and weights-file equivalents).
    cultivationPlayBase = dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale.ORIGIN,
    battlePlayBase = 65
)
// Round cards (17 Dec 2026): the former +15-per-missing-Water influence on gaining Water was removed. A kept
// Water's worth is the designer-set `water` weight, so the influence counted it twice.
