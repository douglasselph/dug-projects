package dugsolutions.leaf.simulation.v35.experiment

import dugsolutions.leaf.simulation.v35.analysis.GameSummary

/** Compact retained output from a high-volume complete-game batch. */
data class BatchRunResult(
    val matchupName: String,
    val summaries: List<GameSummary>
) {
    init {
        require(matchupName.isNotBlank())
        require(summaries.all { it.strikeScoringVersion == summaries.first().strikeScoringVersion }) {
            "Cannot pool different Strike scoring versions"
        }
        require(summaries.all {
            it.rulesEdition == summaries.first().rulesEdition && it.catalogDigest == summaries.first().catalogDigest
        }) { "Cannot mix rules editions or catalog digests in a batch" }
        require(summaries.all { it.gameMode == summaries.first().gameMode }) {
            "Cannot pool Training and Full results in one batch"
        }
        require(summaries.isNotEmpty()) { "Batch result requires at least one completed game" }
    }

    val gamesCompleted: Int
        get() = summaries.size
}
