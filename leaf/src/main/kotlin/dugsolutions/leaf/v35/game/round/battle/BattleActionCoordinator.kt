package dugsolutions.leaf.v35.game.round.battle

import dugsolutions.leaf.v35.battle.BattlePlacementResolver
import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.battle.domain.BattleGridSnapshot
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.BattleGridReportKind
import dugsolutions.leaf.v35.chronicle.domain.BattleMainStage
import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.effect.RoundEffectSlot
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.error.InvalidBattleMainActionDecisionException
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.error.stateNotNull
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.round.blockedByEmptySharedResource
import dugsolutions.leaf.v35.game.round.battlesRemaining
import dugsolutions.leaf.v35.game.round.battleIsNext
import dugsolutions.leaf.v35.game.operation.RollResolver
import dugsolutions.leaf.v35.game.operation.SupportActionExecutor
import dugsolutions.leaf.v35.game.operation.SunlightTokenResolver
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DecisionContextFactory
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.battle.BattleDiePlacementReason
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportAction
import dugsolutions.leaf.v35.player.decision.battle.BattleTurnAction
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleFirstMainActionRequest
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleMainActionRequest
import dugsolutions.leaf.v35.player.decision.battle.BattleMainObservation
import dugsolutions.leaf.v35.player.decision.battle.BattleMainPolicyStage
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleTurnActionRequest
import dugsolutions.leaf.v35.player.decision.battle.BattleSupportObservation
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleSupportActionRequest
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.player.decision.wisp.ChooseWispPlayRequest
import dugsolutions.leaf.v35.player.decision.wisp.WispPlayDecision
import dugsolutions.leaf.v35.player.decision.wisp.WispPlayObservation
import dugsolutions.leaf.v35.tokens.Critter

enum class BattleMainActionStage {
    FIRST,
    SUNLIGHT,
    FINAL
}

data class BattleMainActionResult(
    val playerId: PlayerId,
    val stage: BattleMainActionStage,
    val action: BattleMainAction
)

data class BattleSupportActionResult(
    val playerId: PlayerId,
    val passNumber: Int,
    val action: BattleSupportAction
)

enum class BattleDecisionWindowStage { FIRST_MAIN, SUPPORT_OR_FINAL }

enum class BattleAutomaticDoneReason { NO_LEGAL_CHOICES, POLICY_FILTERED_CHOICES }

data class BattleDecisionPlantSnapshot(
    val playerId: PlayerId,
    val faceUp: Int,
    val faceDown: Int
)

data class BattleDecisionResourceSnapshot(
    val playerId: PlayerId,
    val bees: Int,
    val worms: Int,
    val water: Int,
    val sunlight: Int,
    val mulch: Int,
    val wisps: Int,
    val readyButterflies: Int
)

data class BattleDecisionWindowResult(
    val playerId: PlayerId,
    val stage: BattleDecisionWindowStage,
    val passNumber: Int?,
    val legalMainCount: Int,
    val legalSupportCount: Int,
    val chosenMain: BattleMainAction? = null,
    val chosenSupport: BattleSupportAction? = null,
    val automaticDoneReason: BattleAutomaticDoneReason? = null,
    val finishedAfter: Boolean = false,
    val beforeRows: List<dugsolutions.leaf.v35.battle.domain.BattleGridRowSnapshot>,
    val afterRows: List<dugsolutions.leaf.v35.battle.domain.BattleGridRowSnapshot>,
    val beforePlants: List<BattleDecisionPlantSnapshot>,
    val afterPlants: List<BattleDecisionPlantSnapshot>,
    val beforeResources: List<BattleDecisionResourceSnapshot>,
    val afterResources: List<BattleDecisionResourceSnapshot>,
    val beforeChronicleSequence: Long,
    val afterChronicleSequence: Long
)

data class BattleActionLoopResult(
    val firstMainActions: List<BattleMainActionResult>,
    val supportActions: List<BattleSupportActionResult>,
    val finalMainActions: List<BattleMainActionResult>,
    /** Optional read-only research telemetry; empty on the production path. */
    val decisionWindows: List<BattleDecisionWindowResult> = emptyList()
)

/**
 * Last-resort circuit breaker for malformed Battle strategy/effect loops that
 * keep changing state forever without ever committing Final Main. A legitimate
 * Battle has far fewer Step-5 decisions per player.
 */
private const val MAX_BATTLE_STEP5_DECISIONS_PER_PLAYER = 100

/**
 * Stable Step-5 state used only for loop-safety detection.
 *
 * [observations] contains a current DecisionContext for every Battle player, not
 * only the actor. That makes legitimate progress in another player's private
 * Wisp identity visible to the coordinator's safety check without exposing it to
 * the acting strategy. Pass number is intentionally excluded: advancing a pass
 * without any game-state or legal-choice change is not progress.
 */
private data class BattleStep5DecisionState(
    val legalChoices: List<BattleTurnAction>,
    val observations: List<DecisionContext>
)

/**
 * Executes Battle Steps 4 and 5 after Rank-and-Place has produced a
 * [BattleState].
 *
 * Step 4: every player takes exactly one Main Action, left to right, with no
 * Support Actions interleaved.
 *
 * Step 5: repeated left-to-right passes. Each still-active player chooses one
 * Support Action or takes their final Main Action and leaves the action loop.
 *
 * The coordinator does not trust a strategy/effect combination to eventually
 * finish. For each player it rejects a repeated Step-5 decision state when the
 * legal choices and complete Battle observations are unchanged, and it also
 * enforces a generous per-player hard ceiling as a final circuit breaker for a
 * malformed loop that keeps producing new states forever.
 */
class BattleActionCoordinator(
    private val rollResolver: RollResolver,
    private val effectExecutor: GameEffectExecutor,
    private val supportActionExecutor: SupportActionExecutor,
    private val placementResolver: BattlePlacementResolver =
        BattlePlacementResolver()
) {

    /**
     * Strict research seam: return production legal actions without changing
     * canonical Battle scheduling. The caller owns per-Engagement allowances.
     */
    fun researchLegalMains(game: Game, player: Player, card: RoundCard, state: BattleState): List<BattleMainAction> =
        mainActions(game, player, card, state)

    fun researchLegalSupports(game: Game, player: Player, card: RoundCard, state: BattleState): List<BattleSupportAction> =
        buildList<BattleSupportAction> {
            addAll(supportActions(game, player, card, state))
            if (state.isThreeEngagements && game.config.features.growthPops && player.growthPops.available.isNotEmpty()) {
                val plants = mainActions(game, player, card, state).filterIsInstance<BattleMainAction.ActivatePlant>().filterNot { it.noEffect }
                for (milestone in player.growthPops.available) {
                    for (plant in plants) add(BattleSupportAction.Shared(SupportAction.UseGrowthPop(milestone, plant.card)))
                }
            }
        }.filter { support ->
            val shared = (support as? BattleSupportAction.Shared)?.action
            val selectedDie = when (shared) {
                is SupportAction.UseWaterReroll -> shared.die
                is SupportAction.UseButterfly -> shared.die
                else -> null
            }
            val die = selectedDie?.let { player.dice.hand.getOrNull(it.index) }
            val row = die?.let { state.grid.locationOf(it)?.row }
            row == null || !state.grid.isRowClosed(row)
        }

    /** Revalidate immediately before committing. Counts/token allowances live in research scheduler. */
    fun researchTakeMain(game: Game, player: Player, card: RoundCard, state: BattleState,
                         action: BattleMainAction, stage: BattleMainActionStage) {
        require(action in mainActions(game, player, card, state)) { "Illegal experimental Main: $action" }
        game.chronicle.scoped(mainActionMoment(player, stage, action)) {
            executeMainAction(game, player, card, state, action)
        }
    }

    /** Actual production Support executor including Sunlight-funded Main, Wisp, and Critters. */
    fun researchTakeSupport(game: Game, player: Player, card: RoundCard, state: BattleState,
                            action: BattleSupportAction) {
        require(action in researchLegalSupports(game, player, card, state)) {
            "Illegal experimental Support: $action"
        }
        val pop = (action as? BattleSupportAction.Shared)?.action as? SupportAction.UseGrowthPop
        if (pop == null) {
            executeSupportAction(game, player, card, state, action)
            return
        }
        player.growthPops.reserve(pop.milestone, pop.card.id)
        game.chronicle.scoped(Moment.SupportAction(player.id, ChroniclePhase.BATTLE, SupportActionKind.GROWTH_POP)) {
            executeMainAction(game, player, card, state, BattleMainAction.ActivatePlant(pop.card))
            game.chronicle.record(Moment.GrowthPop(player.id, pop.milestone, pop.card.id.value, pop.card.card.name))
        }
    }

    fun execute(
        game: Game,
        roundCard: RoundCard,
        battleState: BattleState,
        collectResearchPacing: Boolean = false
    ): BattleActionLoopResult {
        require(roundCard.type == RoundCardType.BATTLE) {
            "BattleActionCoordinator requires a Battle Round card: ${roundCard.type}"
        }

        validateBattleState(game, battleState)

        val firstResults = mutableListOf<BattleMainActionResult>()
        val supportResults = mutableListOf<BattleSupportActionResult>()
        val finalResults = mutableListOf<BattleMainActionResult>()
        val pacingWindows = mutableListOf<BattleDecisionWindowResult>()

        fun chronicleSequence(): Long = game.chronicle.entries.lastOrNull()?.sequence ?: 0L
        fun gridSnapshot() = StrikeRow.entries.map { row ->
            BattleGridSnapshot.row(battleState, row, game.assetProvenance)
        }
        fun plantSnapshot() = game.players.map { observed ->
            BattleDecisionPlantSnapshot(
                playerId = observed.id,
                faceUp = observed.creature.cards.count { it.isFaceUp },
                faceDown = observed.creature.cards.count { it.isFaceDown }
            )
        }
        fun resourceSnapshot() = game.players.map { observed ->
            BattleDecisionResourceSnapshot(
                playerId = observed.id,
                bees = observed.critters.count(Critter.BEE),
                worms = observed.critters.count(Critter.WORM),
                water = observed.tokens.waterCount,
                sunlight = observed.tokens.sunlightCount,
                mulch = observed.tokens.mulchTokens.size,
                wisps = observed.wisps.cards.cards.size,
                readyButterflies = observed.butterflies.all.count { observed.butterflies.isFaceUp(it) }
            )
        }
        data class WindowStart(
            val rows: List<dugsolutions.leaf.v35.battle.domain.BattleGridRowSnapshot>,
            val plants: List<BattleDecisionPlantSnapshot>,
            val resources: List<BattleDecisionResourceSnapshot>,
            val sequence: Long
        )
        fun startWindow(): WindowStart = WindowStart(gridSnapshot(), plantSnapshot(), resourceSnapshot(), chronicleSequence())
        fun recordWindow(
            start: WindowStart?, player: Player, stage: BattleDecisionWindowStage, passNumber: Int?,
            legalMainCount: Int, legalSupportCount: Int, chosenMain: BattleMainAction? = null,
            chosenSupport: BattleSupportAction? = null, automaticDoneReason: BattleAutomaticDoneReason? = null
        ) {
            if (start == null) return
            pacingWindows += BattleDecisionWindowResult(
                playerId = player.id, stage = stage, passNumber = passNumber,
                legalMainCount = legalMainCount, legalSupportCount = legalSupportCount,
                chosenMain = chosenMain, chosenSupport = chosenSupport,
                automaticDoneReason = automaticDoneReason, finishedAfter = battleState.isDone(player.id),
                beforeRows = start.rows, afterRows = gridSnapshot(),
                beforePlants = start.plants, afterPlants = plantSnapshot(),
                beforeResources = start.resources, afterResources = resourceSnapshot(),
                beforeChronicleSequence = start.sequence, afterChronicleSequence = chronicleSequence()
            )
        }

        // Step 4 — everybody's first Main Action before anybody may Support.
        battleState.playersInBattleOrder.forEach { player ->
            val windowStart = if (collectResearchPacing) startWindow() else null
            val legal = mainActions(game, player, roundCard, battleState)
            recordRoundEffectOpportunity(game, player, roundCard, legal)
            // In very long Battle sequences a player can legitimately exhaust every
            // possible Main Action: no cycling die remains, all usable Plants are
            // face down, and neither Round effect is currently executable. A human
            // player simply has no first Main Action to take in that state.
            if (legal.isEmpty()) {
                recordWindow(windowStart, player, BattleDecisionWindowStage.FIRST_MAIN, null, 0, 0,
                    automaticDoneReason = BattleAutomaticDoneReason.NO_LEGAL_CHOICES)
                return@forEach
            }

            val context = DecisionContextFactory.create(game, player, battleState)
            val referenceMain =
                player.decisions.battle.chooseFirstMainAction(
                    ChooseBattleFirstMainActionRequest(
                        roundCard = roundCard,
                        legalChoices = legal,
                        context = context
                    )
                )
            validateChosenMainAction(player, referenceMain, legal, "first-reference")
            val chosen = player.decisions.battleMain.chooseMainAction(
                ChooseBattleMainActionRequest(
                    legalActions = legal,
                    referenceAction = referenceMain,
                    observation = BattleMainObservation(
                        stage = BattleMainPolicyStage.FIRST,
                        roundCardName = roundCard.name,
                        firstRoundEffect = roundCard.firstEffect.effect,
                        secondRoundEffect = roundCard.secondEffect.effect,
                        context = context
                    )
                )
            )

            validateChosenMainAction(player, chosen, legal, "first")
            recordRoundEffectChoice(
                game, player, roundCard, legal, mainActionKind(chosen), BattleMainStage.FIRST, chosen
            )

            game.chronicle.scoped(
                mainActionMoment(
                    player = player,
                    stage = BattleMainActionStage.FIRST,
                    action = chosen
                )
            ) {
                executeMainAction(
                    game = game,
                    player = player,
                    roundCard = roundCard,
                    battleState = battleState,
                    action = chosen
                )
            }

            firstResults +=
                BattleMainActionResult(
                    playerId = player.id,
                    stage = BattleMainActionStage.FIRST,
                    action = chosen
                )
            recordWindow(windowStart, player, BattleDecisionWindowStage.FIRST_MAIN, null, legal.size, 0,
                chosenMain = chosen)
        }

        game.chronicle.record(
            Moment.BattleGridReport(
                kind = BattleGridReportKind.AFTER_FIRST_MAIN,
                rows = BattleGridSnapshot.rows(battleState)
            )
        )

        // Step 5 — repeated passes, skipping players after their final Main.
        // Done is authoritative Battle-round state so every later DecisionContext
        // can observe which opponents are no longer able to act.
        var passNumber = 1
        val decisionCounts =
            battleState.playerIdsInBattleOrder.associateWith { 0 }.toMutableMap()
        val seenDecisionStates =
            battleState.playerIdsInBattleOrder
                .associateWith { mutableSetOf<BattleStep5DecisionState>() }
                .toMutableMap()

        while (battleState.donePlayerIds.size < battleState.playerIdsInBattleOrder.size) {
            battleState.playersInBattleOrder.forEach { player ->
                if (battleState.isDone(player.id)) return@forEach

                val decisionCount = decisionCounts.getValue(player.id) + 1
                decisionCounts[player.id] = decisionCount
                stateCheck(
                    decisionCount <= MAX_BATTLE_STEP5_DECISIONS_PER_PLAYER,
                    context = "BattleActionCoordinator"
                ) {
                    "Player ${player.id.value} exceeded " +
                        "$MAX_BATTLE_STEP5_DECISIONS_PER_PLAYER Battle Step-5 decisions " +
                        "without taking Final Main; Battle action loop may be cycling"
                }

                val windowStart = if (collectResearchPacing) startWindow() else null
                val finalMains =
                    mainActions(game, player, roundCard, battleState)
                val legalSupports = supportActions(game, player, roundCard, battleState)

                val legalChoices = buildList {
                    legalSupports.mapTo(this) { BattleTurnAction.Support(it) }
                    finalMains.mapTo(this) { BattleTurnAction.FinalMain(it) }
                }

                val sunlightChoices = legalChoices.count { choice ->
                    (choice as? BattleTurnAction.Support)?.action is BattleSupportAction.UseSunlight
                }
                if (sunlightChoices > 0) {
                    game.chronicle.record(
                        Moment.SunlightSupportOpportunity(
                            playerId = player.id,
                            legalExtraMainActions = sunlightChoices
                        )
                    )
                }

                recordRoundEffectOpportunity(game, player, roundCard, finalMains)

                // A player may likewise reach Step 5 with neither a Support Action
                // nor a legal final Main Action. Treat that as being finished rather
                // than making an impossible decision. If Supports remain, they are
                // still offered even when no final Main is currently available.
                if (legalChoices.isEmpty()) {
                    battleState.markDone(player.id)
                    recordWindow(windowStart, player, BattleDecisionWindowStage.SUPPORT_OR_FINAL, passNumber,
                        finalMains.size, legalSupports.size,
                        automaticDoneReason = BattleAutomaticDoneReason.NO_LEGAL_CHOICES)
                    return@forEach
                }

                val context = DecisionContextFactory.create(game, player, battleState)
                val decisionState =
                    BattleStep5DecisionState(
                        legalChoices = legalChoices,
                        observations = battleState.playersInBattleOrder.map { observedPlayer ->
                            DecisionContextFactory.create(game, observedPlayer, battleState)
                        }
                    )
                stateCheck(
                    seenDecisionStates.getValue(player.id).add(decisionState),
                    context = "BattleActionCoordinator"
                ) {
                    "Player ${player.id.value} repeated the same Battle Step-5 decision state; " +
                        "Battle action loop is not making observable progress and could loop forever"
                }

                val rawBattleChoice =
                    player.decisions.battle.chooseTurnAction(
                        ChooseBattleTurnActionRequest(
                            roundCard = roundCard,
                            passNumber = passNumber,
                            legalChoices = legalChoices,
                            context = context
                        )
                    )
                val policyLegalChoices = selectBattleWispCandidate(
                    game = game,
                    player = player,
                    raw = legalChoices,
                    referenceAction = rawBattleChoice,
                    passNumber = passNumber,
                    context = context
                )
                // WispPlayPolicy can legitimately remove every remaining Wisp choice by
                // choosing Hold. If those Wisps were the player's only legal Step-5 actions,
                // the policy-filtered choice set is now empty. That means the player has
                // nothing they are willing and able to do this pass; finish them rather than
                // constructing an impossible ChooseBattleTurnActionRequest.
                if (policyLegalChoices.isEmpty()) {
                    battleState.markDone(player.id)
                    recordWindow(windowStart, player, BattleDecisionWindowStage.SUPPORT_OR_FINAL, passNumber,
                        finalMains.size, legalSupports.size,
                        automaticDoneReason = BattleAutomaticDoneReason.POLICY_FILTERED_CHOICES)
                    return@forEach
                }

                val battleChoice = if (rawBattleChoice in policyLegalChoices) rawBattleChoice else
                    player.decisions.battle.chooseTurnAction(
                        ChooseBattleTurnActionRequest(
                            roundCard = roundCard,
                            passNumber = passNumber,
                            legalChoices = policyLegalChoices,
                            context = context
                        )
                    )
                val chosen = player.decisions.battleSupport.chooseSupport(
                    ChooseBattleSupportActionRequest(
                        legalActions = policyLegalChoices,
                        referenceAction = battleChoice,
                        observation = BattleSupportObservation(
                            passNumber = passNumber,
                            roundCardName = roundCard.name,
                            firstRoundEffect = roundCard.firstEffect.effect,
                            secondRoundEffect = roundCard.secondEffect.effect,
                            context = context
                        )
                    )
                )

                val policyChosen = when (chosen) {
                    is BattleTurnAction.FinalMain -> {
                        validateChosenMainAction(player, chosen.action, finalMains, "final-reference")
                        val finalAction = player.decisions.battleMain.chooseMainAction(
                            ChooseBattleMainActionRequest(
                                legalActions = finalMains,
                                referenceAction = chosen.action,
                                observation = BattleMainObservation(
                                    stage = BattleMainPolicyStage.FINAL,
                                    roundCardName = roundCard.name,
                                    firstRoundEffect = roundCard.firstEffect.effect,
                                    secondRoundEffect = roundCard.secondEffect.effect,
                                    context = context
                                )
                            )
                        )
                        validateChosenMainAction(player, finalAction, finalMains, "final")
                        BattleTurnAction.FinalMain(finalAction)
                    }
                    is BattleTurnAction.Support -> {
                        decisionCheck(chosen in policyLegalChoices, context = "BattleActionCoordinator") {
                            "BattleStrategy returned a Step-5 Support Action that was not offered: $chosen; legal=$policyLegalChoices"
                        }
                        chosen
                    }
                }

                val selectedBattleMain = when (policyChosen) {
                    is BattleTurnAction.FinalMain -> policyChosen.action
                    is BattleTurnAction.Support ->
                        (policyChosen.action as? BattleSupportAction.UseSunlight)?.mainAction
                }
                val selectedRoundMain = selectedBattleMain?.let(::mainActionKind)
                val selectedStage = when (policyChosen) {
                    is BattleTurnAction.FinalMain -> BattleMainStage.FINAL
                    is BattleTurnAction.Support -> BattleMainStage.SUNLIGHT
                }
                recordRoundEffectChoice(
                    game, player, roundCard, finalMains, selectedRoundMain, selectedStage, selectedBattleMain
                )

                when (policyChosen) {
                    is BattleTurnAction.Support -> {

                        executeSupportAction(
                            game = game,
                            player = player,
                            roundCard = roundCard,
                            battleState = battleState,
                            action = policyChosen.action
                        )
                        supportResults +=
                            BattleSupportActionResult(
                                playerId = player.id,
                                passNumber = passNumber,
                                action = policyChosen.action
                            )
                    }

                    is BattleTurnAction.FinalMain -> {
                        game.chronicle.scoped(
                            mainActionMoment(
                                player = player,
                                stage = BattleMainActionStage.FINAL,
                                action = policyChosen.action
                            )
                        ) {
                            executeMainAction(
                                game = game,
                                player = player,
                                roundCard = roundCard,
                                battleState = battleState,
                                action = policyChosen.action
                            )
                        }
                        finalResults +=
                            BattleMainActionResult(
                                playerId = player.id,
                                stage = BattleMainActionStage.FINAL,
                                action = policyChosen.action
                            )
                        battleState.markDone(player.id)
                    }
                }
                when (policyChosen) {
                    is BattleTurnAction.FinalMain -> recordWindow(
                        windowStart, player, BattleDecisionWindowStage.SUPPORT_OR_FINAL, passNumber,
                        finalMains.size, legalSupports.size, chosenMain = policyChosen.action
                    )
                    is BattleTurnAction.Support -> recordWindow(
                        windowStart, player, BattleDecisionWindowStage.SUPPORT_OR_FINAL, passNumber,
                        finalMains.size, legalSupports.size, chosenSupport = policyChosen.action
                    )
                }
            }

            game.chronicle.record(
                Moment.BattleGridReport(
                    kind = BattleGridReportKind.AFTER_PASS,
                    passNumber = passNumber,
                    rows = BattleGridSnapshot.rows(battleState)
                )
            )
            passNumber++
        }

        return BattleActionLoopResult(
            firstMainActions = firstResults.toList(),
            supportActions = supportResults.toList(),
            finalMainActions = finalResults.toList(),
            decisionWindows = pacingWindows.toList()
        )
    }

    private fun validateBattleState(
        game: Game,
        battleState: BattleState
    ) {
        stateCheck(
            battleState.playerIdsInBattleOrder.toSet() ==
                game.players.map { it.id }.toSet(),
            context = "BattleActionCoordinator"
        ) {
            "BattleState players do not match Game players"
        }

        battleState.playersInBattleOrder.forEach { player ->
            player.dice.hand.forEach { die ->
                val location = battleState.grid.locationOf(die)
                stateCheck(
                    location?.playerId == player.id,
                    context = "BattleActionCoordinator"
                ) {
                    "Battle action loop requires every current Hand die to be placed first; " +
                        "player=${player.id.value} die=$die location=$location"
                }
            }
        }
    }

    private fun recordRoundEffectOpportunity(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        mains: List<BattleMainAction>
    ) {
        game.chronicle.record(
            Moment.RoundEffectOpportunity(
                playerId = player.id,
                phase = ChroniclePhase.BATTLE,
                roundCardName = roundCard.name,
                firstEffect = roundCard.firstEffect.effect,
                secondEffect = roundCard.secondEffect.effect,
                firstExecutable = BattleMainAction.RoundEffect1 in mains,
                secondExecutable = BattleMainAction.RoundEffect2 in mains,
                firstBlockedBySharedResource = BattleMainAction.RoundEffect1 !in mains &&
                    blockedByEmptySharedResource(game, roundCard.firstEffect.effect),
                secondBlockedBySharedResource = BattleMainAction.RoundEffect2 !in mains &&
                    blockedByEmptySharedResource(game, roundCard.secondEffect.effect)
            )
        )
    }

    private fun recordRoundEffectChoice(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        mains: List<BattleMainAction>,
        selectedMainAction: MainActionKind?,
        battleStage: BattleMainStage,
        selectedAction: BattleMainAction? = null
    ) {
        val legalKinds = mains.map(::mainActionKind)
        val legalPlantNames = mains.filterIsInstance<BattleMainAction.ActivatePlant>()
            .map { it.card.card.name }
            .distinct()
            .sorted()
        val selectedPlantName = (selectedAction as? BattleMainAction.ActivatePlant)?.card?.card?.name
        game.chronicle.record(
            Moment.RoundEffectChoice(
                playerId = player.id,
                phase = ChroniclePhase.BATTLE,
                roundCardName = roundCard.name,
                firstEffect = roundCard.firstEffect.effect,
                secondEffect = roundCard.secondEffect.effect,
                firstExecutable = MainActionKind.ROUND_EFFECT_1 in legalKinds,
                secondExecutable = MainActionKind.ROUND_EFFECT_2 in legalKinds,
                legalMainActions = legalKinds,
                selectedMainAction = selectedMainAction,
                sunlightHeld = player.tokens.sunlightCount,
                battlesRemaining = battlesRemaining(game),
                battleNext = battleIsNext(game),
                legalPlantCardNames = legalPlantNames,
                selectedPlantCardName = selectedPlantName,
                battleStage = battleStage
            )
        )
    }

    private fun mainActions(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        battleState: BattleState
    ): List<BattleMainAction> =
        buildList {
            if (
                (!player.dice.isSupplyEmpty || !player.dice.isDiscardEmpty) &&
                placementResolver.legalRows(battleState, player).isNotEmpty()
            ) {
                add(BattleMainAction.Draw)
            }

            player.creature.cards
                .filter { it.isFaceUp }
                .mapNotNull { card ->
                    val executable = effectExecutor.canExecute(
                        GameEffectRequest(
                            game = game,
                            actor = player,
                            effect = game.effectFor(player, card.card),
                            source = GameEffectSource.Plant(card),
                            phase = GameEffectPhase.BATTLE,
                            battleState = battleState
                        )
                    )
                    when {
                        executable -> BattleMainAction.ActivatePlant(card)
                        player.decisions.considersNoEffectActivations -> BattleMainAction.ActivatePlant(card, noEffect = true)
                        else -> null
                    }
                }
                .let(::addAll)

            if (
                canExecuteRoundEffect(
                    game,
                    player,
                    roundCard,
                    battleState,
                    RoundEffectSlot.FIRST
                )
            ) {
                add(BattleMainAction.RoundEffect1)
            }

            if (
                canExecuteRoundEffect(
                    game,
                    player,
                    roundCard,
                    battleState,
                    RoundEffectSlot.SECOND
                )
            ) {
                add(BattleMainAction.RoundEffect2)
            }
        }

    private fun validateChosenMainAction(player: Player, chosen: BattleMainAction, legal: List<BattleMainAction>, stage: String) {
        if (chosen in legal) return
        val reason = when (chosen) {
            BattleMainAction.Draw -> "BattleStrategy selected Draw for player ${player.id.value} during $stage Main Action, but no die can legally be drawn and placed"
            is BattleMainAction.ActivatePlant -> "BattleStrategy selected Plant activation ${chosen.card.id} for player ${player.id.value} during $stage Main Action, but that Plant is not legally activatable"
            BattleMainAction.RoundEffect1 -> "BattleStrategy selected Round Effect 1 for player ${player.id.value} during $stage Main Action, but that Round effect is not executable"
            BattleMainAction.RoundEffect2 -> "BattleStrategy selected Round Effect 2 for player ${player.id.value} during $stage Main Action, but that Round effect is not executable"
        }
        throw InvalidBattleMainActionDecisionException("BattleActionCoordinator", "$reason; legal=$legal")
    }

    private fun selectBattleWispCandidate(
        game: Game,
        player: Player,
        raw: List<BattleTurnAction>,
        referenceAction: BattleTurnAction,
        passNumber: Int,
        context: DecisionContext
    ): List<BattleTurnAction> {
        val wispActions = raw.filter { action ->
            val shared = (action as? BattleTurnAction.Support)?.action as? BattleSupportAction.Shared
            shared?.action is SupportAction.PlayWisp
        }
        if (wispActions.isEmpty()) return raw
        val cards = wispActions.mapNotNull { action ->
            val shared = (action as? BattleTurnAction.Support)?.action as? BattleSupportAction.Shared
            (shared?.action as? SupportAction.PlayWisp)?.card
        }
        val referenceCard = run {
            val shared = (referenceAction as? BattleTurnAction.Support)?.action as? BattleSupportAction.Shared
            (shared?.action as? SupportAction.PlayWisp)?.card
        }
        val decision = player.decisions.wispPlay.chooseWisp(
            ChooseWispPlayRequest(
                legalCards = cards,
                referenceCard = referenceCard?.takeIf { it in cards },
                allowHold = true,
                observation = WispPlayObservation(
                    phase = RoundCardType.BATTLE,
                    supportPassNumber = passNumber,
                    context = context
                )
            )
        )
        game.chronicle.record(
            Moment.WispPlayDecision(
                playerId = player.id, phase = ChroniclePhase.BATTLE,
                legalWispNames = cards.map { it.name },
                selectedWispName = (decision as? WispPlayDecision.Play)?.card?.name,
                referenceWispName = referenceCard?.name,
                supportPassNumber = passNumber
            )
        )
        val withoutWisps = raw.filterNot { it in wispActions }
        return when (decision) {
            WispPlayDecision.Hold -> withoutWisps
            is WispPlayDecision.Play -> withoutWisps + BattleTurnAction.Support(
                BattleSupportAction.Shared(SupportAction.PlayWisp(decision.card))
            )
        }
    }

    private fun supportActions(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        battleState: BattleState
    ): List<BattleSupportAction> =
        buildList {
            player.wisps.cards.cards
                .filter { game.config.features.wisps }
                .filterNot { it.playImmediately }
                .filter { card ->
                    effectExecutor.canExecute(
                        GameEffectRequest(
                            game = game,
                            actor = player,
                            effect = card.effect,
                            source = GameEffectSource.Wisp(card),
                            phase = GameEffectPhase.BATTLE,
                            battleState = battleState
                        )
                    )
                }
                .forEach {
                    add(BattleSupportAction.Shared(SupportAction.PlayWisp(it)))
                }

            val handDice =
                player.dice.hand.mapIndexedNotNull { index, die ->
                    if (
                        battleState.grid.locationOf(die)?.playerId ==
                        player.id
                    ) {
                        HandDieChoice(index, die.sides, die.value)
                    } else {
                        null
                    }
                }

            if (player.tokens.canSpendWater) {
                add(BattleSupportAction.Shared(SupportAction.UseWaterRefresh))
                val open = handDice.filter { choice ->
                    val row = battleState.grid.locationOf(player.dice.hand[choice.index])?.row
                    row != null && !battleState.grid.isRowClosed(row)
                }
                SupportAction.UseWaterReroll.choices(open, player.enhancedWater).forEach {
                    add(BattleSupportAction.Shared(it))
                }
            }

            if (placementResolver.legalRows(battleState, player).isNotEmpty()) {
                player.tokens.mulchTokens
                    .filter { it.sides != null }
                    .forEach {
                        add(
                            BattleSupportAction.Shared(
                                SupportAction.UseMulch(it)
                            )
                        )
                    }
            }

            if (player.critters.count(Critter.WORM) > 0) {
                player.creature.cards.forEach {
                    add(
                        BattleSupportAction.Shared(
                            SupportAction.UseWormFlip(it.id)
                        )
                    )
                }
            }

            player.butterflies.all
                .filter { game.config.features.butterflies && player.butterflies.isFaceUp(it) }
                .forEach { butterfly ->
                    handDice.forEach { die ->
                        add(
                            BattleSupportAction.Shared(
                                SupportAction.UseButterfly(
                                    butterfly = butterfly,
                                    die = die
                                )
                            )
                        )
                    }
                }

            if (player.tokens.hasSunlight) {
                mainActions(game, player, roundCard, battleState).forEach { main ->
                    add(BattleSupportAction.UseSunlight(main))
                }
            }

            val openRows =
                StrikeRow.entries.filter { row ->
                    !battleState.grid.isRowClosed(row) &&
                        !battleState.grid.isPlayerWithdrawn(player.id, row)
                }

            Critter.entries.forEach { critter ->
                if (player.critters.count(critter) > 0) {
                    openRows.forEach { row ->
                        add(
                            BattleSupportAction.PlaceCritter(
                                critter = critter,
                                row = row
                            )
                        )
                    }
                }
            }
        }

    private fun executeMainAction(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        battleState: BattleState,
        action: BattleMainAction
    ) {
        when (action) {
            BattleMainAction.Draw -> {
                val rolled =
                    stateNotNull(
                        rollResolver.draw(player),
                        context = "BattleActionCoordinator"
                    ) {
                        "Battle Draw became unavailable for player ${player.id.value}"
                    }

                val placement = placementResolver.placeNewHandDie(
                    battleState = battleState,
                    player = player,
                    die = rolled.die,
                    reason = BattleDiePlacementReason.MAIN_DRAW,
                    context = DecisionContextFactory.create(game, player, battleState)
                )
                game.assetProvenance.markSunlightFundedDraw(player.id, rolled.die)
                game.assetProvenance.markBattlePlacement(player.id, rolled.die, placement.row)
                game.chronicle.record(
                    Moment.BattleDieRow(
                        rollSequence = rolled.chronicleSequence,
                        playerId = player.id,
                        sides = rolled.die.sides,
                        value = rolled.die.value,
                        row = placement.row
                    )
                )
            }

            is BattleMainAction.ActivatePlant -> {
                val current = player.creature.get(action.card.id)
                decisionCheck(
                    current != null &&
                        current.isFaceUp &&
                        current == action.card,
                    context = "BattleActionCoordinator"
                ) {
                    "Battle Plant activation target is no longer legal: ${action.card.id}"
                }

                val request = GameEffectRequest(
                    game = game,
                    actor = player,
                    effect = game.effectFor(player, current.card),
                    source = GameEffectSource.Plant(current),
                    phase = GameEffectPhase.BATTLE,
                    battleState = battleState
                )
                if (effectExecutor.canExecute(request)) {
                    effectExecutor.execute(request)
                } else {
                    // Designer ruling (16 Dec 2026): a Ready Plant may be activated only to spend it.
                    decisionCheck(player.decisions.considersNoEffectActivations, context = "BattleActionCoordinator") {
                        "Battle Plant effect is no longer executable: ${game.effectFor(player, current.card)}"
                    }
                    game.chronicle.record(Moment.Marker(
                        "No-effect activation: ${player.id.value} spends ${current.card.name}"
                    ))
                }
                if (player.creature.get(current.id) != null) stateCheck(player.creature.faceDown(current.id)) {
                    "Activated Battle Plant could not be flipped face down: ${current.id}"
                }
            }

            BattleMainAction.RoundEffect1 ->
                executeRoundEffect(
                    game,
                    player,
                    roundCard,
                    battleState,
                    RoundEffectSlot.FIRST
                )

            BattleMainAction.RoundEffect2 ->
                executeRoundEffect(
                    game,
                    player,
                    roundCard,
                    battleState,
                    RoundEffectSlot.SECOND
                )
        }
    }

    private fun executeSupportAction(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        battleState: BattleState,
        action: BattleSupportAction
    ) {
        when (action) {
            is BattleSupportAction.UseSunlight -> {
                val legalMains = mainActions(game, player, roundCard, battleState)
                validateChosenMainAction(player, action.mainAction, legalMains, "Sunlight")
                decisionCheck(player.tokens.hasSunlight, context = "BattleActionCoordinator") {
                    "Player ${player.id.value} no longer owns Sunlight for Support"
                }
                stateCheck(SunlightTokenResolver.spend(game, player), context = "BattleActionCoordinator") {
                    "Validated Sunlight token could not be spent"
                }
                val sunlightRoundLineageId = game.assetProvenance.consumeSunlight(player.id)
                game.chronicle.record(
                    Moment.SupportAction(
                        playerId = player.id,
                        phase = ChroniclePhase.BATTLE,
                        action = SupportActionKind.SUNLIGHT
                    )
                )
                game.chronicle.scoped(
                    mainActionMoment(
                        player = player,
                        stage = BattleMainActionStage.SUNLIGHT,
                        action = action.mainAction
                    )
                ) {
                    game.assetProvenance.withSunlightFunding(player.id, sunlightRoundLineageId) {
                        executeMainAction(
                            game = game,
                            player = player,
                            roundCard = roundCard,
                            battleState = battleState,
                            action = action.mainAction
                        )
                    }
                }
                val sunlightPlant = (action.mainAction as? BattleMainAction.ActivatePlant)?.card
                game.assetProvenance.markSunlightMainAction(
                    lineageId = sunlightRoundLineageId,
                    action = mainActionKind(action.mainAction).name,
                    plantName = sunlightPlant?.card?.name
                )
                game.chronicle.record(
                    Moment.SunlightMainAction(
                        playerId = player.id,
                        action = mainActionKind(action.mainAction),
                        plantCardId = sunlightPlant?.id?.value,
                        plantName = sunlightPlant?.card?.name,
                        plantEffect = sunlightPlant?.card?.let(game.config.plantValues::effectFor)
                    )
                )
            }

            is BattleSupportAction.Shared ->
                supportActionExecutor.executeBattle(
                    game = game,
                    player = player,
                    battleState = battleState,
                    action = action.action
                )

            is BattleSupportAction.PlaceCritter -> {
                battleState.grid.placeCritter(
                    player = player,
                    row = action.row,
                    critter = action.critter
                )
                game.chronicle.record(
                    Moment.SupportAction(
                        playerId = player.id,
                        phase = ChroniclePhase.BATTLE,
                        action = when (action.critter) {
                            Critter.BEE -> SupportActionKind.CRITTER_BEE
                            Critter.WORM -> SupportActionKind.CRITTER_WORM
                        },
                        row = action.row
                    )
                )
            }
        }
    }

    private fun canExecuteRoundEffect(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        battleState: BattleState,
        slot: RoundEffectSlot
    ): Boolean {
        val effect = when (slot) {
            RoundEffectSlot.FIRST -> roundCard.firstEffect.effect
            RoundEffectSlot.SECOND -> roundCard.secondEffect.effect
        }
        return effectExecutor.canExecute(
            GameEffectRequest(
                game = game,
                actor = player,
                effect = effect,
                source = GameEffectSource.Round(roundCard, slot),
                phase = GameEffectPhase.BATTLE,
                battleState = battleState
            )
        )
    }

    private fun executeRoundEffect(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        battleState: BattleState,
        slot: RoundEffectSlot
    ) {
        val effect = when (slot) {
            RoundEffectSlot.FIRST -> roundCard.firstEffect.effect
            RoundEffectSlot.SECOND -> roundCard.secondEffect.effect
        }
        val request = GameEffectRequest(
            game = game,
            actor = player,
            effect = effect,
            source = GameEffectSource.Round(roundCard, slot),
            phase = GameEffectPhase.BATTLE,
            battleState = battleState
        )
        effectCheck(effectExecutor.canExecute(request)) {
            "Battle Round effect is no longer executable: $effect"
        }
        effectExecutor.execute(request)
    }

    private fun mainActionMoment(
        player: Player,
        stage: BattleMainActionStage,
        action: BattleMainAction
    ): Moment.MainAction =
        Moment.MainAction(
            playerId = player.id,
            phase = ChroniclePhase.BATTLE,
            action = mainActionKind(action),
            battleStage = when (stage) {
                BattleMainActionStage.FIRST -> BattleMainStage.FIRST
                BattleMainActionStage.SUNLIGHT -> BattleMainStage.SUNLIGHT
                BattleMainActionStage.FINAL -> BattleMainStage.FINAL
            }
        )

    private fun mainActionKind(action: BattleMainAction): MainActionKind =
        when (action) {
            BattleMainAction.Draw -> MainActionKind.DRAW
            is BattleMainAction.ActivatePlant -> MainActionKind.ACTIVATE_PLANT
            BattleMainAction.RoundEffect1 -> MainActionKind.ROUND_EFFECT_1
            BattleMainAction.RoundEffect2 -> MainActionKind.ROUND_EFFECT_2
        }
}
