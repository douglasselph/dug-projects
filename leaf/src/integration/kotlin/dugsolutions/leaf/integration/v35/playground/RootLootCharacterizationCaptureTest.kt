package dugsolutions.leaf.integration.v35.playground

import dugsolutions.leaf.integration.v35.support.GameScenario
import dugsolutions.leaf.integration.v35.support.IntegrationGameHarness
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.cultivation.BuildContest
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationStrategy
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/**
 * Playground characterization (19 Dec 2026): what the unmodified Human Baseline does with Root Loot
 * (`Root_09_03`, "Draw any die from your Dice Supply") in a real game on the first-game Grove.
 *
 * At every Cultivation choice by a Root Loot owner it records whether Root Loot is Ready (face up) or Spent
 * (face down), the dice in Supply, Hand and Discard, the legal choices and their scores, and the choice made.
 * It records the die Root Loot drew, Battle uses, and the Creature and dice after each round's Cleanup.
 *
 * The Cultivation chooser is wrapped only to observe: the wrapper calls the original once per request and
 * adds no scoring and no random draws. A parity check replays the same seeds unwrapped through the normal
 * game runner and requires the same purchases and final scores. The trace must match the stored candidate reference.
 */
class RootLootCharacterizationCaptureTest {
    companion object {
        private const val ROOT_LOOT = "Root_09_03"
        private val GROVE = listOf("Root_05_02", "Root_07_01", "Root_09_03", "Vine_07_04", "Vine_09_01",
            "Vine_11_04", "Flower_11_03", "Flower_14_02", "Flower_17_04")
        private val OUT: Path = Path.of("build/playground/pg01-root-loot-traces.txt")
        /** The approved recording (designer, 23 Dec 2026). Earlier ones stay in evidence/pg01 and, for HB-v39-02-C, evidence/pg02-candidate. */
        private val REFERENCE: Path = Path.of("doc/playground/evidence/dec23-scoring/root-loot-traces.txt")

        /** Chosen by scanning seeds 1-40: Root Loot is grafted by both players, Ready and Spent, and resolves in both phases. */
        private const val SEED = 4L
    }

    @Test
    fun `capture Root Loot Ready and Spent in a real game`() {
        val first = capture(SEED)
        val second = capture(SEED)
        assertEquals(first.text, second.text, "Two captures of the same seeds differ")
        assertEquals(unwrapped(SEED), first.outcome, "The observing wrapper changed the game")
        assertTrue(first.readyDecisions > 0, "Root Loot was never Ready at a Cultivation choice:\n${first.text}")
        assertTrue(first.spentDecisions > 0, "Root Loot was never Spent at a Cultivation choice:\n${first.text}")
        Files.createDirectories(OUT.parent)
        Files.writeString(OUT, first.text)
        assertEquals(Files.readString(REFERENCE), first.text,
            "Root Loot play differs from the candidate reference ($REFERENCE); new trace in $OUT. " +
                "A deliberate change needs the designer's approval and a separately identified candidate.")
    }

    internal data class Capture(val text: String, val outcome: String, val readyDecisions: Int, val spentDecisions: Int)

    private fun scenario(seed: Long, factory: PlayerDecisionFactory) = GameScenario(
        numPlayers = 2,
        selectedPlantNames = GROVE,
        roundSetup = GameRoundSetup.standard(),
        seed = seed,
        strategySeed = seed + 1,
        decisionFactories = List(2) { factory },
        battleStructure = BattleStructure.THREE_ENGAGEMENTS,
        recordDecisionReasoning = true,
        recordResearchEffectOutputs = true
    )

    /** Purchases in order and final scores: what the parity check compares. */
    private fun outcome(game: Game, finals: List<Pair<Int, Int>>): String =
        game.chronicle.entries.filterIsInstance<GameEntry.Purchase>()
            .joinToString(" ") { "P${it.playerId.value}:${it.itemName}" } + " | final " + finals.joinToString(" ") { "P${it.first}=${it.second}" }

    private fun unwrapped(seed: Long): String =
        IntegrationGameHarness(scenario(seed, PlayerDecisionFactory.humanBaseline())).use { harness ->
            val result = harness.runGame()
            outcome(harness.game, result.finalScoring.scores.map { it.playerId.value to it.totalVp })
        }

    internal fun capture(seed: Long): Capture {
        val log = StringBuilder()
        var ready = 0
        var spent = 0
        lateinit var game: Game

        val factory = object : PlayerDecisionFactory {
            override fun create(): DecisionDirector = error("seeded creation only")
            override fun create(strategyRandomizer: StrategyRandomizer): DecisionDirector =
                create(strategyRandomizer, DecisionReasoningSink.NONE)
            override fun create(strategyRandomizer: StrategyRandomizer, reasoningSink: DecisionReasoningSink): DecisionDirector {
                val director = PlayerDecisionFactory.humanBaseline().create(strategyRandomizer, reasoningSink)
                return director.copy(cultivation = Observer(director.cultivation) { request, choice, reasoning ->
                    val board = request.context.self.board
                    val loot = board.creature.filter { it.name == ROOT_LOOT }
                    if (loot.isEmpty()) return@Observer
                    if (loot.any { it.isFaceUp }) ready++ else spent++
                    log.appendLine("  choice (Main actions left ${request.mainActionsRemaining}) RootLoot[" +
                        loot.joinToString(",") { "#${it.id.value} ${if (it.isFaceUp) "READY" else "SPENT"}" } +
                        "] readyPlants=${board.creature.count { it.isFaceUp }}/${board.creature.size}" +
                        " supply=${board.supply.map { it.sides }.sorted()} hand=${board.hand.map { "D${it.sides}:${it.value}" }}" +
                        " discard=${board.discard.map { it.sides }.sorted()}")
                    val lootLegal = request.legalChoices.any { isLoot(it) }
                    log.appendLine("      Root Loot activation legal=$lootLegal; chose ${reasoning?.alternatives?.firstOrNull { it.selected }?.choiceLabel ?: label(choice)}")
                    reasoning?.let { r ->
                        r.alternatives.sortedByDescending { it.total }.forEach { alt ->
                            log.appendLine("      ${if (alt.selected) "*" else " "} ${alt.choiceLabel} = ${alt.total}")
                            if (alt.choiceLabel.contains(ROOT_LOOT)) alt.adjustments.forEach {
                                log.appendLine("            ${"%+d".format(it.amount)} ${it.reason}")
                            }
                        }
                    }
                }.also { it.gameRef = { game } })
            }
        }

        log.appendLine("# Root Loot characterization: Human Baseline both seats, 2 players, first-game Grove, standard 3/2/2,")
        log.appendLine("# Three Engagements. Mechanical seed $seed, strategy seed ${seed + 1}. Ready = face up, Spent = face down.")
        log.appendLine("# Each 'choice' line is the position the Human Baseline saw; '*' marks the option it took.")
        var finals: List<Pair<Int, Int>> = emptyList()
        IntegrationGameHarness(scenario(seed, factory)).use { harness ->
            game = harness.game
            CardEffectReadiness.requireExecutableGame(game)
            while (!game.roundDeck.isEmpty) {
                val mark = game.chronicle.entries.size
                val before = log.length
                val execution = checkNotNull(harness.runNextRound())
                val window = game.chronicle.entries.drop(mark)
                val reveal = window.filterIsInstance<GameEntry.RoundRevealed>().firstOrNull()
                val body = log.substring(before)
                log.setLength(before)
                log.appendLine()
                log.appendLine("## Round ${reveal?.roundNumber ?: "?"} ${reveal?.let { "${it.cardType} ${it.cardName}" } ?: execution}")
                log.append(body)
                window.forEach { entry ->
                    when {
                        entry is GameEntry.Purchase && entry.kind == PurchaseKind.PLANT && entry.itemName == ROOT_LOOT ->
                            log.appendLine("  P${entry.playerId.value} BOUGHT Root Loot")
                        entry is GameEntry.PlantEffectDecision && entry.plantId == ROOT_LOOT ->
                            log.appendLine("  P${entry.playerId.value} Root Loot target (${entry.phase}): selected=${entry.selectedChoiceId}" +
                                " legal=${entry.legalChoiceIds}")
                        entry is GameEntry.EffectResolved && entry.sourceKind == EffectSourceKind.PLANT && entry.sourceName == ROOT_LOOT ->
                            log.appendLine("  Root Loot resolved for P${entry.playerId.value}")
                        entry is GameEntry.Marker && entry.message.contains(ROOT_LOOT) ->
                            log.appendLine("  marker: ${entry.message}")
                    }
                }
                game.players.filter { p -> p.creature.cards.any { it.card.name == ROOT_LOOT } }
                    .forEach { log.appendLine("  [after Cleanup] ${describe(it)}") }
            }
            finals = harness.scoreFinalState().scores.map { it.playerId.value to it.totalVp }
        }
        log.appendLine()
        log.appendLine("## Final " + finals.joinToString(" ") { "P${it.first}=${it.second} VP" })
        return Capture(log.toString(), outcome(game, finals), ready, spent)
    }

    private fun isLoot(action: CultivationAction): Boolean =
        ((action as? CultivationAction.Main)?.action as? CultivationMainAction.ActivatePlant)?.card?.card?.name == ROOT_LOOT

    private fun label(action: CultivationAction): String = action.toString()

    private fun describe(player: Player): String {
        val dice = player.dice
        val loot = player.creature.cards.filter { it.card.name == ROOT_LOOT }
            .joinToString(",") { "#${it.id.value} ${if (it.isFaceUp) "READY" else "SPENT"}" }
        return "P${player.id.value} RootLoot[$loot] readyPlants=${player.creature.cards.count { it.isFaceUp }}/${player.creature.cards.size}" +
            " supply=${dice.supply.map { it.sides }.sorted()} hand=${dice.hand.map { it.sides }.sorted()}" +
            " discard=${dice.discard.map { it.sides }.sorted()}"
    }

    /**
     * Observe-only wrapper: each call goes to the original exactly once, then [onChoice] sees the request, the
     * choice and the reasoning the original recorded for it.
     */
    private class Observer(
        private val original: CultivationStrategy,
        private val onChoice: Observer.(ChooseCultivationActionRequest, CultivationAction, GameEntry.DecisionReasoning?) -> Unit
    ) : CultivationStrategy {
        var gameRef: () -> Game = { error("game not set") }

        override fun objectToShortage(request: BuildContest): Boolean = original.objectToShortage(request)
        override fun chooseReplacement(request: ChooseCultivationActionRequest): CultivationAction? = original.chooseReplacement(request)
        override fun chooseSunlightMain(request: ChooseCultivationActionRequest): CultivationMainAction? = original.chooseSunlightMain(request)
        override fun chooseAction(request: ChooseCultivationActionRequest): CultivationAction {
            val entries = gameRef().chronicle.entries
            val mark = entries.size
            val choice = original.chooseAction(request)
            val reasoning = gameRef().chronicle.entries.drop(mark).filterIsInstance<GameEntry.DecisionReasoning>().lastOrNull()
            onChoice(request, choice, reasoning)
            return choice
        }
    }
}

