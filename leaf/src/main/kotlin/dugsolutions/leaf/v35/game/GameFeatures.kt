package dugsolutions.leaf.v35.game

/**
 * Research switches for the v39 features that a single comparison may turn off with
 * everything else matched (R-06). By default they follow [GameMode]: all on in Full,
 * all off in Training. Mulch and the Wisp transfer cards are always part of the game.
 *
 * Off means the feature never enters play: no Wisp deck or Wisp roll rewards; no
 * Butterflies in the Grove and none scored; no Growth Pop stock or awards; and the
 * Wispquake event does not fire on the last Wisp gain. Effects that would use a missing
 * feature are skipped as cannot-be-performed, per the general resolution principle.
 *
 * [rootWellWaterSameRound] is a rule variant, not a feature (designer, 17 Dec 2026). On, the
 * rule: the Water Root Well gives may be spent the same round, including to Refresh. Off, that
 * Water is usable only in a later round, like ordinary Water and Mulch. On in both modes.
 */
data class GameFeatures(
    val wisps: Boolean,
    val butterflies: Boolean,
    val growthPops: Boolean,
    val wispquake: Boolean,
    val rootWellWaterSameRound: Boolean = true
) {
    companion object {
        fun of(mode: GameMode) = when (mode) {
            GameMode.FULL -> GameFeatures(wisps = true, butterflies = true, growthPops = true, wispquake = true)
            GameMode.TRAINING -> GameFeatures(wisps = false, butterflies = false, growthPops = false, wispquake = false)
        }
    }

    init {
        require(wisps || !wispquake) { "Wispquake requires Wisps" }
    }

    /** Switches that differ from [mode]'s defaults, e.g. "butterflies=off"; empty when none do. */
    fun differencesFrom(mode: GameMode): String {
        val default = of(mode)
        return listOf(
            "wisps" to (wisps to default.wisps),
            "butterflies" to (butterflies to default.butterflies),
            "growthPops" to (growthPops to default.growthPops),
            "wispquake" to (wispquake to default.wispquake),
            "rootWellWaterSameRound" to (rootWellWaterSameRound to default.rootWellWaterSameRound)
        ).filter { (_, v) -> v.first != v.second }
            .joinToString(",") { (name, v) -> "$name=" + if (v.first) "on" else "off" }
    }
}
