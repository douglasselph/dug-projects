package dugsolutions.leaf.v35.player.decision.baseline.card

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.tokens.Critter

/**
 * Vines B (designer-agreed 17 Dec 2026, CARD_PLAY_GUIDE.md), shared by Cultivation and Battle scoring.
 * Battle projections live in `VinesBBattlePriority`.
 */
object VinesBCardPlay {
    val PARTING_THORN = GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE
    val VINE_AND_DINE: Set<GameEffect> =
        setOf(GameEffect.SPEND_CRITTER_TO_RAISE_FIVE, GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5)

    /** Own-card flips scored like Shift Happens in Cultivation: Shift Happens and Parting Thorn. */
    val OWN_FLIP: Set<GameEffect> = setOf(VinesACardPlay.SHIFT, PARTING_THORN)

    /**
     * What a spent critter is worth: the one-shot Raise it would give when used (Worm +1, Bee +2).
     * Spent critters go back to the Grove, never to the player.
     */
    fun critterPips(critter: Critter): Int = if (critter == Critter.BEE) 2 else 1

    /** The critter Vine and Dine pays: the cheaper one held (a Worm before a Bee), or null with none. */
    fun cheapestCritter(context: DecisionContext): Critter? = when {
        context.self.board.worms > 0 -> Critter.WORM
        context.self.board.bees > 0 -> Critter.BEE
        else -> null
    }
}
