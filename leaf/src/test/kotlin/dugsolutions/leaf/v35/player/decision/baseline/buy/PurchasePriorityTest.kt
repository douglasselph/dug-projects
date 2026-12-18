package dugsolutions.leaf.v35.player.decision.baseline.buy

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.buy.BuyItem
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PurchasePriorityTest {
    @Test
    fun `Plant purchase tags expose Plant type to owned-card influencers`() {
        val root = BuyItem.Plant(plant("Root_Tag", GameEffect.RAISE_ANY_DIE_PLUS_1, PlantType.ROOT))
        val vine = BuyItem.Plant(plant("Vine_Tag", GameEffect.RAISE_ANY_DIE_PLUS_1, PlantType.VINE))
        val flower = BuyItem.Plant(plant("Flower_Tag", GameEffect.RAISE_ANY_DIE_PLUS_1, PlantType.FLOWER))

        assertEquals(setOf(dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag.ACQUIRE_ROOT), PurchasePriority.tags(root))
        assertEquals(setOf(dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag.ACQUIRE_VINE), PurchasePriority.tags(vine))
        assertEquals(setOf(dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag.ACQUIRE_FLOWER), PurchasePriority.tags(flower))
        assertEquals(emptySet(), PurchasePriority.tags(BuyItem.Die(dugsolutions.leaf.v35.random.die.DieSides.D6)))
    }

    @Test
    fun `a graft reaching 5 or 8 Plant cards reaches a Growth Pop only when Pops are on and not yet earned`() {
        fun owning(count: Int, earned: List<Int> = emptyList(), enabled: Boolean = true): DecisionContext {
            val base = context(owned = List(count) { rootRecall() }, battleRoundsRemaining = 1)
            return base.copy(
                grove = base.grove.copy(growthPopsEnabled = enabled),
                self = base.self.copy(board = base.self.board.copy(earnedGrowthPops = earned))
            )
        }
        assertEquals(5, PurchasePriority.reachedGrowthPop(owning(4)))
        assertEquals(8, PurchasePriority.reachedGrowthPop(owning(7, earned = listOf(5))))
        assertEquals(null, PurchasePriority.reachedGrowthPop(owning(3)))
        assertEquals(null, PurchasePriority.reachedGrowthPop(owning(5, earned = listOf(5))))
        assertEquals(null, PurchasePriority.reachedGrowthPop(owning(4, earned = listOf(5))))
        assertEquals(null, PurchasePriority.reachedGrowthPop(owning(4, enabled = false)))
    }

    private fun rootRecall() = plant(
        name = "Root_09_04",
        effect = GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
        type = PlantType.ROOT,
        cost = 7,
        vp = 1
    )

    private fun context(
        owned: List<PlantCard> = emptyList(),
        battleRoundsRemaining: Int?,
        isFinalCultivationRound: Boolean = false
    ): DecisionContext = DecisionContext.EMPTY.copy(
        phase = RoundCardType.CULTIVATION,
        progress = DecisionContext.EMPTY.progress.copy(
            battleRoundsRemaining = battleRoundsRemaining,
            isFinalCultivationRound = isFinalCultivationRound
        ),
        self = DecisionContext.EMPTY.self.copy(
            board = DecisionContext.EMPTY.self.board.copy(
                id = PlayerId(1),
                creature = owned.mapIndexed(::view)
            )
        )
    )

    private fun view(index: Int, card: PlantCard) = CreatureCardView(
        id = CreatureCardId(index + 1),
        name = card.name,
        title = card.title,
        type = card.type,
        cost = card.cost,
        effect = card.effect,
        scoringRule = card.scoringRule,
        side = CreatureSide.LEFT,
        position = CreaturePosition(-(index + 1), 0),
        facing = CreatureCard.Facing.FACE_UP,
        isSnippable = true
    )

    private fun plant(
        name: String,
        effect: GameEffect,
        type: PlantType = PlantType.ROOT,
        cost: Int = 9,
        vp: Int = 1
    ) = PlantCard(
        quantity = 6,
        name = name,
        title = name,
        type = type,
        cost = cost,
        lineIcon = null,
        vpIcon = "",
        typeIcon = "",
        fgColor = "",
        textColor = "",
        fullImage = "",
        backgroundImage = "",
        cardBackgroundImage = "",
        effect = effect,
        scoringRule = PlantScoringRule.Fixed(vp)
    )
}
