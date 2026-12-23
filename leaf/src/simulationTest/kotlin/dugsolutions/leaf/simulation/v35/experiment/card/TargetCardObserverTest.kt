package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.simulation.v35.experiment.baseline.loadCatalogs
import dugsolutions.leaf.v35.common.FirstGameDefault
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleStrategy
import dugsolutions.leaf.v35.player.decision.battle.BattleTurnAction
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleFirstMainActionRequest
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleTurnActionRequest
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectBattleDieRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectStrategy
import dugsolutions.leaf.v35.player.decision.plant.PlantEffectPolicy
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.koin.dsl.koinApplication
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** PG-09: watching a card changes no game, and what is reported agrees with the game's own record. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TargetCardObserverTest {
    companion object {
        private const val SEED = 20261222900L
        private const val GAMES = 40
        private val CARDS = listOf("Root_05_02", "Vine_07_04", "Flower_11_03")
    }

    private val app = koinApplication { modules(appModules) }
    private val koin = app.koin.also { loadCatalogs(it.get(), it.get(), it.get(), it.get(), it.get(), it.get()) }
    private val grove = FirstGameDefault.PLANT_NAMES.map { requireNotNull(koin.get<PlantCardManager>().getCard(it)) }

    @AfterAll fun close() = app.close()

    private fun game(sample: Int, watch: (Int, PlayerDecisionFactory) -> PlayerDecisionFactory = { _, f -> f },
                     effects: Map<Int, Map<String, GameEffect>> = emptyMap()): Game =
        koin.get<GameFactory>()(GameConfig(
            selectedPlantCards = grove,
            playerDecisionFactories = List(2) { watch(it, PlayerDecisionFactory.humanBaseline()) },
            seed = SEED + sample, strategySeed = SEED + 1_000 + sample, researchPlantEffectsBySeat = effects
        ))

    private fun observed(card: String, sample: Int, effects: Map<Int, Map<String, GameEffect>> = emptyMap()): Pair<Game, List<Map<String, Int>>> {
        val observer = TargetCardObserver(card)
        val game = game(sample, observer::watch, effects)
        ObservedGames(koin.get(), koin.get()).run(game, observer)
        return game to (0..1).map { TargetCardObserver.COLUMNS.zip(observer.seat(it)).toMap() }
    }

    @Test fun `an observed game is the ordinary game, entry for entry`() {
        CARDS.forEachIndexed { i, card ->
            val plain = game(i).also { koin.get<GameRunner>().run(it) }
            assertEquals(plain.chronicle.entries, observed(card, i).first.chronicle.entries, card)
        }
    }

    @Test fun `each step contains the next, and every card has Battle opportunities`() {
        for (card in CARDS) {
            val seats = (0 until GAMES).flatMap { observed(card, it).second }
            val sum = { column: String -> seats.sumOf { it.getValue(column) } }
            println("TARGET_OBSERVED,$card," + TargetCardObserver.COLUMNS.joinToString(",") { "$it=${sum(it)}" })
            seats.forEach { s ->
                assertTrue(s.getValue("target_buy_rounds_legal") <= s.getValue("target_buy_rounds_in_stock"))
                assertTrue(s.getValue("target_buy_rounds_in_stock") <= s.getValue("buy_rounds"))
                assertTrue(s.getValue("target_cultivations_chosen") <= s.getValue("target_cultivations_legal"))
                assertTrue(s.getValue("target_strikes_chosen") <= s.getValue("target_strikes_legal"))
                assertTrue(s.getValue("target_strikes_legal") <= s.getValue("strikes_faced"))
            }
            assertTrue(sum("target_buy_rounds_legal") > 0 && sum("target_strikes_legal") > 0, card)
        }
    }

    /**
     * Holds the live die the engine is about to reduce, and reads it again at the next Battle decision by
     * either player, before anyone acts again. The reported pips must equal the real drop on every such die.
     */
    @Test fun `Sapping Snapdragon's reported reduction is the real drop on the opponent's die`() {
        var checked = 0
        repeat(GAMES) { sample ->
            val observer = TargetCardObserver("Flower_11_03")
            lateinit var game: Game
            var held: (() -> Unit)? = null
            fun reported(seat: Int) = observer.seat(seat)[TargetCardObserver.COLUMNS.indexOf("output_opponent_pips_reduced")]
            fun spy(seat: Int) = PlayerDecisionFactory {
                val director = DecisionDirector.humanBaseline()
                director.copy(
                    plantEffect = PlantEffectPolicy { source, fallback ->
                        val inner = director.plantEffect.strategyFor(source, fallback)
                        object : EffectStrategy by inner {
                            override fun chooseBattleDie(request: ChooseEffectBattleDieRequest) =
                                inner.chooseBattleDie(request).also { choice ->
                                    val owner = game.players.first { it.id == choice.ownerId }
                                    if (source.plantId == "Flower_11_03" && owner !== game.players[seat]) {
                                        val die = owner.dice.hand[choice.die.index]
                                        val earlier = reported(seat)
                                        held = {
                                            assertEquals(choice.die.value - die.value, reported(seat) - earlier, "game $sample")
                                            checked++
                                        }
                                    }
                                }
                        }
                    },
                    battle = object : BattleStrategy by director.battle {
                        private fun check() { held?.invoke(); held = null }
                        override fun chooseFirstMainAction(request: ChooseBattleFirstMainActionRequest): BattleMainAction {
                            check()
                            return director.battle.chooseFirstMainAction(request)
                        }
                        override fun chooseTurnAction(request: ChooseBattleTurnActionRequest): BattleTurnAction {
                            check()
                            return director.battle.chooseTurnAction(request)
                        }
                    }
                )
            }
            game = koin.get<GameFactory>()(GameConfig(
                selectedPlantCards = grove, playerDecisionFactories = List(2) { observer.watch(it, spy(it)) },
                seed = SEED + sample, strategySeed = SEED + 1_000 + sample
            ))
            ObservedGames(koin.get(), koin.get()).run(game, observer)
        }
        println("SAPPING_REAL_DROPS_CHECKED,$checked")
        assertTrue(checked > 0, "no reduction could be checked in $GAMES games")
    }

    @Test fun `a substituted effect takes nothing from the opponent`() {
        repeat(GAMES) { sample ->
            val off = mapOf("Flower_11_03" to GameEffect.RESEARCH_NO_EFFECT)
            observed("Flower_11_03", sample, mapOf(0 to off, 1 to off)).second.forEach {
                assertEquals(0, it.getValue("output_opponent_pips_reduced"))
            }
        }
    }
}
