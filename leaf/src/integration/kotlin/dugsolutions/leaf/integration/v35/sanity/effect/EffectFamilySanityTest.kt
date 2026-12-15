package dugsolutions.leaf.integration.v35.sanity.effect

import dugsolutions.leaf.integration.v35.sanity.battle.battleHarness
import dugsolutions.leaf.integration.v35.sanity.cultivation.cultivationHarness
import dugsolutions.leaf.integration.v35.sanity.cultivation.finishBuildWithWater
import dugsolutions.leaf.integration.v35.support.BattleAssertions
import dugsolutions.leaf.integration.v35.support.ChronicleQueries
import dugsolutions.leaf.integration.v35.support.DieSpec
import dugsolutions.leaf.integration.v35.support.giveNextWisp
import dugsolutions.leaf.integration.v35.support.graftPlant
import dugsolutions.leaf.integration.v35.support.setPlayerDice
import dugsolutions.leaf.integration.v35.support.decision.ScriptedDecisionDirector
import dugsolutions.leaf.integration.v35.support.random.ScriptedRandomizer
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.battle.BattleTurnAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.random.die.DieSides
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * One real-engine scenario per broad effect family.
 *
 * Individual effect corner cases belong in unit tests. These scenarios prove
 * the production round/action graph can actually reach representative effects
 * through real Plant/Wisp play and leave coherent Player/Grid/Chronicle state.
 */
class EffectFamilySanityTest {

    @Test
    fun `simple Set effect reaches real Plant activation and changes chosen die`() {
        val p1 = ScriptedDecisionDirector()
        val p2 = ScriptedDecisionDirector().apply { finishBuildWithWater() }

        cultivationHarness(first = p1, second = p2).use { harness ->
            harness.setPlayerDice(
                playerId = 1,
                hand = listOf(
                    DieSpec(DieSides.D6, 5),
                    DieSpec(DieSides.D8, 1)
                )
            )
            val rootKindred = harness.graftPlant(1, "Root Kindred", faceUp = true)

            p1.effect.thenDiePair { request ->
                request.legalChoices.first {
                    it.source.value == 5 && it.target.value == 1
                }
            }
            p1.cultivation.thenMain(CultivationMainAction.ActivatePlant(rootKindred))
            p1.cultivation.thenMain(CultivationMainAction.RoundEffect1)
            p1.cultivation.thenDone()

            harness.revealNextRound()
            harness.runCultivationBuildActions()

            assertEquals(listOf(5, 5), harness.snapshot().player(1).hand.map { it.value })
            assertEquals(
                GameEffect.SET_DIE_TO_MATCH_ANOTHER,
                plantEffectsFor(harness, 1).single().effect
            )
            p1.assertExhausted()
            p2.assertExhausted()
        }
    }

    @Test
    fun `historical Queens Blossom draws two dice during Cultivation without discarding`() {
        val p1 = ScriptedDecisionDirector()
        val p2 = ScriptedDecisionDirector().apply { finishBuildWithWater() }
        val randomizer = ScriptedRandomizer().rolls(7, 9)

        cultivationHarness(randomizer = randomizer, first = p1, second = p2).use { harness ->
            harness.setPlayerDice(
                playerId = 1,
                supply = listOf(DieSpec(DieSides.D8), DieSpec(DieSides.D10)),
                hand = listOf(DieSpec(DieSides.D6, 5))
            )
            // Retain the historical draw-two contract until the separate Flower task.
            harness.graftPlant(1, "Berry Tasty")
            val current = harness.catalog.requirePlant("Flower_17_04")
            assertEquals(GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE, current.effect)
            val queen = harness.graftPlant(1, current.name, faceUp = true,
                historicalEffect = GameEffect.DRAW_TWO_DICE)

            p1.cultivation.thenMain(CultivationMainAction.ActivatePlant(queen))
            p1.cultivation.thenMain(CultivationMainAction.RoundEffect1)
            p1.cultivation.thenDone()

            harness.revealNextRound()
            harness.runCultivationBuildActions()
            val player = harness.snapshot().player(1)

            assertEquals(listOf(6, 8, 10), player.hand.map { it.sides })
            assertEquals(listOf(5, 7, 9), player.hand.map { it.value })
            assertTrue(player.discard.isEmpty())
            assertEquals(
                GameEffect.DRAW_TWO_DICE,
                plantEffectsFor(harness, 1).single().effect
            )
            assertEquals(
                listOf(7, 9),
                ChronicleQueries.dieRollsFor(harness.chronicleEntries(), PlayerId(1)).map { it.value }
            )
            randomizer.assertExhausted()
            p1.assertExhausted()
            p2.assertExhausted()
        }
    }

    @Test
    fun `resource gain effect takes Water from Grove through Plant activation`() {
        val p1 = ScriptedDecisionDirector()
        val p2 = ScriptedDecisionDirector().apply { finishBuildWithWater() }
        val randomizer = ScriptedRandomizer().rolls(4)

        cultivationHarness(randomizer = randomizer, first = p1, second = p2).use { harness ->
            val rootWell = harness.graftPlant(1, "Root Well", faceUp = true)

            p1.cultivation.thenMain(CultivationMainAction.ActivatePlant(rootWell))
            p1.cultivation.thenMain(CultivationMainAction.Draw)
            p1.cultivation.thenDone()

            harness.revealNextRound()
            harness.runCultivationBuildActions()
            val snapshot = harness.snapshot()

            assertEquals(1, snapshot.player(1).water)
            assertEquals(
                GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT,
                plantEffectsFor(harness, 1).single().effect
            )
            randomizer.assertExhausted()
            p1.assertExhausted()
            p2.assertExhausted()
        }
    }

    @Test
    fun `row manipulation effect reaches Battle Grid and reduces only chosen opposing row`() {
        val p1 = ScriptedDecisionDirector()
        val p2 = ScriptedDecisionDirector()

        battleHarness(decisions = listOf(p1, p2)).use { harness ->
            harness.setPlayerDice(1, hand = d8Hand(6, 5, 4))
            harness.setPlayerDice(2, hand = d8Hand(5, 4, 3))
            val vine = harness.graftPlant(1, "Vine and Punishment", faceUp = true)

            p1.effect.thenStrikeRow { StrikeRow.TOP }
            p1.battle.thenFirstMain(BattleMainAction.ActivatePlant(vine))
            p1.battle.thenTurn(BattleTurnAction.FinalMain(BattleMainAction.RoundEffect2))
            p2.battle.thenFirstMain(BattleMainAction.RoundEffect2)
            p2.battle.thenTurn(BattleTurnAction.FinalMain(BattleMainAction.RoundEffect2))

            harness.revealNextRound()
            harness.runBattleRankAndPlace()
            harness.runBattleActions()
            val battle = harness.battleSnapshot()

            BattleAssertions.assertDieValues(battle, 2, StrikeRow.TOP, 2)
            BattleAssertions.assertDieValues(battle, 2, StrikeRow.MIDDLE, 4)
            BattleAssertions.assertDieValues(battle, 2, StrikeRow.BOTTOM, 3)
            assertEquals(
                GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3,
                plantEffectsFor(harness, 1).single().effect
            )
            p1.assertExhausted()
            p2.assertExhausted()
        }
    }

    @Test
    fun `cross player manipulation Wisp swaps ownership and Battle location together`() {
        val p1 = ScriptedDecisionDirector()
        val p2 = ScriptedDecisionDirector()

        battleHarness(
            wispNames = listOf("Wisp_Swap_Die"),
            decisions = listOf(p1, p2)
        ).use { harness ->
            harness.setPlayerDice(1, hand = d8Hand(6, 5, 4))
            harness.setPlayerDice(2, hand = d8Hand(5, 4, 3))
            val pollenTheft = harness.giveNextWisp(1)

            p1.effect.thenCrossPlayerSwap { request ->
                request.legalChoices.first {
                    it.ownDie.row == StrikeRow.TOP &&
                        it.opponentDie.ownerId == PlayerId(2) &&
                        it.opponentDie.row == StrikeRow.BOTTOM
                }
            }
            p1.battle.thenFirstMain(BattleMainAction.RoundEffect2)
            p1.battle.thenTurn(
                BattleTurnAction.Support(
                    BattleSupportAction.Shared(
                        SupportAction.PlayWisp(pollenTheft)
                    )
                )
            )
            p1.battle.thenTurn(BattleTurnAction.FinalMain(BattleMainAction.RoundEffect2))
            p2.battle.thenFirstMain(BattleMainAction.RoundEffect2)
            p2.battle.thenTurn(BattleTurnAction.FinalMain(BattleMainAction.RoundEffect2))

            harness.revealNextRound()
            harness.runBattleRankAndPlace()
            harness.runBattleActions()
            val battle = harness.battleSnapshot()

            BattleAssertions.assertDieValues(battle, 1, StrikeRow.TOP, 3)
            BattleAssertions.assertDieValues(battle, 2, StrikeRow.BOTTOM, 6)
            assertTrue(harness.snapshot().player(1).wisps.isEmpty())
            val effect = ChronicleQueries.effectsFor(harness.chronicleEntries(), PlayerId(1))
                .single { it.effect == GameEffect.SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE }
            assertEquals(EffectSourceKind.WISP, effect.sourceKind)
            p1.assertExhausted()
            p2.assertExhausted()
        }
    }

    @Test
    fun `Vine and Again with no reusable spent Plant simply spends itself`() {
        val p1 = ScriptedDecisionDirector()
        val p2 = ScriptedDecisionDirector().apply { finishBuildWithWater() }

        cultivationHarness(first = p1, second = p2).use { harness ->
            val vineAndAgain = harness.graftPlant(1, "Vine and Again", faceUp = true)

            p1.cultivation.thenMain(CultivationMainAction.ActivatePlant(vineAndAgain))
            p1.cultivation.thenMain(CultivationMainAction.RoundEffect1)
            p1.cultivation.thenDone()

            harness.revealNextRound()
            harness.runCultivationBuildActions()

            val snapshot = harness.snapshot().player(1)
            assertTrue(snapshot.plants.single { it.id == vineAndAgain.id.value }.faceUp.not())
            assertEquals(
                listOf(GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT),
                plantEffectsFor(harness, 1).map { it.effect }
            )
            p1.assertExhausted()
            p2.assertExhausted()
        }
    }

    @Test
    fun `recursive Vine and Again reuses spent Root through same top level executor`() {
        val p1 = ScriptedDecisionDirector()
        val p2 = ScriptedDecisionDirector().apply { finishBuildWithWater() }

        cultivationHarness(first = p1, second = p2).use { harness ->
            harness.setPlayerDice(1, hand = listOf(DieSpec(DieSides.D8, 2)))
            harness.graftPlant(1, "Root Four More")
            val vineAndAgain = harness.graftPlant(1, "Vine and Again", faceUp = true)

            p1.effect.thenPlantEffect { request ->
                request.legalChoices.single { it.cardName == "Root_05_02" }
            }
            repeat(4) { p1.effect.thenDie { it.legalChoices.single() } }
            p1.cultivation.thenMain(CultivationMainAction.ActivatePlant(vineAndAgain))
            p1.cultivation.thenMain(CultivationMainAction.RoundEffect1)
            p1.cultivation.thenDone()

            harness.revealNextRound()
            harness.runCultivationBuildActions()
            val snapshot = harness.snapshot().player(1)

            assertEquals(6, snapshot.hand.single().value)
            assertTrue(snapshot.plants.all { !it.faceUp })
            assertEquals(
                setOf(
                    GameEffect.DISTRIBUTE_FOUR_RAISES,
                    GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT
                ),
                plantEffectsFor(harness, 1).map { it.effect }.toSet()
            )
            assertEquals(2, plantEffectsFor(harness, 1).size)
            p1.assertExhausted()
            p2.assertExhausted()
        }
    }

    private fun d8Hand(vararg values: Int): List<DieSpec> =
        values.map { DieSpec(DieSides.D8, it) }

    private fun plantEffectsFor(
        harness: dugsolutions.leaf.integration.v35.support.IntegrationGameHarness,
        playerId: Int
    ) =
        ChronicleQueries.effectsFor(harness.chronicleEntries(), PlayerId(playerId))
            .filter { it.sourceKind == EffectSourceKind.PLANT }
}
