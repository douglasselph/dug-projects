package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementChoice
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementDecision
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementMainPlanSource
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementPolicy
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.HumanGuidedEngagementPolicy
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.ThreeEngagementBattle
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.round.RoundCoordinator
import dugsolutions.leaf.v35.game.round.RoundExecutor
import dugsolutions.leaf.v35.game.round.battle.BattleRound
import dugsolutions.leaf.v35.game.round.cultivation.CultivationRound
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectBattleDieRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectBattleDieChoice
import dugsolutions.leaf.v35.player.decision.effect.EffectStrategy
import dugsolutions.leaf.v35.player.decision.plant.PlantEffectPolicy
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.round.domain.RoundCard

/**
 * Watches one Plant through one game (Playground PG-09): when it could be bought or activated, when it was, and what
 * it took from an opponent's dice. It delegates every decision unchanged and draws no randomness, so an observed game
 * is the same game. It lives outside `src/main` because every reference player is frozen against that code.
 *
 * Use one per game: wrap the seats' factories with [watch], run the game with [ObservedGames], then read [seat].
 */
class TargetCardObserver(private val targetId: String) {
    companion object {
        val COLUMNS = listOf(
            "buy_rounds", "target_buy_rounds_in_stock", "target_buy_rounds_legal",
            "target_cultivations_legal", "target_cultivations_chosen",
            "strikes_faced", "target_strikes_legal", "target_strikes_chosen",
            "target_rounds_activated_twice", "output_opponent_dice_reduced", "output_opponent_pips_reduced"
        )
    }

    /** One player's turn at one Strike. */
    private data class Strike(val round: Int, val player: PlayerId, val row: StrikeRow)

    private val faced = mutableSetOf<Strike>()
    private val legal = mutableSetOf<Strike>()
    private val chosen = mutableSetOf<Strike>()
    private val reductions = mutableListOf<Pair<Int, Int>>()
    private lateinit var game: Game

    internal fun begin(game: Game) {
        check(!this::game.isInitialized) { "An observer watches one game" }
        this.game = game
    }

    /** [factory]'s player at [seat], with the target's opponent-die choices recorded. */
    fun watch(seat: Int, factory: PlayerDecisionFactory): PlayerDecisionFactory = object : PlayerDecisionFactory {
        override fun create() = watched(factory.create())
        override fun create(strategyRandomizer: StrategyRandomizer) = watched(factory.create(strategyRandomizer))
        override fun create(strategyRandomizer: StrategyRandomizer, reasoningSink: DecisionReasoningSink) =
            watched(factory.create(strategyRandomizer, reasoningSink))

        private fun watched(director: DecisionDirector): DecisionDirector {
            val inner = director.plantEffect
            return director.copy(plantEffect = PlantEffectPolicy { source, fallback ->
                val strategy = inner.strategyFor(source, fallback)
                if (source.plantId != targetId || source.effect != GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE) strategy
                else object : EffectStrategy by strategy {
                    override fun chooseBattleDie(request: ChooseEffectBattleDieRequest) =
                        strategy.chooseBattleDie(request).also { reduced(seat, it) }
                }
            })
        }
    }

    /** The engine reduces the chosen die by 2 per grafted Vine, and a die never goes below 1. */
    private fun reduced(seat: Int, choice: EffectBattleDieChoice) {
        val player = game.players[seat]
        if (choice.ownerId == player.id) return
        reductions += seat to minOf(2 * player.creature.vines.size, choice.die.value - 1)
    }

    internal fun engagement(request: EngagementDecision, choice: EngagementChoice) {
        val strike = Strike(game.roundNumber, request.playerId, request.row)
        faced += strike
        val funded = request.legalSupports.mapNotNull { (it as? BattleSupportAction.UseSunlight)?.mainAction }
        if ((request.legalMains + funded).any(::isTarget)) legal += strike
        val taken = when (choice) {
            is EngagementChoice.Main -> choice.action
            is EngagementChoice.Support -> (choice.action as? BattleSupportAction.UseSunlight)?.mainAction
            EngagementChoice.Pass -> null
        }
        if (taken != null && isTarget(taken)) chosen += strike
    }

    /** An activation that would do nothing is not an opportunity. */
    private fun isTarget(action: BattleMainAction) =
        action is BattleMainAction.ActivatePlant && !action.noEffect && action.card.card.name == targetId

    /** [COLUMNS] for one seat of the finished game. */
    fun seat(seat: Int): List<Int> {
        val id = game.players[seat].id
        var round = 0
        val buys = mutableMapOf<Int, MutableList<GameEntry.BuyDecision>>()
        val legalMains = mutableSetOf<Int>()
        val chosenMains = mutableSetOf<Int>()
        val activations = mutableMapOf<Int, Int>()
        for (entry in game.chronicle.entries) when (entry) {
            is GameEntry.RoundRevealed -> round = entry.roundNumber
            is GameEntry.BuyDecision -> if (entry.playerId == id) buys.getOrPut(round) { mutableListOf() } += entry
            is GameEntry.RoundEffectChoice -> if (entry.playerId == id && entry.phase == ChroniclePhase.CULTIVATION) {
                if (targetId in entry.legalPlantCardNames) legalMains += round
                if (entry.selectedPlantCardName == targetId) chosenMains += round
            }
            is GameEntry.EffectResolved -> if (entry.playerId == id && entry.sourceKind == EffectSourceKind.PLANT &&
                entry.sourceName == targetId) activations.merge(round, 1, Int::plus)
            else -> Unit
        }
        fun buyRounds(test: (Int, Boolean) -> Boolean) = buys.count { (_, decisions) ->
            decisions.any { d -> d.plants.any { it.cardName == targetId && test(it.remainingSupply, it.legal) } }
        }
        val mine = reductions.filter { it.first == seat }.map { it.second }
        return listOf(
            buys.size, buyRounds { stock, _ -> stock > 0 }, buyRounds { _, legal -> legal },
            legalMains.size, chosenMains.size,
            faced.count { it.player == id }, legal.count { it.player == id }, chosen.count { it.player == id },
            activations.count { it.value > 1 }, mine.count { it > 0 }, mine.sum()
        )
    }
}

/**
 * Runs games as the standard [GameRunner] does, telling a [TargetCardObserver] what each Battle turn offered. The
 * Battle steps are those of the engine's own Three Engagements executor.
 */
class ObservedGames(cultivation: CultivationRound, battle: BattleRound) {
    private var observer: TargetCardObserver? = null

    private val runner = GameRunner(RoundCoordinator(cultivation, battle, object : RoundExecutor {
        override fun execute(game: Game, roundCard: RoundCard) {
            battle.executeOpeningDraw(game)
            val placement = battle.executeRankAndPlace(game)
            val policy = HumanGuidedEngagementPolicy(game)
            ThreeEngagementBattle(battle).execute(game, placement.battleState,
                object : EngagementPolicy, EngagementMainPlanSource by policy {
                    override fun choose(request: EngagementDecision): EngagementChoice =
                        policy.choose(request).also { observer!!.engagement(request, it) }
                })
        }
    }))

    fun run(game: Game, observer: TargetCardObserver) = try {
        this.observer = observer
        observer.begin(game)
        runner.run(game)
    } finally {
        this.observer = null
    }
}
