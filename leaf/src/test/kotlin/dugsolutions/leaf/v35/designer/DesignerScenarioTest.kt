package dugsolutions.leaf.v35.designer

import dugsolutions.leaf.v35.cardplay.CardPlayTable
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.CultivationSupportPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.DrawPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.SunlightTokenPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.MulchView
import dugsolutions.leaf.v35.player.decision.context.PlantStackView
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.tokens.Token
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.test.assertTrue

/**
 * Designer scenarios (mandate, 17 Dec 2026): each Human Baseline weight in
 * `data/ai/human-baseline-pip-equivalents.properties` is set from the designer's answer to a concrete
 * choice, and each such answer is codified here as a test named "designer scenario: ...". The test sets
 * up the position with the weights in force and confirms the Human Baseline makes the designer's choice.
 * Scores compared are the ones the Cultivation strategy compares (Draw, Plant activation, Support, Done).
 */
class DesignerScenarioTest {
    companion object {
        private val POLICY = HumanBaselinePolicy()
        private val SCORERS = HumanBaselineCardScorerRegistry()

        private const val KINDRED = "Root_07_04"
        private const val FOUR_MORE = "Root_05_02"
        private const val AWAKENING = "Root_07_01"
        private const val ROOT_CAUSE = "Root_09_02"

        private val MID_GAME = DecisionContext.EMPTY.progress.copy(cultivationRoundsRemaining = 3, isFinalCultivationRound = false)

        /** A Cultivation position with no Buy cost in reach unless [costs] are given. */
        private fun position(
            hand: List<DieView> = emptyList(),
            supply: List<Int> = emptyList(),
            costs: List<Int> = emptyList(),
            water: Int = 0,
            mulch: List<MulchView> = emptyList(),
            sunlight: Int = 0,
            creature: List<CreatureCardView> = emptyList(),
            progress: dugsolutions.leaf.v35.player.decision.context.GameProgressView = MID_GAME
        ): DecisionContext {
            val base = DecisionContext.EMPTY
            return base.copy(
                phase = RoundCardType.CULTIVATION,
                progress = progress,
                grove = base.grove.copy(plantStacks = costs.map { stack(it) }),
                self = base.self.copy(board = base.self.board.copy(
                    hand = hand,
                    supply = supply.mapIndexed { i, sides -> DieView(i, sides, 1) },
                    water = water, mulch = mulch, sunlight = sunlight, creature = creature
                ))
            )
        }

        private fun stack(cost: Int) = PlantStackView("Flower_$cost", "A wanted Flower", PlantType.FLOWER, cost,
            GameEffect.GAIN_ONE_VP, PlantScoringRule.Fixed(1), 1)

        private fun die(index: Int, sides: Int, value: Int) = DieView(index, sides, value)

        private fun draw(context: DecisionContext) = DrawPriority.score(context, POLICY.normalPurchasingPower(context)).total

        /** An on-scale card effect, scored from the Draw origin. */
        private fun effect(context: DecisionContext, effect: GameEffect) = CardScoringHelpers.playScore(
            context, CardPhase.CULTIVATION, effect, "scenario", PipScale.ORIGIN, POLICY.normalPurchasingPower(context)
        ).total

        private fun support(context: DecisionContext, action: SupportAction) =
            CultivationSupportPriority.score(context, action, SCORERS, POLICY).total

        private fun done(context: DecisionContext) = POLICY.cultivationDoneScore(context)

        private fun plant(table: CardPlayTable, id: String, context: DecisionContext = table.context()) =
            PlantActivationPriority.score(context, table.plant(id), SCORERS, POLICY).total

        private fun battleNext(context: DecisionContext) =
            context.copy(progress = context.progress.copy(upcomingRoundTypes = listOf(RoundCardType.BATTLE)))

        private fun spentPlant(id: Int, faceUp: Boolean) = CreatureCardView(
            CreatureCardId(id), "Root_05_02", "Root Four More", PlantType.ROOT, 5, GameEffect.DISTRIBUTE_FOUR_RAISES,
            PlantScoringRule.Fixed(1), CreatureSide.LEFT, CreaturePosition(-1, id),
            if (faceUp) CreatureCard.Facing.FACE_UP else CreatureCard.Facing.FACE_DOWN, true
        )

        private fun d(sides: Int, value: Int) = FixedEffectDie(sides, value)
    }

    /** Weight `vp`, `vp.last_cultivation_round`. One die showing 1 makes the effect worth exactly 1 VP. */
    @Nested
    inner class `1 VP` {
        @Test
        fun `designer scenario - mid-game, 1 VP beats a D6 Draw`() {
            val context = position(hand = listOf(die(0, 8, 1)), supply = listOf(6))
            val vp = effect(context, GameEffect.GAIN_VP_PER_ONE_SHOWING)
            assertTrue(vp > draw(context), "1 VP $vp vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - mid-game, a D10 Draw is about even with 1 VP and narrowly wins`() {
            val context = position(hand = listOf(die(0, 8, 1)), supply = listOf(10))
            val vp = effect(context, GameEffect.GAIN_VP_PER_ONE_SHOWING)
            assertTrue(draw(context) > vp, "D10 Draw ${draw(context)} vs 1 VP $vp")
            assertTrue(draw(context) - vp <= PipScale.POINTS_PER_PIP, "about even: within one pip")
        }

        @Test
        fun `designer scenario - last Cultivation round, 1 VP beats any Draw, even a D20`() {
            val last = MID_GAME.copy(cultivationRoundsRemaining = 0, isFinalCultivationRound = true)
            val context = position(hand = listOf(die(0, 8, 1)), supply = listOf(20), progress = last)
            val vp = effect(context, GameEffect.GAIN_VP_PER_ONE_SHOWING)
            assertTrue(vp > draw(context), "1 VP $vp vs D20 Draw ${draw(context)}")
        }
    }

    /** Weight `buy.new_cost_reached`. A sure +2 is Raise all dice +2 on a single die. */
    @Nested
    inner class `Reaching a new Buy cost` {
        @Test
        fun `designer scenario - at 12 with a 14 Flower, a D6 Draw beats a sure +2`() {
            val context = position(hand = listOf(die(0, 20, 12)), supply = listOf(6), costs = listOf(14, 17))
            val sure = effect(context, GameEffect.RAISE_ALL_DICE_PLUS_2)
            assertTrue(draw(context) > sure, "D6 Draw ${draw(context)} vs sure +2 $sure")
        }

        @Test
        fun `designer scenario - at 12 with a 14 Flower, a sure +2 beats a D4 Draw`() {
            val context = position(hand = listOf(die(0, 20, 12)), supply = listOf(4), costs = listOf(14, 17))
            val sure = effect(context, GameEffect.RAISE_ALL_DICE_PLUS_2)
            assertTrue(sure > draw(context), "sure +2 $sure vs D4 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - at 15 with a 17 Flower, a sure +2 beats a D4 Draw`() {
            val context = position(hand = listOf(die(0, 20, 15)), supply = listOf(4), costs = listOf(14, 17))
            val sure = effect(context, GameEffect.RAISE_ALL_DICE_PLUS_2)
            assertTrue(sure > draw(context), "sure +2 $sure vs D4 Draw ${draw(context)}")
        }
    }

    /** Weights `water`, `water.last`. After both Main Actions a Support must beat Done. */
    @Nested
    inner class Water {
        private fun reroll(sides: Int, value: Int, water: Int): Pair<Int, Int> {
            val context = position(hand = listOf(die(0, sides, value)), water = water)
            return support(context, SupportAction.UseWaterReroll(HandDieChoice(0, sides, value))) to done(context)
        }

        @Test
        fun `designer scenario - with 2 Water, a D8 showing 2 is not rerolled`() {
            val (reroll, done) = reroll(8, 2, water = 2)
            assertTrue(reroll < done, "reroll $reroll vs Done $done")
        }

        @Test
        fun `designer scenario - with 2 Water, a D20 showing 3 is rerolled`() {
            val (reroll, done) = reroll(20, 3, water = 2)
            assertTrue(reroll > done, "reroll $reroll vs Done $done")
        }

        @Test
        fun `designer scenario - with the last Water, a D20 showing 3 is kept but a D20 showing 2 is rerolled`() {
            val (three, done) = reroll(20, 3, water = 1)
            assertTrue(three < done, "D20@3 reroll $three vs Done $done")
            val (two, _) = reroll(20, 2, water = 1)
            assertTrue(two > done, "D20@2 reroll $two vs Done $done")
        }
    }

    /** Weight `mulch.battle_premium`. */
    @Test
    fun `designer scenario - after both Main Actions, a Mulch storing a D8 is kept for Battle`() {
        val context = position(mulch = listOf(MulchView(0, DieSides.D8, false)))
        val use = support(context, SupportAction.UseMulch(Token.MULCH(DieSides.D8)))
        assertTrue(use < done(context), "use Mulch $use vs Done ${done(context)}")
    }

    /** Weights `butterfly`, `butterfly.refresh_due`. A D10 showing 3 gains 2.8 on a keep-the-better reroll. */
    @Nested
    inner class Butterflies {
        private val action = SupportAction.UseButterfly(Butterfly.entries.first(), HandDieChoice(0, 10, 3))

        @Test
        fun `designer scenario - mid-cycle, a Butterfly is kept rather than spent on a D10 showing 3`() {
            val context = position(hand = listOf(die(0, 10, 3)), creature = listOf(spentPlant(1, faceUp = true)))
            assertTrue(support(context, action) < done(context), "${support(context, action)} vs Done ${done(context)}")
        }

        @Test
        fun `designer scenario - with a Refresh due at Cleanup, the Butterfly is used on a D10 showing 3`() {
            val context = position(hand = listOf(die(0, 10, 3)), creature = listOf(spentPlant(1, faceUp = false)))
            assertTrue(support(context, action) > done(context), "${support(context, action)} vs Done ${done(context)}")
        }
    }

    /** Weights `sunlight`, `sunlight.per_held`. Battle is two rounds away. */
    @Nested
    inner class Sunlight {
        private val twoAway = MID_GAME.copy(battleRoundsRemaining = 2,
            upcomingRoundTypes = listOf(RoundCardType.CULTIVATION, RoundCardType.BATTLE))

        @Test
        fun `designer scenario - holding no Sunlight, a Sunlight token beats a D6 Draw`() {
            val context = position(supply = listOf(6), progress = twoAway)
            val token = SunlightTokenPriority.score(context).total
            assertTrue(token > draw(context), "Sunlight $token vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - holding one Sunlight, a second still beats a D6 Draw`() {
            val context = position(supply = listOf(6), sunlight = 1, progress = twoAway)
            val token = SunlightTokenPriority.score(context).total
            assertTrue(token > draw(context), "second Sunlight $token vs D6 Draw ${draw(context)}")
        }
    }

    /** Weights `refresh.last_ready`, `refresh.restored_max`. Kindred copies the 4 onto the D6 showing 3: +1 pip. */
    @Nested
    inner class Refresh {
        private fun table() = CardPlayTable(false,
            listOf(CardPlayTable.Graft(FOUR_MORE, ready = false), CardPlayTable.Graft(KINDRED),
                CardPlayTable.Graft(ROOT_CAUSE, ready = false)),
            hand = listOf(d(6, 3), d(8, 4)), supply = listOf(d(6, 1)), laterCultivationRounds = 2)

        @Test
        fun `designer scenario - a +1 Root Kindred as the last Ready Plant beats a D6 Draw, bringing two Spent Plants back`() {
            val table = table()
            val context = table.context()
            assertTrue(plant(table, KINDRED, context) > draw(context), "Kindred ${plant(table, KINDRED, context)} vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - with Battle next, the last-Ready Kindred wins by at least as much`() {
            val table = table()
            val now = table.context()
            val battle = battleNext(now)
            assertTrue(plant(table, KINDRED, battle) > draw(battle), "Kindred ${plant(table, KINDRED, battle)} vs D6 Draw ${draw(battle)}")
            assertTrue(plant(table, KINDRED, battle) - draw(battle) >= plant(table, KINDRED, now) - draw(now))
        }
    }

    /** Weight `hold_for_battle.max`. */
    @Test
    fun `designer scenario - Battle next, Draw a D6 rather than spend Root Four More for +4`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(FOUR_MORE), CardPlayTable.Graft(ROOT_CAUSE)),
            hand = listOf(d(8, 1), d(6, 2)), supply = listOf(d(6, 1)), laterCultivationRounds = 2)
        val battle = battleNext(table.context())
        assertTrue(draw(battle) > plant(table, FOUR_MORE, battle), "D6 Draw ${draw(battle)} vs Four More ${plant(table, FOUR_MORE, battle)}")
    }

    /** Weights `upgrade.*`. Root Awakening upgrades the D4 showing 2 to a D6 for good: +1.5 pips now. */
    @Test
    fun `designer scenario - mid-game with small dice, a lasting upgrade gaining 1_5 now beats a D4 Draw`() {
        val table = CardPlayTable(false, listOf(CardPlayTable.Graft(AWAKENING)),
            hand = listOf(d(4, 2), d(6, 5), d(4, 3)), supply = listOf(d(4, 1)), laterCultivationRounds = 4)
        val context = table.context()
        assertTrue(plant(table, AWAKENING, context) > draw(context), "Awakening ${plant(table, AWAKENING, context)} vs D4 Draw ${draw(context)}")
    }
}
