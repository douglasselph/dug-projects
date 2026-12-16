package dugsolutions.leaf.v35.game.scoring

import dugsolutions.leaf.v35.chronicle.ChronicleTextRenderer
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.effect.*
import dugsolutions.leaf.v35.game.*
import dugsolutions.leaf.v35.game.operation.*
import dugsolutions.leaf.v35.game.round.RoundCoordinator
import dugsolutions.leaf.v35.game.round.RoundExecutor
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.context.DecisionContextFactory
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.tokens.Token
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.junit.jupiter.api.Test
import kotlin.test.*

class V39ScoringTest {
    private val plants = PlantCardRegistry().apply {
        loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST),
            CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
    }
    private val wisps = WispCardRegistry(GameEffectConverter()).apply {
        loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST))
    }

    // Hand transcription of the printed icons, independent of the production parser.
    private val fixed = mapOf(
        "Root_05_01" to 1, "Root_05_02" to 1, "Root_05_03" to 1, "Root_05_04" to 1,
        "Root_07_01" to 2, "Root_07_02" to 2, "Root_07_03" to 1, "Root_07_04" to 2,
        "Root_09_01" to 2, "Root_09_02" to 2, "Root_09_03" to 2, "Root_09_04" to 2,
        "Vine_07_01" to 2, "Vine_07_02" to 2, "Vine_07_03" to 2, "Vine_07_04" to 1,
        "Vine_09_01" to 2, "Vine_09_02" to 2, "Vine_09_03" to 2, "Vine_09_04" to 2,
        "Vine_11_01" to 2, "Vine_11_02" to 3, "Vine_11_03" to 2, "Vine_11_04" to 2,
        "Flower_11_04" to 2, "Flower_14_01" to 2, "Flower_14_02" to 2, "Flower_14_03" to 2,
        "Flower_17_01" to 2, "Flower_17_02" to 2, "Flower_17_03" to 2, "Flower_17_04" to 2
    )
    private val variable = mapOf(
        "Flower_11_01" to PlantScoringRule.PerButterfly,
        "Flower_11_02" to PlantScoringRule.PerGraftedFlower,
        "Flower_11_03" to PlantScoringRule.PerGraftedVine,
        "Flower_14_04" to PlantScoringRule.PerOwnedD4
    )
    private val wispPoints = mapOf(
        "Wisp_Award_VP" to 2, "Wisp_Award_VP2" to 3, "Wisp_Gain_Critters" to 1,
        "Wisp_Gain_Green" to 1, "Wisp_Gain_Purple" to 1, "Wisp_Gain_Red" to 1,
        "Wisp_Gain_Yellow" to 1, "Wisp_Mulch_Die" to 1, "Wisp_Quake" to 0,
        "Wisp_Swap_Die" to 1, "Wisp_Upgrade_Die" to 1, "Wisps_Last_Word" to 1
    )

    private fun Player.graft(name: String, ready: Boolean = false): CreatureCard {
        val card = checkNotNull(plants.getCard(name))
        val placed = creature.graft(card, creature.legalPlacements(card).first())
        if (ready) creature.faceUp(placed.id)
        return checkNotNull(creature.get(placed.id))
    }

    private fun checkScore(game: Game, expected: PlayerFinalScore) {
        val actor = game.players.single { it.id == expected.playerId }
        assertEquals(expected, FinalScorer().score(game).scores.single { it.playerId == actor.id })
        val view = DecisionContextFactory.create(game, actor)
        val board = view.self.board
        val plant = board.creature.sumOf { CardScoringHelpers.projectedVp(view, it.scoringRule) }
        val held = view.self.wisps.sumOf { it.endGameVp }
        assertEquals(expected, PlayerFinalScore(actor.id, board.vp, plant, held,
            board.vp + plant + held, board.creature.size))
    }

    @Test
    fun everyPrintedIdentityAndFixedPointValue() {
        val cards = plants.getAllCards()
        assertEquals(36, cards.size)
        assertEquals(fixed.keys + variable.keys, cards.map { it.name }.toSet())
        for (card in cards) {
            val name = card.name
            val points = fixed[name]
            if (points == null) {
                assertEquals(variable.getValue(name), card.scoringRule, name)
                continue
            }
            assertEquals(PlantScoringRule.Fixed(points), card.scoringRule, name)
            val game = GameEngineTestFixture.game()
            val actor = game.players.first()
            val flower = card.type == PlantType.FLOWER
            if (flower) actor.graft("Vine_07_04")
            val graft = actor.graft(name)
            val total = points + if (flower) 1 else 0
            val score = PlayerFinalScore(actor.id, 0, total, 0, total, if (flower) 2 else 1)
            checkScore(game, score)
            actor.creature.faceUp(graft.id)
            checkScore(game, score)
        }
        assertEquals(12, wisps.getAllCards().size)
        assertEquals(wispPoints.keys, wisps.getAllCards().map { it.name }.toSet())
        for (card in wisps.getAllCards()) {
            val vp = wispPoints.getValue(card.name)
            assertEquals(vp, card.endGameVp, card.name)
            val game = GameEngineTestFixture.game()
            val actor = game.players.first()
            if (card.name == "Wisp_Quake") assertEquals(0, card.count) else actor.wisps.add(card)
            checkScore(game, PlayerFinalScore(actor.id, 0, 0, vp, vp, 0))
        }
    }

    @Test
    fun backboneRaisesSixButScoresThreePerCopyThenRecountsAfterSnip() {
        val game = GameEngineTestFixture.game()
        val p = game.players.first()
        p.graft("Vine_07_04")
        p.graft("Vine_09_01")
        val source = p.graft("Flower_11_02", true)
        p.graft("Flower_11_02")
        val outer = p.graft("Flower_17_03")
        val die = FixedEffectDie(12, 2)
        p.dice.addToHand(die)
        DefaultGameEffectExecutor().execute(GameEffectRequest(game, p, source.card.effect,
            GameEffectSource.Plant(source), GameEffectPhase.CULTIVATION))
        assertEquals(8, die.value)
        // Vines 1 + 2, two Backbones at 3 each, Edelweiss 2.
        checkScore(game, PlayerFinalScore(p.id, 0, 11, 0, 11, 5))
        assertNotNull(p.creature.snip(outer.id))
        checkScore(game, PlayerFinalScore(p.id, 0, 7, 0, 7, 4))
    }

    @Test
    fun sappingCountsReadyAndSpentVinesForEveryCopy() {
        val game = GameEngineTestFixture.game()
        val p = game.players.first()
        p.graft("Vine_07_04", true)
        p.graft("Vine_09_01")
        p.graft("Flower_11_03")
        p.graft("Flower_11_03", true)
        checkScore(game, PlayerFinalScore(p.id, 0, 7, 0, 7, 4))
    }

    @Test
    fun transferredAndSpentButterfliesScoreOnlyForTheirCurrentOwner() {
        val game = GameEngineTestFixture.game()
        val (a, b) = game.players
        for (p in game.players) {
            p.graft("Vine_07_04")
            p.graft("Flower_11_01")
        }
        val butterfly = game.grove.butterflies.all.first()
        assertTrue(game.grove.butterflies.remove(butterfly))
        a.butterflies.add(butterfly)
        a.butterflies.faceDown(butterfly)
        checkScore(game, PlayerFinalScore(a.id, 0, 2, 0, 2, 2))
        assertTrue(a.butterflies.remove(butterfly))
        b.butterflies.add(butterfly)
        checkScore(game, PlayerFinalScore(a.id, 0, 1, 0, 1, 2))
        checkScore(game, PlayerFinalScore(b.id, 0, 2, 0, 2, 2))
    }

    @Test
    fun eachOwnedD4ZoneAddsExactlyOnePerSurvivingPetal() {
        val game = GameEngineTestFixture.game()
        val p = game.players.first()
        p.graft("Vine_07_04")
        p.graft("Flower_14_04")
        val second = p.graft("Flower_14_04", true)
        fun expect(total: Int) = checkScore(game, PlayerFinalScore(p.id, 0, total, 0, total, 3))
        expect(1)
        p.dice.addToSupply(FixedEffectDie(4, 1))
        expect(3)
        p.dice.addToHand(FixedEffectDie(4, 2))
        expect(5)
        p.dice.addToDiscard(FixedEffectDie(4, 3))
        expect(7)
        p.tokens.add(Token.MULCH(DieSides.D4))
        expect(9)
        p.tokens.add(Token.PENDING_MULCH(DieSides.D4))
        expect(11)
        assertNotNull(p.creature.snip(second.id))
        checkScore(game, PlayerFinalScore(p.id, 0, 6, 0, 6, 2))
    }

    @Test
    fun mixedScoreAndChronicleExportExcludePlayedWispAndUnownedDice() {
        val game = GameEngineTestFixture.game(1, 0)
        val (p, other) = game.players
        p.addVp(7)
        p.graft("Root_05_03")
        p.graft("Vine_07_03", true)
        p.graft("Vine_09_01")
        p.graft("Flower_11_01")
        p.graft("Flower_14_04", true)
        p.graft("Flower_17_03")
        for (butterfly in game.grove.butterflies.all.take(2)) {
            assertTrue(game.grove.butterflies.remove(butterfly))
            p.butterflies.add(butterfly)
        }
        p.dice.addToSupply(FixedEffectDie(4, 1)).addToHand(FixedEffectDie(4, 2))
            .addToDiscard(FixedEffectDie(4, 3)).addToDiscard(FixedEffectDie(8, 5))
        p.tokens.add(Token.MULCH(DieSides.D4)).add(Token.PENDING_MULCH(DieSides.D4))
        other.dice.addToHand(FixedEffectDie(4, 4))
        game.grove.graftBed.returnD4()
        val played = checkNotNull(wisps.getCard("Wisp_Gain_Critters"))
        p.wisps.add(played).add(checkNotNull(wisps.getCard("Wisp_Award_VP")))
            .add(checkNotNull(wisps.getCard("Wisp_Award_VP2")))
        // 1 + 2 + 2 + 2 Butterflies + 5 D4s + 2 = 14. Tokens 7, retained Wisps 2 + 3.
        checkScore(game, PlayerFinalScore(p.id, 7, 14, 6, 27, 6))
        val play = RoundExecutor { active, _ ->
            SupportActionExecutor(RollResolver(active.grove, active.chronicle),
                RefreshResolver(active.chronicle), DefaultGameEffectExecutor())
                .executeCultivation(active, p, SupportAction.PlayWisp(played))
        }
        val result = GameRunner(RoundCoordinator(play, play)).run(game)
        val expected = PlayerFinalScore(p.id, 7, 14, 5, 26, 6)
        checkScore(game, expected)
        assertEquals(expected, result.finalScoring.scores.first())
        val row = game.chronicle.entries.filterIsInstance<GameEntry.FinalScore>().single { it.playerId == p.id }
        assertEquals(listOf("Wisp_Award_VP", "Wisp_Award_VP2"), row.unplayedWispNames)
        assertContains(ChronicleTextRenderer.render(game.chronicle.entries),
            "FINAL SCORE P1 total=26 existing=7 plants=14 wisps=5 graftedPlants=6")
    }

    @Test
    fun trainingExcludesStrayFullComponentsAndBreaksOnlyTopScoreTies() {
        val game = GameEngineTestFixture.game(1, 0, gameMode = GameMode.TRAINING)
        val (a, b) = game.players
        a.graft("Vine_07_04")
        a.graft("Flower_11_01")
        // Deliberately inject stale Full state to test the scoring boundary.
        a.wisps.add(checkNotNull(wisps.getCard("Wisp_Award_VP2")))
        a.butterflies.add(dugsolutions.leaf.v35.tokens.Butterfly.GREEN)
        b.addVp(1)
        checkScore(game, PlayerFinalScore(a.id, 0, 1, 0, 1, 2))
        assertEquals(listOf(a.id), FinalScorer().score(game).winnerIds)
        b.addVp(2)
        assertEquals(listOf(b.id), FinalScorer().score(game).winnerIds)
        a.addVp(2)
        b.graft("Root_05_03")
        b.graft("Vine_07_04")
        a.addVp(2)
        val noop = RoundExecutor { _, _ -> }
        val run = GameRunner(RoundCoordinator(noop, noop)).run(game)
        assertEquals(listOf(a.id, b.id), run.finalScoring.winnerIds)
        assertTrue(game.chronicle.entries.filterIsInstance<GameEntry.FinalScore>().all {
            it.unplayedWispNames.isEmpty() && it.unplayedWispVp == 0
        })
    }
}
