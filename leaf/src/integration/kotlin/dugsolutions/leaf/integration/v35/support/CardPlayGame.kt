package dugsolutions.leaf.integration.v35.support

import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleTurnActionRequest
import dugsolutions.leaf.v35.player.decision.battle.BattleTurnAction
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleFirstMainActionRequest
import dugsolutions.leaf.v35.player.decision.battle.BattleStrategy
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.ResearchEffectOutput
import dugsolutions.leaf.v35.player.PlayerId

/**
 * R-07 per-card integration helper: one fixed-seed v39-02 Full game (Three Engagements, standard
 * ten rounds) with a Grove forced to contain [cardId], played by Human Baseline players.
 *
 * It reports whether the card was offered, bought, grafted and resolved, with each resolution's
 * measured output, so a per-card test can assert the agreed use: offered, bought, activated,
 * resolves with real output, and no wasted use.
 *
 * Per-card tests use [sweep], not a hand-picked seed (designer, 20 Dec 2026). A normal run starts at a
 * random seed in [SEEDS] and plays forward until the card's coverage is met, checking the agreed play on
 * every game that uses the card; `-Dleaf.cardplay.seed=<n>` starts there instead, to replay a failure.
 * `./gradlew cardPlayExhaustiveTest` (`-Dleaf.cardplay.exhaustive=true`) plays every seed in [SEEDS].
 */
object CardPlayGame {

    /** The seeds card-play tests draw from. */
    val SEEDS: LongRange = 1L..40L
    val BOTH_PHASES: Set<String> = setOf("CULTIVATION", "BATTLE")
    private val DIE_CHOICE = Regex("""DIE:\d+:D(\d+)@(\d+)""")
    private val BATTLE_DIE_CHOICE = Regex("""BDIE:P(\d+):\w+:DIE:\d+:D\d+@(\d+)""")
    private const val SEED_PROPERTY = "leaf.cardplay.seed"
    private const val EXHAUSTIVE_PROPERTY = "leaf.cardplay.exhaustive"

    /** The games one [sweep] played, in order. */
    data class Sweep(val cardId: String, val games: List<Evidence>) {
        /** Games in which the card resolved at least once. */
        val used: List<Evidence> get() = games.filter { it.used }
        /** Phases the card resolved in, over every game played. */
        val phases: Set<String> get() = used.flatMap { game -> game.resolutions.map { it.phase.name } }.toSet()
        val seeds: List<Long> get() = games.map { it.seed }
    }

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
        /**
         * Of [noEffectActivations], those not followed by that player's Refresh in the same round. Spending the
         * last Ready Plant to Refresh the Spent Plants is a fair use (designer, 17 Dec 2026; applied to card-play
         * tests, 20 Dec 2026), and so is a Battle Main Action that had to be taken with no Draw available; any other
         * activation only to spend the card is wasted.
         */
        val noEffectActivationsWithoutRefresh: Int,
        val chronicle: List<GameEntry>,
        /** Chronicle indices at which a Battle Main Action was chosen with no Draw among the legal ones. */
        val battleMainsWithoutDraw: Set<Int> = emptySet()
    ) {
        val used: Boolean get() = resolutions.isNotEmpty()

        /**
         * Outputs of the card's own activations, leaving out resolutions another card chained into it (such as
         * Vine and Again reusing its effect), which that card's choice decides. Outputs pair with [resolutions].
         */
        val directOutputs: List<ResearchEffectOutput>
            get() = resolutions.zip(outputs).filter { (resolution, _) -> resolution.hierarchyDepth == 1 }.map { it.second }

        /**
         * Whether [use] had to gain something. A reuse chained from another card is that card's choice (judged by
         * that card), and two activations are fair with no gain (designer, 17 Dec 2026; applied to card-play tests,
         * 20 Dec 2026): a free Growth Pop, where the alternative is doing nothing, and the last Ready Plant spent to
         * Refresh the Spent Plants. A Main Action taken when Draw was not available need not gain either: a Main
         * Action cannot be skipped, and the Round Effects it was weighed against are guarded by a designer scenario
         * (R10RootsCardPlayTest, Double Down with every die at its max; designer, 20 Dec 2026).
         */
        fun mustGain(use: GameEntry.EffectResolved): Boolean {
            if (use.hierarchyDepth != 1) return false
            val index = chronicle.indexOf(use)
            return !fromGrowthPop(index) && !spentToRefresh(index, use.playerId) && !drawUnavailable(index, use.playerId)
        }

        /**
         * Whether chronicle entry [index] follows a Main Action by [player] whose Round Effect choice, recorded just
         * before it, listed no Draw among the legal Main Actions. Unknown (false) when no such record exists.
         */
        fun drawUnavailable(index: Int, player: PlayerId): Boolean {
            val main = chronicle.getOrNull(index - 1)
            if (main !is GameEntry.MainAction || main.playerId != player) return false
            // Battles played as three Strikes record no RoundEffectChoice; [play] observes the legal actions instead.
            if (index - 1 in battleMainsWithoutDraw) return true
            val choice = chronicle.subList(0, index - 1).asReversed().takeWhile {
                it !is GameEntry.RoundCompleted && !(it is GameEntry.MainAction && it.playerId == player)
            }.firstOrNull { it is GameEntry.RoundEffectChoice && it.playerId == player } as GameEntry.RoundEffectChoice?
            return choice != null && MainActionKind.DRAW !in choice.legalMainActions
        }

        /** Whether [player] Refreshed later in the round of chronicle entry [index], with no Plant activated by Main Action in between. */
        fun spentToRefresh(index: Int, player: PlayerId): Boolean {
            val later = chronicle.drop(index + 1).takeWhile { it !is GameEntry.RoundCompleted }
            val refresh = later.indexOfFirst { it is GameEntry.Refresh && it.playerId == player }
            return refresh >= 0 && later.take(refresh).none {
                it is GameEntry.MainAction && it.playerId == player && it.action == MainActionKind.ACTIVATE_PLANT
            }
        }

        /**
         * The card's resolution that target choice [decision] belongs to. A choice made inside the resolution is
         * recorded after it; one made before the resolution starts (a Growth Pop's target) is recorded at depth 0.
         */
        fun useOf(decision: GameEntry.PlantEffectDecision): GameEntry.EffectResolved? {
            val index = chronicle.indexOf(decision)
            return if (decision.hierarchyDepth == 0) {
                chronicle.drop(index + 1).firstOrNull { it is GameEntry.EffectResolved && it in resolutions }
            } else {
                chronicle.subList(0, index).lastOrNull { it is GameEntry.EffectResolved && it in resolutions }
            } as GameEntry.EffectResolved?
        }

        /** Each use that [mustGain] raises a die. */
        fun assertEveryUseRaises() {
            kotlin.test.assertEquals(resolutions.size, outputs.size, "every resolution is measured")
            resolutions.zip(outputs).filter { (use, _) -> mustGain(use) }.forEach { (_, output) ->
                kotlin.test.assertTrue(output.existingHandDieValueDelta > 0, "raised nothing: $output")
            }
        }

        /**
         * Each use that [mustGain] gains something: a raise, a new die, or a die stored as Mulch by the Root it
         * activates (Root Recall), which the measured output omits. Designer, 20 Dec 2026, for Berry Tasty;
         * applied to every card that activates a Root. Three more gains count (designer, 23 Dec 2026): a Critter, a cut
         * to an opponent's die, and a raise that the Root the card must activate then undoes.
         */
        fun assertEveryUseGains() {
            kotlin.test.assertEquals(resolutions.size, outputs.size, "every resolution is measured")
            resolutions.zip(outputs).filter { (use, _) -> mustGain(use) }.forEach { (use, output) ->
                val during = chronicle.drop(chronicle.indexOf(use) + 1).takeWhile { it !is GameEntry.MainAction && it !is GameEntry.SupportAction }
                val mulched = during.any { it is GameEntry.MulchStored && it.playerId == use.playerId }
                kotlin.test.assertTrue(output.existingHandDieValueDelta > 0 || output.newHandDice > 0 || mulched ||
                    gainedCritter(use, during) || cutOpponent(use, during) || raiseUndone(use, during),
                    "gained nothing: $output")
            }
        }

        /** A Root [use] activated gained a Critter; the Chronicle has no entry for the Critter itself. */
        private fun gainedCritter(use: GameEntry.EffectResolved, during: List<GameEntry>): Boolean =
            during.any { it is GameEntry.EffectResolved && it.playerId == use.playerId && it.hierarchyDepth > use.hierarchyDepth &&
                it.effect == GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT }

        /** [use]'s own choice reduced an opponent's die that could still go down. */
        private fun cutOpponent(use: GameEntry.EffectResolved, during: List<GameEntry>): Boolean =
            use.effect == GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE && during.any {
                it is GameEntry.PlantEffectDecision && it.playerId == use.playerId && it.effect == use.effect &&
                    BATTLE_DIE_CHOICE.matchEntire(it.selectedChoiceId.orEmpty())?.let { m ->
                        m.groupValues[1].toInt() != use.playerId.value && m.groupValues[2].toInt() > 1
                    } == true
            }

        /** Vine's the Limit set a die below its maximum to its maximum, then the Root it must activate changed a die. */
        private fun raiseUndone(use: GameEntry.EffectResolved, during: List<GameEntry>): Boolean =
            use.effect == GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT &&
                during.any {
                    it is GameEntry.PlantEffectDecision && it.playerId == use.playerId && it.effect == use.effect &&
                        DIE_CHOICE.matchEntire(it.selectedChoiceId.orEmpty())?.let { m -> m.groupValues[2].toInt() < m.groupValues[1].toInt() } == true
                } &&
                during.any { it is GameEntry.EffectResolved && it.playerId == use.playerId && it.hierarchyDepth > use.hierarchyDepth &&
                    it.effect in setOf(GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS, GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE) }

        /**
         * Whether the activation behind chronicle entry [index] was a free Growth Pop rather than a Main Action.
         * A target choice is recorded before the Growth Pop's SupportAction, so the chosen Support decision counts.
         */
        fun fromGrowthPop(index: Int): Boolean =
            chronicle.subList(0, index).lastOrNull {
                it is GameEntry.MainAction || it is GameEntry.SupportAction ||
                    (it is GameEntry.CultivationSupportDecision && it.selectedActionId != null)
            }.let {
                (it is GameEntry.SupportAction && it.action == SupportActionKind.GROWTH_POP) ||
                    (it is GameEntry.CultivationSupportDecision && it.selectedActionId!!.startsWith("CULT_SUPPORT:GROWTH_POP"))
            }
    }

    fun play(cardId: String, seed: Long, players: Int = 2): Evidence {
        lateinit var game: Game
        val withoutDraw = mutableSetOf<Int>()
        val scenario = GameScenario(
            numPlayers = players,
            selectedPlantNames = listOf(cardId),
            roundSetup = GameRoundSetup.standard(),
            seed = seed,
            strategySeed = seed + 1,
            decisionFactories = List(players) { observed { legal ->
                if (BattleMainAction.Draw !in legal) withoutDraw += game.chronicle.entries.size
            } },
            battleStructure = BattleStructure.THREE_ENGAGEMENTS,
            recordResearchEffectOutputs = true
        )
        IntegrationGameHarness(scenario).use { harness ->
            game = harness.game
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
                noEffectActivations = entries.count { isNoEffect(it, name) },
                noEffectActivationsWithoutRefresh = entries.withIndex().count { (i, e) ->
                    isNoEffect(e, name) && i - 1 !in withoutDraw && run {
                        val player = (e as GameEntry.Marker).message.removePrefix("No-effect activation: ").substringBefore(" spends ")
                        entries.drop(i + 1).takeWhile { it !is GameEntry.RoundCompleted }
                            .none { it is GameEntry.Refresh && it.playerId.value.toString() == player }
                    }
                },
                chronicle = entries,
                battleMainsWithoutDraw = withoutDraw
            )
        }
    }

    /** The Human Baseline with each Battle Main Action choice shown to [see]; its choices and random draws are unchanged. */
    private fun observed(see: (List<BattleMainAction>) -> Unit) = object : PlayerDecisionFactory {
        private val delegate = PlayerDecisionFactory.humanBaseline()
        override fun create(): DecisionDirector = error("seeded creation only")
        override fun create(strategyRandomizer: StrategyRandomizer): DecisionDirector = watch(delegate.create(strategyRandomizer))
        override fun create(strategyRandomizer: StrategyRandomizer, reasoningSink: DecisionReasoningSink): DecisionDirector =
            watch(delegate.create(strategyRandomizer, reasoningSink))

        private fun watch(director: DecisionDirector): DecisionDirector = director.copy(battle = object : BattleStrategy by director.battle {
            override fun chooseFirstMainAction(request: ChooseBattleFirstMainActionRequest): BattleMainAction {
                see(request.legalChoices)
                return director.battle.chooseFirstMainAction(request)
            }

            override fun chooseTurnAction(request: ChooseBattleTurnActionRequest): BattleTurnAction {
                request.legalChoices.filterIsInstance<BattleTurnAction.FinalMain>().map { it.action }.takeIf { it.isNotEmpty() }?.let(see)
                return director.battle.chooseTurnAction(request)
            }
        })
    }

    private fun isNoEffect(entry: GameEntry, name: String): Boolean =
        entry is GameEntry.Marker && entry.message.startsWith("No-effect activation") && entry.message.endsWith(" spends $name")

    /**
     * Plays [cardId] over [SEEDS] (see the class comment for the order) until [covered] holds over the games
     * played, or over all of [SEEDS] when exhaustive. Every game that uses the card must be offered it, have
     * no wasted use and pass [check]; a failure names the seed to replay. Fails if [covered] never holds.
     */
    fun sweep(
        cardId: String,
        covered: (Sweep) -> Boolean = { it.phases == BOTH_PHASES },
        check: (Evidence) -> Unit = {}
    ): Sweep {
        val exhaustive = System.getProperty(EXHAUSTIVE_PROPERTY)?.toBoolean() == true
        val start = System.getProperty(SEED_PROPERTY)?.toLong()
            ?: if (exhaustive) SEEDS.first else SEEDS.first + kotlin.random.Random.nextLong(SEEDS.last - SEEDS.first + 1)
        require(start in SEEDS) { "$SEED_PROPERTY=$start is outside $SEEDS" }
        val size = SEEDS.last - SEEDS.first + 1
        val games = mutableListOf<Evidence>()
        // Exhaustive runs record every failing game instead of stopping at the first.
        val failures = mutableListOf<String>()
        for (step in 0 until size) {
            val seed = SEEDS.first + Math.floorMod(start - SEEDS.first + step, size)
            val game = play(cardId, seed)
            games += game
            if (game.used) {
                try {
                    kotlin.test.assertTrue(game.offered, "$cardId not offered")
                    kotlin.test.assertTrue(game.bought.sum() > 0, "$cardId used but bought ${game.bought}")
                    kotlin.test.assertEquals(0, game.noEffectActivationsWithoutRefresh, "activations made only to spend the card, with no Refresh")
                    check(game)
                } catch (failure: AssertionError) {
                    val message = "$cardId, seed $seed (replay with -D$SEED_PROPERTY=$seed): ${failure.message}"
                    if (!exhaustive) throw AssertionError(message, failure)
                    failures += message
                }
            }
            if (!exhaustive && covered(Sweep(cardId, games))) break
        }
        val sweep = Sweep(cardId, games)
        println("CARDPLAY $cardId ${if (exhaustive) "exhaustive" else "start=$start"} seeds=${sweep.seeds} " +
            "used=${sweep.used.map { it.seed }} phases=${sweep.phases}")
        if (exhaustive) {
            val report = java.nio.file.Path.of("build/playground/cardplay-exhaustive/$cardId.txt")
            java.nio.file.Files.createDirectories(report.parent)
            java.nio.file.Files.writeString(report, buildString {
                appendLine("$cardId seeds ${SEEDS.first}..${SEEDS.last}: used in ${sweep.used.map { it.seed }}, phases ${sweep.phases}")
                appendLine("failing games: ${failures.size}")
                failures.forEach { appendLine(it) }
            })
        }
        kotlin.test.assertTrue(failures.isEmpty(), "${failures.size} failing games:\n" + failures.joinToString("\n"))
        kotlin.test.assertTrue(covered(sweep), "$cardId coverage not met over seeds ${sweep.seeds}: " +
            "used in ${sweep.used.map { it.seed }}, phases ${sweep.phases}")
        return sweep
    }

    /** First seed in [from] until [from] + [tries] whose game satisfies [accept]; for picking a test seed. */
    fun findSeed(cardId: String, from: Long = 1L, tries: Int = 40, accept: (Evidence) -> Boolean = { it.used }): Evidence? =
        (from until from + tries).asSequence().map { play(cardId, it) }.firstOrNull(accept)
}
