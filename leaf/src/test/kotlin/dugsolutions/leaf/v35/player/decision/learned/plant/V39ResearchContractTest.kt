package dugsolutions.leaf.v35.player.decision.learned.plant

import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.baseline.effect.HumanBaselineEffectStrategy
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.effect.*
import dugsolutions.leaf.v35.player.decision.plant.*
import java.nio.file.Files
import kotlin.test.*

class V39ResearchContractTest {
    @Test fun eachAdapterRecordsTheActualLegalSelection() {
        val context = DecisionContext.EMPTY
        val root = EffectPlantChoice(CreatureCardId(1), "Root_05_01", true)
        val replacements = listOf("Root_07_01", "Root_07_02").map { TransplantChoice(root, it) }
        val shifts = listOf(1, 2).map { ShiftTarget(PlayerId(it), root) }
        val branches = listOf(DrawOrVine.DRAW, DrawOrVine.VINE)
        fun exercise(policy: PlantEffectPolicy): List<PlantEffectDecisionRecord> {
            val records = mutableListOf<PlantEffectDecisionRecord>()
            fun <T : Any> force(id: String, effect: GameEffect, kind: String, legal: List<T>, act: (EffectStrategy) -> T) {
                val trace = PlantEffectDecisionTrace { records.add(it) }
                val strategy = policy.strategyFor(PlantEffectSource(id, effect, trace), HumanBaselineEffectStrategy())
                val before = records.size
                val selected = act(strategy)
                assertTrue(selected in legal)
                assertEquals(before + 1, records.size)
                val record = records.last()
                assertEquals(kind, record.decisionKind)
                assertEquals(legal.map(::plantEffectChoiceId), record.legalChoiceIds)
                assertEquals(plantEffectChoiceId(selected), record.selectedChoiceId)
                assertEquals(legal.size, record.legalChoiceIds.distinct().size)
            }
            force("Root_07_03", GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY, "TRANSPLANT", replacements) {
                it.chooseTransplant(ChooseTransplantRequest(replacements, context))
            }
            force("Vine_07_01", GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE, "SHIFT", shifts) {
                it.chooseShiftTarget(ChooseShiftTargetRequest(shifts, context))
            }
            force("Flower_17_04", GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE, "DRAW_OR_VINE", branches) {
                it.chooseDrawOrVine(ChooseDrawOrVineRequest(branches, context))
            }
            return records
        }
        for (policy in listOf(HumanPlantEffectPolicy(), LearnedPlantEffectPolicy(LearnedPlantEffectWeights.zeros()))) {
            assertEquals(exercise(policy), exercise(policy))
        }
    }

    @Test fun identityChecksApplyBeforeParsingWeightsOrInterventions() {
        val path = Files.createTempFile("policy", ".weights")
        try {
            LearnedPlantEffectWeights.zeros().save(path)
            val text = Files.readString(path)
            assertTrue(text.startsWith(ResearchIdentity.header("weights")))
            LearnedPlantEffectWeights.load(path)
            for (wrong in listOf("rules=v38", ResearchIdentity.key(GameMode.TRAINING), "catalog=other")) {
                Files.writeString(path, text.replace(ResearchIdentity.key(GameMode.FULL), wrong))
                val error = assertFailsWith<IllegalArgumentException> { LearnedPlantEffectWeights.load(path) }
                assertTrue(error.message.orEmpty().contains("Unsupported frozen weights"))
            }
            val body = "card_id,cost\nRoot_07_03,9"
            assertFailsWith<IllegalArgumentException> { ResearchIdentity.overlay(body, "old-market.csv") }
            assertEquals(body, ResearchIdentity.overlay(ResearchIdentity.header("overlay") + "\n" + body, "current.csv"))
        } finally {
            Files.deleteIfExists(path)
        }
    }
}
