package dugsolutions.leaf.v35.wisp

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.random.Randomizer
import dugsolutions.leaf.v35.wisp.domain.WispCard
import dugsolutions.leaf.v35.wisp.domain.WispCards

/**
 * Mutable per-game Wisp draw deck.
 *
 * WispCardManager stores one definition per CSV row. reset() normally expands
 * each definition by playable count, excluding the printed event reference. An
 * exact reset order may instead be supplied for deterministic scenarios.
 */
class WispDeck(
    private val wispCardManager: WispCardManager,
    private val randomizer: Randomizer,
    private val exactResetCards: List<WispCard>? = null,
    val enabled: Boolean = true,
    /** R-06 research switch: whether the last Wisp gain fires the Wispquake event. */
    val quakeEnabled: Boolean = enabled
) {

    private var eventOwner: PlayerId? = null
    private var finalDraw: WispCard? = null
    private var drawPile = WispCards(emptyList())

    val cards: WispCards
        get() = drawPile

    val remaining: Int
        get() = drawPile.size

    val isEmpty: Boolean
        get() = remaining == 0

    fun reset() {
        finalDraw = null
        eventOwner = null
        if (!enabled) {
            setupExact(exactResetCards.orEmpty())
            return
        }
        exactResetCards?.let {
            setupExact(it)
            return
        }

        val expanded = wispCardManager.getAllCards().cards
            .flatMap { card ->
                List(card.count) { card }
            }

        drawPile = WispCards(
            randomizer.shuffled(expanded)
        )
    }

    /**
     * Installs an exact draw order without consulting [randomizer].
     *
     * The first item in [cards] is the next Wisp drawn. A scenario may use a
     * partial deck, but may not request more physical copies of a card than
     * its playable CSV count provides.
     */
    fun setupExact(cards: List<WispCard>) {
        require(enabled || cards.isEmpty()) { "Training cannot include a Wisp deck" }
        validatePhysicalCopies(cards)
        finalDraw = null
        eventOwner = null
        drawPile = WispCards(cards.toList())
    }

    fun draw(): WispCard? {
        val card = drawPile.getOrNull(0) ?: return null
        drawPile = WispCards(drawPile.cards.drop(1))
        if (isEmpty && enabled && quakeEnabled) finalDraw = card
        return card
    }

    /** Dispatch only after the gained card and its acquisition record are in place. */
    internal fun completeGain(owner: PlayerId, card: WispCard, dispatch: (WispCard) -> Unit) {
        if (card !== finalDraw) return
        finalDraw = null
        // Historical synthetic decks can lack the v39 event reference.
        val event = wispCardManager.getCard("Wisp_Quake") ?: return
        if (event.effect != GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE) return
        eventOwner = owner
        try {
            dispatch(event)
        } finally {
            eventOwner = null
        }
    }

    internal fun canResolveQuake(owner: PlayerId): Boolean =
        enabled && quakeEnabled && isEmpty && eventOwner == owner

    internal fun beginQuake(owner: PlayerId) {
        check(canResolveQuake(owner)) { "Wispquake requires the last Wisp gain" }
        eventOwner = null
    }

    private fun validatePhysicalCopies(cards: List<WispCard>) {
        cards.groupingBy { it.name.trim().lowercase() }
            .eachCount()
            .forEach { (name, requested) ->
                val definition = requireNotNull(wispCardManager.getCard(name)) {
                    "Exact Wisp deck contains unknown card: $name"
                }
                require(requested <= definition.count) {
                    "Exact Wisp deck requests too many copies of ${definition.name}: " +
                        "requested=$requested, available=${definition.count}"
                }
            }

        cards.forEach { card ->
            val definition = requireNotNull(wispCardManager.getCard(card.name)) {
                "Exact Wisp deck contains unknown card: ${card.name}"
            }
            require(card == definition) {
                "Exact Wisp deck card does not match catalog definition: ${card.name}"
            }
        }
    }
}
