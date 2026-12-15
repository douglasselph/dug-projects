package dugsolutions.leaf.v35.player

/** Only Battle cleanup expires these owner-specific permissions. */
class BattleRoundModifiers {
    var barkskin = false
        internal set
    var swish = false
        internal set
    var endure = false
        internal set

    val woundMargin: Int get() = if (barkskin) 10 else 5

    internal fun clearBattle() {
        barkskin = false
        swish = false
        endure = false
    }
}
