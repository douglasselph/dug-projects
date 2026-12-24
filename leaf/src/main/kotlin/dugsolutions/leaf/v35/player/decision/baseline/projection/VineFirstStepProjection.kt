package dugsolutions.leaf.v35.player.decision.baseline.projection

import dugsolutions.leaf.v35.battle.domain.BattleSquare
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleAnalysisMode
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleDiePlacementAnalyzer
import dugsolutions.leaf.v35.player.decision.context.BattleDieView
import dugsolutions.leaf.v35.player.decision.context.BattlePlayerRowView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The position after a cost-11 Vine's own step, before the Root it must activate (designer, 23 Dec 2026). The Root is
 * scored from here, so one improvement is not counted for both the Vine and the Root. Unknown Draws take their average
 * roll, each in its best Strike. A scoring aid only: nothing here is rolled or changed in the game.
 */
object VineFirstStepProjection {
    /** [dieIndex] is the die set to its maximum, or discarded for the Draws; null when there is none. */
    fun after(context: DecisionContext, effect: GameEffect, dieIndex: Int? = null): DecisionContext {
        val usable = usableDice(context)
        return when (effect) {
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT ->
                context.withValues(usable.filter { it.sides == 8 }.associate { it.index to min(it.sides, it.value + 4) })
            GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT ->
                context.withValues(usable.associate { it.index to min(it.sides, it.value + 2) })
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT ->
                context.withValues(usable.filter { it.index == dieIndex }.associate { it.index to it.sides })
            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT -> if (dieIndex == null) context else afterDraws(context, dieIndex)
            else -> context
        }
    }

    /** Own dice an effect may change: in Battle, only those in an open Strike. */
    fun usableDice(context: DecisionContext): List<DieView> {
        val battle = context.battle ?: return context.self.board.hand
        val open = battle.rows.filterNot { it.closed }
            .flatMap { row -> row.forPlayer(context.self.id)?.takeUnless { it.withdrawn }?.dice.orEmpty() }.map { it.handIndex }.toSet()
        return context.self.board.hand.filter { it.index in open }
    }

    private fun afterDraws(context: DecisionContext, discarded: Int): DecisionContext {
        val board = context.self.board
        val sides = ExpectedDrawProjection.drawSides(board.supply.map { it.sides }, board.discard.map { it.sides }, 2)
        val next = (board.hand.maxOfOrNull { it.index } ?: -1) + 1
        val start = context.withHand(board.hand.filterNot { it.index == discarded })
            .withOwnRows { row -> row.withDice(row.dice.filterNot { it.handIndex == discarded }) }
        return sides.foldIndexed(start) { i, position, size ->
            val die = DieView(next + i, size, CultivationPipOutcome.expectedNewDie(size).roundToInt().coerceIn(1, size))
            position.withDrawn(die)
        }
    }

    private fun DecisionContext.withDrawn(die: DieView): DecisionContext {
        if (battle == null) return withHand(self.board.hand + die)
        val row = BattleDiePlacementAnalyzer()(this, die.value.toDouble(), BattleAnalysisMode.EXPECTED)
            .maxByOrNull { it.tacticalValue }?.realization ?: return this
        return withHand(self.board.hand + die).withOwnRows { own ->
            if (own.row != row || own.dice.size >= BattleSquare.MAX_DICE) own
            else own.withDice(own.dice + BattleDieView(die.index, die.sides, die.value))
        }
    }

    private fun DecisionContext.withValues(values: Map<Int, Int>): DecisionContext =
        withHand(self.board.hand.map { die -> values[die.index]?.let { die.copy(value = it) } ?: die })
            .withOwnRows { row -> row.withDice(row.dice.map { die -> values[die.handIndex]?.let { die.copy(value = it) } ?: die }) }

    private fun DecisionContext.withHand(hand: List<DieView>): DecisionContext =
        copy(self = self.copy(board = self.board.copy(hand = hand)))

    private fun DecisionContext.withOwnRows(change: (BattlePlayerRowView) -> BattlePlayerRowView): DecisionContext =
        copy(battle = battle?.let { view ->
            view.copy(rows = view.rows.map { row ->
                if (row.closed) row else row.copy(players = row.players.map { if (it.playerId == self.id && !it.withdrawn) change(it) else it })
            })
        })

    private fun BattlePlayerRowView.withDice(changed: List<BattleDieView>): BattlePlayerRowView {
        val moved = changed.sumOf { it.value } - dice.sumOf { it.value }
        return copy(dice = changed, dieTotal = dieTotal + moved, total = total + moved)
    }
}
