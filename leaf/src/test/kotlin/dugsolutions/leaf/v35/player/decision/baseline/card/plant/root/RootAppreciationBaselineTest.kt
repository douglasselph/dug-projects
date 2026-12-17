package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionCandidate
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class RootAppreciationBaselineTest {
    @Test
    fun `a Ready Root Appreciation adds one pip to Worm acquisition and nothing to Bees`() {
        val worm = DecisionCandidate("worm", PriorityScore(50), setOf(DecisionTag.ACQUIRE_WORM))
        val bee = DecisionCandidate("bee", PriorityScore(50), setOf(DecisionTag.ACQUIRE_BEE))
        fun withAppreciation(facing: CreatureCard.Facing) = DecisionContext.EMPTY.copy(
            self = DecisionContext.EMPTY.self.copy(
                board = DecisionContext.EMPTY.self.board.copy(creature = listOf(CreatureCardView(
                    id = CreatureCardId(1), name = "Root_07_02", title = "Root Appreciation", type = PlantType.ROOT, cost = 7,
                    effect = GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT, scoringRule = PlantScoringRule.Fixed(2),
                    side = CreatureSide.LEFT, position = CreaturePosition(-1, 0), facing = facing, isSnippable = true
                )))
            )
        )
        val ready = withAppreciation(CreatureCard.Facing.FACE_UP)
        assertEquals(RootsCCardPlay.points(1.0), RootAppreciationBaseline.adjustments(ready, worm).sumOf { it.amount })
        assertEquals(0, RootAppreciationBaseline.adjustments(ready, bee).sumOf { it.amount })
        assertEquals(0, RootAppreciationBaseline.adjustments(withAppreciation(CreatureCard.Facing.FACE_DOWN), worm).sumOf { it.amount })
        assertEquals(0, RootAppreciationBaseline.adjustments(DecisionContext.EMPTY, worm).sumOf { it.amount })
    }
}
