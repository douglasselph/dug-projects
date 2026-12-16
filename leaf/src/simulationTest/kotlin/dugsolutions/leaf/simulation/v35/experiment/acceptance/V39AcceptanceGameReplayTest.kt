package dugsolutions.leaf.simulation.v35.experiment.acceptance

import dugsolutions.leaf.simulation.v35.analysis.GameSummary
import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.TrashDestination
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.grove.Grove
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.tokens.Token
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.koin.dsl.koinApplication
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Task 17 acceptance: short fixed-seed v39-01 games for Training and Full modes at
 * 2, 3 and 4 players, each played twice in one application and compared event by
 * event. Every game must pass the full-game readiness guard with the official catalog.
 *
 * These are rules-engine determinism and conservation checks, not balance evidence.
 */
class V39AcceptanceGameReplayTest {
    companion object {
        private val MODES = listOf(GameMode.TRAINING, GameMode.FULL)
        private val PLAYER_COUNTS = listOf(2, 3, 4)
        private val POLICIES = listOf("human-baseline", "mechanical-control")
        /** Full-game Groves that place the Plants random Groves did not resolve into actual legal games. */
        private val FORCED_GROVES = listOf(
            listOf("Root_07_03", "Root_09_04", "Vine_09_04", "Vine_11_01",
                "zFlower_11_02", "zFlower_14_03", "zFlower_17_02"),
            listOf("Vine_11_03", "zFlower_17_04"),
            listOf("Vine_11_02")
        )
        private const val ROUNDS = 10
        private const val BATTLES = 3
    }

    private data class CompletedRun(
        val summary: GameSummary,
        val chronicle: List<GameEntry>,
        val grove: List<String>
    )

    @TestFactory
    fun fixedSeedReplayMatrix(): List<DynamicTest> =
        MODES.flatMap { mode ->
            PLAYER_COUNTS.flatMap { players ->
                POLICIES.map { policy ->
                    DynamicTest.dynamicTest("$mode / $players players / $policy") {
                        runScenario(mode, players, policy)
                    }
                }
            }
        }

    @TestFactory
    fun forcedGroveReplayMatrix(): List<DynamicTest> =
        FORCED_GROVES.withIndex().flatMap { (index, grove) ->
            PLAYER_COUNTS.flatMap { players ->
                POLICIES.map { policy ->
                    DynamicTest.dynamicTest("FULL forced Grove ${index + 1} / $players players / $policy") {
                        runScenario(GameMode.FULL, players, policy, grove, 7919L * (index + 1))
                    }
                }
            }
        }

    private fun runScenario(
        mode: GameMode,
        players: Int,
        policy: String,
        forcedPlants: List<String> = emptyList(),
        extraOffset: Long = 0L
    ) {
        val application = koinApplication { modules(appModules) }
        try {
            val koin = application.koin
            val plantRegistry = koin.get<PlantCardRegistry>().apply {
                loadFromCsv(
                    CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
                    CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST)
                )
            }
            val wispRegistry = koin.get<WispCardRegistry>().apply {
                loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))
            }
            val roundRegistry = koin.get<RoundCardRegistry>().apply {
                loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
            }
            koin.get<PlantCardManager>().loadCards(plantRegistry)
            koin.get<WispCardManager>().loadCards(wispRegistry)
            koin.get<RoundCardManager>().loadCards(roundRegistry)

            val factoryFor = when (policy) {
                "human-baseline" -> PlayerDecisionFactory::humanBaseline
                else -> PlayerDecisionFactory::mechanicalControl
            }
            val offset = players * 1009L + (if (mode == GameMode.FULL) 17L else 0L) +
                (if (policy == "human-baseline") 0L else 101L) + extraOffset
            val selected = forcedPlants.map { name ->
                requireNotNull(plantRegistry.getCard(name)) { "Missing official Plant: $name" }
            }
            val config = GameConfig(
                selectedPlantCards = selected,
                playerDecisionFactories = List(players) { factoryFor() },
                roundSetup = GameRoundSetup.standard(),
                battleStructure = BattleStructure.THREE_ENGAGEMENTS,
                seed = 20261216L + offset,
                strategySeed = 20261217L + offset,
                gameMode = mode
            )
            assertEquals(ROUNDS, config.roundSetup.totalRounds)

            val factory = koin.get<GameFactory>()
            val runner = koin.get<GameRunner>()
            val first = runAndCheck(factory, runner, config, players, mode)
            selected.forEach { card ->
                assertTrue(card.name in first.grove, "Forced Plant missing from Grove: ${card.name}")
            }
            val second = runAndCheck(factory, runner, config, players, mode)

            assertEquals(first.grove, second.grove, "Grove diverged: $mode/$players/$policy")
            assertEquals(first.summary, second.summary, "Summaries diverged: $mode/$players/$policy")
            assertEquals(first.chronicle, second.chronicle, "Decision traces diverged: $mode/$players/$policy")
            println(
                "V39_ACCEPTANCE_PASS,mode=$mode,forced=${forcedPlants.size},players=$players,policy=$policy," +
                    "seed=${config.seed},grove=${first.grove.joinToString("|")}," +
                    "scores=${first.summary.players.joinToString("|") { it.totalVp.toString() }}," +
                    "winners=${first.summary.winnerIds.joinToString("|") { it.value.toString() }}," +
                    "events=${first.chronicle.size}," +
                    "effects=${first.chronicle.count { it is GameEntry.EffectResolved }}," +
                    "wispsAcquired=${first.chronicle.count { it is GameEntry.WispAcquired }}," +
                    "growthPops=${first.chronicle.count { it is GameEntry.GrowthPop }},replays=2," +
                    "resolved=${first.chronicle.filterIsInstance<GameEntry.EffectResolved>()
                        .map { "${it.sourceKind}:${it.sourceName}" }.distinct().sorted().joinToString("|")}"
            )
        } finally {
            application.close()
        }
    }

    private fun runAndCheck(
        factory: GameFactory,
        runner: GameRunner,
        config: GameConfig,
        players: Int,
        mode: GameMode
    ): CompletedRun {
        val game = factory(config)
        val grove = game.grove.plantMarket.stacks.map { it.card.name }
        val wispTotal = game.grove.wispDeck.remaining + game.players.sumOf { it.wisps.cards.cards.size }
        val diceAtStart = diceBySides(game)
        val result = runner.run(game)

        assertEquals(mode, result.gameMode)
        assertEquals(ROUNDS, result.roundsCompleted)
        assertTrue(game.isComplete)
        assertEquals(players, result.finalScoring.scores.size)
        assertTrue(result.finalScoring.winnerIds.isNotEmpty())
        assertTrue(game.players.all { it.dice.hand.isEmpty() }, "Final Battle must clear all Hands")

        val chronicle = game.chronicle.entries
        checkStrikesResolveOnce(chronicle)
        checkModeComponents(mode, chronicle, game, wispTotal)
        checkSharedInventory(game)
        checkDiceConservation(diceAtStart, game, chronicle)
        checkPlantStock(game)
        checkScoring(game, result.finalScoring.scores, mode)

        val summary = GameSummaryExtractor.extract(game, result)
        assertEquals(result.finalScoring.winnerIds, summary.winnerIds)
        val grafted = game.players.flatMap { player -> player.creature.cards.map { it.card.name } }
        println("V39_ACCEPTANCE_GRAFTED,mode=$mode,players=$players,seed=${config.seed}," +
            "grafted=${grafted.groupingBy { it }.eachCount().toSortedMap()}," +
            "offeredMain=${chronicle.filterIsInstance<GameEntry.RoundEffectChoice>()
                .flatMap { it.legalPlantCardNames }.groupingBy { it }.eachCount().toSortedMap()}")
        return CompletedRun(summary, chronicle, grove)
    }

    /** No double resolution: each Battle resolves High, Middle and Low exactly once, each with one Doom. */
    private fun checkStrikesResolveOnce(chronicle: List<GameEntry>) {
        assertEquals(ROUNDS, chronicle.count { it is GameEntry.RoundRevealed })
        assertEquals(ROUNDS, chronicle.count { it is GameEntry.RoundCompleted })
        val battles = chronicle.withIndex().filter { (_, entry) ->
            entry is GameEntry.RoundRevealed && entry.cardType == RoundCardType.BATTLE
        }
        assertEquals(BATTLES, battles.size)
        battles.forEach { (start, revealed) ->
            val round = (revealed as GameEntry.RoundRevealed).roundNumber
            val end = chronicle.indexOfFirst { entry ->
                entry is GameEntry.RoundCompleted && entry.roundNumber == round &&
                    entry.cardType == RoundCardType.BATTLE
            }
            assertTrue(end > start, "Battle $round did not complete")
            val events = chronicle.subList(start, end + 1)
            val strikes = events.filterIsInstance<GameEntry.StrikeResolved>()
            assertEquals(StrikeRow.entries.toList(), strikes.map { it.row }.sorted(),
                "Battle $round must resolve each Strike exactly once")
            assertEquals(BATTLES, events.count { it is GameEntry.Doom }, "Battle $round must Doom once per Strike")
        }
    }

    private fun checkModeComponents(mode: GameMode, chronicle: List<GameEntry>, game: Game, wispTotal: Int) {
        when (mode) {
            GameMode.TRAINING -> {
                assertTrue(chronicle.none { it is GameEntry.WispAcquired }, "Training excludes Wisps")
                assertTrue(chronicle.none { it is GameEntry.GrowthPop }, "Training excludes Growth Pops")
                assertTrue(game.players.all { it.butterflies.size == 0 }, "Training excludes Butterflies")
                assertEquals(0, wispTotal)
            }
            GameMode.FULL -> {
                assertEquals(32, wispTotal, "Full deals from 32 physical Wisps, never the event reference")
                // A play is an actual Wisp-sourced resolution; decision records only show what was offered.
                val played = chronicle.count {
                    it is GameEntry.EffectResolved && it.sourceKind == EffectSourceKind.WISP &&
                        it.sourceName != "Wisp_Quake"
                }
                val held = game.players.sumOf { it.wisps.cards.cards.size }
                assertEquals(wispTotal, game.grove.wispDeck.remaining + held + played,
                    "Wisp copies must be in the deck, held, or played exactly once")
                assertTrue(game.players.all { player -> player.wisps.cards.cards.none { it.name == "Wisp_Quake" } })
            }
        }
    }

    /** Finite shared tokens are returned when spent; at game end every copy is in the Grove or a player area. */
    private fun checkSharedInventory(game: Game) {
        for (critter in Critter.entries) {
            assertEquals(Grove.CRITTERS_PER_TYPE,
                game.grove.critters.count(critter) + game.players.sumOf { it.critters.count(critter) },
                "Critter $critter leaked")
        }
        assertEquals(Grove.TOKENS_PER_TYPE,
            game.grove.tokens.count(Token.WATER) + game.players.sumOf { it.tokens.waterCount }, "Water leaked")
        assertEquals(Grove.TOKENS_PER_TYPE,
            game.grove.tokens.count(Token.SUNLIGHT) + game.players.sumOf { it.tokens.sunlightCount },
            "Sunlight leaked")
        assertEquals(Grove.TOKENS_PER_TYPE,
            game.grove.tokens.count(Token.MULCH()) +
                game.players.sumOf { it.tokens.mulchCount + it.tokens.pendingMulchCount }, "Mulch leaked")
    }

    /**
     * Dice by size in the Graft Bed, every player's Supply, Hand and Discard (Battle grid dice
     * are logically in Hand), and every Mulch token holding a die, in the Grove or a player area.
     */
    private fun diceBySides(game: Game): Map<DieSides, Int> {
        val counts = DieSides.entries.associateWith { 0 }.toMutableMap()
        fun add(sides: DieSides) { counts[sides] = counts.getValue(sides) + 1 }
        game.grove.graftBed.counts.forEach { (sides, n) -> counts[sides] = counts.getValue(sides) + n }
        game.players.forEach { player ->
            (player.dice.supply + player.dice.hand + player.dice.discard).forEach { add(DieSides.from(it.sides)) }
            player.tokens.mulchTokens.mapNotNull { it.sides }.forEach(::add)
            player.tokens.pendingMulchTokens.mapNotNull { it.sides }.forEach(::add)
        }
        game.grove.tokens.mulchTokens.mapNotNull { it.sides }.forEach(::add)
        return counts
    }

    /**
     * No die is created or lost. Per size: start = end + dice that left the game. Only a larger
     * Trashed die (a Trashed D4 returns to the Graft Bed) and the replaced die of a non-D4
     * Upgrade leave the game; every gain takes from the Graft Bed or a stored Mulch die.
     */
    private fun checkDiceConservation(start: Map<DieSides, Int>, game: Game, chronicle: List<GameEntry>) {
        val end = diceBySides(game)
        val left = DieSides.entries.associateWith { sides ->
            chronicle.count { it is GameEntry.TrashDie && it.sides == sides && it.destination == TrashDestination.OUT_OF_GAME } +
                chronicle.count { it is GameEntry.Upgrade && it.from == sides && sides != DieSides.D4 }
        }
        val mulched = chronicle.count { it is GameEntry.MulchStored }
        println("V39_ACCEPTANCE_DICE,start=${start.values.sum()},end=${end.values.sum()}," +
            "leftGame=${left.values.sum()},upgrades=${chronicle.count { it is GameEntry.Upgrade }}," +
            "trashed=${chronicle.count { it is GameEntry.TrashDie }},mulched=$mulched")
        for (sides in DieSides.entries) {
            assertEquals(start.getValue(sides), end.getValue(sides) + left.getValue(sides),
                "Dice $sides leaked: start ${start[sides]}, end ${end[sides]}, left the game ${left[sides]}")
        }
    }

    /** Each of the nine stacks holds six physical copies: stock plus grafted copies (Snip/Transplant return stock). */
    private fun checkPlantStock(game: Game) {
        game.grove.plantMarket.stacks.forEach { stack ->
            val grafted = game.players.sumOf { player ->
                player.creature.cards.count { it.card.name == stack.card.name }
            }
            assertEquals(stack.card.quantity, stack.remaining + grafted, "Plant copies leaked: ${stack.card.name}")
        }
    }

    /** Independent per-copy Plant VP recomputation guards against stale scoring paths. */
    private fun checkScoring(
        game: Game,
        scores: List<dugsolutions.leaf.v35.game.scoring.PlayerFinalScore>,
        mode: GameMode
    ) {
        scores.forEach { score ->
            assertEquals(score.totalVp, score.existingVp + score.plantVp + score.unplayedWispVp)
            val player = game.players.single { it.id == score.playerId }
            assertEquals(independentPlantVp(player, mode), score.plantVp, "Plant VP mismatch for ${player.id}")
            assertEquals(player.creature.size, score.graftedPlantCount)
            if (mode == GameMode.TRAINING) assertEquals(0, score.unplayedWispVp)
        }
    }

    private fun independentPlantVp(player: Player, mode: GameMode): Int {
        val cards = player.creature.cards
        val flowers = cards.count { it.card.type == PlantType.FLOWER }
        val vines = cards.count { it.card.type == PlantType.VINE }
        val butterflies = if (mode == GameMode.TRAINING) 0 else player.butterflies.size
        val dice = player.dice.supply + player.dice.discard + player.dice.hand
        val d4s = dice.count { it.sides == 4 } +
            player.tokens.mulchTokens.count { it.sides?.value == 4 } +
            player.tokens.pendingMulchTokens.count { it.sides?.value == 4 }
        return cards.sumOf { graft ->
            when (val rule = graft.card.scoringRule) {
                is PlantScoringRule.Fixed -> rule.points
                PlantScoringRule.PerGraftedVine -> vines
                PlantScoringRule.PerGraftedFlower -> flowers
                PlantScoringRule.PerButterfly -> butterflies
                else -> d4s
            }
        }
    }
}
