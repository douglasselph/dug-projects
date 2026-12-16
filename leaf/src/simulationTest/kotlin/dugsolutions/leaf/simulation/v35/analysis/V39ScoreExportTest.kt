package dugsolutions.leaf.simulation.v35.analysis

import dugsolutions.leaf.simulation.v35.learning.buy.VpLedgerAccumulator
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.CsvFile
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.PAIR_SCORE_HEADER
import dugsolutions.leaf.simulation.v35.experiment.battlepacing.pairScoreColumns
import dugsolutions.leaf.v35.game.scoring.FinalScorer
import java.nio.file.Files
import dugsolutions.leaf.v35.chronicle.GameChronicle
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.GameEffectConverter
import dugsolutions.leaf.v35.game.*
import dugsolutions.leaf.v35.game.round.RoundCoordinator
import dugsolutions.leaf.v35.game.round.RoundExecutor
import dugsolutions.leaf.v35.grove.Grove
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.random.Randomizer
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.round.RoundDeck
import dugsolutions.leaf.v35.tokens.Token
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import dugsolutions.leaf.v35.wisp.WispDeck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class V39ScoreExportTest {
    @Test
    fun completedScoreSurvivesSummaryAndBuyLedger() {
        val registry = PlantCardRegistry().apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
                CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
        }
        val cards = registry.getAllCards().associateBy { it.name }
        val wisps = WispCardRegistry(GameEffectConverter()).apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))
        }
        // Same isolated cost-11 placeholder as ExecutableGameFixture. Never bought or scored.
        val market = listOf("Root_05_03", "Root_07_02", "Root_09_02", "Vine_07_03", "Vine_09_01",
            "Vine_09_03", "Flower_11_01", "Flower_14_04", "Flower_17_03").map { id ->
            val card = cards.getValue(id)
            if (id == "Vine_09_03") card.copy(cost = 11) else card
        }
        val rng = Randomizer.create(41L)
        val rounds = RoundCardRegistry(GameEffectConverter()).apply {
            loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST))
        }
        val deck = RoundDeck(RoundCardManager().apply { loadCards(rounds) }, rng).apply {
            setup(numBattle = 1, numCultivation = 0)
        }
        val config = GameConfig.mechanicalControl(selectedPlantCards = market, numPlayers = 2,
            roundSetup = GameRoundSetup.Ordered(0, 1), seed = 41L)
        val grove = Grove(market, WispDeck(WispCardManager(), rng))
        val players = (1..2).map { Player(PlayerId(it), DecisionDirector.mechanicalControl()) }
        val game = Game(config, grove, players, GameChronicle(), deck, rng)
        val p = players.first()
        players.last().addVp(20)
        val expected = mapOf("Root_05_03" to 1L, "Vine_07_03" to 2L, "Vine_09_01" to 2L,
            "Flower_11_01" to 2L, "Flower_14_04" to 5L, "Flower_17_03" to 2L)
        for (name in expected.keys) {
            val card = checkNotNull(grove.plantMarket.stackFor(name)?.take())
            p.creature.graft(card, p.creature.legalPlacements(card).first())
        }
        repeat(2) { checkNotNull(grove.tokens.pull(Token.MULCH())) }
        p.tokens.add(Token.MULCH(DieSides.D4)).add(Token.PENDING_MULCH(DieSides.D4))
        p.dice.addToSupply(game.dieFactory(DieSides.D4)).addToHand(game.dieFactory(DieSides.D4))
            .addToDiscard(game.dieFactory(DieSides.D4))
        // Before two Butterflies, both Wisps and the tokens, the same six grafts score 12.
        val comparison = FinalScorer().score(game)
        for (butterfly in grove.butterflies.all.take(2)) {
            assertTrue(grove.butterflies.remove(butterfly))
            p.butterflies.add(butterfly)
        }
        p.butterflies.faceDown(p.butterflies.all.first())
        p.wisps.add(checkNotNull(wisps.getCard("Wisp_Award_VP")))
            .add(checkNotNull(wisps.getCard("Wisp_Award_VP2")))
        p.addVp(7)

        // Isolate the finalization boundary. The round executor preserves the prepared zones.
        val noop = RoundExecutor { _, _ -> }
        val result = GameRunner(RoundCoordinator(noop, noop, noop)).run(game)
        val directory = Files.createTempDirectory("leaf-score")
        val file = directory.resolve("pairs.csv")
        try {
            CsvFile(file, PAIR_SCORE_HEADER).use { it.row(*pairScoreColumns(result.finalScoring, comparison, 0)) }
            val lines = Files.readAllLines(file)
            assertEquals("26,12,14,12,5,0,true,false", lines.last())
            assertEquals(8, lines.first().split(',').size)
        } finally {
            Files.deleteIfExists(file)
            Files.deleteIfExists(directory)
        }
        val summary = GameSummaryExtractor.extract(game, result)
        val row = summary.players.single { it.playerId == p.id }
        assertEquals(2, row.finalButterflyCount)
        assertEquals(5, row.ownedDiceSignature.d4)
        assertEquals(6, row.finalPlantCount)
        assertEquals(2, row.finalWispCount)
        assertEquals(listOf(7, 14, 5, 26), listOf(row.existingVp, row.plantVp, row.unplayedWispVp, row.totalVp))
        assertEquals(1.0, row.winShare)
        val ledger = VpLedgerAccumulator()
        ledger.addGame(row, game.chronicle.entries, cards)
        assertEquals(expected, ledger.plantVpByCard.toMap())
        assertEquals(0L, ledger.unattributedPlantVp)
        assertEquals(26L, ledger.finalVp)
        val legacy = VpLedgerAccumulator()
        legacy.addGame(row.copy(finalButterflyCount = null), game.chronicle.entries, cards)
        assertEquals(2L, legacy.unattributedPlantVp)
        assertEquals(26L, legacy.finalVp)
    }
}
