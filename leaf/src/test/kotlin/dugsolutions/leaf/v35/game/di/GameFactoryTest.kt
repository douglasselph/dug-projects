package dugsolutions.leaf.v35.game.di

import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.grove.di.GroveFactory
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.GrovePlantResolver
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.reward.ChooseCritterRequest
import dugsolutions.leaf.v35.random.Randomizer
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameFactoryTest {

    private lateinit var factory: GameFactory
    private lateinit var selectedCards: List<PlantCard>
    private lateinit var wispManager: WispCardManager
    private lateinit var roundManager: RoundCardManager
    private lateinit var plantManager: PlantCardManager

    @BeforeEach
    fun setup() {
        val converter =
            GameEffectConverter()

        val wispRegistry =
            WispCardRegistry(converter)

        wispRegistry.loadFromCsv(
            CardDataFiles.dataPath(CardDataFiles.WISP_LIST)
        )

        wispManager =
            WispCardManager().apply {
                loadCards(wispRegistry)
            }

        val roundRegistry =
            RoundCardRegistry(converter)

        roundRegistry.loadFromCsv(
            CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)
        )

        roundManager =
            RoundCardManager().apply {
                loadCards(roundRegistry)
            }

        val plantRegistry =
            PlantCardRegistry(converter)

        plantRegistry.loadFromCsv(
            CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
            CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST)
        )

        val allPlants =
            plantRegistry.getAllCards()

        selectedCards =
            listOf(
                allPlants.first { it.type == PlantType.ROOT && it.cost == 5 },
                allPlants.first { it.type == PlantType.ROOT && it.cost == 7 },
                allPlants.first { it.type == PlantType.ROOT && it.cost == 9 },
                allPlants.first { it.type == PlantType.VINE && it.cost == 7 },
                allPlants.first { it.type == PlantType.VINE && it.cost == 9 },
                allPlants.first { it.type == PlantType.VINE && it.cost == 11 },
                allPlants.first { it.type == PlantType.FLOWER && it.cost == 11 },
                allPlants.first { it.type == PlantType.FLOWER && it.cost == 14 },
                allPlants.first { it.type == PlantType.FLOWER && it.cost == 17 }
            )

        plantManager = PlantCardManager().apply { loadCards(plantRegistry) }

        factory =
            GameFactory(
                groveFactory =
                    GroveFactory(
                        wispCardManager =
                            wispManager
                    ),
                roundCardManager =
                    roundManager,
                grovePlantResolver =
                    GrovePlantResolver(plantManager)
            )
    }

    @Test
    fun invoke_withoutPlantOverrides_resolvesAReproducibleRulesLegalGrove() {
        fun names(seed: Long): List<String> {
            val game = factory(
                GameConfig.humanBaseline(seed = seed, strategySeed = 999L)
            )
            return game.grove.plantMarket.stacks.map { it.card.name }
        }

        val first = names(12000L)
        val repeated = names(12000L)

        assertEquals(first, repeated)
        assertEquals(9, first.size)
    }

    @Test
    fun invoke_createsRequestedPlayersWithLocalIdsAndStartingDice() {
        val game =
            factory(
                GameConfig.baseline(
                    selectedPlantCards =
                        selectedCards,
                    numPlayers = 4,
                    seed = 100L
                )
            )

        assertEquals(
            listOf(1, 2, 3, 4),
            game.players.map {
                it.id.value
            }
        )

        game.players.forEach { player ->
            assertEquals(
                6,
                player.dice.supplySize
            )
            assertEquals(
                3,
                player.dice.supply.count {
                    it.sides == 4
                }
            )
            assertEquals(
                3,
                player.dice.supply.count {
                    it.sides == 6
                }
            )
            assertTrue(
                player.dice.hand.isEmpty()
            )
            assertTrue(
                player.dice.discard.isEmpty()
            )
        }
    }

    @Test
    fun invoke_setsUpConfiguredRoundDeck() {
        val game =
            factory(
                GameConfig.baseline(
                    selectedPlantCards =
                        selectedCards,
                    numPlayers = 2,
                    roundSetup =
                        GameRoundSetup.Ordered(
                            cultivationRounds = 5,
                            battleRounds = 3
                        ),
                    seed = 200L
                )
            )

        assertEquals(
            8,
            game.roundDeck.remaining
        )

        assertTrue(
            game.roundDeck.cards.cards
                .take(5)
                .all {
                    it.type ==
                        RoundCardType.CULTIVATION
                }
        )

        assertTrue(
            game.roundDeck.cards.cards
                .drop(5)
                .all {
                    it.type ==
                        RoundCardType.BATTLE
                }
        )
    }

    @Test
    fun sameReusableConfig_createsFreshDecisionDirectors() {
        val config =
            GameConfig.baseline(
                selectedPlantCards =
                    selectedCards,
                numPlayers = 2,
                roundSetup =
                    GameRoundSetup.Ordered(
                        cultivationRounds = 1,
                        battleRounds = 1
                    ),
                seed = 300L
            )

        val first =
            factory(config)

        val second =
            factory(config)

        assertFalse(
            first.players[0].decisions ===
                second.players[0].decisions
        )

        assertFalse(
            first.players[1].decisions ===
                second.players[1].decisions
        )
    }

    @Test
    fun sameSeed_producesSameInitialRoundAndWispDeckOrder() {
        val config =
            GameConfig.baseline(
                selectedPlantCards =
                    selectedCards,
                numPlayers = 2,
                roundSetup =
                    GameRoundSetup.Ordered(
                        cultivationRounds = 5,
                        battleRounds = 3
                    ),
                seed = 12345L
            )

        val first =
            factory(config)

        val second =
            factory(config)

        assertEquals(
            first.roundDeck.cards.cards.map {
                it.name
            },
            second.roundDeck.cards.cards.map {
                it.name
            }
        )

        assertEquals(
            first.grove.wispDeck.cards.cards.map {
                it.name
            },
            second.grove.wispDeck.cards.cards.map {
                it.name
            }
        )
    }

    @Test
    fun recordDecisionReasoning_enabledWritesSelectedHumanBaselineScoreToGameChronicle() {
        val game = factory(
            GameConfig.humanBaseline(
                selectedPlantCards = selectedCards,
                numPlayers = 2,
                seed = 123L,
                recordDecisionReasoning = true
            )
        )
        val context = DecisionContext.EMPTY.copy(
            phase = RoundCardType.CULTIVATION,
            progress = DecisionContext.EMPTY.progress.copy(
                currentCultivationRoundNumber = 1
            )
        )

        game.players.first().decisions.reward.chooseCritter(
            ChooseCritterRequest(
                legalChoices = listOf(Critter.BEE, Critter.WORM),
                ownedCritters = emptyList(),
                context = context
            )
        )

        val reasoningEntries =
            game.chronicle.entries.filterIsInstance<GameEntry.DecisionReasoning>()

        assertEquals(1, reasoningEntries.size)
        assertEquals(game.players.first().id, reasoningEntries.single().playerId)
        assertEquals("BEE", reasoningEntries.single().choiceLabel)
        assertTrue(
            reasoningEntries.single().adjustments.any { adjustment ->
                adjustment.reason == "Ordinary Critter reward preference"
            }
        )
    }

    @Test
    fun chronicleDetail_enabledAlsoRecordsSelectedHumanBaselineScore() {
        val game = factory(
            GameConfig.humanBaseline(
                selectedPlantCards = selectedCards,
                numPlayers = 2,
                seed = 321L,
                chronicleDetail = true
            )
        )
        val context = DecisionContext.EMPTY.copy(
            phase = RoundCardType.CULTIVATION,
            progress = DecisionContext.EMPTY.progress.copy(
                currentCultivationRoundNumber = 1
            )
        )

        game.players.first().decisions.reward.chooseCritter(
            ChooseCritterRequest(
                legalChoices = listOf(Critter.BEE, Critter.WORM),
                ownedCritters = emptyList(),
                context = context
            )
        )

        assertEquals(
            1,
            game.chronicle.entries.filterIsInstance<GameEntry.DecisionReasoning>().size
        )
    }

    @Test
    fun recordDecisionReasoning_disabledByDefaultDoesNotWriteScoreEntries() {
        val game = factory(
            GameConfig.humanBaseline(
                selectedPlantCards = selectedCards,
                numPlayers = 2,
                seed = 456L
            )
        )
        val context = DecisionContext.EMPTY.copy(
            phase = RoundCardType.CULTIVATION,
            progress = DecisionContext.EMPTY.progress.copy(
                currentCultivationRoundNumber = 1
            )
        )

        game.players.first().decisions.reward.chooseCritter(
            ChooseCritterRequest(
                legalChoices = listOf(Critter.BEE, Critter.WORM),
                ownedCritters = emptyList(),
                context = context
            )
        )

        assertTrue(
            game.chronicle.entries.none { entry ->
                entry is GameEntry.DecisionReasoning
            }
        )
    }

    @Test
    fun strategyTieRandomness_doesNotConsumeMechanicalRandomizer() {
        val captured = mutableListOf<StrategyRandomizer>()
        val decisionFactory =
            object : PlayerDecisionFactory {
                override fun create(): DecisionDirector =
                    DecisionDirector.mechanicalControl()

                override fun create(
                    strategyRandomizer: StrategyRandomizer
                ): DecisionDirector {
                    captured += strategyRandomizer
                    return DecisionDirector.mechanicalControl()
                }
            }
        val mechanicalRandomizer = CountingRandomizer(24680L)

        factory(
            config = GameConfig(
                selectedPlantCards = selectedCards,
                playerDecisionFactories = listOf(decisionFactory, decisionFactory),
                seed = 111L,
                strategySeed = 222L
            ),
            randomizer = mechanicalRandomizer
        )

        assertEquals(2, captured.size)
        assertTrue(captured[0] !== captured[1])

        val mechanicalCallsBeforeTieBreak = mechanicalRandomizer.calls
        captured[0].nextInt(10)
        captured[1].nextInt(10)

        assertEquals(
            mechanicalCallsBeforeTieBreak,
            mechanicalRandomizer.calls
        )
    }

    @Test
    fun separateGames_doNotShareMutableGameState() {
        val config =
            GameConfig.baseline(
                selectedPlantCards =
                    selectedCards,
                numPlayers = 2,
                roundSetup =
                    GameRoundSetup.Ordered(
                        cultivationRounds = 2,
                        battleRounds = 1
                    ),
                seed = 999L
            )

        val first =
            factory(config)

        val second =
            factory(config)

        assertTrue(first !== second)
        assertTrue(
            first.randomizer !==
                second.randomizer
        )
        assertTrue(
            first.chronicle !==
                second.chronicle
        )
        assertTrue(
            first.grove !==
                second.grove
        )
        assertTrue(
            first.roundDeck !==
                second.roundDeck
        )
        assertTrue(
            first.players[0] !==
                second.players[0]
        )

        first.grove.graftBed.take(
            DieSides.D6
        )
        first.players[0].addVp(1)
        first.chronicle.record(
            Moment.Marker("first game")
        )
        first.roundDeck.next()

        assertEquals(
            8,
            first.grove.graftBed.count(
                DieSides.D6
            )
        )
        assertEquals(
            9,
            second.grove.graftBed.count(
                DieSides.D6
            )
        )

        assertEquals(
            1,
            first.players[0].vp
        )
        assertEquals(
            0,
            second.players[0].vp
        )

        assertEquals(
            1,
            first.chronicle.entries.size
        )
        assertTrue(
            second.chronicle.entries.isEmpty()
        )

        assertEquals(
            2,
            first.roundDeck.remaining
        )
        assertEquals(
            3,
            second.roundDeck.remaining
        )
    }


    @Test
    fun invoke_acceptsInjectedRandomizerAndExactDecksWithoutSetupShuffle() {
        val randomizer = ExactOnlyRandomizer()
        val roundCards = listOf(
            requireNotNull(roundManager.getCard("Resource_Compost_Mulch")),
            requireNotNull(roundManager.getCard("Battle_Bubble_Burrow"))
        )
        val wispCards = listOf(
            requireNotNull(wispManager.getCard("Wisp_Award_VP"))
        )
        val config = GameConfig.baseline(
            selectedPlantCards = selectedCards,
            numPlayers = 2,
            roundSetup = GameRoundSetup.Ordered(
                cultivationRounds = 1,
                battleRounds = 1
            )
        )

        val game = factory(
            config = config,
            randomizer = randomizer,
            exactRoundCards = roundCards,
            exactWispCards = wispCards
        )

        assertTrue(game.randomizer === randomizer)
        assertEquals(roundCards, game.roundDeck.cards.cards)
        assertEquals(wispCards, game.grove.wispDeck.cards.cards)
        assertEquals(0, randomizer.shuffleCalls)
    }

    @Test
    fun invoke_exactRoundDeckSizeMustMatchConfiguredRoundCount() {
        val config = GameConfig.baseline(
            selectedPlantCards = selectedCards,
            numPlayers = 2,
            roundSetup = GameRoundSetup.Ordered(
                cultivationRounds = 1,
                battleRounds = 1
            )
        )
        val oneRound = listOf(
            requireNotNull(roundManager.getCard("Resource_Compost_Mulch"))
        )

        kotlin.test.assertFailsWith<IllegalArgumentException> {
            factory(
                config = config,
                randomizer = ExactOnlyRandomizer(),
                exactRoundCards = oneRound,
                exactWispCards = emptyList()
            )
        }
    }

    private class CountingRandomizer(
        seed: Long
    ) : Randomizer {
        private val delegate = Randomizer.create(seed)

        var calls: Int = 0
            private set

        override fun nextBoolean(): Boolean {
            calls++
            return delegate.nextBoolean()
        }

        override fun nextInt(from: Int, until: Int): Int {
            calls++
            return delegate.nextInt(from, until)
        }

        override fun nextInt(until: Int): Int {
            calls++
            return delegate.nextInt(until)
        }

        override fun <T> randomOrNull(list: List<T>): T? {
            calls++
            return delegate.randomOrNull(list)
        }

        override fun <T> shuffled(list: List<T>): List<T> {
            calls++
            return delegate.shuffled(list)
        }
    }

    private class ExactOnlyRandomizer : Randomizer {
        var shuffleCalls: Int = 0
            private set

        override fun nextBoolean(): Boolean =
            error("No boolean randomness expected")

        override fun nextInt(from: Int, until: Int): Int =
            error("No integer randomness expected")

        override fun nextInt(until: Int): Int =
            error("No integer randomness expected")

        override fun <T> randomOrNull(list: List<T>): T? =
            error("No random selection expected")

        override fun <T> shuffled(list: List<T>): List<T> {
            shuffleCalls++
            error("Exact deck construction must not shuffle")
        }
    }

}
