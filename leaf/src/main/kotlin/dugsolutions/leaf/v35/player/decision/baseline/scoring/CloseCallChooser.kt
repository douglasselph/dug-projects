package dugsolutions.leaf.v35.player.decision.baseline.scoring

import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer

/**
 * Chooses among close options the way a person who is genuinely unsure might (designer, 18 Dec 2026).
 *
 * Every option whose worth is within [band] (a share of the best worth) of the best has a chance, and that
 * chance tapers to zero at the band's edge: an option's weight is `1 - gap / (band x best)`. With worths 70,
 * 60 and 50 and a 0.20 band, 70 is chosen 78% of the time, 60 22% and 50 never. A band of 0, a best worth of
 * zero or less, or a single option inside the band chooses the best (first on ties) and draws no random
 * number, so clear-cut decisions leave the strategy random stream untouched.
 */
object CloseCallChooser {
    private const val SCALE = 1_000_000

    fun <T> choose(options: List<T>, worth: (T) -> Double, band: Double, random: StrategyRandomizer): T {
        require(options.isNotEmpty()) { "A close call needs at least one option" }
        require(band in 0.0..1.0) { "Close-call band must be 0.0..1.0: $band" }
        val best = options.maxByOrNull(worth)!!
        val bestWorth = worth(best)
        if (band == 0.0 || bestWorth <= 0.0) return best
        val weights = options.map { option -> option to weight(bestWorth, worth(option), band) }.filter { it.second > 0.0 }
        if (weights.size <= 1) return best
        val total = weights.sumOf { it.second }
        var roll = random.nextInt(SCALE) / SCALE.toDouble() * total
        weights.forEach { (option, weight) ->
            if (roll < weight) return option
            roll -= weight
        }
        return weights.last().first
    }

    /** The chance weight of an option worth [value] when the best is worth [best] (> 0). */
    fun weight(best: Double, value: Double, band: Double): Double =
        (1.0 - (best - value) / (band * best)).coerceAtLeast(0.0)
}
