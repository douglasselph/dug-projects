package dugsolutions.leaf.v35.game.di

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExecutableGameFixtureTest {
    @Test
    fun isolatedSubsetCannotStandInForTheOfficialCatalog() {
        val plants = PlantCardRegistry().apply {
            loadFromCsv(
                CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
                CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST)
            )
        }
        val wisps = WispCardRegistry(GameEffectConverter()).apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))
        }
        // All cost-11 Vines chain into a Ready Root. A nine-stack fixture
        // still needs an isolated Grove until the chains are verified.
        val tier = plants.getAllCards().filter { it.type.name == "VINE" && it.cost == 11 }
        assertEquals(4, tier.size)
        assertTrue(tier.all { it.effect in CardEffectReadiness.awaitingVineVerification })
        kotlin.test.assertFailsWith<IllegalStateException> { ExecutableGameFixture.plants(plants) }

        val isolated = ExecutableGameFixture.lifecyclePlants(plants)
        assertEquals(11, isolated.single { it.name == "Vine_09_03" }.cost)
        assertEquals(9, requireNotNull(plants.getCard("Vine_09_03")).cost)
        assertTrue(ExecutableGameFixture.lifecycleWisps.isEmpty())

        val physicalWisps = ExecutableGameFixture.wisps(wisps)
        assertTrue(physicalWisps.isNotEmpty())
        assertTrue(physicalWisps.none { it.effect in CardEffectReadiness.pending })
        assertTrue(physicalWisps.none { it.name == "Wisp_Quake" })
        assertEquals(2, physicalWisps.count { it.name == "Wisp_Award_VP" })
        assertEquals(1, physicalWisps.count { it.name == "Wisp_Award_VP2" })
        physicalWisps.groupingBy { it.name }.eachCount().forEach { (id, count) ->
            assertTrue(count <= requireNotNull(wisps.getCard(id)).count)
        }
    }

    @Test
    fun executableRoundsRespectScheduleAndPhysicalInventory() {
        val rounds = RoundCardRegistry(GameEffectConverter()).apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
        }
        for (setup in listOf(GameRoundSetup.standard(), GameRoundSetup.Ordered(2, 2), GameRoundSetup.Ordered(12, 6))) {
            val physicalRounds = ExecutableGameFixture.rounds(rounds, setup)
            assertEquals(setup.roundTypes, physicalRounds.map { it.type })
            assertEquals(setup.battleRounds, physicalRounds.count { it.type == RoundCardType.BATTLE })
            assertTrue(physicalRounds.none {
                it.firstEffect.effect in CardEffectReadiness.pending ||
                    it.secondEffect.effect in CardEffectReadiness.pending
            })
            physicalRounds.groupingBy { it.name }.eachCount().forEach { (id, count) ->
                assertTrue(count <= requireNotNull(rounds.getCard(id)).quantity)
            }
        }
        kotlin.test.assertFailsWith<IllegalStateException> {
            ExecutableGameFixture.rounds(rounds, GameRoundSetup.Ordered(2, 7))
        }
    }
}
