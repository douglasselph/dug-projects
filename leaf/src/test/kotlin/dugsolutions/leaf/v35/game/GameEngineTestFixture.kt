package dugsolutions.leaf.v35.game

import dugsolutions.leaf.v35.chronicle.GameChronicle
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.grove.Grove
import dugsolutions.leaf.v35.plant.PlantValueResolver
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.random.Randomizer
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundValueResolver
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.RoundDeck
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import dugsolutions.leaf.v35.wisp.WispDeck

internal object GameEngineTestFixture {

    fun game(
        cultivationRounds: Int = 2,
        battleRounds: Int = 2,
        seed: Long = 123L,
        players: List<Player>? = null,
        populateWispDeck: Boolean = false,
        plantValues: PlantValueResolver = PlantValueResolver.CANONICAL,
        roundValues: RoundValueResolver = RoundValueResolver.CANONICAL,
        battleStructure: BattleStructure = BattleStructure.LEGACY_WHOLE_BATTLE,
        /** Use only mechanically ready Round definitions for tests with recording executors. */
        executableRoundCardsOnly: Boolean = false,
        gameMode: GameMode = GameMode.FULL,
        rootCards: List<PlantCard> = emptyList(),
        researchFeatures: dugsolutions.leaf.v35.game.GameFeatures? = null
    ): Game {
        val gamePlayers = players ?: listOf(player(1), player(2))
        val randomizer = Randomizer.create(seed)
        val setup = GameRoundSetup.Ordered(cultivationRounds, battleRounds)
        val config = GameConfig(
            gameMode = gameMode,
            selectedPlantCards = selectedCards().map { slot ->
                rootCards.firstOrNull { it.type == slot.type && it.cost == slot.cost } ?: slot
            },
            playerDecisionFactories = List(gamePlayers.size) { PlayerDecisionFactory.humanBaseline() },
            roundSetup = setup,
            battleStructure = battleStructure, // Historical tests default to the main-source legacy executor.
            seed = seed,
            plantValues = plantValues,
            roundValues = roundValues,
            researchFeatures = researchFeatures
        )
        val roundCardManager = roundManager().apply {
            if (executableRoundCardsOnly) {
                // GameRunner tests use recording executors and test lifecycle semantics,
                // not unfinished card mechanics. Preserve real CSV definitions and
                // quantities while excluding effects not yet executable.
                loadCards(getAllCards().cards.filter { card ->
                    card.firstEffect.effect !in CardEffectReadiness.pending &&
                        card.secondEffect.effect !in CardEffectReadiness.pending
                })
            }
        }
        val roundDeck = RoundDeck(
            roundCardManager = roundCardManager,
            randomizer = randomizer
        ).apply {
            setup(
                numBattle = battleRounds,
                numCultivation = cultivationRounds
            )
        }
        val grove = Grove(
            gameMode = gameMode,
            selectedPlantCards = config.selectedPlantCards,
            wispDeck = WispDeck(
                if (populateWispDeck) populatedWispManager() else WispCardManager(),
                randomizer,
                enabled = gameMode.wispsEnabled
            ),
            features = config.features
        )

        return Game(
            config = config,
            grove = grove,
            players = gamePlayers,
            chronicle = GameChronicle(),
            roundDeck = roundDeck,
            randomizer = randomizer
        )
    }

    private fun populatedWispManager(): WispCardManager {
        val registry = WispCardRegistry(GameEffectConverter())
        registry.loadFromCsv(
            CardDataFiles.dataPath(CardDataFiles.WISP_LIST)
        )
        return WispCardManager().apply { loadCards(registry) }
    }

    private fun roundManager(): RoundCardManager {
        val registry = RoundCardRegistry(GameEffectConverter())
        registry.loadFromCsv(
            CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)
        )
        return RoundCardManager().apply { loadCards(registry) }
    }

    private fun player(id: Int): Player =
        Player(PlayerId(id), DecisionDirector.baseline())

    private fun selectedCards(): List<PlantCard> =
        listOf(
            card("Root_1", PlantType.ROOT, 5),
            card("Root_2", PlantType.ROOT, 7),
            card("Root_3", PlantType.ROOT, 9),
            card("Vine_1", PlantType.VINE, 7),
            card("Vine_2", PlantType.VINE, 9),
            card("Vine_3", PlantType.VINE, 11),
            card("Flower_1", PlantType.FLOWER, 11),
            card("Flower_2", PlantType.FLOWER, 14),
            card("Flower_3", PlantType.FLOWER, 17)
        )

    private fun card(name: String, type: PlantType, cost: Int): PlantCard =
        PlantCard(
            quantity = 4,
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
            effect = GameEffect.UNKNOWN
        )
}
