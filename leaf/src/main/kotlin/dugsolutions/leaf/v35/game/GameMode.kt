package dugsolutions.leaf.v35.game

/** Tabletop ruleset, independent of policy training and round length. */
enum class GameMode {
    FULL,
    TRAINING;

    val wispsEnabled: Boolean get() = this == FULL
    val butterfliesEnabled: Boolean get() = this == FULL
    val growthPopsEnabled: Boolean get() = this == FULL
}
