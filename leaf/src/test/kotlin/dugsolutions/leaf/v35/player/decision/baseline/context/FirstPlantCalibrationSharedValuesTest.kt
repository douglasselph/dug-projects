package dugsolutions.leaf.v35.player.decision.baseline.context

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FirstPlantCalibrationSharedValuesTest {
    @Test
    fun `immediate refresh cancels Battle preservation and creates positive shared value`() {
        val root = card(1, "Root_05_02", GameEffect.RAISE_DIE_PLUS_4, CreatureCard.Facing.FACE_UP)
        val queen = card(2, "Flower_17_04", GameEffect.DRAW_TWO_DICE, CreatureCard.Facing.FACE_DOWN)
        val context = context(root, queen)
        val refreshValue = CreatureRefreshValue()
        val refresh = refreshValue.observe(context, root)
        val preservation = PhasePreservationValue().observe(context, root)

        assertTrue(refresh.immediateRefresh)
        assertTrue(refreshValue.priorityAdjustment(refresh) > 0)
        assertEquals(0, PhasePreservationValue().priorityAdjustment(preservation))
    }

    @Test
    /** Designer, 17 Dec (R-14): an on-scale card costs the full cap; Queen's Battle base reaches the cap too. */
    fun `Root Four More on the one value scale carries the full hold cap, as much as Queen`() {
        val root = card(1, "Root_05_02", GameEffect.RAISE_DIE_PLUS_4, CreatureCard.Facing.FACE_UP)
        val queen = card(2, "Flower_17_04", GameEffect.DRAW_TWO_DICE, CreatureCard.Facing.FACE_UP)
        val spent = card(3, "Root_09_02", GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE, CreatureCard.Facing.FACE_DOWN)
        val context = context(root, queen, spent)
        val preservation = PhasePreservationValue()

        val rootPenalty = preservation.priorityAdjustment(preservation.observe(context, root))
        val queenPenalty = preservation.priorityAdjustment(preservation.observe(context, queen))
        // Both at the cap, halved alike by the two-action Refresh opportunity (two Ready Plants).
        assertEquals(-HumanBaselinePolicy().holdForBattleMaxPenalty(context) / 2, rootPenalty)
        assertEquals(rootPenalty, queenPenalty)
    }

    @Test
    fun `a surplus Ready Plant that Battle's two Main Actions would not reach costs nothing to spend`() {
        val (weak, cards) = threeReadyWithWeakest()
        val preservation = PhasePreservationValue(OFF_SCALE)
        val observation = preservation.observe(context(*cards), weak)

        assertEquals(2, observation.battleActivationCapacity)
        assertTrue(observation.surplusForBattle)
        assertEquals(0, preservation.priorityAdjustment(observation))
    }

    @Test
    fun `Sunlight, Growth Pops and chain links raise Battle capacity so the same Plant is held`() {
        val (weak, cards) = threeReadyWithWeakest()
        val preservation = PhasePreservationValue(OFF_SCALE)
        val sunlit = context(*cards).let { it.copy(self = it.self.copy(board = it.self.board.copy(sunlight = 1))) }
        val popped = context(*cards).let { it.copy(self = it.self.copy(board = it.self.board.copy(earnedGrowthPops = listOf(5)))) }
        val chain = card(4, "Vine_09_03", GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT, CreatureCard.Facing.FACE_UP)
        val chained = context(*(cards + chain))

        for (context in listOf(sunlit, popped)) {
            assertEquals(3, preservation.observe(context, weak).battleActivationCapacity)
            assertTrue(preservation.priorityAdjustment(preservation.observe(context, weak), context) < 0)
        }
        assertEquals(3, preservation.observe(chained, weak).battleActivationCapacity)
    }

    @Test
    fun `holding cost halves with Water and ends once Battle is two or more rounds away`() {
        val root = card(1, "Root_05_02", GameEffect.RAISE_DIE_PLUS_4, CreatureCard.Facing.FACE_UP)
        val spent = card(2, "Root_09_02", GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE, CreatureCard.Facing.FACE_DOWN)
        val spent2 = card(3, "Root_07_01", GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE, CreatureCard.Facing.FACE_DOWN)
        val preservation = PhasePreservationValue()
        fun penalty(context: DecisionContext) = preservation.priorityAdjustment(preservation.observe(context, root), context)
        // Root is the only Ready card: spending it Refreshes the Creature, so no holding cost.
        assertEquals(0, penalty(context(root, spent, spent2)))

        val other = card(4, "Flower_17_04", GameEffect.DRAW_TWO_DICE, CreatureCard.Facing.FACE_DOWN)
        val ready2 = card(5, "Root_05_01", GameEffect.DOUBLE_DIE_DRAW_IF_MAX, CreatureCard.Facing.FACE_UP)
        val ready3 = card(6, "Root_05_04", GameEffect.DOUBLE_DIE_DRAW_IF_MAX, CreatureCard.Facing.FACE_UP)
        val next = context(root, ready2, ready3, other).let {
            it.copy(self = it.self.copy(board = it.self.board.copy(sunlight = 2)))
        }
        val full = penalty(next)
        assertTrue(full < 0)

        val twoAway = next.copy(progress = next.progress.copy(upcomingRoundTypes = listOf(RoundCardType.CULTIVATION, RoundCardType.BATTLE)))
        // Designer, 17 Dec (R-15): no holding cost two rounds away; a lot can happen in a full extra round.
        assertEquals(0, penalty(twoAway))
        val threeAway = next.copy(progress = next.progress.copy(
            upcomingRoundTypes = listOf(RoundCardType.CULTIVATION, RoundCardType.CULTIVATION, RoundCardType.BATTLE)))
        assertEquals(0, penalty(threeAway))
        val watered = next.copy(self = next.self.copy(board = next.self.board.copy(water = 1)))
        assertEquals(full / 2, penalty(watered))
    }

    @Test
    fun `holding cost follows the policy settings`() {
        val (weak, cards) = threeReadyWithWeakest()
        val context = context(*cards).let { it.copy(self = it.self.copy(board = it.self.board.copy(sunlight = 1))) }
        // The percentage applies to off-scale cards; the cap bounds both (the weakest card here is off scale).
        val none = object : HumanBaselinePolicy() {
            override fun holdForBattlePercentOfBattleValue(context: DecisionContext): Int = 0
            override fun holdForBattleMaxPenalty(context: DecisionContext): Int = 0
        }
        val preservation = PhasePreservationValue(OFF_SCALE, policy = none)
        assertEquals(0, preservation.priorityAdjustment(preservation.observe(context, weak), context))
    }

    /**
     * Three off-scale Ready Plants and one spent; the first returned is the weakest in Battle. Every real Plant is
     * on the one value scale (an on-scale card is never surplus; designer, 17 Dec), so these are test-only cards
     * with hand-set Battle bases, scored by [OFF_SCALE]. Their plain effects keep chain links out of capacity.
     */
    private fun threeReadyWithWeakest(): Pair<CreatureCardView, Array<CreatureCardView>> {
        val ready = listOf(
            card(1, "Flower_90_01", GameEffect.DRAW_TWO_DICE, CreatureCard.Facing.FACE_UP),
            card(2, "Flower_90_02", GameEffect.DRAW_TWO_DICE, CreatureCard.Facing.FACE_UP),
            card(3, "Flower_90_03", GameEffect.DRAW_TWO_DICE, CreatureCard.Facing.FACE_UP)
        )
        val weak = ready.minBy { OFF_SCALE.forPlant(it).battlePlayBase }
        check(ready.count { OFF_SCALE.forPlant(it).battlePlayBase == OFF_SCALE.forPlant(weak).battlePlayBase } == 1) {
            "Test needs a unique weakest Battle card"
        }
        val spent = card(9, "Root_09_02", GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE, CreatureCard.Facing.FACE_DOWN)
        return weak to (ready + spent).toTypedArray()
    }

    private class OffScale(name: String, battle: Int) :
        dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer(setOf(name), GameEffect.DRAW_TWO_DICE, battle, battle)

    private val OFF_SCALE = dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry(
        dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry.defaultScorers() +
            listOf(OffScale("Flower_90_01", 82), OffScale("Flower_90_02", 85), OffScale("Flower_90_03", 104))
    )

    private fun context(vararg cards: CreatureCardView): DecisionContext {
        val base = DecisionContext.EMPTY
        return base.copy(
            phase = RoundCardType.CULTIVATION,
            progress = base.progress.copy(upcomingRoundTypes = listOf(RoundCardType.BATTLE)),
            self = base.self.copy(board = base.self.board.copy(creature = cards.toList()))
        )
    }

    private fun card(id: Int, name: String, effect: GameEffect, facing: CreatureCard.Facing) = CreatureCardView(
        id = CreatureCardId(id), name = name, title = name,
        type = if (name.startsWith("Flower")) PlantType.FLOWER else if (name.startsWith("Vine")) PlantType.VINE else PlantType.ROOT,
        cost = name.split("_")[1].toInt(),
        effect = effect, scoringRule = PlantScoringRule.Fixed(1), side = CreatureSide.LEFT,
        position = CreaturePosition(-id, 0), facing = facing, isSnippable = true
    )
}
