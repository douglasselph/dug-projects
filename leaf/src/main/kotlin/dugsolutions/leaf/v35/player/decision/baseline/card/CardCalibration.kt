package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale

/**
 * Where each card stands on the one value scale (R-12). A card is *on scale* in Cultivation when
 * it starts from the Draw origin and adds only measured pips and weights-file pip equivalents, so
 * gaining nothing scores the origin, below any Draw. A card still on a hand-set base can beat a
 * Draw while gaining nothing; its batch (R-13 to R-19) moves it onto the scale.
 */
object CardCalibration {
    /**
     * Cards moved onto the scale, by card ID; each batch adds its cards when their play is agreed.
     * R-08, R-10 and R-11 (Roots) moved in R-12. A hand-set base that happens to equal the origin
     * does not count.
     */
    val ON_SCALE: Set<String> = setOf(
        "Root_05_01", "Root_05_02", "Root_05_03", "Root_05_04",
        "Root_07_01", "Root_07_02", "Root_07_03", "Root_07_04",
        "Root_09_01", "Root_09_02", "Root_09_03", "Root_09_04",
        "Vine_07_01", "Vine_07_02", "Vine_07_03", "Vine_07_04",
        "Vine_09_01", "Vine_09_02", "Vine_09_03", "Vine_09_04",
        "Vine_11_01", "Vine_11_02", "Vine_11_03", "Vine_11_04",
        "Flower_11_01", "Flower_11_02", "Flower_11_03", "Flower_11_04",
        "Flower_14_01", "Flower_14_02", "Flower_14_03", "Flower_14_04",
        "Flower_17_01", "Flower_17_02", "Flower_17_03", "Flower_17_04",
        "Wisp_Award_VP", "Wisp_Award_VP2", "Wisp_Gain_Critters", "Wisp_Gain_Green", "Wisp_Gain_Purple",
        "Wisp_Gain_Red", "Wisp_Gain_Yellow", "Wisp_Mulch_Die", "Wisp_Swap_Die", "Wisp_Upgrade_Die", "Wisps_Last_Word"
    )

    fun onScale(scorer: HumanBaselineCardScorer): Boolean = scorer.cardNames.any { it in ON_SCALE }

    /** Cultivation score of a Draw of a die with [sides], with no new Buy cost in reach. */
    fun drawScore(sides: Int): Int = PipScale.ORIGIN + PipScale.points(DieValueHeuristics.expectedRoll(sides))

    /** Pips the card must gain to beat a Draw of [sides]; zero or less means it wins while gaining nothing. */
    fun pipsToBeatDraw(scorer: HumanBaselineCardScorer, sides: Int = 6): Double =
        (drawScore(sides) - scorer.cultivationPlayBase).toDouble() / PipScale.POINTS_PER_PIP
}
