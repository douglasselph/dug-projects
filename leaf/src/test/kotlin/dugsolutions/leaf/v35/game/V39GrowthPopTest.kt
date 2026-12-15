package dugsolutions.leaf.v35.game

import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class V39GrowthPopTest {
    @Test
    fun firstCrossingsOnlyEvenWhenShrinkingRebuildingAndReplacing() {
        val game = GameEngineTestFixture.game()
        val player = game.players.first()
        val root = game.config.selectedPlantCards.first()
        val creature = player.creature
        fun graft() = creature.graft(root, creature.legalPlacements(root).first())
        repeat(4) { graft() }
        assertTrue(player.growthPops.earned.isEmpty())
        val fifth = graft()
        player.growthPops.reserve(5, fifth.id)
        requireNotNull(creature.snip(fifth.id))
        assertEquals(listOf(5), player.growthPops.earned)
        repeat(3) { graft() }
        assertEquals(7, creature.cards.size)
        assertTrue(player.growthPops.available.isEmpty())
        val eighth = graft()
        assertEquals(listOf(8), player.growthPops.available)
        val replacement = requireNotNull(creature.replaceGraft(eighth.id, root, eighth.facing))
        requireNotNull(creature.snip(replacement.id))
        graft()
        assertEquals(listOf(5, 8), player.growthPops.earned)
        assertEquals(listOf(8), player.growthPops.available)
        assertEquals(listOf(5, 8), game.chronicle.entries.filterIsInstance<GameEntry.GrowthPop>().map { it.milestone })
    }

    @Test
    fun trainingNeverAwardsGrowthPops() {
        val game = GameEngineTestFixture.game(gameMode = GameMode.TRAINING)
        val player = game.players.first()
        val root = game.config.selectedPlantCards.first()
        repeat(8) { player.creature.graft(root, player.creature.legalPlacements(root).first()) }
        player.creature.faceUpAll()
        assertTrue(player.growthPops.earned.isEmpty())
        assertTrue(player.growthPops.available.isEmpty())
        assertTrue(game.chronicle.entries.none { it is GameEntry.GrowthPop })
    }
}
