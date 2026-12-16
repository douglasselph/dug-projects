package dugsolutions.leaf.v35.player.decision.learned.wisp
import dugsolutions.leaf.v35.wisp.domain.WispCard
object LearnedWispPlayCatalog {
    fun prepare(weights: LearnedWispPlayWeights, cards: List<WispCard>): LearnedWispPlayWeights {
        var prepared = weights
        for (card in cards.filter { it.count > 0 }) {
            val keys = listOf(
                LearnedWispPlayWeights.wispFeature(card.name),
                LearnedWispPlayWeights.effectFeature(card.effect.name)
            )
            for (key in keys) {
                if (key !in prepared.namedWeights()) prepared = prepared.withNamed(key, 0.0)
            }
        }
        return prepared
    }
}
