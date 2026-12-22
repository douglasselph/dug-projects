package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyWeights
import java.nio.file.Path

/**
 * The named players of a schema v2 Plant question (Playground PG-08), taken from one frozen roster.
 *
 * - [companion] plays every decision outside Buy, and is the "baseline" opponent in training and evaluation. The Buy
 *   search builds on the unmodified Human Baseline, so only a plain Human Baseline entry can be the companion.
 * - [heldOut] opponents play only in the held-out evaluation. Training never sees them.
 *
 * [load] refuses everything the runner cannot represent. It runs before the first game of every phase.
 */
class QuestionRoster private constructor(
    val roster: ReferenceRoster,
    val companion: ReferenceRoster.Member,
    val heldOut: List<ReferenceRoster.Member>
) {
    companion object {
        private const val PLAYERS = 2

        fun load(
            path: Path,
            digest: String,
            companion: String,
            heldOut: List<String>,
            registry: ReferencePlayerRegistry = ReferencePlayerRegistry()
        ): QuestionRoster {
            val roster = ReferenceRoster.load(path, registry)
            require(roster.digest == digest) { "Roster $path has digest ${roster.digest}; the question pins $digest" }
            require(roster.status == ReferenceRoster.Status.FROZEN) {
                "Roster ${roster.name} is ${roster.status.label}; a Plant question needs a frozen roster"
            }
            require(roster.rules == ResearchIdentity.EDITION) {
                "Roster ${roster.name} plays rules ${roster.rules}, not ${ResearchIdentity.EDITION}"
            }
            require(roster.players == PLAYERS && roster.mode == GameMode.FULL.name) {
                "Roster ${roster.name} is for ${roster.players} players in ${roster.mode}; the runner plays 2 in FULL"
            }
            fun member(name: String, role: String): ReferenceRoster.Member {
                require(roster.diagnostics.none { it.name == name }) { "$name is a diagnostic player and cannot be $role" }
                return requireNotNull(roster.members.firstOrNull { it.name == name }) {
                    "$name is not a member of ${roster.name}; members: ${roster.members.map { it.name }}"
                }
            }
            val plays = member(companion, "the companion")
            require(plays.entry.implementation == "human-baseline" && plays.entry.personality == null) {
                "$companion cannot be the companion: the Buy search builds on the unmodified Human Baseline " +
                    "(implementation ${plays.entry.implementation}, personality ${plays.entry.personality ?: "neutral"})"
            }
            require(heldOut.isNotEmpty() && heldOut.distinct().size == heldOut.size) {
                "Name at least one held-out opponent, each once: $heldOut"
            }
            require(companion !in heldOut) { "$companion is the training opponent, so it is not held out" }
            return QuestionRoster(roster, plays, heldOut.map { member(it, "a held-out opponent") })
        }
    }

    /** Part of the run identity: an output folder never mixes rosters or roles. */
    val identity: String
        get() = "roster=${roster.name}@${roster.digest} companion=${companion.name} heldOut=${heldOut.joinToString(",") { it.name }}"

    val companionFactory: PlayerDecisionFactory get() = companion.profile.decisionFactory

    fun heldOutFactory(name: String): PlayerDecisionFactory = heldOut.first { it.name == name }.profile.decisionFactory

    /** Refuses game seeds a learned member trained on. */
    fun requireUnseenSeeds(mechanical: LongRange, strategy: LongRange) {
        heldOut.forEach { member ->
            val seen = LearnedBuyWeights.load(Path.of(member.entry.weights ?: return@forEach)).provenance
            val games = seen.gamesPerPolicy?.toLong() ?: return@forEach
            listOf(seen.mechanicalSeedStart to mechanical, seen.strategySeedStart to strategy).forEach { (start, ours) ->
                val trained = (start ?: return@forEach) until start + games
                require(ours.last < trained.first || trained.last < ours.first) {
                    "Held-out seeds $ours overlap ${member.name}'s training seeds $trained"
                }
            }
        }
    }
}
