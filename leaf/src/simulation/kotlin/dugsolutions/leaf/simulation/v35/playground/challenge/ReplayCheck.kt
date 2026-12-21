package dugsolutions.leaf.simulation.v35.playground.challenge

import dugsolutions.leaf.simulation.v35.analysis.GameSummary

/** Compares a replayed game with the row a challenge recorded for it: VP, win shares, winner and rounds. */
object ReplayCheck {
    /** Field name to (recorded, replayed) for every field that differs; empty when the replay matches. */
    fun differences(recorded: Map<String, String>, summary: GameSummary): Map<String, Pair<String?, String>> {
        val (one, two) = summary.players.sortedBy { it.seat }
        val winner = when {
            summary.winnerIds.size > 1 -> "tie"
            one.won -> "seat1"
            two.won -> "seat2"
            else -> "none"
        }
        val replayed = mapOf(
            "status" to "ok",
            "winner" to winner,
            "seat1_vp" to one.totalVp.toString(),
            "seat2_vp" to two.totalVp.toString(),
            "seat1_win_share" to one.winShare.toString(),
            "seat2_win_share" to two.winShare.toString(),
            "rounds" to summary.roundsCompleted.toString()
        )
        return replayed.filter { (key, value) -> recorded[key] != value }.mapValues { (key, value) -> recorded[key] to value }
    }
}
