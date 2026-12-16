package dugsolutions.leaf.v35.game

import dugsolutions.leaf.v35.error.lifecycleCheck
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.chronicle.Chronicle
import dugsolutions.leaf.v35.grove.Grove
import dugsolutions.leaf.v35.game.random.EventRollRandomness
import dugsolutions.leaf.v35.game.intervention.MechanicalIntervention
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.random.Randomizer
import dugsolutions.leaf.v35.random.die.di.DieFactory
import dugsolutions.leaf.v35.round.RoundDeck
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.research.provenance.AssetProvenance

/**
 * Durable state graph for one isolated game.
 *
 * Game does not run itself. GameRunner / round coordinators execute
 * rules against this state and record outcomes through [chronicle].
 *
 * v35 deliberately has no separate Table aggregate. Grove + Players + the
 * other per-game state live directly here.
 */
class Game(
    val config: GameConfig,
    val grove: Grove,
    players: List<Player>,
    val chronicle: Chronicle,
    val roundDeck: RoundDeck,
    /** Mechanical rules RNG only; strategy tie breaking owns separate streams. */
    val randomizer: Randomizer,
    /** Fresh experiment intervention for this Game; NONE in ordinary play. */
    val mechanicalIntervention: MechanicalIntervention = MechanicalIntervention.NONE,
    /** Game-local die construction preserving this Game's random/config state. */
    val dieFactory: DieFactory = DieFactory(randomizer),
    /** Narrow game-local research provenance; never consulted by gameplay decisions. */
    val assetProvenance: AssetProvenance = AssetProvenance()
) {
    internal val pendingBuild = mutableListOf<dugsolutions.leaf.v35.game.round.cultivation.PendingBuild>()

    val eventRollRandomness: EventRollRandomness? =
        if (config.eventBasedDieRolls) EventRollRandomness(
            masterSeed = requireNotNull(config.seed) {
                "eventBasedDieRolls requires an explicit mechanical seed"
            },
            sharedPercentile = config.sharedPercentileDieRolls
        ) else null

    init {
        require(config.gameMode == grove.gameMode) { "Game and Grove modes disagree" }
        require(config.features == grove.features) { "Game and Grove features disagree" }
        require(!config.sharedPercentileDieRolls || config.eventBasedDieRolls) {
            "sharedPercentileDieRolls requires eventBasedDieRolls=true"
        }
    }

    var status: GameStatus = GameStatus.READY
        private set

    val isComplete: Boolean
        get() = status == GameStatus.COMPLETE

    /**
     * Defensive structural view. The Player instances are the live mutable
     * player state for this Game.
     */
    val players: List<Player> =
        players.toList()

    init {
        if (config.features.growthPops) {
            for (owner in this.players) {
                fun observe(before: Int, after: Int) {
                    owner.growthPops.observe(before, after) { milestone ->
                        chronicle.record(dugsolutions.leaf.v35.chronicle.domain.Moment.GrowthPop(owner.id, milestone))
                    }
                }
                owner.creature.onSizeChange = { observe(it.before, it.after) }
                observe(0, owner.creature.cards.size)
            }
        }
    }

    /** Read-only after the game: calibrated effect output, not an estimate of caused final VP. */
    val researchEffectOutputs: MutableList<ResearchEffectOutput> = mutableListOf()

    fun effectFor(player: Player, card: PlantCard): GameEffect {
        val seat = players.indexOfFirst { it === player }
        require(seat >= 0) { "Effect actor must belong to this game" }
        return config.researchPlantEffectsBySeat[seat]?.get(card.name)
            ?: config.plantValues.effectFor(card)
    }

    /**
     * RoundDeck remains the single source of truth for the revealed card.
     */
    val currentRound: RoundCard?
        get() = roundDeck.top

    /**
     * Zero before the first reveal, then the 1-based number of the most
     * recently revealed Round.
     */
    val roundNumber: Int
        get() = config.roundSetup.totalRounds - roundDeck.remaining

    /**
     * Means the final configured card has been revealed. GameRunner owns the
     * stronger concept of "fully resolved and complete."
     */
    val hasRevealedFinalRound: Boolean
        get() = roundDeck.isEmpty

    internal fun start() {
        lifecycleCheck(status == GameStatus.READY) {
            "Game can only start from READY: $status"
        }
        status = GameStatus.RUNNING
    }

    internal fun complete() {
        lifecycleCheck(status == GameStatus.RUNNING) {
            "Game can only complete from RUNNING: $status"
        }
        status = GameStatus.COMPLETE
    }
}
