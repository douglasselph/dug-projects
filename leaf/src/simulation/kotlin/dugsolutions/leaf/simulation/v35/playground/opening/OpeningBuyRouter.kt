package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.v35.player.decision.buy.BuyChoice
import dugsolutions.leaf.v35.player.decision.buy.BuyPayment
import dugsolutions.leaf.v35.player.decision.buy.BuyStrategy
import dugsolutions.leaf.v35.player.decision.buy.ChoosePaymentRequest
import dugsolutions.leaf.v35.player.decision.buy.ChoosePurchaseRequest
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.round.domain.RoundCardType

/**
 * One seat's Buy for a v3 opening profile (Playground PG-07b.2): HB-v39-02-C's own Buy ([base]) everywhere except an
 * opening Buy, which goes to [opening], C's Buy built under the profile's weights.
 *
 * The delegate is chosen once per Buy, at its first decision (`purchasesMadeThisBuy == 0`), and kept for that Buy's
 * continuations and payments, because C's Buy caches its planned second purchase and payment between calls. Routing:
 * - [Route.OUTSIDE]: no real context, not Cultivation, or a Battle already played: C.
 * - [Route.SHORTAGE]: inside the opening window but owning fewer than [diceMinimum] dice (Supply + Hand + Discard, as
 *   C counts them) at the Buy's first decision: C for the whole Buy, so replenishing is never reweighted.
 * - [Route.OPENING]: otherwise [opening].
 *
 * A continuation or payment with no live Buy, or from another round or phase than the one routed, goes to C and
 * clears the routing: stale opening behavior is never inherited. Done also clears it. State is local to this router,
 * which belongs to one director (one seat in one game). It draws no randomness of its own; [trace] sees each routing.
 */
class OpeningBuyRouter(
    private val base: BuyStrategy,
    private val opening: BuyStrategy,
    private val diceMinimum: Int,
    private val trace: (Routing) -> Unit = {}
) : BuyStrategy {

    enum class Route { OUTSIDE, SHORTAGE, OPENING }

    /** One Buy's routing: the round it began in, the dice the player owned then, and where it went. */
    data class Routing(val roundNumber: Int, val diceOwned: Int, val route: Route)

    private var active: BuyStrategy? = null
    private var activeRound: Int = -1
    private var activePhase: RoundCardType? = null

    override fun choosePurchase(request: ChoosePurchaseRequest): BuyChoice {
        val context = request.context
        val delegate = if (request.purchasesMadeThisBuy == 0) {
            select(context)
        } else {
            active?.takeIf { sameBuy(context) } ?: base.also { clear() }
        }
        val choice = delegate.choosePurchase(request)
        if (choice == BuyChoice.Done) clear()
        return choice
    }

    override fun choosePayment(request: ChoosePaymentRequest): BuyPayment {
        val delegate = active?.takeIf { sameBuy(request.context) } ?: base.also { clear() }
        return delegate.choosePayment(request)
    }

    private fun select(context: DecisionContext): BuyStrategy {
        val route = route(context, diceMinimum)
        val board = context.self.board
        trace(Routing(context.progress.roundNumber, board.supply.size + board.hand.size + board.discard.size, route))
        val delegate = if (route == Route.OPENING) opening else base
        active = delegate
        activeRound = context.progress.roundNumber
        activePhase = context.phase
        return delegate
    }

    private fun sameBuy(context: DecisionContext): Boolean =
        context != DecisionContext.EMPTY && context.progress.roundNumber == activeRound && context.phase == activePhase

    private fun clear() {
        active = null
        activeRound = -1
        activePhase = null
    }

    companion object {
        /** Where a Buy beginning in [context] goes, for a parent whose `buy.dice_minimum` is [diceMinimum]. */
        fun route(context: DecisionContext, diceMinimum: Int): Route {
            if (context == DecisionContext.EMPTY || context.phase != RoundCardType.CULTIVATION ||
                context.progress.battleRoundsCompleted != 0) return Route.OUTSIDE
            val board = context.self.board
            return if (board.supply.size + board.hand.size + board.discard.size < diceMinimum) Route.SHORTAGE else Route.OPENING
        }
    }
}
