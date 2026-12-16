package dugsolutions.leaf.integration.v35.support

import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.intervention.MechanicalInterventionFactory
import dugsolutions.leaf.v35.random.Randomizer
import dugsolutions.leaf.v35.plant.PlantValueResolver
import dugsolutions.leaf.v35.random.die.di.DieFactory

/**
 * Immutable top-level setup instructions for a deterministic integration game.
 *
 * A scenario deliberately names Plant definitions rather than embedding
 * mutable game state. [IntegrationGameHarness] resolves those names through
 * the real CSV-backed [IntegrationCatalog] and then calls the production
 * GameFactory.
 */
data class GameScenario(
    val numPlayers: Int = 2,
    val selectedPlantNames: List<String> =
        IntegrationCatalog.FIRST_GAME_PLANT_NAMES,
    val roundSetup: GameRoundSetup = GameRoundSetup.firstGame(),
    val seed: Long? = 1L,
    val dieConfig: DieFactory.Config = DieFactory.Config.RANDOM,
    val decisionFactories: List<PlayerDecisionFactory> = emptyList(),
    /** Optional exact Round draw order, expressed as stable CSV names. */
    val exactRoundNames: List<String>? = null,
    /** Optional exact Wisp draw order, expressed as stable CSV names. */
    val exactWispNames: List<String>? = null,
    /**
     * Optional per-harness Randomizer factory. When absent, GameFactory uses
     * the normal seeded production Randomizer.
     */
    val randomizerFactory: (() -> Randomizer)? = null,
    /** Strategy-only tie-breaking seed; independent from injected mechanics. */
    val strategySeed: Long? = seed,
    /** Emit scored Human Baseline decision reasoning into the game Chronicle. */
    val recordDecisionReasoning: Boolean = false,
    /** Compact Chronicle text by default; true enables full diagnostic detail. */
    val chronicleDetail: Boolean = false,
    /** Optional experiment-only mechanical intervention; fresh state per Game. */
    val mechanicalInterventionFactory: MechanicalInterventionFactory = MechanicalInterventionFactory.NONE,
    /** Optional explicit per-game Plant value/effect resolver for integration research scenarios. */
    val plantValues: PlantValueResolver = PlantValueResolver.CANONICAL,
    /** Historical integration suite validates the main-source whole-Battle executor. */
    val battleStructure: BattleStructure = BattleStructure.LEGACY_WHOLE_BATTLE,
    /** Record per-resolution research effect outputs (card-play evidence, R-07). */
    val recordResearchEffectOutputs: Boolean = false
) {
    init {
        require(numPlayers in 2..4) {
            "Integration scenario requires 2 to 4 players: $numPlayers"
        }
        require(decisionFactories.isEmpty() || decisionFactories.size == numPlayers) {
            "Decision factory count must be empty or equal numPlayers: " +
                "factories=${decisionFactories.size}, players=$numPlayers"
        }
        exactRoundNames?.let { names ->
            require(names.size == roundSetup.totalRounds) {
                "Exact Round deck size must match roundSetup.totalRounds: " +
                    "exact=${names.size}, configured=${roundSetup.totalRounds}"
            }
        }
    }

    internal fun toGameConfig(catalog: IntegrationCatalog): GameConfig {
        val factories =
            if (decisionFactories.isEmpty()) {
                List(numPlayers) { PlayerDecisionFactory.mechanicalControl() }
            } else {
                decisionFactories
            }

        return GameConfig(
            selectedPlantCards = catalog.plants(selectedPlantNames).map { card ->
                if (plantValues === LifecycleGrove) LifecycleGrove.effectiveCardFor(card) else card
            },
            playerDecisionFactories = factories,
            roundSetup = roundSetup,
            battleStructure = battleStructure,
            seed = seed,
            dieConfig = dieConfig,
            strategySeed = strategySeed,
            recordDecisionReasoning = recordDecisionReasoning,
            chronicleDetail = chronicleDetail,
            mechanicalInterventionFactory = mechanicalInterventionFactory,
            plantValues = plantValues,
            recordResearchEffectOutputs = recordResearchEffectOutputs
        )
    }
}

/**
 * Mirrors the unit lifecycle fixture. All official cost-11 Vines require unverified
 * chains. Only these explicit integration scenarios move Saplink into that slot.
 */
internal object LifecycleGrove : PlantValueResolver {
    val names = listOf(
        "Root_05_03", "Root_07_02", "Root_09_02",
        "Vine_07_03", "Vine_09_01", "Vine_09_03",
        "Flower_11_04", "Flower_14_01", "Flower_17_03"
    )

    override fun costFor(card: PlantCard): Int = if (card.name == "Vine_09_03") 11 else card.cost
    override fun isAvailable(card: PlantCard): Boolean = true
}

internal fun GameScenario.withLifecycleGrove(): GameScenario {
    require(plantValues === PlantValueResolver.CANONICAL)
    return copy(selectedPlantNames = LifecycleGrove.names, plantValues = LifecycleGrove)
}
