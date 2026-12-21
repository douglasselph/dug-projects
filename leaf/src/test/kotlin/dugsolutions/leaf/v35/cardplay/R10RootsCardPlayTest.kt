package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import dugsolutions.leaf.v35.player.decision.baseline.battle.RootsBBattlePriority
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.game.GameFeatures
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.CompostLifetimePriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.MulchPriority
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleUtilityPolicy
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.random.die.Die
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Roots B: the agreed human play for Root Double Down, Root Four More, Root Well and Root Kindred
 * (doc/policies/human-baseline/CARD_PLAY_GUIDE.md), with the real Human Baseline.
 * Battle hands are placed High, Mid, Low in order, for both players.
 */
class R10RootsCardPlayTest {

    companion object {
        private const val DOUBLE_DOWN = "Root_05_01"
        private const val FOUR_MORE = "Root_05_02"
        private const val ROOT_WELL = "Root_05_04"
        private const val KINDRED = "Root_07_04"
        private val SCORERS = HumanBaselineCardScorerRegistry()

        private fun d(sides: Int, value: Int): Die = FixedEffectDie(sides, value)
        private fun CardPlayTable.values(): List<String> = actor.dice.hand.map { "D${it.sides}=${it.value}" }
        private fun BattleMainAction.plantName(): String? = (this as? BattleMainAction.ActivatePlant)?.card?.card?.name

        private fun CardPlayTable.cultivationScore(id: String) =
            PlantActivationPriority.score(context(), plant(id), SCORERS, HumanBaselinePolicy())
    }

    // Root Double Down

    /**
     * Seed 5 of the card-play sweep found this: every die at its max and nothing to draw, with only the two
     * Compost and Mulch Round Effects as other Main Actions. Each of those costs more than it gains, so a Main
     * Action that gains nothing is the best choice (designer, 20 Dec 2026). The card-play test therefore accepts
     * a use that gains nothing when Draw was not available; this test guards the Round Effects it cannot see.
     */
    @Test
    fun `designer scenario - Cultivation, every die at its max and nothing to draw - Double Down for nothing beats a costly Round Effect`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(DOUBLE_DOWN)), hand = listOf(d(6, 6), d(4, 4), d(6, 6)),
            laterCultivationRounds = 4)
        val context = table.context()
        val power = HumanBaselinePolicy().normalPurchasingPower(context)
        val doubleDown = table.cultivationScore(DOUBLE_DOWN).total
        val mulch = MulchPriority.score(context, power).total
        val upgrade = CompostLifetimePriority.score(context, power).total
        assertEquals(BattleUtilityPolicy.ORIGIN, doubleDown, "Double Down gains nothing here")
        assertTrue(doubleDown > mulch, "Double Down $doubleDown vs Mulch $mulch")
        assertTrue(doubleDown > upgrade, "Double Down $doubleDown vs Upgrade $upgrade")
    }

    @Test
    fun `Double Down prefers the die that lands on its max and draws`() {
        // D6@3 and D20@3 both gain 3, but only the D6 reaches its max and draws.
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(DOUBLE_DOWN)), hand = listOf(d(20, 3), d(6, 3)),
            supply = listOf(d(10, 5)))
        table.resolve(DOUBLE_DOWN)
        assertEquals(listOf("D20=3", "D6=6", "D10=5"), table.values())
    }

    @Test
    fun `Double Down takes a big gain over a small gain with a draw`() {
        // D20@9 gains 9; D6@3 gains 3 plus one expected D10 draw (5.5).
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(DOUBLE_DOWN)), hand = listOf(d(6, 3), d(20, 9)),
            supply = listOf(d(10, 5)))
        table.resolve(DOUBLE_DOWN)
        assertEquals(listOf("D6=3", "D20=18"), table.values())
    }

    @Test
    fun `Double Down is held for a gain of one with no draw`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(DOUBLE_DOWN)), hand = listOf(d(20, 1), d(12, 1)))
        // R-12: Draw origin plus one pip, below the smallest Draw; no other Spent Plant, so no Refresh credit.
        val score = table.cultivationScore(DOUBLE_DOWN)
        assertTrue(score.total < CardCalibration.drawScore(4), "$score")
    }

    @Test
    fun `Double Down is held when every die is at its max and there is nothing to draw`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(DOUBLE_DOWN)), hand = listOf(d(6, 6), d(12, 12)))
        val score = table.cultivationScore(DOUBLE_DOWN)
        assertEquals(PipScale.ORIGIN, score.total, "$score")
    }

    @Test
    fun `Double Down in Battle doubles onto a max for the bonus draw`() {
        // All Strikes won; doubling the D6@5 reaches its max and draws.
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(DOUBLE_DOWN)),
            hand = listOf(d(8, 7), d(6, 5), d(12, 9)), opponentHand = listOf(d(8, 2), d(6, 1), d(4, 1)),
            supply = listOf(d(10, 5)))
        table.resolve(DOUBLE_DOWN)
        assertEquals(listOf("D8=7", "D6=6", "D12=9", "D10=5"), table.values())
    }

    @Test
    fun `designer scenario - Battle, a D20 showing 12 in a Strike already won and a D8 showing 3 in a tied Strike, nothing to draw - Double Down doubles the D8`() {
        // Designer, 20 Dec 2026 (found in a played game): in Battle the doubled die is judged by its effect on the
        // Strikes, not its pips. +8 on the D20 changes nothing; +3 on the D8 wins the tied Low Strike.
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(DOUBLE_DOWN)),
            hand = listOf(d(20, 20), d(20, 12), d(8, 3)), opponentHand = listOf(d(10, 5), d(10, 3), d(8, 3)))
        table.resolve(DOUBLE_DOWN)
        assertEquals(listOf("D20=20", "D20=12", "D8=6"), table.values())
    }

    @Test
    fun `designer scenario - Battle, every Strike Square already holds three dice - Double Down counts no bonus draw`() {
        // Designer, 20 Dec 2026 (found in a played game): the bonus die is drawn only when a Strike Square has
        // room for it, so a full grid gives Double Down its raise alone. Doubling the D4 showing 2 reaches its max.
        fun score(dice: Int, supply: List<Die>) = CardPlayTable(true, listOf(CardPlayTable.Graft(DOUBLE_DOWN)),
            hand = (listOf(d(4, 2)) + List(8) { d(20, 20) }).take(dice),
            opponentHand = listOf(d(4, 1), d(4, 1), d(4, 1)), supply = supply
        ).let { RootsBBattlePriority().doubleDownTarget(it.context(), EffectDieChoice(0, 4, 2))!!.total }
        assertEquals(score(9, emptyList()), score(9, listOf(d(10, 5))), "full grid: a die to draw adds nothing")
        assertTrue(score(8, listOf(d(10, 5))) > score(8, emptyList()), "room for one more die: the bonus draw counts")
    }

    // Root Four More

    @Test
    fun `Four More puts every Raise on the one Strike it can bring level`() {
        // Behind High 3 to 7; Mid and Low already won.
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(FOUR_MORE)),
            hand = listOf(d(8, 3), d(6, 2), d(12, 6)), opponentHand = listOf(d(8, 7), d(6, 1), d(4, 2)))
        table.resolve(FOUR_MORE)
        assertEquals(listOf("D8=7", "D6=2", "D12=6"), table.values())
    }

    @Test
    fun `Four More splits its Raises to win two Strikes and is chosen for it`() {
        // Behind Mid 2 to 4 and tied Low 5 to 5: Mid +3 and Low +1 win both.
        val table = CardPlayTable(true, listOf(CardPlayTable.Graft(FOUR_MORE)),
            hand = listOf(d(8, 8), d(6, 2), d(12, 5)), opponentHand = listOf(d(8, 2), d(6, 4), d(12, 5)))
        assertEquals(FOUR_MORE, table.battleChoice().plantName())
        table.resolve(FOUR_MORE)
        assertEquals(listOf("D8=8", "D6=5", "D12=6"), table.values())
    }

    // Root Kindred

    @Test
    fun `Kindred copies a high value onto a big die showing low`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(KINDRED)), hand = listOf(d(8, 8), d(20, 3), d(6, 2)))
        table.resolve(KINDRED)
        assertEquals(listOf("D8=8", "D20=8", "D6=2"), table.values())
    }

    @Test
    fun `Kindred is held when every copy would lower a die`() {
        // No die can show a higher value than it does: D8@7, D6@5, D4@3.
        val cultivation = CardPlayTable(false, listOf(CardPlayTable.Graft(KINDRED)), hand = listOf(d(8, 7), d(6, 5), d(4, 3)))
        val score = SCORERS.forPlant(cultivation.plant(KINDRED).card).playScore(cultivation.context(), CardPhase.CULTIVATION, KINDRED)
        assertTrue(score.adjustments.any { it.reason == "No copy raises a die" }, "$score")

        val battle = CardPlayTable(true, listOf(CardPlayTable.Graft(KINDRED)),
            hand = listOf(d(8, 7), d(6, 5), d(12, 9)), opponentHand = listOf(d(8, 2), d(6, 1), d(4, 1)))
        assertNotEquals(KINDRED, battle.battleChoice().plantName())
    }

    // Root Well

    private fun rootWellTable(features: GameFeatures? = null) = CardPlayTable(false,
        listOf(CardPlayTable.Graft(ROOT_WELL), CardPlayTable.Graft("Root_07_01", ready = false), CardPlayTable.Graft("Root_09_03", ready = false)),
        hand = listOf(d(8, 5), d(6, 4)), laterCultivationRounds = 1, features = features)

    @Test
    fun `Root Well refreshes valuable spent Plants at once, readying itself, and the loop is bounded`() {
        val table = rootWellTable()
        val score = table.cultivationScore(ROOT_WELL)
        assertTrue(score.adjustments.none { it.reason == "Hold for Battle" }, "Root Well comes back Ready: $score")

        table.buildChoice() // runs the whole Build step
        val entries = table.game.chronicle.entries
        val wells = entries.count { it is GameEntry.EffectResolved && it.playerId == table.actor.id && it.sourceName == ROOT_WELL }
        val refreshes = entries.count { it is GameEntry.SupportAction && it.playerId == table.actor.id && it.action == SupportActionKind.WATER_REFRESH }
        assertTrue(wells >= 1 && refreshes >= 1, "wells=$wells refreshes=$refreshes")
        // Exploit guard: every Refresh is paid for by a Root Well activation (one Main Action and one Grove Water each).
        assertTrue(refreshes <= wells && wells <= 2, "wells=$wells refreshes=$refreshes")
    }

    @Test
    fun `with same-round Water switched off Root Well has no Water to spend`() {
        val table = rootWellTable(GameFeatures.of(GameMode.FULL).copy(rootWellWaterSameRound = false))
        val score = table.cultivationScore(ROOT_WELL)
        assertTrue(score.adjustments.any { it.reason == "No Water to spend this round" }, "$score")
    }
}
