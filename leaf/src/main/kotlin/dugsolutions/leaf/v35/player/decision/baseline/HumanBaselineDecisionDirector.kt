package dugsolutions.leaf.v35.player.decision.baseline

import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.baseline.battle.HumanBaselineBattleStrategy
import dugsolutions.leaf.v35.player.decision.battle.HumanBattleSupportPolicy
import dugsolutions.leaf.v35.player.decision.battle.HumanBattleMainPolicy
import dugsolutions.leaf.v35.player.decision.baseline.buy.HumanBaselineBuyStrategy
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseScoreModifier
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.cultivation.HumanBaselineCultivationStrategy
import dugsolutions.leaf.v35.player.decision.cultivation.HumanCultivationMainPolicy
import dugsolutions.leaf.v35.player.decision.cultivation.HumanCultivationSupportPolicy
import dugsolutions.leaf.v35.player.decision.baseline.effect.HumanBaselineEffectStrategy
import dugsolutions.leaf.v35.player.decision.baseline.influence.BaselineInfluenceRegistry
import dugsolutions.leaf.v35.player.decision.baseline.placement.HumanBaselineCreaturePlacementStrategy
import dugsolutions.leaf.v35.player.decision.baseline.reward.HumanBaselineRewardStrategy
import dugsolutions.leaf.v35.player.decision.baseline.scoring.BaselineScoreEngine
import dugsolutions.leaf.v35.player.decision.baseline.support.HumanBaselineSupportStrategy
import dugsolutions.leaf.v35.player.decision.baseline.wound.HumanBaselineWoundStrategy
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.player.decision.wisp.HumanWispPlayPolicy

/**
 * Canonical wiring for the Human Baseline layer.
 *
 * Every decision area shares one score engine, one card-scorer registry and one
 * influence registry. Cross-cutting strategy assumptions are supplied by one
 * injectable [HumanBaselinePolicy], allowing simulation experiments to tune or
 * override Human Baseline behavior without changing the game engine. Strategies enumerate legal candidates, score them, apply
 * influences, and use the shared strategy RNG for genuine score ties plus
 * explicitly modeled human tendencies such as probabilistic Compost use.
 */
class HumanBaselineDecisionDirector(
    strategyRandomizer: StrategyRandomizer = StrategyRandomizer.create(),
    reasoningSink: DecisionReasoningSink = DecisionReasoningSink.NONE,
    purchaseScoreModifier: PurchaseScoreModifier = PurchaseScoreModifier.NONE,
    internal val policy: HumanBaselinePolicy = HumanBaselinePolicy.active(),
    internal val scoreEngine: BaselineScoreEngine = BaselineScoreEngine(
        randomizer = strategyRandomizer,
        reasoningSink = reasoningSink
    ),
    internal val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
    internal val influenceRegistry: BaselineInfluenceRegistry = BaselineInfluenceRegistry(cardScorers)
) {
    internal val reward = HumanBaselineRewardStrategy(
        scoreEngine = scoreEngine,
        influenceRegistry = influenceRegistry,
        policy = policy,
        strategyRandomizer = strategyRandomizer
    )
    internal val wound = HumanBaselineWoundStrategy(
        scoreEngine = scoreEngine,
        cardScorers = cardScorers,
        influenceRegistry = influenceRegistry,
        policy = policy
    )
    internal val placement = HumanBaselineCreaturePlacementStrategy(
        scoreEngine = scoreEngine,
        influenceRegistry = influenceRegistry,
        policy = policy
    )
    internal val cultivation = HumanBaselineCultivationStrategy(
        scoreEngine = scoreEngine,
        cardScorers = cardScorers,
        influenceRegistry = influenceRegistry,
        policy = policy,
        strategyRandomizer = strategyRandomizer
    )
    internal val cultivationMain = HumanCultivationMainPolicy()
    internal val cultivationSupport = HumanCultivationSupportPolicy()
    internal val battleMain = HumanBattleMainPolicy()
    internal val battleSupport = HumanBattleSupportPolicy()
    internal val wispPlay = HumanWispPlayPolicy()
    internal val battle = HumanBaselineBattleStrategy(
        scoreEngine = scoreEngine,
        cardScorers = cardScorers,
        influenceRegistry = influenceRegistry,
        policy = policy,
        strategyRandomizer = strategyRandomizer
    )
    internal val buy = HumanBaselineBuyStrategy(
        scoreEngine = scoreEngine,
        cardScorers = cardScorers,
        influenceRegistry = influenceRegistry,
        purchaseScoreModifier = purchaseScoreModifier,
        strategyRandomizer = strategyRandomizer,
        policy = policy
    )
    internal val support = HumanBaselineSupportStrategy(
        scoreEngine = scoreEngine,
        influenceRegistry = influenceRegistry
    )
    internal val effect = HumanBaselineEffectStrategy(
        scoreEngine = scoreEngine,
        cardScorers = cardScorers,
        influenceRegistry = influenceRegistry,
        policy = policy
    )

    fun createDirector(): DecisionDirector = DecisionDirector(
        reward = reward,
        wound = wound,
        placement = placement,
        cultivation = cultivation,
        cultivationMain = cultivationMain,
        cultivationSupport = cultivationSupport,
        battle = battle,
        battleMain = battleMain,
        battleSupport = battleSupport,
        wispPlay = wispPlay,
        buy = buy,
        support = support,
        effect = effect,
        // Designer (17 Dec 2026): a sensible human spends a Ready Plant with no possible effect when it is the
        // last Ready one and the all-Spent Refresh brings back valuable Plants.
        considersNoEffectActivations = true
    )
}
