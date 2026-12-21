package dugsolutions.leaf.v35.player.decision

/**
 * Runs work on behalf of one player under that player's own settings. Code that decides for a player outside its
 * [DecisionDirector] areas keeps one helper per seat and runs it through [run]. [SHARED] runs work as is, so every
 * player without per-seat settings shares one helper, as before per-seat settings existed.
 */
interface DecisionSeat {
    fun <T> run(block: () -> T): T

    companion object {
        val SHARED: DecisionSeat = object : DecisionSeat {
            override fun <T> run(block: () -> T): T = block()
            override fun toString(): String = "DecisionSeat.SHARED"
        }
    }
}
