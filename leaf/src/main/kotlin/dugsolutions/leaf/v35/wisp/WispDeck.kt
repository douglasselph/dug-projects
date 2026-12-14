package dugsolutions.leaf.v35.wisp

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
    val enabled: Boolean = true
) {

    private var drawPile = WispCards(emptyList())

    val cards: WispCards
        get() = drawPile

    val remaining: Int
        get() = drawPile.size

    val isEmpty: Boolean
        get() = remaining == 0

    fun reset() {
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
        drawPile = WispCards(cards.toList())
    }

    fun draw(): WispCard? {
        val card = drawPile.getOrNull(0) ?: return null
        drawPile = WispCards(drawPile.cards.drop(1))
        return card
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
