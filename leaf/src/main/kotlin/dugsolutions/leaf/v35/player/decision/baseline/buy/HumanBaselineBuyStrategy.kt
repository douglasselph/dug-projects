package dugsolutions.leaf.v35.player.decision.baseline.buy

import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.influence.BaselineInfluenceRegistry
import dugsolutions.leaf.v35.player.decision.baseline.scoring.BaselineScoreEngine
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.buy.*
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.mechanical.buy.MechanicalBuyStrategy
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.tokens.Critter

/**
 * Human Baseline Buy: value-based shopping (designer, 18 Dec 2026).
 *
 * 1. [HumanBaselineBuyPlanner] scores every way to spend the Hand on up to two purchases by what they are
 *    worth to this player ([PurchaseWorth]) and picks a plan, near-equal plans varying by the close-call band.
 * 2. BuyCoordinator re-enters after every purchase. A cached planned step is used while it is still offered
 *    and payable; otherwise the planner runs again on the fresh state.
 * 3. A plan worth nothing or less ends the Buy (Done).
 * 4. Payment follows the plan. A payment asked for outside a plan (a learned Buy policy delegates payment
 *    here) spends the least Critter worth, then overpays least, then uses the fewest dice.
 *
 * All randomness uses [StrategyRandomizer], never the mechanical RNG.
 */
class HumanBaselineBuyStrategy(
    private val delegate: BuyStrategy = MechanicalBuyStrategy(),
    internal val scoreEngine: BaselineScoreEngine = BaselineScoreEngine(),
    internal val cardScorers: HumanBaselineCardScorerRegistry = HumanBaselineCardScorerRegistry(),
    internal val influenceRegistry: BaselineInfluenceRegistry = BaselineInfluenceRegistry(cardScorers),
    purchaseScoreModifier: PurchaseScoreModifier = PurchaseScoreModifier.NONE,
    strategyRandomizer: StrategyRandomizer = StrategyRandomizer.create(),
    internal val policy: HumanBaselinePolicy = HumanBaselinePolicy.active()
) : BuyStrategy {

    private val buyPlanner = HumanBaselineBuyPlanner(
        policy = policy,
        cardScorers = cardScorers,
        purchaseScoreModifier = purchaseScoreModifier,
        strategyRandomizer = strategyRandomizer,
        scoreEngine = scoreEngine
    )
    private val plannedSteps = ArrayDeque<HumanBaselineBuyPlanner.PlannedStep>()
    private var pendingPlannedStep: HumanBaselineBuyPlanner.PlannedStep? = null

    override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice {
        if (request.context == DecisionContext.EMPTY) return delegate.choosePurchase(request)
        if (request.purchasesMadeThisBuy == 0) clearPlannedSequence()
        if (request.options.isEmpty()) {
            clearPlannedSequence()
            return BuyChoice.Done
        }

        val cached = plannedSteps.firstOrNull()
        if (cached != null && plannedStepStillAvailable(cached, request)) {
            pendingPlannedStep = cached
            return BuyChoice.Purchase(cached.item)
        }
        if (cached != null) clearPlannedSequence()

        val projected = buyPlanner.plan(request)
        if (projected.isEmpty()) return BuyChoice.Done
        plannedSteps.addAll(projected)
        pendingPlannedStep = plannedSteps.first()
        return BuyChoice.Purchase(plannedSteps.first().item)
    }

    override fun choosePayment(request: ChoosePaymentRequest): BuyPayment {
        if (request.context == DecisionContext.EMPTY) return delegate.choosePayment(request)

        val planned = pendingPlannedStep
        if (planned != null && planned.item == request.item && plannedPaymentStillAvailable(planned.payment, request)) {
            pendingPlannedStep = null
            if (plannedSteps.firstOrNull() == planned) plannedSteps.removeFirst()
            return planned.payment
        }
        if (planned != null) clearPlannedSequence()

        val payments = enumeratePayments(request)
        if (payments.isEmpty()) return BuyPayment()
        val weights = PipEquivalents.current
        fun critterWorth(payment: BuyPayment) = payment.critters.sumOf {
            if (it.critter == Critter.BEE) weights["bee.held"] else weights["worm.held"]
        }
        return payments.minWithOrNull(
            compareBy<BuyPayment> { critterWorth(it) }
                .thenBy { it.total - request.cost }
                .thenBy { it.dice.size }
        )!!
    }

    private fun clearPlannedSequence() {
        plannedSteps.clear()
        pendingPlannedStep = null
    }

    private fun plannedStepStillAvailable(
        step: HumanBaselineBuyPlanner.PlannedStep,
        request: ChoosePurchaseRequest
    ): Boolean =
        step.item in request.options &&
            containsResources(request.context.self.board.hand.map { BuyDieResource(it.sides, it.value) }, step.payment.dice) &&
            request.context.self.board.bees >= step.payment.critters.count { it.critter == Critter.BEE } &&
            request.context.self.board.worms >= step.payment.critters.count { it.critter == Critter.WORM }

    private fun plannedPaymentStillAvailable(payment: BuyPayment, request: ChoosePaymentRequest): Boolean =
        containsResources(request.availableDice, payment.dice) &&
            containsResources(request.availableCritters, payment.critters) &&
            payment.total >= request.cost

    private fun <T> containsResources(available: List<T>, required: List<T>): Boolean {
        val remaining = available.toMutableList()
        return required.all { remaining.remove(it) }
    }

    /** Enumerate complete sufficient payments; never add resources after a payment is already sufficient. */
    private fun enumeratePayments(request: ChoosePaymentRequest): List<BuyPayment> {
        val resources = request.availableDice.map { Resource(die = it, value = it.value) } +
            request.availableCritters.map { Resource(critter = it, value = it.value) }
        val payments = mutableListOf<BuyPayment>()

        fun search(index: Int, selected: MutableList<Resource>, total: Int) {
            if (total >= request.cost) {
                payments += BuyPayment(
                    dice = selected.mapNotNull { it.die },
                    critters = selected.mapNotNull { it.critter }
                )
                return
            }
            if (index >= resources.size) return
            selected += resources[index]
            search(index + 1, selected, total + resources[index].value)
            selected.removeAt(selected.lastIndex)
            search(index + 1, selected, total)
        }

        search(0, mutableListOf(), 0)
        return payments
    }

    private data class Resource(
        val die: BuyDieResource? = null,
        val critter: BuyCritterResource? = null,
        val value: Int
    )
}
