package dugsolutions.leaf.v35.game.round.cultivation

import dugsolutions.leaf.v35.effect.handler.TransplantEffect
import dugsolutions.leaf.v35.error.stateNotNull
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.handler.chooseRequiredHandDie
import dugsolutions.leaf.v35.effect.handler.handChoices
import dugsolutions.leaf.v35.game.operation.SunlightTokenResolver
import dugsolutions.leaf.v35.game.operation.UpgradeResolver
import dugsolutions.leaf.v35.player.decision.cultivation.BuildContest
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.effect.RoundEffectSlot
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.round.blockedByEmptySharedResource
import dugsolutions.leaf.v35.game.round.battlesRemaining
import dugsolutions.leaf.v35.game.round.battleIsNext
import dugsolutions.leaf.v35.game.operation.RollResolver
import dugsolutions.leaf.v35.game.operation.RollInterventionContext
import dugsolutions.leaf.v35.game.intervention.MechanicalRollSource
import dugsolutions.leaf.v35.game.operation.SupportActionExecutor
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DecisionContextFactory
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationMainActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainObservation
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationSupportActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationSupportDecision
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationSupportObservation
import dugsolutions.leaf.v35.player.decision.cultivation.stableCultivationSupportId
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.player.decision.wisp.ChooseWispPlayRequest
import dugsolutions.leaf.v35.player.decision.wisp.WispPlayDecision
import dugsolutions.leaf.v35.player.decision.wisp.WispPlayObservation
import dugsolutions.leaf.v35.tokens.Critter

internal class PendingBuild(
    val owner: PlayerId,
    val component: String,
    val action: CultivationMainAction?,
    val resolve: () -> Unit
)

private class BuildSeat(val player: Player) {
    var used = 0
    var supports = 0
    var decisions = 0
    val seen = mutableSetOf<CultivationDecisionState>()
}

private class BuildIntent(
    val player: Player,
    val commitment: CultivationAction,
    val number: Int?,
    val request: GameEffectRequest?,
    val component: String?,
    val stock: () -> Int
) {
    val choice = commitment as? CultivationAction.Main
    val wisp = (commitment as? CultivationAction.Support)?.action as? SupportAction.PlayWisp
    var cancelled = false
    var pop: SupportAction.UseGrowthPop? = null
    var sunlightOrigin: Long? = null
    val targetFace = request?.buildTarget?.value
}

/** One committed Main token, including an acquisition awaiting Buy. */
data class CultivationActionResult(
    val playerId: PlayerId,
    val actionNumber: Int,
    val action: CultivationMainAction
)

/** One successfully completed optional Support Action. */
data class CultivationSupportActionResult(
    val playerId: PlayerId,
    val sequence: Int,
    val action: SupportAction
)

data class CultivationBuildActionsResult(
    val actions: List<CultivationActionResult>,
    val supportActions: List<CultivationSupportActionResult> = emptyList()
)

data class CultivationBuildResult(
    val openingDrawCounts: Map<PlayerId, Int>,
    val actions: List<CultivationActionResult>,
    val supportActions: List<CultivationSupportActionResult> = emptyList()
)

/**
 * Last-resort circuit breaker for a malformed strategy/executor that keeps
 * producing new observable states forever. Normal Cultivation Build is far
 * below this many decision opportunities.
 */
private const val MAX_CULTIVATION_DECISIONS_PER_PLAYER = 100

/**
 * Observable state at one Cultivation Build decision boundary.
 *
 * If the same state is reached twice for one player, another call to the strategy
 * would be asking the same question again without any observable progress.
 */
private data class CultivationDecisionState(
    val mainActionsRemaining: Int,
    val legalChoices: List<CultivationAction>,
    val context: DecisionContext
)

/**
 * Executes Cultivation's opening Draw-and-Roll and Build action loop.
 *
 * Each player must complete exactly two Main Actions, but may interleave any
 * number of currently legal Support Actions before choosing Done. After every
 * completed action the coordinator rebuilds the legal choices and player-facing
 * [dugsolutions.leaf.v35.player.decision.context.DecisionContext] before asking
 * the strategy again.
 *
 * The coordinator does not trust a strategy to eventually choose Done. It keeps
 * the observable decision states seen for each player and fails if one repeats.
 * Reaching the same Main-actions-remaining value, legal choices, and decision
 * context again means the Build loop has made no observable progress and could
 * otherwise cycle forever. A generous per-player decision-count ceiling is a
 * final circuit breaker for a malformed loop that somehow changes observable
 * state on every pass.
 */
class CultivationBuildCoordinator(
    private val rollResolver: RollResolver,
    private val effectExecutor: GameEffectExecutor,
    private val supportActionExecutor: SupportActionExecutor
) {

    fun execute(
        game: Game,
        roundCard: RoundCard
    ): CultivationBuildResult {
        require(roundCard.type == RoundCardType.CULTIVATION) {
            "Cultivation Build requires a Cultivation Round card: ${roundCard.type}"
        }

        val openingDrawCounts = executeOpeningDraw(game)
        val actions = executeActions(game, roundCard)

        return CultivationBuildResult(
            openingDrawCounts = openingDrawCounts,
            actions = actions.actions,
            supportActions = actions.supportActions
        )
    }

    /** Executes only Cultivation Step 2: every player's opening Draw 3. */
    fun executeOpeningDraw(game: Game): Map<PlayerId, Int> {
        val openingDrawCounts = linkedMapOf<PlayerId, Int>()
        game.players.forEach { player ->
            var count = 0
            repeat(3) {
                if (
                    rollResolver.draw(
                        player = player,
                        interventionContext = RollInterventionContext(
                            roundNumber = game.roundNumber,
                            roundType = RoundCardType.CULTIVATION,
                            source = MechanicalRollSource.CULTIVATION_OPENING_DRAW
                        )
                    ) != null
                ) count++
            }
            openingDrawCounts[player.id] = count
            game.chronicle.record(
                Moment.OpeningDrawCompleted(
                    phase = ChroniclePhase.CULTIVATION,
                    playerId = player.id,
                    count = count
                )
            )
        }
        return openingDrawCounts.toMap()
    }

    /** Executes only Cultivation Step 3: Main/Support action selection. */
    fun executeActions(
        game: Game,
        roundCard: RoundCard
    ): CultivationBuildActionsResult {
        require(roundCard.type == RoundCardType.CULTIVATION) {
            "Cultivation Build requires a Cultivation Round card: ${roundCard.type}"
        }

        val mainActionResults = mutableListOf<CultivationActionResult>()
        val supportActionResults = mutableListOf<CultivationSupportActionResult>()

        check(game.pendingBuild.isEmpty()) { "Unresolved claims from an earlier Build" }
        val active = game.players.map { BuildSeat(it) }.toMutableList()
        while (active.isNotEmpty()) {
            val intents = mutableListOf<BuildIntent>()
            val seats = active.iterator()
            while (seats.hasNext()) {
                val seat = seats.next()
                val player = seat.player
                seat.decisions++
                stateCheck(
                    seat.decisions <= MAX_CULTIVATION_DECISIONS_PER_PLAYER,
                    context = "CultivationBuildCoordinator"
                ) {
                    "Player ${player.id.value} exceeded " +
                        "$MAX_CULTIVATION_DECISIONS_PER_PLAYER Cultivation decisions without choosing Done; " +
                        "Build may be looping"
                }

                val mainActionsRemaining = 2 - seat.used
                val legalChoices = legalChoices(
                    game = game,
                    player = player,
                    roundCard = roundCard,
                    mainActionsRemaining = mainActionsRemaining
                )
                if (mainActionsRemaining > 0) {
                    recordRoundEffectOpportunity(game, player, roundCard, legalChoices)
                }
                // A player can legitimately run out of legal Build actions. For example,
                // Battle Doom can leave them with no dice anywhere, while their face-up
                // Plants and both Round effects require a die. In that state there is no
                // decision for the strategy to make: finish this player's Build even if
                // fewer than two Main Actions were possible.
                if (legalChoices.isEmpty()) {
                    seats.remove()
                    continue
                }

                val context = DecisionContextFactory.create(game, player)
                val decisionState = CultivationDecisionState(
                    mainActionsRemaining = mainActionsRemaining,
                    legalChoices = legalChoices,
                    context = context
                )
                stateCheck(
                    seat.seen.add(decisionState),
                    context = "CultivationBuildCoordinator"
                ) {
                    "Player ${player.id.value} repeated the same Cultivation decision state; " +
                        "Build is not making observable progress and could loop forever"
                }

                if (player.tokens.hasSunlight) {
                    val extra = if (mainActionsRemaining > 0) legalChoices.filterIsInstance<CultivationAction.Main>()
                        else mainActions(game, player, roundCard).map { CultivationAction.Main(it) }
                    val selected = if (extra.isEmpty()) null else player.decisions.cultivation.chooseSunlightMain(
                        ChooseCultivationActionRequest(roundCard, mainActionsRemaining, extra, context)
                    )
                    if (selected != null) {
                        decisionCheck(extra.any { it.action == selected }) { "Illegal Sunlight Main" }
                        val intent = prepare(game, player, roundCard, CultivationAction.Main(selected), null)
                        stateCheck(SunlightTokenResolver.spend(game, player)) { "Missing Sunlight" }
                        intent.sunlightOrigin = game.assetProvenance.consumeSunlight(player.id, GameEffectPhase.CULTIVATION)
                        game.chronicle.record(Moment.SupportAction(
                            player.id, ChroniclePhase.CULTIVATION, SupportActionKind.SUNLIGHT
                        ))
                        intents += intent
                        continue
                    }
                }

                val cultivationChoice = player.decisions.cultivation.chooseAction(
                    ChooseCultivationActionRequest(
                        roundCard = roundCard,
                        mainActionsRemaining = mainActionsRemaining,
                        legalChoices = legalChoices,
                        context = context
                    )
                )
                decisionCheck(cultivationChoice in legalChoices) {
                    "CultivationStrategy returned an action that was not offered: $cultivationChoice"
                }
                val chosen = applySupportAndMainPolicies(
                    game = game,
                    player = player,
                    roundCard = roundCard,
                    mainActionsRemaining = mainActionsRemaining,
                    legalChoices = legalChoices,
                    context = context,
                    cultivationChoice = cultivationChoice
                )
                if (mainActionsRemaining > 0) {
                    recordRoundEffectChoice(game, player, roundCard, legalChoices, chosen, cultivationChoice)
                }

                when (chosen) {
                    is CultivationAction.Main -> {
                        decisionCheck(seat.used < 2) { "Both Main tokens already used" }
                        seat.used++
                        intents += prepare(game, player, roundCard, chosen, seat.used)
                        mainActionResults += CultivationActionResult(player.id, seat.used, chosen.action)
                    }

                    is CultivationAction.Support -> {
                        val pop = chosen.action as? SupportAction.UseGrowthPop
                        val claim = (chosen.action as? SupportAction.PlayWisp)?.let { prepareWisp(game, player, it) }
                        if (claim != null) {
                            // A committed copy cannot be used again or given away while awaiting Buy.
                            check(player.wisps.remove(requireNotNull(claim.wisp).card))
                            intents += claim
                        } else if (pop != null) {
                            val activation = CultivationAction.Main(CultivationMainAction.ActivatePlant(pop.card))
                            val intent = prepare(game, player, roundCard, activation, null)
                            player.growthPops.reserve(pop.milestone, pop.card.id)
                            intent.pop = pop
                            intents += intent
                        } else {
                            supportActionExecutor.executeCultivation(game, player, chosen.action)
                        }
                        seat.supports++
                        supportActionResults += CultivationSupportActionResult(
                            playerId = player.id,
                            sequence = seat.supports,
                            action = chosen.action
                        )
                    }

                    CultivationAction.Done -> {
                        val hasLegalMain = legalChoices.any { it is CultivationAction.Main }
                        decisionCheck(seat.used == 2 || !hasLegalMain) {
                            "Player ${player.id.value} cannot finish Build before using both Main Actions while a legal Main remains"
                        }
                        seats.remove()
                    }
                }
            }
            resolvePass(game, roundCard, intents)
            for (intent in intents.filter { it.cancelled }) {
                supportActionResults.removeAll { it.playerId == intent.player.id && it.action === intent.pop }
            }
        }

        return CultivationBuildActionsResult(
            actions = mainActionResults.toList(),
            supportActions = supportActionResults.toList()
        )
    }

    private fun recordRoundEffectOpportunity(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        legalChoices: List<CultivationAction>
    ) {
        val mains = legalChoices.filterIsInstance<CultivationAction.Main>().map { it.action }.toSet()
        game.chronicle.record(
            Moment.RoundEffectOpportunity(
                playerId = player.id,
                phase = ChroniclePhase.CULTIVATION,
                roundCardName = roundCard.name,
                firstEffect = roundCard.firstEffect.effect,
                secondEffect = roundCard.secondEffect.effect,
                firstExecutable = CultivationMainAction.RoundEffect1 in mains,
                secondExecutable = CultivationMainAction.RoundEffect2 in mains,
                firstBlockedBySharedResource = CultivationMainAction.RoundEffect1 !in mains &&
                    blockedByEmptySharedResource(game, roundCard.firstEffect.effect),
                secondBlockedBySharedResource = CultivationMainAction.RoundEffect2 !in mains &&
                    blockedByEmptySharedResource(game, roundCard.secondEffect.effect)
            )
        )
    }

    private fun recordRoundEffectChoice(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        legalChoices: List<CultivationAction>,
        chosen: CultivationAction,
        humanBaselineChoice: CultivationAction
    ) {
        val legalMains = legalChoices.filterIsInstance<CultivationAction.Main>().map { mainActionKind(it.action) }
        val selectedMain = (chosen as? CultivationAction.Main)?.action
        val humanMain = (humanBaselineChoice as? CultivationAction.Main)?.action
        game.chronicle.record(
            Moment.RoundEffectChoice(
                playerId = player.id,
                phase = ChroniclePhase.CULTIVATION,
                roundCardName = roundCard.name,
                firstEffect = roundCard.firstEffect.effect,
                secondEffect = roundCard.secondEffect.effect,
                firstExecutable = MainActionKind.ROUND_EFFECT_1 in legalMains,
                secondExecutable = MainActionKind.ROUND_EFFECT_2 in legalMains,
                legalMainActions = legalMains,
                legalPlantCardNames = legalChoices.filterIsInstance<CultivationAction.Main>()
                    .mapNotNull { (it.action as? CultivationMainAction.ActivatePlant)?.card?.card?.name }
                    .distinct(),
                selectedMainAction = selectedMain?.let(::mainActionKind),
                sunlightHeld = player.tokens.sunlightCount,
                battlesRemaining = battlesRemaining(game),
                battleNext = battleIsNext(game),
                humanBaselineSelectedMainAction = humanMain?.let(::mainActionKind),
                selectedPlantCardName = (selectedMain as? CultivationMainAction.ActivatePlant)?.card?.card?.name,
                humanBaselineSelectedPlantCardName = (humanMain as? CultivationMainAction.ActivatePlant)?.card?.card?.name
            )
        )
    }

    /**
     * Routes optional Cultivation Support timing through its own policy seam.
     *
     * The existing Cultivation strategy still supplies the Human/Mechanical reference
     * choice.  Human/Mechanical support policies reproduce that choice exactly. A
     * learned support policy may instead spend another legal Support or PASS. PASS
     * proceeds to a Main action when one remains, or Done after both Mains are spent.
     */
    private fun applySupportAndMainPolicies(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        mainActionsRemaining: Int,
        legalChoices: List<CultivationAction>,
        context: DecisionContext,
        cultivationChoice: CultivationAction
    ): CultivationAction {
        val rawLegalSupports = legalChoices.filterIsInstance<CultivationAction.Support>().map { it.action }
        val referenceWisp = ((cultivationChoice as? CultivationAction.Support)?.action as? SupportAction.PlayWisp)?.card
        val legalSupports = selectCultivationWispCandidate(
            game = game,
            player = player,
            raw = rawLegalSupports,
            referenceCard = referenceWisp,
            mainActionsRemaining = mainActionsRemaining,
            context = context
        )
        if (legalSupports.isEmpty()) {
            return applyMainPolicy(
                game, player, roundCard, mainActionsRemaining, legalChoices, context, cultivationChoice
            )
        }

        val rawReferenceSupport = (cultivationChoice as? CultivationAction.Support)?.action
        val referenceSupport = rawReferenceSupport?.takeIf { it in legalSupports }
        val request = ChooseCultivationSupportActionRequest(
            legalActions = legalSupports,
            referenceAction = referenceSupport,
            observation = CultivationSupportObservation(
                mainActionsRemaining = mainActionsRemaining,
                roundCardName = roundCard.name,
                firstRoundEffect = roundCard.firstEffect.effect,
                secondRoundEffect = roundCard.secondEffect.effect,
                context = context
            )
        )
        val selected = player.decisions.cultivationSupport.chooseSupport(request)
        val selectedId = when (selected) {
            CultivationSupportDecision.Pass -> null
            is CultivationSupportDecision.Use -> selected.action.stableCultivationSupportId()
        }
        game.chronicle.record(
            Moment.CultivationSupportDecision(
                playerId = player.id,
                mainActionsRemaining = mainActionsRemaining,
                legalActionIds = legalSupports.map { it.stableCultivationSupportId() },
                selectedActionId = selectedId,
                referenceActionId = referenceSupport?.stableCultivationSupportId(),
                faceDownPlants = context.self.board.creature.count { it.isFaceDown },
                spentButterflies = context.self.board.butterflies.count { !it.isFaceUp }
            )
        )

        return when (selected) {
            is CultivationSupportDecision.Use -> {
                decisionCheck(selected.action in legalSupports) {
                    "CultivationSupportPolicy returned an action that was not offered: ${selected.action}"
                }
                CultivationAction.Support(selected.action)
            }
            CultivationSupportDecision.Pass -> {
                if (cultivationChoice !is CultivationAction.Support) {
                    applyMainPolicy(
                        game, player, roundCard, mainActionsRemaining, legalChoices, context, cultivationChoice
                    )
                } else if (mainActionsRemaining == 0) {
                    decisionCheck(CultivationAction.Done in legalChoices) {
                        "Cultivation Support PASS had no legal completion action"
                    }
                    CultivationAction.Done
                } else {
                    // The reference strategy wanted Support, but the support policy declined it.
                    // Ask the same strategy for its best Main-only fallback. This extra reference
                    // call is never made for Human/Mechanical support policies, preserving their
                    // historical RNG stream and exact behavior.
                    val mainOnlyChoices = legalChoices.filterIsInstance<CultivationAction.Main>()
                    if (mainOnlyChoices.isEmpty()) {
                        // A player can have unused Main tokens but no executable Main action
                        // while optional Supports remain. PASS means decline those Supports and
                        // finish Build, matching the normal no-legal-Main early-finish rule.
                        CultivationAction.Done
                    } else {
                        val fallback = player.decisions.cultivation.chooseAction(
                            ChooseCultivationActionRequest(
                                roundCard = roundCard,
                                mainActionsRemaining = mainActionsRemaining,
                                legalChoices = mainOnlyChoices,
                                context = context
                            )
                        )
                        decisionCheck(fallback is CultivationAction.Main && fallback in mainOnlyChoices) {
                            "Cultivation strategy did not return a legal Main-only fallback: $fallback"
                        }
                        applyMainPolicy(
                            game, player, roundCard, mainActionsRemaining, mainOnlyChoices, context, fallback
                        )
                    }
                }
            }
        }
    }

    /**
     * Keeps optional Cultivation Support timing with the existing Cultivation
     * strategy while routing the high-level Main choice through its independent
     * policy seam. Human and Mechanical policies return the reference choice,
     * so this refactor is behavior-preserving until a learned policy is supplied.
     */
    private fun applyMainPolicy(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        mainActionsRemaining: Int,
        legalChoices: List<CultivationAction>,
        context: DecisionContext,
        cultivationChoice: CultivationAction
    ): CultivationAction {
        val referenceMain = cultivationChoice as? CultivationAction.Main ?: return cultivationChoice
        val legalMains = legalChoices.filterIsInstance<CultivationAction.Main>().map { it.action }
        val selected = player.decisions.cultivationMain.chooseMainAction(
            ChooseCultivationMainActionRequest(
                legalActions = legalMains,
                referenceAction = referenceMain.action,
                observation = CultivationMainObservation(
                    mainActionsRemaining = mainActionsRemaining,
                    roundCardName = roundCard.name,
                    firstRoundEffect = roundCard.firstEffect.effect,
                    secondRoundEffect = roundCard.secondEffect.effect,
                    context = context,
                    roundCard = roundCard
                )
            )
        )
        decisionCheck(selected in legalMains) {
            "CultivationMainPolicy returned an action that was not offered: $selected"
        }
        val effective = game.config.cultivationDecisionReplay?.observe(
            roundNumber = game.roundNumber,
            playerId = player.id,
            mainActionsRemaining = mainActionsRemaining,
            roundCard = roundCard,
            roundValues = game.config.roundValues,
            legalActions = legalMains,
            chosen = selected
        ) ?: selected
        return if (effective == referenceMain.action) {
            referenceMain
        } else {
            // Probability metadata belongs to the reference Human choice and must
            // not be transferred to a replacement policy choice.
            CultivationAction.Main(effective)
        }
    }

    private fun selectCultivationWispCandidate(
        game: Game,
        player: Player,
        raw: List<SupportAction>,
        referenceCard: dugsolutions.leaf.v35.wisp.domain.WispCard?,
        mainActionsRemaining: Int,
        context: DecisionContext
    ): List<SupportAction> {
        val wisps = raw.filterIsInstance<SupportAction.PlayWisp>()
        if (wisps.isEmpty()) return raw
        val legalCards = wisps.map { it.card }
        val decision = player.decisions.wispPlay.chooseWisp(
            ChooseWispPlayRequest(
                legalCards = legalCards,
                referenceCard = referenceCard?.takeIf { c -> wisps.any { it.card == c } },
                allowHold = true,
                observation = WispPlayObservation(
                    phase = RoundCardType.CULTIVATION,
                    mainActionsRemaining = mainActionsRemaining,
                    context = context
                )
            )
        )
        game.chronicle.record(
            Moment.WispPlayDecision(
                playerId = player.id, phase = ChroniclePhase.CULTIVATION,
                legalWispNames = legalCards.map { it.name },
                selectedWispName = (decision as? WispPlayDecision.Play)?.card?.name,
                referenceWispName = referenceCard?.name,
                mainActionsRemaining = mainActionsRemaining
            )
        )
        val withoutWisps = raw.filterNot { it is SupportAction.PlayWisp }
        return when (decision) {
            WispPlayDecision.Hold -> withoutWisps
            is WispPlayDecision.Play -> withoutWisps + SupportAction.PlayWisp(decision.card)
        }
    }

    private fun legalChoices(
        game: Game,
        player: Player,
        roundCard: RoundCard,
        mainActionsRemaining: Int
    ): List<CultivationAction> =
        buildList {
            val pops = if (game.config.features.growthPops) player.growthPops.available else emptyList()
            if (mainActionsRemaining > 0 || pops.isNotEmpty()) {
                val mains = mainActions(game, player, roundCard)
                if (mainActionsRemaining > 0) mains.mapTo(this) { CultivationAction.Main(it) }
                for (milestone in pops) {
                    // A Growth Pop is offered only for an activation that does something.
                    for (plant in mains.filterIsInstance<CultivationMainAction.ActivatePlant>().filterNot { it.noEffect }) {
                        add(CultivationAction.Support(SupportAction.UseGrowthPop(milestone, plant.card)))
                    }
                }
            }

            supportActions(game, player).mapTo(this) {
                CultivationAction.Support(it)
            }

            if (mainActionsRemaining == 0) {
                add(CultivationAction.Done)
            }
        }

    private fun mainActions(
        game: Game,
        player: Player,
        roundCard: RoundCard
    ): List<CultivationMainAction> =
        buildList {
            if (!player.dice.isSupplyEmpty || !player.dice.isDiscardEmpty) {
                add(CultivationMainAction.Draw)
            }

            player.creature.cards
                .filter { it.isFaceUp }
                .filterNot { card -> game.pendingBuild.any {
                    it.owner == player.id && (it.action as? CultivationMainAction.ActivatePlant)?.card?.id == card.id
                } }
                .mapNotNull { card ->
                    val executable = effectExecutor.canExecute(
                        GameEffectRequest(
                            game = game,
                            actor = player,
                            effect = game.effectFor(player, card.card),
                            source = GameEffectSource.Plant(card),
                            phase = GameEffectPhase.CULTIVATION
                        )
                    )
                    when {
                        executable -> CultivationMainAction.ActivatePlant(card)
                        player.decisions.considersNoEffectActivations -> CultivationMainAction.ActivatePlant(card, noEffect = true)
                        else -> null
                    }
                }
                .let(::addAll)

            if (canExecuteRoundEffect(game, player, roundCard, RoundEffectSlot.FIRST)) {
                add(CultivationMainAction.RoundEffect1)
            }
            if (canExecuteRoundEffect(game, player, roundCard, RoundEffectSlot.SECOND)) {
                add(CultivationMainAction.RoundEffect2)
            }
        }

    private fun supportActions(
        game: Game,
        player: Player
    ): List<SupportAction> =
        buildList {
            player.wisps.cards.cards
                .filter { game.config.features.wisps }
                .filterNot { it.playImmediately || it.battleOnly }
                .filter { card ->
                    effectExecutor.canExecute(
                        GameEffectRequest(
                            game = game,
                            actor = player,
                            effect = card.effect,
                            source = GameEffectSource.Wisp(card),
                            phase = GameEffectPhase.CULTIVATION
                        )
                    )
                }
                .mapTo(this, SupportAction::PlayWisp)

            val handDice = player.dice.hand.mapIndexed { index, die ->
                HandDieChoice(
                    index = index,
                    sides = die.sides,
                    value = die.value
                )
            }

            if (player.tokens.canSpendWater) {
                add(SupportAction.UseWaterRefresh)
                addAll(SupportAction.UseWaterReroll.choices(handDice, player.enhancedWater))
            }

            player.tokens.mulchTokens
                .filter { it.sides != null }
                .mapTo(this, SupportAction::UseMulch)

            val hasWorm =
                player.critters.count(Critter.WORM) > 0
            if (hasWorm) {
                player.creature.cards.forEach {
                    add(SupportAction.UseWormFlip(it.id))
                }
            }

            player.butterflies.all
                .filter { game.config.features.butterflies && player.butterflies.isFaceUp(it) }
                .forEach { butterfly ->
                    handDice.forEach { die ->
                        add(
                            SupportAction.UseButterfly(
                                butterfly = butterfly,
                                die = die
                            )
                        )
                    }
                }
        }

    private fun canExecuteRoundEffect(
        game: Game,
        player: Player,
        roundCard: RoundCard,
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
                phase = GameEffectPhase.CULTIVATION
            )
        )
    }

    private fun prepare(
        game: Game, player: Player, card: RoundCard, choice: CultivationAction.Main, number: Int?
    ): BuildIntent {
        fun request(effect: GameEffect, source: GameEffectSource) =
            GameEffectRequest(game, player, effect, source, GameEffectPhase.CULTIVATION)
        val action = choice.action
        val effect = when (action) {
            CultivationMainAction.Draw -> null
            is CultivationMainAction.ActivatePlant ->
                request(game.effectFor(player, action.card.card), GameEffectSource.Plant(action.card))
            CultivationMainAction.RoundEffect1 ->
                request(card.firstEffect.effect, GameEffectSource.Round(card, RoundEffectSlot.FIRST))
            CultivationMainAction.RoundEffect2 ->
                request(card.secondEffect.effect, GameEffectSource.Round(card, RoundEffectSlot.SECOND))
        }
        fun intent(key: String? = null, prepared: GameEffectRequest? = effect, stock: () -> Int = { 0 }) =
            BuildIntent(player, choice, number, prepared, key, stock)
        if (effect == null || !effectExecutor.supports(effect.effect)) return intent()
        // A no-effect activation only spends the Plant; there is nothing to claim or target.
        if (action is CultivationMainAction.ActivatePlant && !effectExecutor.canExecute(effect)) return intent()
        val tokens = game.grove.tokens
        return when (effect.effect) {
            GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT ->
                if (game.grove.critters.count(Critter.WORM) == 0) intent()
                else intent("Worm") { game.grove.critters.count(Critter.WORM) }
            GameEffect.GAIN_D10_TO_DISCARD -> intent(DieSides.D10.name) { game.grove.graftBed.count(DieSides.D10) }
            GameEffect.GAIN_D12_TO_DISCARD -> intent(DieSides.D12.name) { game.grove.graftBed.count(DieSides.D12) }
            GameEffect.GAIN_D20_TO_DISCARD -> intent(DieSides.D20.name) { game.grove.graftBed.count(DieSides.D20) }
            GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY -> {
                val pair = TransplantEffect.select(effect)
                val stack = checkNotNull(game.grove.plantMarket.stackFor(pair.replacementName))
                intent("Plant:${pair.replacementName}", effect.copy(transplant = pair)) { stack.remaining }
            }
            GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT ->
                if (tokens.hasWater) intent("Water") { tokens.waterCount } else intent()
            GameEffect.GAIN_WATER_TOKEN -> intent("Water") { tokens.waterCount }
            GameEffect.GAIN_SUNLIGHT_TOKEN -> intent("Sunlight") { tokens.sunlightCount }
            GameEffect.MULCH_DIE_FROM_HAND -> {
                val target = chooseRequiredHandDie(effect, handChoices(player))
                intent("Mulch", effect.copy(buildTarget = target)) { tokens.mulchCount }
            }
            GameEffect.MULCH_CHOSEN_DISCARD_DIE,
            GameEffect.MULCH_DIE_FROM_DISCARD, GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD ->
                intent("Mulch") { tokens.mulchCount }
            GameEffect.UPGRADE_DIE_FROM_HAND,
            GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW -> {
                val upgrade = UpgradeResolver()
                val compost = effect.effect == GameEffect.UPGRADE_DIE_FROM_HAND
                fun destination(die: dugsolutions.leaf.v35.random.die.Die): DieSides? =
                    if (compost) upgrade.nextNormalStep(DieSides.from(die.sides))
                    else UpgradeResolver.awakeningSize(DieSides.from(die.sides), die.value) { game.grove.graftBed.has(it) }
                val target = chooseRequiredHandDie(effect, handChoices(player) {
                    compost || destination(it) != null
                })
                val prepared = effect.copy(buildTarget = target)
                val size = destination(target)
                if (size == null || !game.grove.graftBed.has(size)) intent(prepared = prepared)
                else intent(size.name, prepared) { game.grove.graftBed.count(size) }
            }
            else -> intent()
        }
    }

    private fun prepareWisp(game: Game, player: Player, play: SupportAction.PlayWisp): BuildIntent? {
        val request = GameEffectRequest(game, player, play.card.effect, GameEffectSource.Wisp(play.card),
            GameEffectPhase.CULTIVATION)
        val claim = when (play.card.effect) {
            GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW -> {
                fun result(sides: Int) = UpgradeResolver.overgrowthSize(DieSides.from(sides)) {
                    game.grove.graftBed.has(it)
                }
                val target = chooseRequiredHandDie(request, handChoices(player) { result(it.sides) != null })
                val size = requireNotNull(result(target.sides))
                BuildIntent(player, CultivationAction.Support(play), null, request.copy(buildTarget = target), size.name) {
                    game.grove.graftBed.count(size)
                }
            }
            GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD ->
                BuildIntent(player, CultivationAction.Support(play), null, request, "Mulch") { game.grove.tokens.mulchCount }
            else -> return null
        }
        return claim
    }

    private fun resolveWisp(game: Game, card: RoundCard, intent: BuildIntent, play: SupportAction.PlayWisp) {
        val player = intent.player
        player.wisps.add(play.card)
        val request = requireNotNull(intent.request)
        val target = request.buildTarget
        val valid = target == null || (player.dice.hand.any { it === target } &&
            UpgradeResolver.overgrowthSize(DieSides.from(target.sides)) {
                game.grove.graftBed.has(it)
            }?.name == intent.component)
        if (valid && intent.stock() > 0 && effectExecutor.canExecute(request)) {
            supportActionExecutor.executeCultivation(game, player, play, target)
            return
        }

        // A missed Support claim never grants an extra Main. The unplayed copy stays in hand.
        game.chronicle.record(Moment.Marker("Build unavailable: ${player.id.value} ${intent.component}"))
        val options = supportActions(game, player).map { CultivationAction.Support(it) } + CultivationAction.Done
        val context = DecisionContextFactory.create(game, player)
        val reference = player.decisions.cultivation.chooseReplacement(
            ChooseCultivationActionRequest(card, 0, options, context)
        ) ?: return
        decisionCheck(reference in options) { "Illegal replacement for contested Wisp" }
        val replacement = applySupportAndMainPolicies(game, player, card, 0, options, context, reference)
        decisionCheck(replacement in options) { "Illegal Support policy choice for contested Wisp" }
        if (replacement is CultivationAction.Support) {
            supportActionExecutor.executeCultivation(game, player, replacement.action)
        }
    }

    private fun resolvePass(game: Game, card: RoundCard, intents: List<BuildIntent>) {
        val contested = game.pendingBuild.mapTo(mutableSetOf()) { it.component }
        for ((key, group) in intents.groupBy { it.component }) {
            if (key == null || key in contested) continue
            val available = group.first().stock()
            if (group.size <= available) continue
            val objection = group.drop(available).any { intent ->
                intent.player.decisions.cultivation.objectToShortage(BuildContest(
                    key, available, group.size, intent.choice?.action,
                    DecisionContextFactory.create(game, intent.player), intent.wisp
                ))
            }
            if (objection) contested += key
        }
        for (intent in intents) {
            val key = intent.component
            if (key != null && key in contested) {
                game.chronicle.record(Moment.Marker("Build contested: ${intent.player.id.value} $key"))
                game.pendingBuild += PendingBuild(intent.player.id, key, intent.choice?.action) {
                    resolveIntent(game, card, intent)
                }
            } else resolveIntent(game, card, intent)
        }
    }

    /** The same Main Action, an activation matched by its card whether or not it can still do anything. */
    private fun sameMain(a: CultivationMainAction, b: CultivationMainAction): Boolean =
        if (a is CultivationMainAction.ActivatePlant && b is CultivationMainAction.ActivatePlant) a.card.id == b.card.id else a == b

    private fun resolveIntent(game: Game, card: RoundCard, original: BuildIntent) {
        original.wisp?.let { return resolveWisp(game, card, original, it) }
        val choice = requireNotNull(original.choice)
        val player = original.player
        val target = original.request?.buildTarget
        val faceStillValid = original.request?.effect != GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW ||
            (original.targetFace == 3) == (target?.value == 3)
        val pairValid = original.request?.let { it.transplant == null || effectExecutor.canExecute(it) } ?: true
        val available = pairValid && faceStillValid && (original.component == null || original.stock() > 0) &&
            (target == null || player.dice.hand.any { it === target }) &&
            mainActions(game, player, card).any { sameMain(it, choice.action) }
        val pop = original.pop
        if (!available && pop != null) {
            original.cancelled = true
            player.growthPops.cancel(pop.milestone)
            game.chronicle.record(Moment.Marker("Build cancelled Growth Pop ${pop.milestone} for ${player.id}"))
            return
        }
        val intent = if (available) original else {
            val options = mainActions(game, player, card).filterNot { sameMain(it, choice.action) }
                .map { CultivationAction.Main(it) }
            game.chronicle.record(Moment.Marker("Build unavailable: ${player.id.value} ${original.component}"))
            if (options.isEmpty()) return
            val context = DecisionContextFactory.create(game, player)
            val reference = player.decisions.cultivation.chooseReplacement(
                ChooseCultivationActionRequest(card, 1, options, context)
            ) ?: return
            decisionCheck(reference is CultivationAction.Main && reference in options) {
                "Illegal replacement for unavailable Build action"
            }
            val replacement = applyMainPolicy(game, player, card, 1, options, context, reference)
            decisionCheck(replacement is CultivationAction.Main && replacement in options) {
                "Illegal replacement Main policy choice"
            }
            prepare(game, player, card, replacement, original.number)
        }
        val selected = requireNotNull(intent.choice)
        val action = selected.action
        fun perform() {
            val parent = if (pop != null) {
                Moment.SupportAction(player.id, ChroniclePhase.CULTIVATION, SupportActionKind.GROWTH_POP)
            } else Moment.MainAction(
                playerId = player.id, phase = ChroniclePhase.CULTIVATION,
                action = mainActionKind(action), actionNumber = intent.number,
                decisionProbabilityPercent = selected.decisionProbabilityPercent
            )
            game.chronicle.scoped(parent) {
                val request = intent.request
                if (request == null) {
                    val roll = stateNotNull(rollResolver.draw(player)) { "Draw became unavailable for ${player.id.value}" }
                    if (intent.number == null) game.assetProvenance.markSunlightFundedDraw(player.id, roll.die)
                } else {
                    if (action is CultivationMainAction.ActivatePlant && !effectExecutor.canExecute(request)) {
                        // Designer ruling (16 Dec 2026): skip every part that cannot be performed.
                        effectCheck(player.decisions.considersNoEffectActivations) {
                            "Build effect became unavailable: ${request.effect}"
                        }
                        game.chronicle.record(Moment.Marker(
                            "No-effect activation: ${player.id.value} spends ${action.card.card.name}"
                        ))
                    } else {
                        effectCheck(effectExecutor.canExecute(request)) { "Build effect became unavailable: ${request.effect}" }
                        effectExecutor.execute(request)
                    }
                    if (action is CultivationMainAction.ActivatePlant) {
                        if (player.creature.get(action.card.id) != null) {
                            stateCheck(player.creature.faceDown(action.card.id)) { "Could not spend activated Plant" }
                        }
                        if (pop != null) game.chronicle.record(
                            Moment.GrowthPop(player.id, pop.milestone, pop.card.id.value, pop.card.card.name)
                        )
                    }
                }
                Unit
            }
        }
        if (pop != null || intent.number != null) return perform()
        val plant = (action as? CultivationMainAction.ActivatePlant)?.card
        game.assetProvenance.withSunlightFunding(player.id, original.sunlightOrigin) { perform() }
        game.assetProvenance.markSunlightMainAction(original.sunlightOrigin, mainActionKind(action).name, plant?.card?.name)
        game.chronicle.record(Moment.SunlightMainAction(
            player.id, mainActionKind(action), plant?.id?.value, plant?.card?.name,
            plant?.let { game.effectFor(player, it.card) }
        ))
    }

    private fun mainActionKind(action: CultivationMainAction): MainActionKind =
        when (action) {
            CultivationMainAction.Draw -> MainActionKind.DRAW
            is CultivationMainAction.ActivatePlant -> MainActionKind.ACTIVATE_PLANT
            CultivationMainAction.RoundEffect1 -> MainActionKind.ROUND_EFFECT_1
            CultivationMainAction.RoundEffect2 -> MainActionKind.ROUND_EFFECT_2
        }
}
