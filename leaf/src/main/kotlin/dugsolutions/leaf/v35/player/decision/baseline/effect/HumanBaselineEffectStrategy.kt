package dugsolutions.leaf.v35.player.decision.baseline.effect

import dugsolutions.leaf.v35.player.decision.baseline.card.VinesACardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.VinesCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersACardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.FlowersCCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.projection.ExpectedDrawProjection
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipScale
import dugsolutions.leaf.v35.player.decision.effect.ChooseDrawOrVineRequest
import dugsolutions.leaf.v35.player.decision.effect.DrawOrVine
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleUtilityPolicy
import dugsolutions.leaf.v35.player.decision.baseline.battle.VinesABattlePriority
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.SimpleEffectMagnitude
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.CardPhase
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleAnalysisMode
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleBeeSourceAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleGustOfPetalsStrikeRowAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleCollateralActivationPriority
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleGustOfPetalsTargetAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleImmediateStrikeResolveEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleDiePlacementAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleDeterministicStrikeRowTargetAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleOwnDieCollateralAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleSappingSnapdragonProjector
import dugsolutions.leaf.v35.player.decision.baseline.battle.SnapdragonBattlePriority
import dugsolutions.leaf.v35.player.decision.baseline.battle.VinesCBattlePriority
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleOwnDieSwapPairAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleOwnTotalChangeAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleEnabledPlantAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleOpponentPlantTargetAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleOEdelweissAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattlePetalToDie4Analyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattlePollenTheftEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleRootWellTargetAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleSetDieToMatchAnalyzer
import dugsolutions.leaf.v35.player.decision.baseline.battle.BattleTwoStepUpgradeEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.card.CardScoringHelpers
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.PlantPreservationEvaluator
import dugsolutions.leaf.v35.player.decision.baseline.common.DieValueHeuristics
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.CompostLifetimePriority
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.resource.MulchPriority
import dugsolutions.leaf.v35.player.decision.baseline.influence.BaselineInfluenceRegistry
import dugsolutions.leaf.v35.player.decision.baseline.scoring.BaselineScoreEngine
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionCandidate
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag
import dugsolutions.leaf.v35.player.decision.baseline.scoring.LegalChoiceCombinations
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PriorityScore
import dugsolutions.leaf.v35.player.decision.baseline.projection.PetalAcquisitionProjection
import dugsolutions.leaf.v35.player.decision.baseline.projection.PlantResourceProjection
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.effect.*
import dugsolutions.leaf.v35.player.decision.mechanical.effect.MechanicalEffectStrategy
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.player.decision.baseline.card.RootCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.card.RootsBCardPlay
import dugsolutions.leaf.v35.player.decision.baseline.battle.RootsBBattlePriority
import dugsolutions.leaf.v35.player.decision.context.DieView
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Contextual target/branch selection for Plant, Wisp, and Round Effects in Human Baseline.
 *
 * Cultivation target choices deliberately share valuation with the top-level
 * action scorers. Compost, Mulch, and Sunlight delegate to their Round Effect
 * target scorers, and other die-targeting Cultivation effects receive the same
 * policy-defined normal purchasing power used when their card activation was
 * valued. Petal To Die 4 preserves the same Cultivation branch scorer and, in
 * Battle, shares complete branch-realization analysis with its activation value.
 *
 * This prevents the strategy from choosing an action because one target or
 * branch makes it attractive and then realizing a different, weaker result.
 * See `doc/policies/human-baseline/HUMAN_BASELINE_CULTIVATION_PLAN.md`, section 6.
 */
class HumanBaselineEffectStrategy(
    private val delegate: EffectStrategy = MechanicalEffectStrategy(),
    internal val scoreEngine: BaselineScoreEngine = BaselineScoreEngine(),
    internal val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
    internal val plantPreservationEvaluator: PlantPreservationEvaluator = PlantPreservationEvaluator(cardScorers),
    internal val influenceRegistry: BaselineInfluenceRegistry = BaselineInfluenceRegistry(cardScorers),
    internal val policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),
    internal val pollenTheftEvaluator: BattlePollenTheftEvaluator = BattlePollenTheftEvaluator(policy),
    internal val rootWellTargetAnalyzer: BattleRootWellTargetAnalyzer = BattleRootWellTargetAnalyzer(policy),
    internal val immediateStrikeResolveEvaluator: BattleImmediateStrikeResolveEvaluator =
        BattleImmediateStrikeResolveEvaluator(policy),
    internal val twoStepUpgradeEvaluator: BattleTwoStepUpgradeEvaluator = BattleTwoStepUpgradeEvaluator(policy),
    internal val ownTotalChangeAnalyzer: BattleOwnTotalChangeAnalyzer = BattleOwnTotalChangeAnalyzer(policy),
    internal val ownDieCollateralAnalyzer: BattleOwnDieCollateralAnalyzer = BattleOwnDieCollateralAnalyzer(policy),
    internal val sappingProjector: BattleSappingSnapdragonProjector = BattleSappingSnapdragonProjector(policy),
    internal val ownDieSwapPairAnalyzer: BattleOwnDieSwapPairAnalyzer = BattleOwnDieSwapPairAnalyzer(policy),
    internal val gustOfPetalsTargetAnalyzer: BattleGustOfPetalsTargetAnalyzer =
        BattleGustOfPetalsTargetAnalyzer(policy),
    internal val gustOfPetalsStrikeRowAnalyzer: BattleGustOfPetalsStrikeRowAnalyzer =
        BattleGustOfPetalsStrikeRowAnalyzer(policy),
    internal val setDieToMatchAnalyzer: BattleSetDieToMatchAnalyzer =
        BattleSetDieToMatchAnalyzer(policy),
    internal val diePlacementAnalyzer: BattleDiePlacementAnalyzer = BattleDiePlacementAnalyzer(policy),
    internal val deterministicStrikeRowTargetAnalyzer: BattleDeterministicStrikeRowTargetAnalyzer =
        BattleDeterministicStrikeRowTargetAnalyzer(policy),
    internal val enabledPlantAnalyzer: BattleEnabledPlantAnalyzer =
        BattleEnabledPlantAnalyzer(cardScorers, policy),
    internal val opponentPlantTargetAnalyzer: BattleOpponentPlantTargetAnalyzer =
        BattleOpponentPlantTargetAnalyzer(cardScorers, enabledPlantAnalyzer),
    internal val beeSourceAnalyzer: BattleBeeSourceAnalyzer = BattleBeeSourceAnalyzer(),
    internal val petalToDie4Analyzer: BattlePetalToDie4Analyzer = BattlePetalToDie4Analyzer(policy),
    internal val oEdelweissAnalyzer: BattleOEdelweissAnalyzer =
        BattleOEdelweissAnalyzer(cardScorers, enabledPlantAnalyzer)
) : EffectStrategy {

    override fun chooseDie(request: ChooseEffectDieRequest): EffectDieChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseDie(request)
        if (request.effect == GameEffect.MULCH_CHOSEN_DISCARD_DIE) {
            // R-08 Root Recall: the stored die is rolled when used, so only its size matters.
            return choose(request.context, request.legalChoices.map {
                DecisionCandidate(it, PriorityScore(it.sides).adjusted(0, "Mulch the biggest Discard die"))
            })
        }
        if (request.effect == GameEffect.DISTRIBUTE_FOUR_RAISES &&
            request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
        ) {
            // Roots B: plan all remaining Raises together across Strikes; raise the plan's main die now.
            RootsBBattlePriority(policy).fourMoreNext(request.context, request.legalChoices, request.remainingSteps)
                ?.let { return it }
        }
        if (request.effect == GameEffect.DOUBLE_DIE_DRAW_IF_MAX) {
            // Roots B: the doubled die's gain plus the bonus draw when it lands on its max.
            val battle = request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
            val priority = RootsBBattlePriority(policy)
            return choose(request.context, request.legalChoices.map { choice ->
                val battleScore = if (battle) priority.doubleDownTarget(request.context, choice) else null
                DecisionCandidate(choice, battleScore ?: PriorityScore(
                    (RootsBCardPlay.doubleDownPips(request.context, choice.sides, choice.value) * 10).roundToInt()
                ).adjusted(0, "Double Down pips plus the bonus draw at a max"))
            })
        }
        if (request.effect == GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW) {
            val evaluations = twoStepUpgradeEvaluator.evaluateAll(request.context, request.legalChoices)
            if (evaluations.isNotEmpty()) {
                val bestSize = evaluations.maxOf { it.resultingSides.value }
                val finalists = evaluations.filter { it.resultingSides.value == bestSize }
                return choose(
                    request.context,
                    finalists.map { evaluation ->
                        DecisionCandidate(
                            evaluation.choice,
                            PriorityScore(evaluation.battleAnalysis?.tacticalValue?.roundToInt() ?: 0)
                                .adjusted(bestSize, "Maximize Overgrowth resulting die size")
                        )
                    }
                )
            }
        }
        if (request.effect == SnapdragonBattlePriority.EFFECT &&
            request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
        ) {
            // The die whose Raise, with the best cut after it, does most for the Strikes.
            val priority = SnapdragonBattlePriority(policy)
            val candidates = request.legalChoices.mapNotNull { choice ->
                priority.raiseValue(request.context, choice.index)?.let {
                    DecisionCandidate(choice, PriorityScore(it.roundToInt()).adjusted(0, "Raise with the best cut after it"))
                }
            }
            if (candidates.isNotEmpty()) return choose(request.context, candidates)
        }
        // C04: For compound collateral effects the activation and downstream
        // own-die target MUST use the same complete tactical projections.
        // Do not fall back to an independent die heuristic when a legal target
        // has no supported projection: that would silently break parity.
        if (request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
            request.effect in SHARED_COLLATERAL_TARGET_EFFECTS
        ) {
            val projected = BattleCollateralActivationPriority().targetProjections(
                context = request.context,
                effect = request.effect,
                legalHandIndices = request.legalChoices.map { it.index }.toSet()
            ).associateBy { it.handIndex }
            val candidates = request.legalChoices.mapNotNull { choice ->
                projected[choice.index]?.let { projection ->
                    DecisionCandidate(
                        choice,
                        PriorityScore(projection.tacticalValue.roundToInt())
                            .adjusted(0, "Same complete compound projection used for Plant activation")
                    )
                }
            }
            if (candidates.isNotEmpty()) return choose(request.context, candidates)
            // No viable projected target: preserve the mechanical legal choice
            // rather than invent a positive projected advantage.
            return delegate.chooseDie(request)
        }
        val normalPower = policy.normalPurchasingPower(request.context)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val die = dugsolutions.leaf.v35.player.decision.context.DieView(
                    index = choice.index,
                    sides = choice.sides,
                    value = choice.value
                )
                val score = when {
                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect == GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE &&
                        request.requiredBattleRow != null ->
                        battleReapWhatYouRollForcedRowTargetScore(
                            context = request.context,
                            choice = choice,
                            row = request.requiredBattleRow
                        ) ?: CardScoringHelpers.scoreDieTarget(
                            effect = request.effect,
                            context = request.context,
                            die = choice,
                            normalPurchasingPower = normalPower
                        )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect == GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW ->
                        battleEnhancedSappingTargetScore(request.context, request.legalChoices, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect in COLLATERAL_OWN_DIE_BATTLE_TRANSFORMS ->
                        battleCollateralOwnDieTargetScore(request.context, request.effect, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect == GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW ->
                        battleGustOfPetalsTargetScore(request.context, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        (request.effect == GameEffect.UPGRADE_DIE_AND_USE_NOW ||
                            request.effect == GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW) ->
                        battleOneStepUpgradeUseNowTargetScore(request.context, choice, request.effect)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect in SIMPLE_REROLL_OWN_DIE_BATTLE_EFFECTS ->
                        battleSimpleRerollOwnDieTargetScore(request.context, request.effect, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect in DISCARD_DRAW_SOURCE_BATTLE_EFFECTS ->
                        battleDiscardDrawSourceTargetScore(request.context, request.effect, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect in setOf(GameEffect.ROLL_DIE_FROM_DISCARD_INTO_HAND,
                            GameEffect.USE_DIE_FROM_DISCARD_NOW, GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE) ->
                        battleRollDiscardIntoBattleTargetScore(request.context, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect in SECONDARY_OWN_DIE_BATTLE_TRANSFORMS ->
                        battleSecondaryOwnDieTargetScore(request.context, request.effect, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                        request.effect in DETERMINISTIC_OWN_DIE_BATTLE_TRANSFORMS ->
                        battleDeterministicOwnDieTargetScore(request.context, request.effect, choice)
                            ?: CardScoringHelpers.scoreDieTarget(
                                effect = request.effect,
                                context = request.context,
                                die = choice,
                                normalPurchasingPower = normalPower
                            )

                    request.effect == GameEffect.UPGRADE_DIE_FROM_HAND ->
                        CompostLifetimePriority.targetScore(request.context, die, normalPower)
                            ?: PriorityScore(-1000).adjusted(0, "Not a legal Compost target")

                    request.effect == GameEffect.MULCH_DIE_FROM_HAND ->
                        MulchPriority.targetScore(request.context, die, normalPower)

                    else ->
                        CardScoringHelpers.scoreDieTarget(
                            effect = request.effect,
                            context = request.context,
                            die = choice,
                            normalPurchasingPower = normalPower
                        )
                }
                DecisionCandidate(choice, score)
            }
        )
    }

    override fun chooseBattleDie(request: ChooseEffectBattleDieRequest): EffectBattleDieChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseBattleDie(request)
        if (request.effect == SnapdragonBattlePriority.EFFECT) {
            val priority = SnapdragonBattlePriority(policy)
            val candidates = request.legalChoices.mapNotNull { choice ->
                priority.cutValue(request.context, choice.ownerId, choice.die.index)?.let {
                    DecisionCandidate(choice, PriorityScore(it.roundToInt()).adjusted(0, "The cut's Strike consequence"))
                }
            }
            if (candidates.isNotEmpty()) return choose(request.context, candidates)
        }
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val own = choice.ownerId == request.context.self.id
                val swing = if (request.effect == GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE) {
                    val amount = 2 * request.context.self.board.creature.count {
                        it.type == dugsolutions.leaf.v35.plant.domain.PlantType.VINE
                    }
                    minOf(amount, choice.die.value - 1) * (if (own) -1.0 else 1.0)
                } else if (request.effect == GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE ||
                    request.effect == GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE) {
                    -DieValueHeuristics.flipGain(choice.die.sides, choice.die.value).toDouble()
                } else if (own) {
                    DieValueHeuristics.expectedRerollGain(choice.die.sides, choice.die.value)
                } else {
                    -DieValueHeuristics.expectedRerollGain(choice.die.sides, choice.die.value)
                }
                var score = PriorityScore(50 + (swing * 4).roundToInt())
                if (own) score = score.adjusted(CardScoringHelpers.rowNeedBonus(request.context, choice.row), "Own needy row")
                else score = score.adjusted(choice.die.value, "Disrupt a strong opposing die")
                DecisionCandidate(choice, score)
            }
        )
    }

    override fun chooseRootWellBattle(request: ChooseRootWellBattleRequest): RootWellBattleChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseRootWellBattle(request)
        val analyzed = request.legalChoices.mapNotNull { choice ->
            rootWellTargetAnalyzer(request.context, choice)?.let { analysis ->
                DecisionCandidate(
                    choice,
                    PriorityScore(analysis.tacticalValue.roundToInt())
                        .adjusted(0, "Complete expected Root Well Battle realization"),
                    setOf(DecisionTag.SPEND_WATER)
                )
            }
        }
        if (analyzed.isEmpty()) return delegate.chooseRootWellBattle(request)
        return choose(request.context, analyzed)
    }

    override fun chooseCrossPlayerDieSwap(request: ChooseEffectCrossPlayerDieSwapRequest): EffectCrossPlayerDieSwapChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseCrossPlayerDieSwap(request)
        val evaluations = pollenTheftEvaluator.evaluateAll(request.context, request.legalChoices)
        if (evaluations.isEmpty()) return delegate.chooseCrossPlayerDieSwap(request)
        return choose(
            request.context,
            evaluations.map { evaluation ->
                DecisionCandidate(
                    evaluation.choice,
                    PriorityScore(evaluation.analysis.tacticalValue.roundToInt())
                        .adjusted(0, "Complete Pollen Theft Battle Swing")
                )
            }
        )
    }

    override fun chooseOptionalDie(request: ChooseOptionalEffectDieRequest): EffectDieChoice? {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseOptionalDie(request)
        val candidates = request.legalChoices.map { choice ->
            val score = when (request.effect) {
                GameEffect.REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN -> {
                    val protected = choice.value - DieValueHeuristics.expectedRoll(choice.sides)
                    PriorityScore(50 + (protected * 5).roundToInt())
                }
                else -> CardScoringHelpers.scoreDieTarget(
                    effect = request.effect,
                    context = request.context,
                    die = choice,
                    normalPurchasingPower = policy.normalPurchasingPower(request.context)
                )
            }
            DecisionCandidate<EffectDieChoice?>(choice, score)
        } + DecisionCandidate<EffectDieChoice?>(null, PriorityScore(50))
        return choose(request.context, candidates)
    }

    override fun chooseDice(request: ChooseEffectDiceRequest): EffectDiceChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseDice(request)
        if (request.effect == GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW) {
            // R-08: the Supply is drawn smallest first; cycle past small dice ahead of big ones.
            val discard = RootCardPlay.scootDiscard(
                request.legalChoices.map { DieView(it.index, it.sides, it.value) }
            ).map { view -> request.legalChoices.first { it.index == view.index } }
                .take(request.maxChoices)
            return choose(
                request.context,
                listOf(DecisionCandidate(EffectDiceChoice(discard), PriorityScore(50).adjusted(discard.size, "Cycle small Supply dice ahead of bigger ones")))
            )
        }
        val candidates = LegalChoiceCombinations.between(
            choices = request.legalChoices,
            minSize = request.minChoices,
            maxSize = request.maxChoices
        ).map { dice ->
            val choice = EffectDiceChoice(dice)
            DecisionCandidate(choice, scoreDiceSet(request.effect, request.context, choice))
        }
        return choose(request.context, candidates)
    }

    override fun chooseTransplant(request: ChooseTransplantRequest): TransplantChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseTransplant(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val quality = cardScorers.findByName(choice.replacementName)
                    ?.let { max(it.cultivationPlayBase, it.battlePlayBase) }?.coerceIn(0, 99) ?: 40
                DecisionCandidate(
                    choice,
                    PriorityScore(RootCardPlay.transplantTier(request.context, choice))
                        .adjusted(quality, "Replacement card quality")
                )
            }
        )
    }

    override fun chooseDiePair(request: ChooseEffectDiePairRequest): EffectDiePairChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseDiePair(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val score = scorePair(request.effect, request.context, choice)
                DecisionCandidate(
                    choice = choice,
                    score = score,
                    observations = transplantTulipBattleSwapObservations(
                        effect = request.effect,
                        context = request.context,
                        choice = choice
                    )
                )
            }
        )
    }

    override fun chooseOptionalDiePair(request: ChooseOptionalEffectDiePairRequest): EffectDiePairChoice? {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseOptionalDiePair(request)
        val candidates = request.legalChoices.map { choice ->
            DecisionCandidate<EffectDiePairChoice?>(choice, scorePair(request.effect, request.context, choice))
        } + DecisionCandidate<EffectDiePairChoice?>(null, PriorityScore(55))
        return choose(request.context, candidates)
    }

    override fun chooseCritterAndDie(request: ChooseEffectCritterDieRequest): EffectCritterDieChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseCritterAndDie(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val gain = DieValueHeuristics.actualRaiseGain(choice.die.sides, choice.die.value, 5)
                val count = if (choice.critter == Critter.BEE) {
                    request.context.self.board.bees
                } else {
                    request.context.self.board.worms
                }
                val protectedReserve = policy.protectedCritterReserve(request.context).let { reserve ->
                    if (choice.critter == Critter.BEE) reserve.bees else reserve.worms
                }
                val vineAndDine = request.effect in VinesBCardPlay.VINE_AND_DINE
                val reservePenalty = when {
                    // Vines B (17 Dec): the paid critter's one-shot Raise, on the choice's own scale.
                    vineAndDine -> -VinesBCardPlay.critterPips(choice.critter) *
                        (if (request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE) 1 else 4)
                    count <= protectedReserve -> -25
                    count == protectedReserve + 1 -> -10
                    else -> 0
                }
                val baseScore = if (
                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                    request.effect in setOf(GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5, GameEffect.SPEND_CRITTER_TO_RAISE_FIVE)
                ) {
                    val row = rowFor(request.context, choice.die.index)
                    val analysis = row?.let {
                        ownTotalChangeAnalyzer(
                            context = request.context,
                            realization = choice,
                            row = it,
                            change = gain.toDouble(),
                            mode = BattleAnalysisMode.DETERMINISTIC
                        )
                    }
                    analysis?.tacticalValue?.roundToInt() ?: (45 + gain * 4)
                } else {
                    45 + gain * 4
                }
                val critterLabel = if (choice.critter == Critter.BEE) "Bee" else "Worm"
                DecisionCandidate(
                    choice = choice,
                    score = PriorityScore(baseScore).adjusted(
                        reservePenalty,
                        "Existing $critterLabel availability preference"
                    ),
                    tags = buildSet {
                        add(if (choice.critter == Critter.BEE) DecisionTag.SPEND_BEE else DecisionTag.SPEND_WORM)
                        if (request.effect in setOf(GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5, GameEffect.SPEND_CRITTER_TO_RAISE_FIVE)) {
                            add(DecisionTag.SPEND_CRITTER_FOR_VINE_AND_DINE)
                        }
                    }
                )
            }
        )
    }

    override fun choosePetalD4Source(request: ChoosePetalD4SourceRequest): PetalD4SourceChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.choosePetalD4Source(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val score = PetalAcquisitionProjection.scoreAcquisitionSequence(request.context, request.effect, choice)
                DecisionCandidate(choice, score)
            }
        )
    }

    override fun choosePetalToDie4(request: ChoosePetalToDie4Request): PetalToDie4Choice {
        if (request.context == DecisionContext.EMPTY) return delegate.choosePetalToDie4(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val score = if (
                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
                ) {
                    petalToDie4Analyzer(request.context, choice)
                        ?.let { analysis ->
                            CardScoringHelpers.petalToDie4BattleBranchScore(request.context, analysis)
                                .adjusted(
                                    0,
                                    "Complete immediate Battle realization for Petal To Die 4 branch"
                                )
                        }
                        ?: CardScoringHelpers.petalToDie4BranchScore(request.context, choice)
                } else {
                    CardScoringHelpers.petalToDie4BranchScore(request.context, choice)
                }
                DecisionCandidate(choice, score)
            }
        )
    }

    override fun chooseBeeSource(request: ChooseBeeSourceRequest): EffectBeeSourceChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseBeeSource(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val score = if (request.effect == FlowersBCardPlay.BEE_LOVED) PriorityScore(
                    // Flowers B (17 Dec): a steal also takes deny.share of the owner's Bee.
                    ((FlowersBCardPlay.beeSourceValue(request.context, (choice as? EffectBeeSourceChoice.Opponent)?.playerId) ?: 0.0) * 100).roundToInt()
                ) else when (choice) {
                    EffectBeeSourceChoice.Grove -> PriorityScore(PlantResourceProjection.beeSource(request.context, null) ?: 0)
                    is EffectBeeSourceChoice.Opponent -> PriorityScore(
                        PlantResourceProjection.beeSource(request.context, choice.playerId) ?: 0
                    )
                }
                DecisionCandidate(choice, score, setOf(DecisionTag.ACQUIRE_BEE))
            }
        )
    }

    override fun chooseButterflyTarget(request: ChooseEffectButterflyTargetRequest): EffectButterflyTargetChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseButterflyTarget(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                DecisionCandidate(
                    choice,
                    if (request.effect == FlowersACardPlay.NECTAR) {
                        // Flowers A (17 Dec): a steal also takes deny.share of the owner's worth.
                        PriorityScore(((FlowersACardPlay.sourceValue(request.context, choice.ownerId, choice.butterfly) ?: 0.0) * 100).roundToInt())
                    } else PriorityScore(
                        PlantResourceProjection.butterflySource(
                            request.context, choice.ownerId, choice.butterfly
                        ) ?: 0
                    )
                )
            }
        )
    }

    override fun chooseOptionalPlant(request: ChooseOptionalEffectPlantRequest): EffectPlantChoice? {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseOptionalPlant(request)
        if (request.effect in VinesBCardPlay.OWN_FLIP) {
            // Vines B (17 Dec): Parting Thorn's optional own flip, measured like Shift Happens's.
            val context = request.context
            val thornId = context.self.board.creature.firstOrNull { it.effect == request.effect }?.id
            return choose(context, request.legalChoices.map { choice ->
                val view = context.self.board.creature.firstOrNull { it.id == choice.cardId }
                val value = when {
                    view == null || view.id == thornId -> -1_000
                    !choice.isFaceUp -> VinesACardPlay.measuredGain(context, view, cardScorers, laterRound = true)
                        .takeIf { it > 0 } ?: -1
                    else -> VinesACardPlay.shiftFlipDownGain(context, thornId, cardScorers) - 1
                }
                DecisionCandidate<EffectPlantChoice?>(choice, PriorityScore(value))
            } + DecisionCandidate<EffectPlantChoice?>(null, PriorityScore(0)))
        }
        val candidates = request.legalChoices.map { choice ->
            val view = request.context.self.board.creature.firstOrNull { it.id == choice.cardId }
            val score = when {
                view == null -> PriorityScore(0)
                !choice.isFaceUp -> PriorityScore(
                    PlantResourceProjection.facingValue(request.context, view, cardScorers)
                )
                else -> PriorityScore(
                    -PlantResourceProjection.facingValue(request.context, view, cardScorers)
                )
            }
            DecisionCandidate<EffectPlantChoice?>(choice, score)
        } + DecisionCandidate<EffectPlantChoice?>(null, PriorityScore(0))
        return choose(request.context, candidates)
    }

    override fun chooseOpponentPlantWound(request: ChooseEffectOpponentPlantWoundRequest): EffectOpponentPlantWoundChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseOpponentPlantWound(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val battleScore = opponentPlantTargetAnalyzer(
                    context = request.context,
                    effect = request.effect,
                    choice = choice
                )
                if (battleScore != null) {
                    DecisionCandidate(choice, battleScore)
                } else {
                    val owner = request.context.opponents.firstOrNull { it.id == choice.ownerId }
                    val view = owner?.board?.creature?.firstOrNull { it.id == choice.cardId }
                    val value = if (view != null) {
                        plantPreservationEvaluator(request.context, view)
                    } else 0
                    DecisionCandidate(choice, PriorityScore(40 + value))
                }
            }
        )
    }

    override fun chooseShiftTarget(request: ChooseShiftTargetRequest): ShiftTarget {
        val context = request.context
        if (context == DecisionContext.EMPTY) return delegate.chooseShiftTarget(request)
        // Vines A (17 Dec), the same measures as Shift Happens's activation score: ready your Spent Plant
        // with the most gain; flip down your last other Ready Plant to complete the Refresh; in Battle flip
        // down the opponent's Root or Vine whose effect would do the most.
        val shiftId = context.self.board.creature.firstOrNull { it.effect in SHIFT_EFFECTS }?.id
        val battle = context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
        val vinesA = VinesABattlePriority(cardScorers)
        return choose(context, request.legalChoices.map { choice ->
            val own = choice.ownerId == context.self.id
            val owner = context.opponents.firstOrNull { it.id == choice.ownerId }
            val board = if (own) context.self.board else owner?.board
            val card = board?.creature?.firstOrNull { it.id == choice.plant.cardId }
            val value = when {
                card == null || card.id == shiftId -> -1_000
                own && !choice.plant.isFaceUp -> if (battle) {
                    vinesA.effectScore(context, card)?.let { it.total - BattleUtilityPolicy.ORIGIN } ?: 0
                } else VinesACardPlay.measuredGain(context, card, cardScorers)
                own -> if (!battle) VinesACardPlay.shiftFlipDownGain(context, shiftId, cardScorers) - 1 else -1_000
                choice.plant.isFaceUp && owner != null -> vinesA.denial(context, owner, card)
                else -> -1_000
            }
            DecisionCandidate(choice, PriorityScore(value))
        })
    }

    override fun choosePlantEffect(request: ChooseEffectPlantRequest): EffectPlantChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.choosePlantEffect(request)
        val reuseOrActivate = request.effect in setOf(
            GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA, GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE,
            GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE,
            GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT, GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
            GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT, GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT,
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT
        )
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val view = request.context.self.board.creature.firstOrNull {
                    it.id == choice.cardId && it.name == choice.cardName
                }
                val score = if (
                    request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE &&
                    reuseOrActivate &&
                    view != null
                ) {
                    if (request.effect == GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT) {
                        VinesABattlePriority(cardScorers).effectScore(request.context, view) ?: PriorityScore(0)
                    } else if (request.effect in VinesCCardPlay.CHAIN) {
                        // The value that chose the Vine, now on the Strikes its own step left (designer, 23 Dec 2026).
                        PriorityScore(VinesCBattlePriority(cardScorers, policy).rootValue(request.context, view))
                    } else enabledPlantAnalyzer(request.context, view).priority
                } else if (view != null && (request.effect in VinesCCardPlay.CHAIN || request.effect in FlowersCCardPlay.VINE_CHAIN)) {
                    // Vines C and Flowers C (17 Dec): the Plant with the best gain now less its hold-for-Battle cost.
                    PriorityScore(VinesCCardPlay.rootValue(request.context, view, cardScorers, policy))
                } else if (view != null && request.effect == GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT) {
                    // Vines A (17 Dec): what the reused effect gains now.
                    PriorityScore(VinesACardPlay.measuredGain(request.context, view, cardScorers))
                } else if (view != null && reuseOrActivate) {
                    PriorityScore(PlantResourceProjection.facingValue(request.context, view, cardScorers))
                } else if (view != null && choice.isFaceUp) {
                    PriorityScore(-plantPreservationEvaluator(request.context, view))
                } else {
                    cardScorers.forName(choice.cardName)
                        .playScore(request.context, CardPhase.from(request.context.phase), choice.cardName)
                }
                DecisionCandidate(choice, score)
            }
        )
    }

    /**
     * Queen's Blossom (designer, 17 Dec): a second Draw or the best Ready Vine. In Cultivation the Vine is worth
     * its gain now less its hold-for-Battle cost; in Battle each is judged by its Strike projection.
     */
    override fun chooseDrawOrVine(request: ChooseDrawOrVineRequest): DrawOrVine {
        val context = request.context
        if (context == DecisionContext.EMPTY || request.legalChoices.size < 2) return delegate.chooseDrawOrVine(request)
        val battle = context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
        val draw = if (battle) ExpectedDrawProjection.forecast(context, 1).tacticalEstimate.roundToInt()
            else PipScale.points(RootsBCardPlay.drawBonusPips(context))
        val sourceId = FlowersCCardPlay.sourceId(context, FlowersCCardPlay.QUEEN)
        val vines = VinesCCardPlay.readyPlants(context, sourceId, dugsolutions.leaf.v35.plant.domain.PlantType.VINE)
        val vine = vines.maxOfOrNull { view ->
            if (battle) (VinesABattlePriority(cardScorers).effectScore(context, view)?.total ?: 0) - BattleUtilityPolicy.ORIGIN
            else VinesCCardPlay.rootValue(context, view, cardScorers, policy)
        } ?: return DrawOrVine.DRAW
        return if (vine > draw) DrawOrVine.VINE else DrawOrVine.DRAW
    }

    override fun chooseOEdelweiss(request: ChooseOEdelweissRequest): OEdelweissChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseOEdelweiss(request)
        return choose(
            request.context,
            request.legalChoices.map { choice ->
                val score = oEdelweissAnalyzer.bestChoicePriority(
                    request.context, choice, 3 - request.choiceNumber, request.legalChoices
                ) ?: scoreOEdelweissFallback(request.context, choice)
                val target = when (choice) {
                    OEdelweissChoice.Done -> null
                    is OEdelweissChoice.Play -> choice.card
                    is OEdelweissChoice.Flip -> choice.card
                }
                DecisionCandidate(
                    choice = choice,
                    score = score,
                    observations = buildMap {
                        put("decisionFamily", "o-edelweiss-downstream")
                        put("choiceNumber", request.choiceNumber.toString())
                        put("phase", request.context.phase?.name ?: "")
                        put("branch", when (choice) {
                            OEdelweissChoice.Done -> "DONE"
                            is OEdelweissChoice.Play -> "PLAY"
                            is OEdelweissChoice.Flip -> "FLIP"
                        })
                        if (target != null) {
                            put("targetCard", target.cardName)
                            put("targetCardId", target.cardId.value.toString())
                            put("targetFaceUp", target.isFaceUp.toString())
                        }
                        put("faceUpPlants", request.context.self.board.creature.count { it.isFaceUp }.toString())
                        put("faceDownPlants", request.context.self.board.creature.count { it.isFaceDown }.toString())
                    }
                )
            }
        )
    }

    private fun scoreOEdelweissFallback(
        context: DecisionContext,
        choice: OEdelweissChoice
    ): PriorityScore =
        when (choice) {
            OEdelweissChoice.Done -> PriorityScore(35)
            is OEdelweissChoice.Play -> {
                cardScorers.forName(choice.card.cardName)
                    .playScore(context, CardPhase.from(context.phase), choice.card.cardName)
            }
            is OEdelweissChoice.Flip -> {
                val view = context.self.board.creature.firstOrNull { it.id == choice.card.cardId }
                if (!choice.card.isFaceUp) {
                    view?.let {
                        cardScorers.forPlant(it)
                            .playScore(context, CardPhase.from(context.phase), it.name)
                    } ?: PriorityScore(45)
                } else {
                    PriorityScore(-(view?.let { plantPreservationEvaluator(context, it) } ?: 30))
                        .adjusted(0, "Avoid flipping down a valuable ready Plant")
                }
            }
        }

    override fun chooseWispTransfer(request: ChooseWispTransferRequest): EffectWispChoice {
        val direction = if (request.effect == GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP) 1 else -1
        return choose(request.context, request.legalChoices.map {
            DecisionCandidate(it, PriorityScore(50 + direction * it.endGameVp))
        })
    }

    override fun chooseWispsToKeep(request: ChooseWispsToKeepRequest): EffectWispsChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.chooseWispsToKeep(request)
        val candidates = LegalChoiceCombinations.exactly(request.legalChoices, request.keepLimit).map { wisps ->
            val choice = EffectWispsChoice(wisps)
            DecisionCandidate(choice, scoreWispKeepSet(request.context, choice))
        }
        return choose(request.context, candidates)
    }

    override fun chooseDieSize(request: ChooseEffectDieSizeRequest) =
        if (request.context == DecisionContext.EMPTY) delegate.chooseDieSize(request)
        else choose(
            request.context,
            request.legalChoices.map { sides ->
                DecisionCandidate(sides, PriorityScore(40 + sides.value))
            }
        )

    override fun choosePlayer(request: ChooseEffectPlayerRequest) =
        if (request.context == DecisionContext.EMPTY) delegate.choosePlayer(request)
        else choose(
            request.context,
            request.legalChoices.map { playerId ->
                val target = request.context.opponents.firstOrNull { it.id == playerId }
                val plantInvestment = target?.board?.creature?.sumOf { it.cost } ?: 0
                val extraDiceInvestment = target?.board?.dicePower
                    ?.minus(policy.startingDicePower())
                    ?.coerceAtLeast(0) ?: 0
                DecisionCandidate(
                    playerId,
                    PriorityScore(40 + plantInvestment + extraDiceInvestment)
                        .adjusted(0, "Visible development: grafted Plant cost + extra dice power")
                )
            }
        )

    override fun chooseStrikeRow(request: ChooseEffectStrikeRowRequest) =
        if (request.context == DecisionContext.EMPTY) delegate.chooseStrikeRow(request)
        else if (request.effect == GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW) {
            val evaluations = immediateStrikeResolveEvaluator.evaluateAll(request.context, request.legalChoices)
            if (evaluations.isEmpty()) delegate.chooseStrikeRow(request)
            else choose(
                request.context,
                evaluations.map { evaluation ->
                    DecisionCandidate(
                        evaluation.row,
                        PriorityScore(if (evaluation.passesPolicy) 10_000 else 0)
                            .adjusted(evaluation.currentStrikeVp, "Immediate Strike VP")
                    )
                }
            )
        } else if (
            request.effect ==
                GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW
        ) {
            val analyzed = request.legalChoices.mapNotNull { row ->
                gustOfPetalsStrikeRowAnalyzer(request.context, row)?.let { analysis ->
                    DecisionCandidate(
                        row,
                        PriorityScore(analysis.tacticalValue.roundToInt())
                            .adjusted(0, "Expected complete Gust of Petals Strike-row realization")
                    )
                }
            }
            if (analyzed.isEmpty()) delegate.chooseStrikeRow(request)
            else choose(request.context, analyzed)
        } else if ((request.effect == GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ||
                request.effect == GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3) &&
            request.context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
        ) {
            // C04: activation and downstream legal row selection share the exact
            // complete collateral projections, with no second tactical formula.
            val projections = BattleCollateralActivationPriority().targetProjections(
                request.context, request.effect
            ).filter { it.strikeRow in request.legalChoices }.associateBy { it.strikeRow }
            val candidates = request.legalChoices.mapNotNull { row ->
                projections[row]?.let { projected ->
                    DecisionCandidate(
                        row,
                        PriorityScore(projected.tacticalValue.roundToInt())
                            .adjusted(0, "Same complete row projection used for Plant activation")
                    )
                }
            }
            if (candidates.isEmpty()) delegate.chooseStrikeRow(request)
            else choose(request.context, candidates)
        } else if (request.effect in DETERMINISTIC_STRIKE_ROW_BATTLE_EFFECTS) {
            val analyzed = request.legalChoices.mapNotNull { row ->
                deterministicStrikeRowTargetAnalyzer(request.context, request.effect, row)?.let { analysis ->
                    DecisionCandidate(
                        row,
                        PriorityScore(analysis.tacticalValue.roundToInt())
                            .adjusted(0, "Complete deterministic Strike-row realization")
                    )
                }
            }
            if (analyzed.isEmpty()) delegate.chooseStrikeRow(request)
            else choose(request.context, analyzed)
        } else choose(
            request.context,
            request.legalChoices.map { row ->
                DecisionCandidate(row, PriorityScore(40 + CardScoringHelpers.rowNeedBonus(request.context, row)))
            }
        )

    private fun scoreDiceSet(
        effect: GameEffect,
        context: DecisionContext,
        choice: EffectDiceChoice
    ): PriorityScore {
        if (effect == GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE) {
            val preserved = choice.selected.sumOf { it.value - DieValueHeuristics.expectedRoll(it.sides) }
            return PriorityScore(50 + (preserved * 5).roundToInt())
        }
        if (choice.selected.isEmpty()) return PriorityScore(50).adjusted(0, "Choose no dice")

        return when (effect) {
            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE -> {
                val expectedGain = choice.selected.sumOf {
                    DieValueHeuristics.expectedRerollGain(it.sides, it.value)
                }
                PriorityScore(50 + (expectedGain * 5).roundToInt())
                    .adjusted(choice.selected.size, "Evaluate the complete redraw subset")
            }
            GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S -> {
                // Flowers B (17 Dec): cycle a D4 only when the Draw replacing it is worth more than its face.
                val draw = dugsolutions.leaf.v35.player.decision.baseline.card.RootsBCardPlay.drawBonusPips(context)
                PriorityScore(50 + (choice.selected.sumOf { draw - it.value } * 5).roundToInt())
                    .adjusted(0, "Cycle D4s showing less than a Draw")
            }
            GameEffect.GAIN_OR_STEAL_D4_THEN_DISCARD_D4S_AND_DRAW,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_ONLY_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S,
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S -> {
                val expectedGain = choice.selected.sumOf {
                    max(0.0, DieValueHeuristics.expectedRerollGain(it.sides, it.value))
                }
                PriorityScore(50 + (expectedGain * 5).roundToInt())
                    .adjusted(choice.selected.size * 3, "Cycle selected D4s into fresh Draws without losing ownership")
            }
            else -> {
                val targetDelta = choice.selected.sumOf { die ->
                    CardScoringHelpers.scoreDieTarget(effect, context, die).total - 50
                }
                PriorityScore(50 + targetDelta)
                    .adjusted(choice.selected.size, "Evaluate the complete multi-die target set")
            }
        }
    }

    private fun scoreWispKeepSet(
        context: DecisionContext,
        choice: EffectWispsChoice
    ): PriorityScore {
        val total = choice.selected.sumOf { wisp ->
            val view = context.self.wisps.firstOrNull { it.index == wisp.index && it.name == wisp.name }
            val scorer = cardScorers.findByName(wisp.name)
            val play = scorer?.let { max(it.cultivationPlayBase, it.battlePlayBase) } ?: 40
            (view?.endGameVp ?: 0) * 30 + play
        }
        return PriorityScore(total)
            .adjusted(choice.selected.size, "Score the complete Wisp keep set")
    }


    private fun transplantTulipBattleSwapObservations(
        effect: GameEffect,
        context: DecisionContext,
        choice: EffectDiePairChoice
    ): Map<String, String> {
        if (
            effect != GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE ||
            context.phase != dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE
        ) return emptyMap()

        val analysis = ownDieSwapPairAnalyzer(context, effect, choice) ?: return emptyMap()
        val rowSwings = analysis.swing.rowSwings
        if (rowSwings.size != 2) return emptyMap()
        val sourceSwing = rowSwings[0]
        val targetSwing = rowSwings[1]
        val raiseGain = DieValueHeuristics.actualRaiseGain(choice.source.sides, choice.source.value, 2)
        val sourceBeforeTotal = context.battle?.row(sourceSwing.row)?.forPlayer(context.self.id)?.total
        val targetBeforeTotal = context.battle?.row(targetSwing.row)?.forPlayer(context.self.id)?.total
        val sourceAfterTotal = sourceBeforeTotal?.plus(choice.target.value - choice.source.value)
        val targetAfterTotal = targetBeforeTotal?.plus(choice.source.value + raiseGain - choice.target.value)
        return linkedMapOf(
            "decisionFamily" to "transplant-tulip-battle-swap",
            "sourceDie" to "D${choice.source.sides}:${choice.source.value}@${choice.source.index}",
            "targetDie" to "D${choice.target.sides}:${choice.target.value}@${choice.target.index}",
            "sourceRow" to sourceSwing.row.name,
            "targetRow" to targetSwing.row.name,
            "raisedDie" to "source-after-swap",
            "raiseGain" to raiseGain.toString(),
            "sourceBefore" to battleSwapRowState(sourceSwing.before, sourceBeforeTotal),
            "sourceAfter" to battleSwapRowState(sourceSwing.after, sourceAfterTotal),
            "targetBefore" to battleSwapRowState(targetSwing.before, targetBeforeTotal),
            "targetAfter" to battleSwapRowState(targetSwing.after, targetAfterTotal),
            "winningDelta" to rowSwings.sumOf { (if (it.after.currentlyWinning) 1 else 0) - (if (it.before.currentlyWinning) 1 else 0) }.toString(),
            "woundRiskDelta" to rowSwings.sumOf { (if (it.after.woundRisk) 1 else 0) - (if (it.before.woundRisk) 1 else 0) }.toString(),
            "battleVpBefore" to analysis.vpImpact.beforeVp.toString(),
            "battleVpAfter" to analysis.vpImpact.afterVp.toString(),
            "battleVpGain" to analysis.vpImpact.gain.toString(),
            "tacticalUtility" to analysis.tacticalValue.roundToInt().toString()
        )
    }

    private fun battleSwapRowState(
        state: dugsolutions.leaf.v35.player.decision.baseline.battle.BattleSwingState,
        ownTotal: Int?
    ): String =
        "total=${ownTotal ?: "?"},margin=${state.scoreMargin ?: "?"},win=${state.currentlyWinning},wound=${state.woundRisk},secured=${state.securedForNow}"

    private fun scorePair(effect: GameEffect, context: DecisionContext, choice: EffectDiePairChoice): PriorityScore {
        return when (effect) {
            GameEffect.SET_DIE_TO_MATCH_ANOTHER -> {
                if (context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE) {
                    val analysis = setDieToMatchAnalyzer(
                        context = context,
                        pair = choice,
                        realization = choice
                    )
                    if (analysis != null) {
                        PriorityScore(analysis.tacticalValue.roundToInt())
                            .adjusted(0, "Complete Battle realization for set-die-to-match pair")
                    } else {
                        val gain = minOf(choice.target.sides, choice.source.value) - choice.target.value
                        PriorityScore(50 + gain * 5)
                    }
                } else {
                    val gain = minOf(choice.target.sides, choice.source.value) - choice.target.value
                    PriorityScore(50 + gain * 5)
                }
            }
            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE,
            GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE -> {
                if (context.phase == dugsolutions.leaf.v35.round.domain.RoundCardType.BATTLE) {
                    val analysis = ownDieSwapPairAnalyzer(context, effect, choice)
                    if (analysis != null) {
                        PriorityScore(50 + analysis.tacticalValue.roundToInt())
                            .adjusted(0, "Complete Battle realization for own-die swap pair")
                    } else {
                        PriorityScore(45)
                    }
                } else {
                    when (effect) {
                        GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE -> {
                            val sourceRow = rowFor(context, choice.source.index)
                            val targetRow = rowFor(context, choice.target.index)
                            if (sourceRow == null || targetRow == null || sourceRow == targetRow) return PriorityScore(45)
                            val sourceNeed = CardScoringHelpers.rowNeedBonus(context, sourceRow)
                            val targetNeed = CardScoringHelpers.rowNeedBonus(context, targetRow)
                            val improvement = (sourceNeed - targetNeed) * (choice.target.value - choice.source.value) / 10
                            PriorityScore(50 + improvement)
                        }

                        GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE -> {
                            val sourceRow = rowFor(context, choice.source.index)
                            val targetRow = rowFor(context, choice.target.index)
                            if (sourceRow == null || targetRow == null || sourceRow == targetRow) return PriorityScore(45)
                            val sourceNeed = CardScoringHelpers.rowNeedBonus(context, sourceRow)
                            val targetNeed = CardScoringHelpers.rowNeedBonus(context, targetRow)
                            val swapImprovement = (sourceNeed - targetNeed) * (choice.target.value - choice.source.value) / 10
                            val raiseGain = DieValueHeuristics.actualRaiseGain(choice.source.sides, choice.source.value, 2)
                            PriorityScore(50 + swapImprovement + raiseGain * 4)
                        }

                        else -> PriorityScore(50)
                    }
                }
            }
            else -> PriorityScore(50)
        }
    }

    private companion object {
        val SHARED_COLLATERAL_TARGET_EFFECTS = setOf(
            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW
        )
        val COLLATERAL_OWN_DIE_BATTLE_TRANSFORMS = setOf(
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW
        )

        val SIMPLE_REROLL_OWN_DIE_BATTLE_EFFECTS = setOf(
            GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS,
            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3
        )

        val DISCARD_DRAW_SOURCE_BATTLE_EFFECTS = setOf(
            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE,
            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO
        )

        val SECONDARY_OWN_DIE_BATTLE_TRANSFORMS = setOf(
            GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE,
            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE
        )

        val DETERMINISTIC_STRIKE_ROW_BATTLE_EFFECTS = setOf(
            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE,
            GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW,
            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3
        )

        val DETERMINISTIC_OWN_DIE_BATTLE_TRANSFORMS = setOf(
            GameEffect.DOUBLE_ONE_DIE,
            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE,
            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE,
            GameEffect.RAISE_ANY_DIE_PLUS_1,
            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER,
            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE,
            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE,
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20,
            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE,
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
            GameEffect.SET_DIE_UP_TO_D12_TO_MAX,
            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX
        )
    }

    /**
     * Scores deterministic own-die effects whose selected row also changes
     * opposing dice. The dedicated analyzer mirrors the complete engine
     * realization so target choice sees both the actor raise and collateral.
     */
    /** First choice considers every possible anchor; after the engine raises that die,
     * the second callback excludes the first index and compares actual anchor outcomes.
     * The first +2 is not projected a second time at that later callback.
     */
    private fun battleEnhancedSappingTargetScore(
        context: DecisionContext,
        legalChoices: List<EffectDieChoice>,
        choice: EffectDieChoice
    ): PriorityScore? {
        val allIndices = sappingProjector.ownIndices(context)
        val legalIndices = legalChoices.map { it.index }.toSet()
        val excluded = allIndices.filterNot { it in legalIndices }
        val analysis = if (excluded.size == 1) {
            sappingProjector.project(
                context,
                GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW,
                excluded.single(), choice.index, choice,
                initialRaisePending = false
            )
        } else {
            sappingProjector.bestForFirst(
                context,
                GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW,
                choice.index, choice
            )
        } ?: return null
        return PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Complete two-row Sapping Battle projection")
    }

    private fun battleCollateralOwnDieTargetScore(
        context: DecisionContext,
        effect: GameEffect,
        choice: EffectDieChoice
    ): PriorityScore? {
        val analysis = ownDieCollateralAnalyzer(
            context = context,
            effect = effect,
            handIndex = choice.index,
            realization = choice
        ) ?: return null
        return PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Complete immediate Battle realization for collateral own-die transform")
    }


    /**
     * Scores Gust of Petals' first, own-die reroll target using the complete
     * expected immediate Battle realization. The later Strike-Row choice remains
     * a separate post-reroll decision; this valuation uses the best visible
     * expected later row branch without committing it or consuming RNG.
     */
    private fun battleGustOfPetalsTargetScore(
        context: DecisionContext,
        choice: EffectDieChoice
    ): PriorityScore? {
        val analysis = gustOfPetalsTargetAnalyzer(
            context = context,
            choice = choice,
            realization = choice
        ) ?: return null

        return PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Expected complete Battle realization for Gust of Petals own-die target")
    }

    /**
     * Scores a legal one-step or conditional Root Awakening Upgrade target by
     * its expected replacement value on the die's existing Strike row.
     * The effect handler owns destination/Graft Bed legality; do not infer
     * missing inventory from a partial tactical DecisionContext.
     */
    private fun battleOneStepUpgradeUseNowTargetScore(
        context: DecisionContext,
        choice: EffectDieChoice,
        effect: GameEffect
    ): PriorityScore? {
        val destination = if (effect == GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW)
            DieValueHeuristics.conditionalAwakeningUpgradeSides(choice.sides, choice.value, context.grove.graftBed)
        else DieValueHeuristics.nextNormalUpgradeSides(choice.sides)
        // The effect handler has already filtered legal choices against Graft Bed
        // inventory. Do not re-check a projected DecisionContext here: that view
        // may omit stock (e.g. a tactical fixture) even for a legal target.
        // Rechecking also breaks the pre-existing one-step Upgrade valuation.
        val upgradeSides = destination ?: return null
        val expectedChange = DieValueHeuristics.expectedRoll(upgradeSides) - choice.value
        val row = rowFor(context, choice.index) ?: return null
        val analysis = ownTotalChangeAnalyzer(
            context = context,
            realization = choice,
            row = row,
            change = expectedChange,
            mode = BattleAnalysisMode.EXPECTED
        ) ?: return null

        return PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Expected Battle realization for Upgrade-and-use-now target")
    }

    /**
     * Scores simple one-die Battle rerolls by their honest expected change on
     * the die's current Strike row. This is target-before-RNG analysis only:
     * no roll is sampled and the live die remains in its existing row.
     */
    private fun battleSimpleRerollOwnDieTargetScore(
        context: DecisionContext,
        effect: GameEffect,
        choice: EffectDieChoice
    ): PriorityScore? {
        val expectedChange = when (effect) {
            GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS ->
                DieValueHeuristics.expectedRerollUntilAtLeastGain(
                    sides = choice.sides,
                    value = choice.value,
                    minimum = 3
                )

            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ->
                DieValueHeuristics.expectedRerollGain(choice.sides, choice.value)

            else -> return null
        }
        val row = rowFor(context, choice.index) ?: return null
        val analysis = ownTotalChangeAnalyzer(
            context = context,
            realization = choice,
            row = row,
            change = expectedChange,
            mode = BattleAnalysisMode.EXPECTED
        ) ?: return null

        return PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Expected Battle realization for simple own-die reroll target")
    }

    /**
     * Chooses the Discard die for Forget-Me-Not during Battle by the honest
     * expected value of the die after it is rolled and then placed. The source
     * choice happens before that roll, so this deliberately uses mathematical
     * expectation and best currently legal expected placement without consuming
     * mechanical RNG or committing the later actual placement row.
     */
    private fun battleRollDiscardIntoBattleTargetScore(
        context: DecisionContext,
        choice: EffectDieChoice
    ): PriorityScore? {
        val placement = diePlacementAnalyzer(
            context = context,
            dieValue = DieValueHeuristics.expectedRoll(choice.sides),
            mode = BattleAnalysisMode.EXPECTED
        ).maxByOrNull { it.tacticalValue } ?: return null

        return PriorityScore(placement.tacticalValue.roundToInt())
            .adjusted(0, "Expected Battle value after rolling and placing this Discard die")
    }

    /**
     * Scores Reap What You Roll's post-Draw forced-row choice from the actual
     * rolled values now known to the strategy. The row was legally committed
     * by the earlier discard-source choice, but the replacement die was not:
     * both Draws resolve first, then this fresh decision compares the actual
     * candidates in that one mandated destination.
     */
    private fun battleReapWhatYouRollForcedRowTargetScore(
        context: DecisionContext,
        choice: EffectDieChoice,
        row: StrikeRow
    ): PriorityScore? {
        val analysis = diePlacementAnalyzer(
            context = context,
            dieValue = choice.value.toDouble(),
            mode = BattleAnalysisMode.ACTUAL,
            legalRows = listOf(row)
        ).singleOrNull() ?: return null

        val tacticalValue = analysis.tacticalValue
        val score = tacticalValue.roundToInt()
        check(tacticalValue == score.toDouble()) {
            "Actual Reap What You Roll forced placement produced non-integral tactical value $tacticalValue"
        }
        return PriorityScore(score)
            .adjusted(0, "Actual post-Draw value in the committed Reap What You Roll row")
    }

    /**
     * Scores only the source die that is discarded before one/two Battle Draws.
     *
     * The selected die is still on the Battle Grid, so its row can be projected
     * immediately. Draw values use the exact next physical die sizes visible in
     * Supply/Discard and mathematical expectation; no mechanical RNG is consumed.
     *
     * Transplant Tulip's one replacement is forced back into the discarded row.
     * Reap What You Roll's two-draw forced-row version receives the mean expected
     * replacement because the later post-roll die choice remains a separate fresh
     * decision. Any optional swap or free Battle placement is deliberately not
     * pre-committed here. For the free-placement two-draw effect, source targeting
     * therefore measures the tactical cost of removing the chosen die, with only a
     * small expected-value adjustment for source-dependent future draw sizes.
     */
    private fun battleDiscardDrawSourceTargetScore(
        context: DecisionContext,
        effect: GameEffect,
        choice: EffectDieChoice
    ): PriorityScore? {
        val row = rowFor(context, choice.index) ?: return null
        val drawCount = when (effect) {
            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE -> 1
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE,
            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO -> 2
            else -> return null
        }
        val expectedDraws = expectedDrawValuesAfterDiscard(context, choice, drawCount)
        val forcedReplacement = when (effect) {
            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE ->
                expectedDraws.firstOrNull() ?: 0.0

            GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE ->
                expectedDraws.takeIf { it.isNotEmpty() }?.average() ?: 0.0

            GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO -> 0.0
            else -> return null
        }
        val analysis = ownTotalChangeAnalyzer(
            context = context,
            realization = choice,
            row = row,
            change = forcedReplacement - choice.value,
            mode = BattleAnalysisMode.EXPECTED
        ) ?: return null

        var score = PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Expected immediate Battle result of discarding this source die")

        val laterExpectedDrawValue = (expectedDraws.sum() - forcedReplacement).coerceAtLeast(0.0)
        if (laterExpectedDrawValue > 0.0) {
            score = score.adjusted(
                laterExpectedDrawValue.roundToInt(),
                "Expected later Draw value remains for fresh post-roll placement/choice"
            )
        }
        return score
    }

    /**
     * Mirrors PlayerDice.draw() using only public die sizes. The selected source
     * is first moved to Discard, Supply is used until empty, then Discard refills
     * Supply, and each Draw takes the lowest-sided available die. Values are never
     * rolled here; callers receive mathematical expected rolls only.
     */
    private fun expectedDrawValuesAfterDiscard(
        context: DecisionContext,
        choice: EffectDieChoice,
        count: Int
    ): List<Double> {
        val supply = context.self.board.supply.map { it.sides }.toMutableList()
        val discard = context.self.board.discard.map { it.sides }.toMutableList().apply {
            add(choice.sides)
        }
        return buildList {
            repeat(count) {
                if (supply.isEmpty()) {
                    supply += discard
                    discard.clear()
                }
                val sides = supply.minOrNull() ?: return@repeat
                supply.remove(sides)
                add(DieValueHeuristics.expectedRoll(sides))
            }
        }
    }

    /**
     * Scores the initial die target for effects whose +1 Raise is followed by a
     * separate automatic/branching consequence. The selected row is evaluated
     * tactically now, while later legal placement/withdrawal decisions remain
     * separate fresh decisions. Bursting Blossom also receives the same
     * target-specific "create another maximum die" value used by its card
     * scorer; existing maximum-die Draws are target-invariant.
     */
    private fun battleSecondaryOwnDieTargetScore(
        context: DecisionContext,
        effect: GameEffect,
        choice: EffectDieChoice
    ): PriorityScore? {
        val row = rowFor(context, choice.index) ?: return null
        val gain = DieValueHeuristics.actualRaiseGain(choice.sides, choice.value, 1)
        val analysis = ownTotalChangeAnalyzer(
            context = context,
            realization = choice,
            row = row,
            change = gain.toDouble(),
            mode = BattleAnalysisMode.DETERMINISTIC
        ) ?: return null

        var score = PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Immediate Battle realization for secondary-consequence +1 target")

        if (
            effect == GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE &&
            choice.value == choice.sides - 1 &&
            (context.self.board.supply.isNotEmpty() || context.self.board.discard.isNotEmpty())
        ) {
            score = score.adjusted(18, "Selected +1 creates an additional maximum die and Draw")
        }

        return score
    }

    /**
     * Aligns downstream targets for straightforward deterministic own-die value
     * transforms with the same immediate affected-row Battle realization used by
     * top-level Battle analysis. Numeric value change alone is not enough: a
     * smaller change that flips a Strike can beat a larger change elsewhere.
     */
    private fun battleDeterministicOwnDieTargetScore(
        context: DecisionContext,
        effect: GameEffect,
        choice: EffectDieChoice
    ): PriorityScore? {
        val change = when (effect) {
            GameEffect.DOUBLE_ONE_DIE -> minOf(choice.sides, choice.value * 2) - choice.value
            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE,
            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE ->
                DieValueHeuristics.flipGain(choice.sides, choice.value)
            GameEffect.RAISE_ANY_DIE_PLUS_1 -> DieValueHeuristics.actualRaiseGain(choice.sides, choice.value, 1)
            GameEffect.RAISE_D8_PLUS_1 ->
                if (choice.sides == 8) DieValueHeuristics.actualRaiseGain(choice.sides, choice.value, 1) else return null
            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER ->
                DieValueHeuristics.actualRaiseGain(
                    choice.sides,
                    choice.value,
                    context.self.board.creature.count { it.type == PlantType.FLOWER }
                )
            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER ->
                DieValueHeuristics.actualRaiseGain(
                    choice.sides,
                    choice.value,
                    context.self.board.creature.count {
                        it.type == PlantType.VINE || it.type == PlantType.FLOWER
                    }
                )
            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE ->
                DieValueHeuristics.actualRaiseGain(choice.sides, choice.value, 1)
            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE ->
                DieValueHeuristics.actualRaiseGain(
                    choice.sides,
                    choice.value,
                    context.self.board.creature.count {
                        it.type == PlantType.ROOT || it.type == PlantType.VINE
                    }
                )
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20 -> DieValueHeuristics.actualRaiseGain(
                choice.sides, choice.value, requireNotNull(SimpleEffectMagnitude.raiseAmount(effect))
            )
            // Every legal Down Payment target becomes one showing 1, so the VP reward
            // is identical across targets. The target decision therefore compares only
            // the target-dependent Battle cost of reducing this die to 1.
            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE -> 1 - choice.value
            GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
            GameEffect.SET_DIE_UP_TO_D12_TO_MAX,
            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX ->
                DieValueHeuristics.setToMaximumGain(choice.sides, choice.value)
            else -> return null
        }
        val row = rowFor(context, choice.index) ?: return null
        val analysis = ownTotalChangeAnalyzer(
            context = context,
            realization = choice,
            row = row,
            change = change.toDouble(),
            mode = BattleAnalysisMode.DETERMINISTIC
        ) ?: return null
        return PriorityScore(analysis.tacticalValue.roundToInt())
            .adjusted(0, "Immediate Battle realization for deterministic own-die transform")
    }

    private fun rowFor(context: DecisionContext, handIndex: Int) =
        context.battle?.rows?.firstOrNull { row ->
            row.forPlayer(context.self.id)?.dice?.any { it.handIndex == handIndex } == true
        }?.row

    private fun <T> choose(
        context: DecisionContext,
        candidates: List<DecisionCandidate<T>>
    ): T = scoreEngine.chooseValue(
        context = context,
        candidates = candidates,
        influenceRegistry = influenceRegistry
    )
}

private val SHIFT_EFFECTS = setOf(
    GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE,
    GameEffect.FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE
)
