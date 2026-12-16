package dugsolutions.leaf.integration.v35.support

import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.ResearchEffectOutput

/**
 * R-07 per-card integration helper: one fixed-seed v39-02 Full game (Three Engagements, standard
 * ten rounds) with a Grove forced to contain [cardId], played by Human Baseline players.
 *
 * It reports whether the card was offered, bought, grafted and resolved, with each resolution's
 * measured output, so a per-card test can assert the agreed use: offered, bought, activated,
 * resolves with real output, and no wasted use. Use [findSeed] once to pick a seed where the
 * card is used, then pin that seed in the test.
 */
object CardPlayGame {

    data class Evidence(
        val cardId: String,
        val seed: Long,
        val offered: Boolean,
        /** Plant purchases of the card, per seat. */
        val bought: List<Int>,
        /** Copies grafted at game end, per seat. */
        val grafted: List<Int>,
        /** Effect resolutions sourced from the card. */
        val resolutions: List<GameEntry.EffectResolved>,
        /** Measured output per resolution (VP, die raises, dice drawn). */
        val outputs: List<ResearchEffectOutput>,
        /** Activations made only to spend the card (no performable part). */
        val noEffectActivations: Int,
        val chronicle: List<GameEntry>
    ) {
        val used: Boolean get() = resolutions.isNotEmpty()
    }

    fun play(cardId: String, seed: Long, players: Int = 2): Evidence {
        val scenario = GameScenario(
            numPlayers = players,
            selectedPlantNames = listOf(cardId),
            roundSetup = GameRoundSetup.standard(),
            seed = seed,
            strategySeed = seed + 1,
            decisionFactories = List(players) { PlayerDecisionFactory.humanBaseline() },
            battleStructure = BattleStructure.THREE_ENGAGEMENTS,
            recordResearchEffectOutputs = true
        )
        IntegrationGameHarness(scenario).use { harness ->
            val game = harness.game
            CardEffectReadiness.requireExecutableGame(game)
            val name = harness.catalog.plants(listOf(cardId)).single().name
            val offered = game.grove.plantMarket.stacks.any { it.card.name == name }
            harness.runGame()
            val entries = game.chronicle.entries
            val ids = game.players.map { it.id }
            return Evidence(
                cardId = cardId,
                seed = seed,
                offered = offered,
                bought = ids.map { id ->
                    entries.count { it is GameEntry.Purchase && it.playerId == id && it.kind == PurchaseKind.PLANT && it.itemName == name }
                },
                grafted = game.players.map { p -> p.creature.cards.count { it.card.name == name } },
                resolutions = entries.filterIsInstance<GameEntry.EffectResolved>()
                    .filter { it.sourceKind == EffectSourceKind.PLANT && it.sourceName == name },
                outputs = game.researchEffectOutputs.filter { it.plantId == name },
                noEffectActivations = entries.count {
                    it is GameEntry.Marker && it.message.startsWith("No-effect activation") && it.message.endsWith(" spends $name")
                },
                chronicle = entries
            )
        }
    }

    /** First seed in [from] until [from] + [tries] whose game satisfies [accept]; for picking a test seed. */
    fun findSeed(cardId: String, from: Long = 1L, tries: Int = 40, accept: (Evidence) -> Boolean = { it.used }): Evidence? =
        (from until from + tries).asSequence().map { play(cardId, it) }.firstOrNull(accept)
}
