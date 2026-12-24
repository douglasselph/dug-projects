package dugsolutions.leaf.v35.designer

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.cardplay.CardPlayTable
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.player.decision.baseline.battle.VinesBBattlePriority
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleMainPriority
import dugsolutions.leaf.v35.player.decision.baseline.card.CardCalibration
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.CultivationSupportPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.DrawPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.PlantActivationPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.SunlightTokenPriority
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.context.MulchView
import dugsolutions.leaf.v35.player.decision.context.OpponentView
import dugsolutions.leaf.v35.player.decision.context.PlantStackView
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.tokens.Token
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleRoundEffectPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.MulchPriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.WaterPriority
import dugsolutions.leaf.v35.player.decision.baseline.buy.HumanBaselineBuyPlanner
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseScoreModifier
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseWorth
import dugsolutions.leaf.v35.player.decision.baseline.scoring.CloseCallChooser
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import kotlin.math.abs
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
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
        private const val RECALL = "Root_09_04"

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

    /**
     * Weight `shift.ready_later_share`. Shift Happens as the last Main Action: the Plant it readies waits
     * for a later round. Compared with a plain D6 Draw (3.5 pips, no new Buy cost in reach).
     */
    @Nested
    inner class ShiftReadyLater {
        private val shift = "Vine_07_01"
        private val onARoll = "Root_05_03"
        private val d6Draw = CardCalibration.drawScore(6)

        private fun table(target: String, hand: List<FixedEffectDie>, ready: Boolean = false, others: List<CardPlayTable.Graft> = emptyList()) =
            CardPlayTable(false, others + listOf(CardPlayTable.Graft(target, ready = ready), CardPlayTable.Graft(shift)),
                hand = hand, laterCultivationRounds = 2)

        @Test
        fun `designer scenario - Battle next, readying Root Four More for +4 is a toss-up with a D6 Draw`() {
            val table = table(FOUR_MORE, listOf(d(8, 1), d(6, 2)))
            val shiftScore = plant(table, shift, battleNext(table.context()))
            assertTrue(kotlin.math.abs(shiftScore - d6Draw) <= PipScale.POINTS_PER_PIP, "Shift $shiftScore vs D6 Draw $d6Draw")
        }

        @Test
        fun `designer scenario - Cultivation next, do not bother readying Root Four More`() {
            val table = table(FOUR_MORE, listOf(d(8, 1), d(6, 2)))
            assertTrue(plant(table, shift) <= d6Draw, "Shift ${plant(table, shift)} vs D6 Draw $d6Draw")
        }

        @Test
        fun `designer scenario - readying a weak Root on a Roll loses to a D6 Draw`() {
            val table = table(onARoll, listOf(d(6, 2), d(8, 6)))
            assertTrue(plant(table, shift) < d6Draw, "Shift ${plant(table, shift)} vs D6 Draw $d6Draw")
        }

        @Test
        fun `designer scenario - readying a strong card such as Root Cause beats a D6 Draw`() {
            val table = table(ROOT_CAUSE, listOf(d(20, 2), d(6, 5)))
            assertTrue(plant(table, shift) > d6Draw, "Shift ${plant(table, shift)} vs D6 Draw $d6Draw")
        }

        @Test
        fun `designer scenario - Shift Happens burns the last other Ready Plant so every Plant Refreshes`() {
            // Root Cause gains nothing on D8@8 / D6@6; flipping Four More down makes every Plant Spent.
            val table = table(ROOT_CAUSE, listOf(d(8, 8), d(6, 6)), others = listOf(CardPlayTable.Graft(FOUR_MORE)))
            table.resolve(shift)
            assertTrue(!table.plant(FOUR_MORE).isFaceUp && !table.plant(ROOT_CAUSE).isFaceUp)
        }
    }

    /**
     * Weight `vp` in Battle: a VP gained outside a Strike is worth `vp` points, at 1 point per pip of Strike
     * margin. Vine Yield's +1 VP (Middle shows a 1) against Root Four More's +4 in Raises.
     * Battle hands are placed Top, Middle, Bottom in order.
     */
    @Nested
    inner class BattleVp {
        private val vineYield = "Vine_07_04"

        private fun scores(hand: List<FixedEffectDie>, opponent: List<FixedEffectDie>): Pair<Int, Int> {
            val table = CardPlayTable(true, listOf(CardPlayTable.Graft(vineYield), CardPlayTable.Graft(FOUR_MORE)),
                hand = hand, opponentHand = opponent)
            val activations = table.legalBattleMains().filterIsInstance<BattleMainAction.ActivatePlant>()
            fun score(id: String) = BattleMainPriority.score(table.context(), table.round,
                activations.first { it.card.card.name == id }).total
            return score(vineYield) to score(FOUR_MORE)
        }

        @Test
        fun `designer scenario - every Strike decided, +1 VP beats a +4 Raise that changes no outcome`() {
            val (vp, raise) = scores(listOf(d(8, 8), d(6, 1), d(4, 4)), listOf(d(8, 2), d(20, 20), d(20, 19)))
            assertTrue(vp > raise, "Vine Yield $vp vs Four More $raise")
        }

        @Test
        fun `designer scenario - winning a Strike by 2, a Raise that makes the win safe beats +1 VP`() {
            val (vp, raise) = scores(listOf(d(8, 5), d(6, 1), d(4, 4)), listOf(d(8, 3), d(20, 20), d(20, 19)))
            assertTrue(raise > vp, "Vine Yield $vp vs Four More $raise")
        }

        @Test
        fun `designer scenario - losing a Strike by 3, a Raise that ties it beats +1 VP`() {
            val (vp, raise) = scores(listOf(d(8, 5), d(6, 1), d(4, 4)), listOf(d(12, 8), d(20, 20), d(20, 19)))
            assertTrue(raise > vp, "Vine Yield $vp vs Four More $raise")
        }
    }

    /**
     * Sapping Snapdragon in the last Battle, first Main at the Top Strike (designer, 23 Dec 2026): both parts, the Raise
     * and the cut to an opponent's die, are worth what they do to the Strikes. Positions from real Human Baseline games.
     */
    @Nested
    inner class SappingSnapdragonBattle {
        private val snapdragon = "Flower_11_03"
        private val limit = "Vine_11_04"
        private val behold = "Vine_09_01"

        @Test
        fun `designer scenario - four Vines, a sure cut from 14 to 6 that wins Top comes before drawing a D20`() {
            val table = CardPlayTable(true,
                listOf(CardPlayTable.Graft(limit, ready = false), CardPlayTable.Graft(behold, ready = false),
                    CardPlayTable.Graft("Vine_07_04", ready = false), CardPlayTable.Graft(limit, ready = false),
                    CardPlayTable.Graft(snapdragon)),
                // The opponent's Bottom was two D20s totalling 13; one die showing 13 stands for them.
                hand = listOf(d(8, 8), d(8, 3), d(8, 3)), supply = listOf(d(20, 10), d(20, 10)),
                opponentHand = listOf(d(20, 14), d(20, 13), d(20, 13)))
            assertEquals(snapdragon, (table.battleChoice() as? BattleMainAction.ActivatePlant)?.card?.card?.name)
            table.resolve(snapdragon)
            val top = checkNotNull(table.state).grid.square(table.opponent.id, StrikeRow.TOP).dice.single()
            assertEquals(6, top.value)
        }

        @Test
        fun `designer decision - a Battle Draw is worth its chance of winning a Strike, not its average roll`() {
            // Designer, 23 Dec 2026. Only Top can be won: from 8, a D20 needs 7 or more against 14, but only 2 or more against 9.
            fun draw(opponentTop: Int): Int {
                val table = CardPlayTable(true, listOf(CardPlayTable.Graft(FOUR_MORE)), hand = listOf(d(8, 8), d(8, 1), d(8, 1)),
                    supply = listOf(d(20, 10)), opponentHand = listOf(d(20, opponentTop), d(100, 90), d(100, 90)))
                return BattleMainPriority.score(table.context(), table.round, BattleMainAction.Draw).total
            }
            assertTrue(draw(9) - draw(14) > 50, "2 or more ${draw(9)}, 7 or more ${draw(14)}")
        }

        @Test
        fun `designer scenario - three Vines, winning a Strike outright comes before upgrading a die with Root Awakening`() {
            val table = CardPlayTable(true,
                listOf(CardPlayTable.Graft(AWAKENING), CardPlayTable.Graft(limit, ready = false),
                    CardPlayTable.Graft(behold, ready = false), CardPlayTable.Graft("Vine_07_04", ready = false),
                    CardPlayTable.Graft(snapdragon)),
                hand = listOf(d(20, 18), d(8, 8), d(4, 4)), opponentHand = listOf(d(20, 16), d(10, 8), d(6, 6)))
            assertEquals(snapdragon, (table.battleChoice() as? BattleMainAction.ActivatePlant)?.card?.card?.name)
            table.resolve(snapdragon)
            // The designer did not say which die to cut; either choice must win its Strike.
            val grid = checkNotNull(table.state).grid
            val won = StrikeRow.entries.count { row ->
                grid.square(table.actor.id, row).dice.sumOf { it.value } > grid.square(table.opponent.id, row).dice.sumOf { it.value }
            }
            assertEquals(2, won)
        }
    }

    /**
     * Vine and Dine: the paid critter goes to the Grove, so it costs its one-shot Raise (Worm 1, Bee 2 pips).
     * No new weight; these confirm the measure. Mid-game, second Main Action, against a D6 Draw.
     */
    @Nested
    inner class VineAndDineCritter {
        private val vineAndDine = "Vine_09_04"

        /** With [keep], Root Kindred is Ready and Root Cause Spent, so spending Vine and Dine leaves it Spent for Battle. */
        private fun table(worms: Int, bees: Int, later: Int, keep: Boolean = false) =
            CardPlayTable(false,
                (if (keep) listOf(CardPlayTable.Graft(KINDRED), CardPlayTable.Graft(ROOT_CAUSE, ready = false)) else emptyList()) +
                    CardPlayTable.Graft(vineAndDine), hand = listOf(d(10, 3), d(6, 5)),
                supply = listOf(d(6, 1)), laterCultivationRounds = later).also { t ->
                repeat(worms) { t.actor.critters.add(Critter.WORM) }
                repeat(bees) { t.actor.critters.add(Critter.BEE) }
            }

        @Test
        fun `designer scenario - holding 2 Worms, pay a Worm for +5 rather than Draw a D6`() {
            val table = table(worms = 2, bees = 0, later = 3)
            val context = table.context()
            assertTrue(plant(table, vineAndDine, context) > draw(context), "Vine and Dine ${plant(table, vineAndDine, context)} vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - paying the only Bee for +5 loses to a D6 Draw`() {
            val table = table(worms = 0, bees = 1, later = 3)
            val context = table.context()
            assertTrue(draw(context) > plant(table, vineAndDine, context), "Vine and Dine ${plant(table, vineAndDine, context)} vs D6 Draw ${draw(context)}")
        }

        @Test
        // Needs the full hold-for-Battle cap for on-scale cards (designer, 17 Dec).
        fun `designer scenario - last Cultivation round with Battle next, Draw a D6 and save the +5 for Battle`() {
            // Both reach the same new Buy cost, so the +5 buys nothing the Draw would not.
            val table = table(worms = 2, bees = 0, later = 0, keep = true)
            val context = battleNext(table.context())
            assertTrue(draw(context) > plant(table, vineAndDine, context), "Vine and Dine ${plant(table, vineAndDine, context)} vs D6 Draw ${draw(context)}")
        }
    }

    /**
     * Weight `hold_for_battle.max` and the two-rounds-away share (0). A cost-11 Vine must activate a Ready
     * Root, so the chain spends two cards; with Battle next each carries the hold cost. Root Kindred stays
     * Ready and Root Cause Spent, so the chain does not Refresh the Creature.
     */
    @Nested
    inner class VineRootChainHold {
        private val riseAndVine = "Vine_11_03"
        private val vinesTheLimit = "Vine_11_04"

        private fun table(vine: String, hand: List<FixedEffectDie>) =
            CardPlayTable(false, listOf(CardPlayTable.Graft(vine), CardPlayTable.Graft(FOUR_MORE),
                CardPlayTable.Graft(KINDRED), CardPlayTable.Graft(ROOT_CAUSE, ready = false)),
                hand = hand, supply = listOf(d(6, 1)), laterCultivationRounds = 2)

        @Test
        fun `designer scenario - Battle next, Draw a D6 rather than Rise and Vine's +4 chained into Root Four More's +4`() {
            val table = table(riseAndVine, listOf(d(10, 3), d(8, 2)))
            val context = battleNext(table.context())
            assertTrue(draw(context) > plant(table, riseAndVine, context), "Rise and Vine ${plant(table, riseAndVine, context)} vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - Battle two rounds away, Rise and Vine chained into Root Four More beats a D6 Draw`() {
            val table = table(riseAndVine, listOf(d(10, 3), d(8, 2)))
            val context = twoAway(table.context())
            assertTrue(plant(table, riseAndVine, context) > draw(context), "Rise and Vine ${plant(table, riseAndVine, context)} vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - Battle next, Draw a D6 rather than max a D12 showing 2 and chain Root Four More`() {
            val table = table(vinesTheLimit, listOf(d(12, 2), d(8, 2)))
            val context = battleNext(table.context())
            assertTrue(draw(context) > plant(table, vinesTheLimit, context), "Vine's the Limit ${plant(table, vinesTheLimit, context)} vs D6 Draw ${draw(context)}")
        }

        private fun twoAway(context: DecisionContext) = context.copy(progress = context.progress.copy(
            upcomingRoundTypes = listOf(RoundCardType.CULTIVATION, RoundCardType.BATTLE)))
    }

    /**
     * Alluring Nectar (no new weight): a Butterfly is worth `butterfly` plus `vp` per Nectar grafted; a steal
     * also takes `deny.share` of the owner's worth. In Battle the Butterfly gained is what counts.
     */
    @Nested
    inner class AlluringNectarButterfly {
        private val nectar = "Flower_11_01"

        /** A Spent Low & Behold carries the Flower. Grove keeps every Butterfly but GREEN, which the opponent holds Ready. */
        private fun table(battle: Boolean, hand: List<FixedEffectDie>, opponentHand: List<FixedEffectDie> = emptyList(),
                          ownFaceDown: Int = 0) =
            CardPlayTable(battle, listOf(CardPlayTable.Graft(FOUR_MORE), CardPlayTable.Graft("Vine_09_01", ready = false), CardPlayTable.Graft(nectar)),
                hand = hand, opponentHand = opponentHand, supply = listOf(d(6, 1)), laterCultivationRounds = 3).also { t ->
                val grove = t.game.grove.butterflies
                Butterfly.entries.filter { it !in grove.all }.forEach { grove.add(it) }
                grove.remove(Butterfly.GREEN); t.opponent.butterflies.add(Butterfly.GREEN)
                Butterfly.entries.filter { it != Butterfly.GREEN }.take(ownFaceDown).forEach {
                    grove.remove(it); t.actor.butterflies.add(it); t.actor.butterflies.faceDown(it)
                }
            }

        @Test
        fun `designer scenario - Nectar steals the opponent's Butterfly rather than take one from the Grove`() {
            val table = table(false, listOf(d(10, 3), d(6, 5)))
            table.resolve(nectar)
            assertTrue(Butterfly.GREEN in table.actor.butterflies.all && table.opponent.butterflies.all.isEmpty(),
                "mine ${table.actor.butterflies.all}, theirs ${table.opponent.butterflies.all}")
        }

        @Test
        fun `designer scenario - mid-game, holding no Butterfly, Nectar beats a D6 Draw`() {
            val table = table(false, listOf(d(10, 3), d(6, 5)))
            val context = table.context()
            assertTrue(plant(table, nectar, context) > draw(context), "Nectar ${plant(table, nectar, context)} vs D6 Draw ${draw(context)}")
        }

        private fun battle(hand: List<FixedEffectDie>, opponent: List<FixedEffectDie>): Pair<Int, Int> {
            val table = table(true, hand, opponent, ownFaceDown = 2)
            val activations = table.legalBattleMains().filterIsInstance<BattleMainAction.ActivatePlant>()
            fun score(id: String) = BattleMainPriority.score(table.context(), table.round,
                activations.first { it.card.card.name == id }).total
            return score(nectar) to score(FOUR_MORE)
        }

        @Test
        fun `designer scenario - every Strike decided, holding 2 Butterflies, Nectar's Butterfly beats a +4 that changes nothing`() {
            val (nectarScore, raise) = battle(listOf(d(8, 8), d(6, 1), d(4, 4)), listOf(d(8, 2), d(20, 20), d(20, 19)))
            assertTrue(nectarScore > raise, "Nectar $nectarScore vs Four More $raise")
        }

        @Test
        fun `designer scenario - losing a Strike by 3, a +4 that ties it beats Nectar`() {
            val (nectarScore, raise) = battle(listOf(d(8, 5), d(6, 1), d(4, 4)), listOf(d(12, 8), d(20, 20), d(20, 19)))
            assertTrue(raise > nectarScore, "Nectar $nectarScore vs Four More $raise")
        }
    }

    /**
     * Petal To Die 4 (no new weight): the D4 drawn now, `vp` per Petal grafted, the lasting D4 ignored.
     * Bee-loved Bloom (no new weight): the Bee kept is worth its +2; the +2 per Bee this round counts only when
     * spending the Bees now reaches a higher cost, else the Bloom is held (designer: "saving that nice +8 is no joke").
     */
    @Nested
    inner class FlowersBPetalAndBees {
        private val petal = "Flower_14_04"
        private val beeLoved = "Flower_14_01"

        /** A Spent Low & Behold carries the Flower. */
        private fun table(flower: String) =
            CardPlayTable(false, listOf(CardPlayTable.Graft("Vine_09_01", ready = false), CardPlayTable.Graft(flower)),
                hand = listOf(d(10, 3), d(6, 5)), supply = listOf(d(6, 1)), laterCultivationRounds = 3)

        @Test
        fun `designer scenario - mid-game, Petal To Die 4 beats a D6 Draw`() {
            // The Grove's D4 space starts empty; one has been returned to it.
            val table = table(petal).also { it.game.grove.graftBed.returnD4() }
            val context = table.context()
            assertTrue(plant(table, petal, context) > draw(context), "Petal ${plant(table, petal, context)} vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - Bee-loved Bloom steals the opponent's Bee rather than take one from the Grove`() {
            val table = table(beeLoved).also { it.game.grove.critters.add(Critter.BEE); it.opponent.critters.add(Critter.BEE) }
            table.resolve(beeLoved)
            assertTrue(table.actor.critters.count(Critter.BEE) == 1 && table.opponent.critters.count(Critter.BEE) == 0,
                "mine ${table.actor.critters.count(Critter.BEE)}, theirs ${table.opponent.critters.count(Critter.BEE)}")
        }

        /** Hand 8 plus one held Bee at 2 is 10; the Bloom makes both Bees worth 4, for 16. */
        private fun bees(costs: List<Int>): DecisionContext {
            val base = position(hand = listOf(die(0, 10, 3), die(1, 6, 5)), supply = listOf(6), costs = costs)
            return base.copy(grove = base.grove.copy(bees = 1), self = base.self.copy(board = base.self.board.copy(bees = 1)))
        }

        @Test
        fun `designer scenario - holding 1 Bee, Bee-loved Bloom beats a D6 Draw when the boosted Bees reach a higher cost`() {
            val context = bees(listOf(10, 16))
            val bloom = effect(context, GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT)
            assertTrue(bloom > draw(context), "Bee-loved Bloom $bloom vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - holding 1 Bee, a D6 Draw beats Bee-loved Bloom when the boosted Bees reach no new cost`() {
            val context = bees(listOf(10, 20))
            val bloom = effect(context, GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT)
            assertTrue(draw(context) > bloom, "Bee-loved Bloom $bloom vs D6 Draw ${draw(context)}")
        }
    }

    /**
     * Flowers C (no new weight): the chained Vine is worth its gain now less its hold-for-Battle cost; O Edelweiss
     * readies a Spent card and plays it with its two choices; Forget-Me-Not's Discard die counts as a Draw of its size.
     */
    @Nested
    inner class FlowersCChains {
        private val queen = "Flower_17_04"
        private val edelweiss = "Flower_17_03"
        private val forgetMeNot = "Flower_17_02"
        private val lowAndBehold = "Vine_09_01"

        private fun queenChoice(context: DecisionContext) =
            dugsolutions.leaf.v35.player.decision.baseline.effect.HumanBaselineEffectStrategy().chooseDrawOrVine(
                dugsolutions.leaf.v35.player.decision.effect.ChooseDrawOrVineRequest(
                    listOf(dugsolutions.leaf.v35.player.decision.effect.DrawOrVine.DRAW, dugsolutions.leaf.v35.player.decision.effect.DrawOrVine.VINE), context))

        /** A Ready Low & Behold would set the D8 showing 1 to 8 (+7). Root Kindred stays Ready, so nothing Refreshes. */
        private fun queenTable() = CardPlayTable(false, listOf(CardPlayTable.Graft(lowAndBehold), CardPlayTable.Graft(queen),
            CardPlayTable.Graft(KINDRED), CardPlayTable.Graft(ROOT_CAUSE, ready = false)),
            hand = listOf(d(8, 1), d(6, 5)), supply = listOf(d(6, 1), d(6, 1)), laterCultivationRounds = 3)

        @Test
        fun `designer scenario - Cultivation next, Queen's Blossom activates Low & Behold for +7 rather than Draw a second D6`() {
            assertTrue(queenChoice(queenTable().context()) == dugsolutions.leaf.v35.player.decision.effect.DrawOrVine.VINE)
        }

        @Test
        fun `designer scenario - Battle next, Queen's Blossom Draws a second D6 and keeps Low & Behold for Battle`() {
            assertTrue(queenChoice(battleNext(queenTable().context())) == dugsolutions.leaf.v35.player.decision.effect.DrawOrVine.DRAW)
        }

        @Test
        fun `designer scenario - O Edelweiss flips a Spent Root Cause up and plays it on a D20 showing 2`() {
            // Low & Behold carries the Flower; Spent, it would only raise the D4 showing 1 to 4.
            val table = CardPlayTable(false, listOf(CardPlayTable.Graft(lowAndBehold, ready = false), CardPlayTable.Graft(edelweiss),
                CardPlayTable.Graft(FOUR_MORE, ready = false), CardPlayTable.Graft(ROOT_CAUSE, ready = false)),
                hand = listOf(d(20, 2), d(4, 1)), supply = listOf(d(6, 1)), laterCultivationRounds = 3)
            val context = table.context()
            assertTrue(plant(table, edelweiss, context) > draw(context), "O Edelweiss ${plant(table, edelweiss, context)} vs D6 Draw ${draw(context)}")
            table.resolve(edelweiss)
            assertTrue(table.actor.dice.hand.first { it.sides == 20 }.value == 19, "${table.actor.dice.hand.map { "D${it.sides}=${it.value}" }}")
            assertTrue(!table.plant(ROOT_CAUSE).isFaceUp && !table.plant(FOUR_MORE).isFaceUp)
        }

        @Test
        fun `designer scenario - mid-game with a D20 in the Discard and no Ready Vine, Forget-Me-Not beats a D6 Draw`() {
            val table = CardPlayTable(false, listOf(CardPlayTable.Graft(lowAndBehold, ready = false), CardPlayTable.Graft(forgetMeNot)),
                hand = listOf(d(10, 3), d(6, 5)), supply = listOf(d(6, 1)), discard = listOf(d(20, 1)), laterCultivationRounds = 3)
            val context = table.context()
            assertTrue(plant(table, forgetMeNot, context) > draw(context), "Forget-Me-Not ${plant(table, forgetMeNot, context)} vs D6 Draw ${draw(context)}")
        }
    }

    /**
     * Weight `wound.snip_battle` (and `deny.share`). Parting Thorn against Root Four More's +4 in Raises.
     * A Snip is legal only once all the opponent's Plants are Spent. Battle hands: Top, Middle, Bottom.
     */
    @Nested
    inner class PartingThornWound {
        private val thorn = "Vine_09_02"

        private fun scores(hand: List<FixedEffectDie>, opponent: List<FixedEffectDie>): Pair<Int, Int> {
            val table = CardPlayTable(true, listOf(CardPlayTable.Graft(thorn), CardPlayTable.Graft(FOUR_MORE)),
                hand = hand, opponentHand = opponent, opponentGrafts = listOf(CardPlayTable.Graft(ROOT_CAUSE, ready = false)))
            val activations = table.legalBattleMains().filterIsInstance<BattleMainAction.ActivatePlant>()
            fun score(id: String) = BattleMainPriority.score(table.context(), table.round,
                activations.first { it.card.card.name == id }).total
            return score(thorn) to score(FOUR_MORE)
        }

        @Test
        fun `designer scenario - every Strike decided, Snip their Root Cause rather than a +4 Raise that changes nothing`() {
            val (snip, raise) = scores(listOf(d(8, 8), d(6, 1), d(4, 4)), listOf(d(8, 2), d(20, 20), d(20, 19)))
            assertTrue(snip > raise, "Parting Thorn $snip vs Four More $raise")
        }

        @Test
        fun `designer scenario - losing a Strike by 3, a +4 Raise that wins it beats a Snip`() {
            val (snip, raise) = scores(listOf(d(8, 4), d(6, 1), d(4, 4)), listOf(d(8, 7), d(20, 20), d(20, 19)))
            assertTrue(raise > snip, "Parting Thorn $snip vs Four More $raise")
        }

        /**
         * Asked as flip-or-Snip against one opponent, which the Wound rule never offers (a Snip needs every
         * Plant Spent); codified at the value level. Their Ready Four More would turn Middle (6 vs 3) for them.
         */
        @Test
        fun `designer scenario - Snipping their Root Cause is worth more than flipping down a Four More that would turn a Strike`() {
            val table = CardPlayTable(true, listOf(CardPlayTable.Graft(thorn)),
                hand = listOf(d(8, 5), d(6, 6), d(4, 1)), opponentHand = listOf(d(8, 7), d(6, 3), d(4, 4)),
                opponentGrafts = listOf(CardPlayTable.Graft(FOUR_MORE), CardPlayTable.Graft(ROOT_CAUSE, ready = false)))
            val context = table.context()
            val owner = context.opponents.single()
            val vinesB = VinesBBattlePriority(SCORERS)
            val flip = vinesB.flipValue(context, owner, owner.board.creature.first { it.name == FOUR_MORE })
            val snip = vinesB.snipValue(context, owner, owner.board.creature.first { it.name == ROOT_CAUSE })
            assertTrue(flip > 0 && snip > flip, "flip $flip vs Snip $snip")
        }
    }

    /**
     * Wisps: a played Wisp gives up its end-game VP. Weights `butterfly.rounds_per_use`, `bee.held`, `worm.held`;
     * Berry Patient sets no weight but its answer is codified here too.
     */
    @Nested
    inner class Wisps {
        private val wisps = WispCardRegistry(GameEffectConverter()).also { it.loadFromCsv("data/Wisp_Cards.csv") }
        private fun wisp(name: String) = SupportAction.PlayWisp(checkNotNull(wisps.getCard(name)))

        /** Ten rounds in all, [roundsLeft] of them left (this one included); the Grove holds every Butterfly and critter. */
        private fun table(roundsLeft: Int, opponentWisps: List<Int> = listOf(1)): DecisionContext {
            val base = position()
            return base.copy(
                progress = MID_GAME.copy(totalRounds = 10, roundsCompleted = 10 - roundsLeft),
                grove = base.grove.copy(butterflies = Butterfly.entries.toList(), bees = 6, worms = 6),
                opponents = opponentWisps.mapIndexed { i, n ->
                    OpponentView(base.self.board.copy(id = PlayerId(i + 2)), wispCount = n)
                }
            )
        }

        @Test
        fun `designer scenario - early, a Pollinating Wisp's Butterfly is worth more than its 1 VP`() {
            val context = table(roundsLeft = 8)
            val play = support(context, wisp("Wisp_Gain_Red"))
            assertTrue(play > done(context), "play $play vs keep ${done(context)}")
        }

        @Test
        fun `designer scenario - with 2 rounds left, the Pollinating Wisp is kept for its 1 VP`() {
            val context = table(roundsLeft = 2)
            val play = support(context, wisp("Wisp_Gain_Red"))
            assertTrue(play < done(context), "play $play vs keep ${done(context)}")
        }

        @Test
        fun `designer scenario - holding no critters, Whispering Wings is played for two Bees`() {
            val context = table(roundsLeft = 6)
            val play = support(context, wisp("Wisp_Gain_Critters"))
            assertTrue(play > done(context), "play $play vs keep ${done(context)}")
        }

        @Test
        fun `designer scenario - in a 2-player game, Berry Patient is kept for its 3 VP`() {
            val context = table(roundsLeft = 6, opponentWisps = listOf(2))
            val play = support(context, wisp("Wisp_Award_VP2"))
            assertTrue(play < done(context), "play $play vs keep ${done(context)}")
        }

        @Test
        fun `designer scenario - in a 3-player game, Berry Patient is still kept`() {
            val context = table(roundsLeft = 6, opponentWisps = listOf(2, 2))
            val play = support(context, wisp("Wisp_Award_VP2"))
            assertTrue(play < done(context), "play $play vs keep ${done(context)}")
        }

        @Test
        fun `designer scenario - in a 4-player game with every opponent holding a Wisp, Berry Patient is played`() {
            val context = table(roundsLeft = 6, opponentWisps = listOf(1, 1, 1))
            val play = support(context, wisp("Wisp_Award_VP2"))
            assertTrue(play > done(context), "play $play vs keep ${done(context)}")
        }
    }

    /**
     * Round cards and spending a Plant (17 Dec 2026). Weight `die.gained_per_cultivation_round`; the others reuse
     * `water`, `mulch.battle_premium`, `buy.new_cost_reached`, `deny.share`, `wound.snip_battle` and `refresh.*`.
     */
    @Nested
    inner class RoundCards {
        private fun battle(cultivationRoundsLeft: Int) = DecisionContext.EMPTY.copy(
            phase = RoundCardType.BATTLE,
            progress = DecisionContext.EMPTY.progress.copy(cultivationRoundsRemaining = cultivationRoundsLeft),
            grove = DecisionContext.EMPTY.grove.copy(graftBed = mapOf(DieSides.D10 to 2))
        )

        @Test
        fun `designer scenario - gaining a Water beats a D12 Draw, holding none or two`() {
            for (water in listOf(0, 2)) {
                val context = position(supply = listOf(12), water = water)
                val gain = WaterPriority.score(context).total
                assertTrue(gain > draw(context), "Water $gain vs D12 Draw ${draw(context)} holding $water")
            }
        }

        @Test
        fun `designer scenario - Mulch a D8 showing 1 rather than Draw a D6`() {
            val context = position(hand = listOf(die(0, 8, 1)), supply = listOf(6))
            val mulch = MulchPriority.score(context, POLICY.normalPurchasingPower(context)).total
            assertTrue(mulch > draw(context), "Mulch $mulch vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - Draw a D6 rather than Mulch a D6 showing 5`() {
            val context = position(hand = listOf(die(0, 6, 5)), supply = listOf(6))
            val mulch = MulchPriority.score(context, POLICY.normalPurchasingPower(context)).total
            assertTrue(draw(context) > mulch, "Mulch $mulch vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - in the first Battle, Swell's D10 beats 1 VP, in the second Battle 1 VP wins`() {
            fun swell(context: DecisionContext) = BattleRoundEffectPriority.score(context, GameEffect.GAIN_UP_TO_D10_TO_DISCARD).total
            fun vp(context: DecisionContext) = BattleRoundEffectPriority.score(context, GameEffect.GAIN_ONE_VP).total
            val first = battle(cultivationRoundsLeft = 4)
            assertTrue(swell(first) > vp(first), "first Battle: Swell ${swell(first)} vs 1 VP ${vp(first)}")
            val second = battle(cultivationRoundsLeft = 2)
            assertTrue(vp(second) > swell(second), "second Battle: Swell ${swell(second)} vs 1 VP ${vp(second)}")
        }

        /** Battle hands: Top, Middle, Bottom. Losing Top by 7 is a Wound; Barkskin's 10 spares it. */
        @Test
        fun `designer scenario - losing a Strike by 7 with every Plant Spent, Barkskin sparing a Snip beats 1 VP`() {
            val table = CardPlayTable(true, listOf(CardPlayTable.Graft(ROOT_CAUSE, ready = false)),
                hand = listOf(d(8, 1), d(6, 6), d(4, 4)), opponentHand = listOf(d(8, 8), d(6, 2), d(4, 1)))
            val context = table.context()
            val barkskin = BattleRoundEffectPriority.score(context, GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS).total
            val vp = BattleRoundEffectPriority.score(context, GameEffect.GAIN_ONE_VP).total
            assertTrue(barkskin > vp, "Barkskin $barkskin vs 1 VP $vp")
        }

        @Test
        fun `designer scenario - with no Strike lost by 5 to 9, Barkskin is worth nothing`() {
            val table = CardPlayTable(true, listOf(CardPlayTable.Graft(ROOT_CAUSE, ready = false)),
                hand = listOf(d(8, 6), d(6, 6), d(4, 4)), opponentHand = listOf(d(8, 8), d(6, 2), d(4, 1)))
            assertTrue(BattleRoundEffectPriority.score(table.context(), GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS).total == 35)
        }

        /** Root Recall with an empty Discard has nothing to perform: spending it only flips it down. */
        private fun recallTable(otherReady: Boolean) = CardPlayTable(false,
            listOf(CardPlayTable.Graft(RECALL), CardPlayTable.Graft(FOUR_MORE, ready = false),
                CardPlayTable.Graft(AWAKENING, ready = false)) +
                (if (otherReady) listOf(CardPlayTable.Graft("Vine_11_01")) else emptyList()),
            hand = listOf(d(6, 3), d(8, 4)), supply = listOf(d(6, 1)), laterCultivationRounds = 0)

        private fun noEffect(table: CardPlayTable, context: DecisionContext) =
            PlantActivationPriority.score(context, table.plant(RECALL), SCORERS, POLICY, noEffect = true).total

        @Test
        fun `designer scenario - Battle next, spend the last Ready Plant for no effect to Refresh two Spent Plants rather than Draw a D6`() {
            val table = recallTable(otherReady = false)
            val context = battleNext(table.context())
            assertTrue(noEffect(table, context) > draw(context), "no-effect Recall ${noEffect(table, context)} vs D6 Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - a no-effect spend that is not the last Ready Plant is not worth a Main Action`() {
            val table = recallTable(otherReady = true)
            val context = battleNext(table.context())
            assertTrue(draw(context) > noEffect(table, context), "no-effect Recall ${noEffect(table, context)} vs D6 Draw ${draw(context)}")
            assertTrue(done(context) > noEffect(table, context), "no-effect Recall ${noEffect(table, context)} vs Done ${done(context)}")
        }
    }

    /**
     * Value-based Buy (designer, 18 Dec 2026). Weights `buy.plant_uses_per_round`, `buy.battle_round_factor`,
     * `buy.growth_pop_use_share`, `buy.close_call_band`. The Grove is the rulebook's first-game list (p. 5);
     * the player owns three D4, three D6 and two D8.
     */
    @Nested
    inner class ValueBasedBuy {
        private val groveIds = listOf("Root_05_02", "Root_07_01", "Root_09_03", "Vine_07_04", "Vine_09_01",
            "Vine_11_04", "Flower_11_03", "Flower_14_02", "Flower_17_04")
        private val cards = groveIds.map { checkNotNull(CardPlayTable.REGISTRY.getCard(it)) }
        private val market: List<BuyItem> = cards.map { BuyItem.Plant(it) } + DieSides.entries.map { BuyItem.Die(it) }

        private fun buyPosition(
            hand: List<DieView>,
            cultivationRoundsRemaining: Int = 3,
            battleRoundsRemaining: Int = 2,
            final: Boolean = false,
            creature: List<CreatureCardView> = emptyList()
        ): DecisionContext {
            val base = DecisionContext.EMPTY
            val owned = listOf(4, 4, 4, 6, 6, 6, 8, 8).drop(hand.size)
            return base.copy(
                phase = RoundCardType.CULTIVATION,
                progress = base.progress.copy(cultivationRoundsRemaining = cultivationRoundsRemaining,
                    battleRoundsRemaining = battleRoundsRemaining, isFinalCultivationRound = final),
                grove = base.grove.copy(
                    plantStacks = cards.map { PlantStackView(it.name, it.title, it.type, it.cost, it.effect, it.scoringRule, 4) },
                    graftBed = DieSides.entries.associateWith { 4 }
                ),
                self = base.self.copy(board = base.self.board.copy(
                    hand = hand,
                    supply = owned.mapIndexed { i, sides -> DieView(hand.size + i, sides, 1) },
                    creature = creature
                ))
            )
        }

        private fun plan(context: DecisionContext): List<BuyItem> {
            val total = context.self.board.hand.sumOf { it.value }
            val request = ChoosePurchaseRequest(market.filter { it.cost <= total }, context, marketOptions = market)
            return HumanBaselineBuyPlanner(HumanBaselinePolicy(buyCloseCallBandValue = 0.0), SCORERS,
                PurchaseScoreModifier.NONE, StrategyRandomizer { 0 }).plan(request).map { it.item }
        }

        private fun worth(context: DecisionContext) = PurchaseWorth(context, SCORERS, POLICY)

        private fun plantWorth(context: DecisionContext, id: String, before: List<CreatureCardView> = context.self.board.creature) =
            worth(context).plant(context, before, grafted(id, before.size + 1)).sumOf { it.pips }

        private fun grafted(id: String, slot: Int): CreatureCardView {
            val card = checkNotNull(CardPlayTable.REGISTRY.getCard(id))
            return CreatureCardView(CreatureCardId(slot), card.name, card.title, card.type, card.cost, card.effect,
                card.scoringRule, CreatureSide.LEFT, CreaturePosition(-slot, 0), CreatureCard.Facing.FACE_DOWN, true)
        }

        private val twelve = listOf(die(0, 6, 6), die(1, 8, 6))

        /**
         * Designer's Buy scenarios (18 Dec 2026). Round chart: 1-3 Cultivation, 4 Battle, 5-6 Cultivation,
         * 7 Battle, 8-9 Cultivation, 10 final Battle. [dice] is every die the player owns; the Creature is
         * Root Four More and Low & Behold unless [creature] says otherwise.
         */
        private fun scenario(round: Int, dice: List<Int>, creature: List<String> = listOf(FOUR_MORE, "Vine_09_01")): DecisionContext {
            val (cultivation, battles) = when (round) { 2 -> 6 to 3; 5 -> 4 to 2; 8 -> 2 to 1; else -> error("round $round") }
            val base = buyPosition(emptyList(), cultivation, battles, creature = creature.mapIndexed { i, id -> grafted(id, i + 1) })
            return base.copy(self = base.self.copy(board = base.self.board.copy(supply = dice.mapIndexed { i, sides -> die(i, sides, 1) })))
        }

        private fun dieWorth(context: DecisionContext, sides: Int) = worth(context).die(context, sides).sumOf { it.pips }

        private fun plantsWorth(context: DecisionContext, vararg ids: String): Double {
            var before = context.self.board.creature
            return ids.sumOf { id -> grafted(id, before.size + 1).let { g -> plantWorth(context, id, before).also { before = before + g } } }
        }

        /** The designer's pick wins by more than the close-call band, so the Human Baseline always makes it. */
        private fun assertClear(winner: Double, loser: Double, what: String) =
            assertTrue(CloseCallChooser.weight(winner, loser, PipEquivalents.current["buy.close_call_band"]) == 0.0 && winner > loser,
                "$what: ${"%.1f".format(winner)} vs ${"%.1f".format(loser)}")

        /** A toss-up: each side is within the band of the other. */
        private fun assertTossUp(a: Double, b: Double, what: String) =
            assertTrue(CloseCallChooser.weight(maxOf(a, b), minOf(a, b), PipEquivalents.current["buy.close_call_band"]) > 0.0,
                "$what: ${"%.1f".format(a)} vs ${"%.1f".format(b)}")

        private val start = listOf(4, 4, 4, 6, 6, 6)
        private val strong = listOf(6, 8, 8, 10, 10, 12)

        @Test
        fun `designer scenario A - round 2, starting dice, 12 to spend - a D12 beats Vine's the Limit`() {
            val c = scenario(2, start)
            assertClear(dieWorth(c, 12), plantsWorth(c, "Vine_11_04"), "D12 vs Vine's the Limit")
        }

        @Test
        fun `designer scenario B - round 5, D4 D6 D6 D8, 12 to spend - a D12 beats Vine's the Limit`() {
            val c = scenario(5, listOf(4, 6, 6, 8))
            assertClear(dieWorth(c, 12), plantsWorth(c, "Vine_11_04"), "D12 vs Vine's the Limit")
        }

        @Test
        fun `designer scenario C - round 5, strong dice, 12 to spend - Vine's the Limit beats a D12`() {
            val c = scenario(5, strong)
            assertClear(plantsWorth(c, "Vine_11_04"), dieWorth(c, 12), "Vine's the Limit vs D12")
        }

        @Test
        fun `designer scenario D - round 8, only D4 D6 D8, 12 to spend - a D12 beats Vine's the Limit`() {
            val c = scenario(8, listOf(4, 6, 8))
            assertClear(dieWorth(c, 12), plantsWorth(c, "Vine_11_04"), "D12 vs Vine's the Limit")
        }

        @Test
        fun `designer scenario E - round 2, starting dice, no Plants, 12 to spend - Root Awakening plus Root Four More beat a D12`() {
            val c = scenario(2, start, creature = emptyList())
            assertClear(plantsWorth(c, AWAKENING, FOUR_MORE), dieWorth(c, 12), "two Roots vs D12")
        }

        @Test
        fun `designer scenario F - round 5, D4 D6 D6 D8 D8 D10, 12 to spend - Vine's the Limit or a D12 is a toss-up`() {
            val c = scenario(5, listOf(4, 6, 6, 8, 8, 10))
            assertTossUp(plantsWorth(c, "Vine_11_04"), dieWorth(c, 12), "Vine's the Limit vs D12")
        }

        @Test
        fun `designer scenario G - round 8, strong dice, 12 to spend - Vine's the Limit beats a D12`() {
            val c = scenario(8, strong)
            assertClear(plantsWorth(c, "Vine_11_04"), dieWorth(c, 12), "Vine's the Limit vs D12")
        }

        @Test
        fun `designer scenario H - round 8, D6 D6 D8 D8 D10, 12 to spend - Vine's the Limit beats a D12`() {
            val c = scenario(8, listOf(6, 6, 8, 8, 10))
            assertClear(plantsWorth(c, "Vine_11_04"), dieWorth(c, 12), "Vine's the Limit vs D12")
        }

        @Test
        fun `designer scenario I - round 5, only D10 D10 D12, 12 to spend - a D12 beats Vine's the Limit`() {
            val c = scenario(5, listOf(10, 10, 12))
            assertClear(dieWorth(c, 12), plantsWorth(c, "Vine_11_04"), "D12 vs Vine's the Limit")
        }

        @Test
        fun `designer scenario J - round 5, nine mostly small dice, 12 to spend - a D12 beats Vine's the Limit`() {
            val c = scenario(5, listOf(4, 4, 4, 4, 6, 6, 6, 6, 8))
            assertClear(dieWorth(c, 12), plantsWorth(c, "Vine_11_04"), "D12 vs Vine's the Limit")
        }

        @Test
        fun `designer scenario K - round 2, starting dice, 8 to spend - Root Awakening or a D8 is a toss-up`() {
            val c = scenario(2, start)
            assertTossUp(plantsWorth(c, AWAKENING), dieWorth(c, 8), "Root Awakening vs D8")
        }

        @Test
        fun `designer scenario L - round 5, D4 D6 D6 D8, 8 to spend - a D8 beats Root Awakening`() {
            val c = scenario(5, listOf(4, 6, 6, 8))
            assertClear(dieWorth(c, 8), plantsWorth(c, AWAKENING), "D8 vs Root Awakening")
        }

        @Test
        fun `designer scenario - in the last Cultivation round a Plant is bought for its VP, its effect barely counts`() {
            val context = buyPosition(twelve, cultivationRoundsRemaining = 1, battleRoundsRemaining = 1, final = true)
            val parts = worth(context).plant(context, emptyList(), grafted("Vine_11_04", 1))
            val vp = parts.filter { it.reason.contains("VP at") }.sumOf { it.pips }
            assertTrue(vp > 3 * (parts.sumOf { it.pips } - vp), "VP part $vp of ${parts.sumOf { it.pips }}")
            assertTrue(plan(context).all { it is BuyItem.Plant })
        }

        @Test
        fun `designer scenario - a D4 is not bought when it would lower the dice average`() {
            val context = buyPosition(listOf(die(0, 4, 4)))
            assertTrue(worth(context).die(context, 4).sumOf { it.pips } < 0.0)
            assertTrue(plan(context).isEmpty(), "nothing worth buying with 4: ${plan(context)}")
        }

        @Test
        fun `designer scenario - a Plant's uses count a Battle round as 1 and a quarter Cultivation rounds`() {
            val context = scenario(5, strong)
            // Round 5: three Cultivation rounds after this one (6, 8, 9) and two Battles at 1.25 each.
            assertTrue(abs(worth(context).roundsLeft() - 5.5) < 1e-9)
        }

        @Test
        fun `designer scenario - a second copy of a Plant carries no duplicate penalty`() {
            val c = scenario(5, strong)
            val first = plantsWorth(c, FOUR_MORE)
            val owned = c.self.board.creature
            val second = plantWorth(c, FOUR_MORE, owned + grafted(FOUR_MORE, owned.size + 1))
            assertTrue(abs(first - second) < 0.25 * first, "first copy $first, second copy $second")
        }

        @Test
        fun `designer scenario - a Plant reaching a Growth Pop adds half the rounds of a typical Plant's use`() {
            val four = listOf("Root_05_02", "Root_07_01", "Root_09_03", "Vine_09_01").mapIndexed { i, id -> grafted(id, i + 1) }
            val base = buyPosition(twelve, creature = four)
            val context = base.copy(grove = base.grove.copy(growthPopsEnabled = true))
            val parts = worth(context).plant(context, four, grafted("Root_05_02", 5))
            assertTrue(parts.any { it.reason.startsWith("Reaches a Growth Pop") && it.pips > 0.0 }, parts.toString())
        }

        @Test
        fun `designer scenario - close calls - with a 20 percent band, plans worth 70, 60 and 50 are picked about 78, 22 and 0 percent`() {
            val worths = listOf(70.0, 60.0, 50.0)
            val weights = worths.map { CloseCallChooser.weight(70.0, it, 0.20) }
            val shares = weights.map { it / weights.sum() }
            assertTrue(abs(shares[0] - 0.78) < 0.01 && abs(shares[1] - 0.22) < 0.01 && shares[2] == 0.0, shares.toString())
            val picks = (0 until 1000).map { i ->
                CloseCallChooser.choose(worths, { it }, 0.20, StrategyRandomizer { until -> i * until / 1000 })
            }
            assertTrue(picks.count { it == 60.0 } in 200..240 && 50.0 !in picks)
            assertTrue(CloseCallChooser.choose(worths, { it }, 0.0, StrategyRandomizer { 0 }) == 70.0, "a 0 band always takes the best")
        }

        /**
         * Reference review (designer, 19 Dec 2026): a Plant's gain is measured on the player's next hand. A Draw
         * takes the smallest Supply die and the Discard refills the Supply only when it is empty, so the next dice
         * are the Supply smallest first, then the Discard smallest first; the 12 hands differ only in faces.
         */
        @Test
        fun `designer scenario - Supply D8 D10 D10 and Discard D6 D6 D8 - a Plant is measured on the next hand, D8 D10 D10`() {
            assertEquals(listOf(8, 10, 10), PurchaseWorth.nextHand(listOf(10, 8, 10), listOf(8, 6, 6), 3))
            assertEquals(listOf(4, 6, 6, 8), PurchaseWorth.nextHand(listOf(6, 4), listOf(8, 6, 10), 4), "the Discard follows, smallest first")
        }

        @Test
        fun `designer scenario - the same dice in a different order give a Plant the same worth`() {
            val orders = listOf(listOf(6, 6, 8, 8, 10, 10), listOf(10, 10, 8, 8, 6, 6), listOf(8, 6, 10, 8, 6, 10))
            listOf(AWAKENING, FOUR_MORE, "Vine_11_04").forEach { id ->
                val worths = orders.map { plantsWorth(scenario(5, it, creature = emptyList()), id) }
                assertTrue(worths.distinct().size == 1, "$id: $worths")
            }
        }
    }

    /** Reference review (designer, 19 Dec 2026): Root Loot and Critters. */
    @Nested
    inner class ReferenceReview {
        private val loot = "Root_09_03"

        /** Root Loot Ready; five other Plants, Spent unless [otherReady]; the Supply holds two D20s. */
        private fun lootTable(otherReady: Boolean) = CardPlayTable(false,
            listOf(CardPlayTable.Graft(loot), CardPlayTable.Graft(FOUR_MORE, ready = false),
                CardPlayTable.Graft(AWAKENING, ready = false), CardPlayTable.Graft("Vine_07_04", ready = false),
                CardPlayTable.Graft("Vine_11_04", ready = false), CardPlayTable.Graft("Vine_09_01", ready = otherReady)),
            hand = listOf(d(6, 2), d(6, 4), d(10, 1)), supply = listOf(d(20, 1), d(20, 1)), laterCultivationRounds = 0)

        private fun lootScore(table: CardPlayTable, context: DecisionContext) =
            PlantActivationPriority.score(context, table.plant(loot), SCORERS, POLICY).total

        @Test
        fun `designer scenario - Battle next, the last Ready Plant is Root Loot and the Supply holds two D20s - Root Loot beats a Draw`() {
            val table = lootTable(otherReady = false)
            val context = battleNext(table.context())
            assertTrue(lootScore(table, context) > draw(context), "Root Loot ${lootScore(table, context)} vs Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - Battle next, Root Loot is not the last Ready Plant and the Supply holds one size - a Draw beats it`() {
            val table = lootTable(otherReady = true)
            val context = battleNext(table.context())
            assertTrue(draw(context) > lootScore(table, context), "Root Loot ${lootScore(table, context)} vs Draw ${draw(context)}")
        }

        @Test
        fun `designer scenario - Cultivation counts every Bee and Worm toward which Buy costs it can reach, as Buy spends them`() {
            val base = position(hand = listOf(die(0, 6, 5)))
            val context = base.copy(self = base.self.copy(board = base.self.board.copy(bees = 2, worms = 1, beeValue = 2, wormValue = 1)))
            assertEquals(5 + 2 * 2 + 1, POLICY.normalPurchasingPower(context))
        }
    }
}
