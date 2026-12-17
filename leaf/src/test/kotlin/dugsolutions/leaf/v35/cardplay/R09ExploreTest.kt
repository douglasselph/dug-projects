package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import org.junit.jupiter.api.Test

/** Temporary R-09 exploration; deleted before the change is finished. */
class R09ExploreTest {
    private fun d(s: Int, v: Int) = FixedEffectDie(s, v)
    private fun h(t: CardPlayTable) = t.actor.dice.hand.map { "D${it.sides}=${it.value}" }
    private fun score(t: CardPlayTable, id: String) = HumanBaselineCardScorerRegistry().forPlant(t.plant(id).card).playScore(t.context(), if (t.battle) CardPhase.BATTLE else CardPhase.CULTIVATION, t.plant(id).card.name).let { "${it.total} ${it.adjustments.map { a -> a.reason + ":" + a.amount }}" }

    @Test fun explore() {
        val hands = listOf(
            { listOf(d(8, 3), d(6, 2), d(12, 6)) },
            { listOf(d(20, 9), d(12, 7), d(4, 1)) },
            { listOf(d(8, 7), d(6, 5), d(4, 3)) },
            { listOf(d(10, 4), d(6, 3), d(20, 3)) },
            { listOf(d(12, 2), d(8, 8), d(20, 15)) })
        for (id in listOf("Root_05_01", "Root_05_02", "Root_07_04")) for (battle in listOf(false, true)) for (hand in hands) {
            val t = CardPlayTable(battle, listOf(CardPlayTable.Graft(id)), hand = hand(), supply = listOf(d(10, 1), d(12, 1)))
            val before = h(t); val sc = score(t, id)
            val choice = if (battle) t.battleChoice().let { (it as? BattleMainAction.ActivatePlant)?.card?.card?.name ?: it.toString() } else ""
            t.resolve(id)
            println("EXPLORE $id battle=$battle $before -> ${h(t)} score=$sc battleChoice=$choice")
        }
    }
}
