package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.simulation.v35.experiment.baseline.loadCatalogs
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementChoice
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementDecision
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.EngagementPolicy
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.HumanGuidedEngagementPolicy
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.ThreeEngagementBattle
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.common.FirstGameDefault
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.game.round.RoundCoordinator
import dugsolutions.leaf.v35.game.round.RoundExecutor
import dugsolutions.leaf.v35.game.round.battle.BattleRound
import dugsolutions.leaf.v35.game.round.cultivation.CultivationRound
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.PlayerBoardView
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationStrategy
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoning
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.round.domain.RoundCard
import org.junit.jupiter.api.Test
import org.koin.dsl.koinApplication
import java.io.File
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Records every Main decision where a Plant could be activated with some effect, with the player's own score for each
 * option. Watching changes no game. Set `LEAF_ACTIVATION_CAPTURE` to a folder (and `LEAF_ACTIVATION_GAMES`) to keep the
 * positions as one JSON object a line, for choosing designer scenarios.
 */
class DeclinedActivationCaptureTest {
    companion object {
        private const val SEED = 20261223000L
        private val TARGETS = setOf("Vine_07_04", "Flower_11_03")
        private val ROSTER = Path.of("data/players/rosters/frozen-v39-02.properties")
    }

    private class Recorder(val seed: Long, val names: List<String>, val out: MutableList<String>) {
        lateinit var game: Game
        private val reasons = mutableListOf<DecisionReasoning>()

        fun watch(factory: PlayerDecisionFactory) = object : PlayerDecisionFactory {
            override fun create() = error("The engine supplies a randomizer and a sink")
            override fun create(strategyRandomizer: StrategyRandomizer) = create(strategyRandomizer, DecisionReasoningSink.NONE)
            override fun create(strategyRandomizer: StrategyRandomizer, reasoningSink: DecisionReasoningSink): DecisionDirector {
                val director = factory.create(strategyRandomizer, DecisionReasoningSink { reasons += it; reasoningSink.record(it) })
                val inner = director.cultivation
                return director.copy(cultivation = object : CultivationStrategy by inner {
                    override fun chooseAction(request: ChooseCultivationActionRequest): CultivationAction {
                        reasons.clear()
                        return inner.chooseAction(request).also { choice ->
                            val legal = request.legalChoices.mapNotNull {
                                ((it as? CultivationAction.Main)?.action as? CultivationMainAction.ActivatePlant)?.takeUnless { a -> a.noEffect }?.card
                            }
                            val taken = ((choice as? CultivationAction.Main)?.action as? CultivationMainAction.ActivatePlant)?.card
                            record("CULTIVATION", null, request.mainActionsRemaining, legal, taken, choice.toString(), request.context, request.roundCard, true)
                        }
                    }
                })
            }
        }

        fun battle(policy: HumanGuidedEngagementPolicy, card: RoundCard) = EngagementPolicy { request: EngagementDecision ->
            reasons.clear()
            policy.choose(request).also { choice ->
                val legal = request.legalMains.mapNotNull { (it as? BattleMainAction.ActivatePlant)?.takeUnless { a -> a.noEffect }?.card }
                val main = when (choice) {
                    is EngagementChoice.Main -> choice.action
                    is EngagementChoice.Support -> (choice.action as? BattleSupportAction.UseSunlight)?.mainAction
                    EngagementChoice.Pass -> null
                }
                record("BATTLE", request.row.name, request.normalMainsRemaining, legal, (main as? BattleMainAction.ActivatePlant)?.card,
                    choice.toString(), request.context, card, policy.mainPlan(request.playerId, request.row)?.spendNow)
            }
        }

        private fun record(phase: String, row: String?, mains: Int, legal: List<CreatureCard>, taken: CreatureCard?, choice: String,
                           context: DecisionContext, card: RoundCard, offered: Boolean?) {
            val targets = legal.filter { it.card.name in TARGETS }
            if (targets.isEmpty()) return
            val me = context.self.board
            for (target in targets.distinctBy { it.card.name }) out += json(linkedMapOf(
                "seed" to seed, "player" to names[me.id.value - game.players.first().id.value], "round" to game.roundNumber,
                "rounds" to context.progress.totalRounds, "phase" to phase, "row" to row, "mains" to mains,
                "upcoming" to context.progress.upcomingRoundTypes.map { it.name }, "card" to target.card.title,
                "taken" to (taken?.card?.name == target.card.name), "offered" to offered, "choice" to choice,
                "round_effects" to listOf(card.firstEffect.effect.name, card.secondEffect.effect.name),
                "me" to board(me), "opponents" to context.opponents.map { board(it.board) },
                "rows" to context.battle?.rows?.map { it.toString() },
                "decisions" to reasons.map { r -> r.alternatives.map { a -> linkedMapOf("option" to a.choiceLabel, "score" to a.total,
                    "base" to a.baseScore, "selected" to a.selected, "why" to a.adjustments.map { "${it.amount} ${it.reason}" }) } }
            ))
        }

        private fun board(b: PlayerBoardView) = linkedMapOf(
            "vp" to b.vp, "hand" to b.hand.map { "D${it.sides}=${it.value}" }, "supply" to b.supply.map { "D${it.sides}" },
            "discard" to b.discard.map { "D${it.sides}" }, "bees" to b.bees, "worms" to b.worms, "water" to b.water, "sunlight" to b.sunlight,
            "mulch" to b.mulch.size, "butterflies" to b.butterflies.size,
            "ready" to b.creature.filter { it.isFaceUp }.map { it.title }, "spent" to b.creature.filter { it.isFaceDown }.map { it.title })

        private fun json(value: Any?): String = when (value) {
            null -> "null"
            is Number, is Boolean -> value.toString()
            is Map<*, *> -> value.entries.joinToString(",", "{", "}") { json(it.key.toString()) + ":" + json(it.value) }
            is Iterable<*> -> value.joinToString(",", "[", "]") { json(it) }
            else -> "\"" + value.toString().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
        }
    }

    @Test fun `positions are recorded with every option's score, and watching changes no game`() {
        val folder = System.getenv("LEAF_ACTIVATION_CAPTURE")?.let(::File)
        val games = System.getenv("LEAF_ACTIVATION_GAMES")?.toInt() ?: 12
        val app = koinApplication { modules(appModules) }
        try {
            val koin = app.koin
            loadCatalogs(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
            val grove = FirstGameDefault.PLANT_NAMES.map { requireNotNull(koin.get<PlantCardManager>().getCard(it)) }
            // While Human Baseline's code is being changed no published player loads; `LEAF_ACTIVATION_PLAYER=checkout`
            // records the checkout's own Human Baseline against itself instead.
            val checkout = System.getenv("LEAF_ACTIVATION_PLAYER") == "checkout"
            val players = if (checkout) mapOf("checkout" to PlayerDecisionFactory.humanBaseline())
                else ReferenceRoster.load(ROSTER).members.associate { it.name to it.profile.decisionFactory }
            val lines = mutableListOf<String>()
            repeat(games) { i ->
                // Human Baseline against itself, then against the learned buyer, which buys Vine Yield more often.
                val names = if (checkout) listOf("checkout", "checkout") else when (i % 4) {
                    0, 2 -> listOf("HB-v39-02-C", "HB-v39-02-C")
                    1 -> listOf("HB-v39-02-C", "LB-v39-02-A")
                    else -> listOf("LB-v39-02-A", "HB-v39-02-C")
                }
                val recorder = Recorder(SEED + i, names, lines)
                fun game(watched: Boolean) = koin.get<GameFactory>()(GameConfig(
                    selectedPlantCards = grove, seed = SEED + i, strategySeed = SEED + 1_000_000 + i,
                    playerDecisionFactories = names.map { players.getValue(it).let { f -> if (watched) recorder.watch(f) else f } }))
                val game = game(true).also { recorder.game = it }
                val battle = koin.get<BattleRound>()
                GameRunner(RoundCoordinator(koin.get<CultivationRound>(), battle, object : RoundExecutor {
                    override fun execute(game: Game, roundCard: RoundCard) {
                        battle.executeOpeningDraw(game)
                        val placement = battle.executeRankAndPlace(game)
                        ThreeEngagementBattle(battle).execute(game, placement.battleState,
                            recorder.battle(HumanGuidedEngagementPolicy(game), roundCard))
                    }
                })).run(game)
                if (i < 4) {
                    val plain = game(false).also { koin.get<GameRunner>().run(it) }
                    assertEquals(plain.chronicle.entries, game.chronicle.entries, "game $i")
                }
            }
            println("ACTIVATION_POSITIONS,games=$games,positions=${lines.size}")
            assertTrue(lines.isNotEmpty())
            folder?.let { it.mkdirs(); File(it, "positions.jsonl").writeText(lines.joinToString("\n", postfix = "\n")) }
        } finally { app.close() }
    }
}
