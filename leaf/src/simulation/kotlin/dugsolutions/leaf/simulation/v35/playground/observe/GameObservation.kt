package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.chronicle.domain.SunlightTokenChange
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.chronicle.domain.WoundKind
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.PlayerId

/**
 * Observations read from one finished game's structured chronicle (Playground PG-07a). Nothing here touches the game:
 * it reads [GameEntry] values after the game ended, so it cannot change play or consume random draws.
 *
 * Boundaries: a round's state is its `RoundCompleted` snapshot (after that round's cleanup). "Before Battle b" is the
 * snapshot of the round immediately before that Battle round. Events belong to the round revealed most recently, and
 * to the player they name. Seats are 1 and 2 in game order.
 *
 * Growth Pops: an award is a Growth Pop entry without a target, recorded when a milestone (5 or 8 grafted Plants) is
 * first reached; a use is one with a target, recorded after the activation it caused. A Pop is owned from its award,
 * available while not yet used in the current round, and can be used once per round. A legal opportunity is known only
 * in Cultivation, where the Support decision lists the legal options; Battle offers are not recorded.
 */
class GameObservation private constructor(
    val players: List<PlayerObservation>,
    val rounds: List<RoundInfo>,
    val growthPopEvents: List<GrowthPopEvent>,
    val purchases: List<PurchaseEvent>,
    val activations: List<ActivationEvent>,
    val creatureMismatches: List<String>
) {
    companion object {
        val MILESTONES = listOf(5, 8)

        /**
         * Reads [entries]; [seatIds] and [names] are the players' ids and names in seat order, and [plantInfo] gives a
         * card's type, title and cost by card name.
         */
        fun extract(
            entries: List<GameEntry>,
            seatIds: List<PlayerId>,
            names: List<String>,
            plantInfo: (String) -> PlantInfo
        ): GameObservation {
            require(seatIds.size == names.size && seatIds.distinct().size == seatIds.size) { "One distinct id per seat" }
            fun seat(id: PlayerId): Int = seatIds.indexOf(id).also {
                require(it >= 0) { "Chronicle names player $id, who has no seat" }
            }
            val players = names.mapIndexed { index, name -> PlayerObservation(index + 1, name) }
            val rounds = mutableListOf<RoundInfo>()
            val popEvents = mutableListOf<GrowthPopEvent>()
            val purchases = mutableListOf<PurchaseEvent>()
            val activations = mutableListOf<ActivationEvent>()
            val mismatches = mutableListOf<String>()
            val stack = arrayOfNulls<GameEntry>(64)
            var round = 0
            var battle = 0
            val size = IntArray(names.size)

            fun p(id: PlayerId) = players[seat(id)]
            fun info() = rounds.lastOrNull()
            fun roundOf(player: PlayerObservation) = player.round(round, info())

            for (entry in entries) {
                val depth = entry.hierarchyDepth.coerceIn(0, stack.size - 1)
                val parent = if (depth > 0) stack[depth - 1] else null
                stack[depth] = entry
                for (d in depth + 1 until stack.size) stack[d] = null
                when (entry) {
                    is GameEntry.RoundRevealed -> {
                        round = entry.roundNumber
                        val isBattle = entry.cardType == RoundCardType.BATTLE
                        if (isBattle) battle++
                        rounds += RoundInfo(round, isBattle, if (isBattle) battle else null, entry.cardName)
                        players.forEach { pl ->
                            val r = pl.round(round, info())
                            r.popsOwnedAtStart = pl.awards.size
                            r.sizeAtStart = size[pl.seat - 1]
                        }
                    }
                    is GameEntry.Graft -> {
                        val pl = p(entry.playerId)
                        size[pl.seat - 1]++
                        pl.maxCreature = maxOf(pl.maxCreature, size[pl.seat - 1])
                    }
                    is GameEntry.Wound -> {
                        val pl = p(entry.playerId)
                        val r = roundOf(pl)
                        if (entry.kind == WoundKind.SNIPPED) {
                            size[pl.seat - 1] = maxOf(0, size[pl.seat - 1] - 1)
                            r.snipped++
                            pl.snippedPlants += entry.plantName
                        } else r.flipped++
                    }
                    is GameEntry.GrowthPop -> {
                        val pl = p(entry.playerId)
                        val r = roundOf(pl)
                        val phase = if (info()?.battle == true) "BATTLE" else "CULTIVATION"
                        val creature = size[pl.seat - 1]
                        if (entry.plantName == null) {
                            pl.awards[entry.milestone] = round
                            r.popsAwarded += entry.milestone
                            popEvents += GrowthPopEvent(pl.seat, pl.name, round, phase, "award", entry.milestone, null, null,
                                creature, belowMilestone = false)
                        } else {
                            val type = plantInfo(entry.plantName!!).type
                            r.popsUsed += entry.milestone
                            if (info()?.battle == true) r.battlePopUses++ else r.cultivationPopUses++
                            popEvents += GrowthPopEvent(pl.seat, pl.name, round, phase, "use", entry.milestone,
                                entry.plantName, type, creature, belowMilestone = creature < entry.milestone)
                        }
                    }
                    is GameEntry.CultivationSupportDecision -> {
                        val r = roundOf(p(entry.playerId))
                        entry.legalActionIds.filter { it.contains("GROWTH_POP:") }.forEach { id ->
                            id.substringAfter("GROWTH_POP:").substringBefore(':').toIntOrNull()?.let { r.popsLegalInCultivation += it }
                        }
                    }
                    is GameEntry.SupportAction -> {
                        val r = roundOf(p(entry.playerId))
                        val key = "${entry.phase.name.lowercase()}_${entry.action.name.lowercase()}"
                        r.supports[key] = (r.supports[key] ?: 0) + 1
                    }
                    is GameEntry.MainAction -> {
                        val r = roundOf(p(entry.playerId))
                        if (entry.action == MainActionKind.ACTIVATE_PLANT) r.mainActivations++
                    }
                    is GameEntry.EffectResolved -> {
                        val pl = p(entry.playerId)
                        val r = roundOf(pl)
                        if (entry.effect == GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND) r.supportLimitLifted = true
                        if (entry.sourceKind == EffectSourceKind.PLANT) {
                            val source = when {
                                parent is GameEntry.SupportAction && parent.action == SupportActionKind.GROWTH_POP -> "growth_pop"
                                parent is GameEntry.MainAction && parent.action == MainActionKind.ACTIVATE_PLANT -> "main"
                                parent is GameEntry.EffectResolved && parent.sourceKind == EffectSourceKind.PLANT -> "chained"
                                else -> "other:" + (parent?.javaClass?.simpleName ?: "none")
                            }
                            val plant = plantInfo(entry.sourceName)
                            activations += ActivationEvent(pl.seat, pl.name, round, entry.phase.name, entry.sourceName,
                                plant.type, source)
                            r.activations[source.substringBefore(':')] = (r.activations[source.substringBefore(':')] ?: 0) + 1
                            r.activatedPlants[entry.sourceName] = (r.activatedPlants[entry.sourceName] ?: 0) + 1
                        }
                    }
                    is GameEntry.Purchase -> {
                        val pl = p(entry.playerId)
                        val r = roundOf(pl)
                        val type = if (entry.kind == PurchaseKind.PLANT) plantInfo(entry.itemName).type else "Die"
                        purchases += PurchaseEvent(pl.seat, pl.name, round, entry.kind.name, entry.itemName,
                            if (entry.kind == PurchaseKind.PLANT) plantInfo(entry.itemName).title else entry.itemName,
                            type, entry.cost, entry.paymentTotal, r.purchases.size + 1)
                        r.purchases += purchases.last()
                    }
                    is GameEntry.Upgrade -> roundOf(p(entry.playerId)).upgrades++
                    is GameEntry.DieGained -> roundOf(p(entry.playerId)).diceGained++
                    is GameEntry.TrashDie -> roundOf(p(entry.playerId)).diceTrashed++
                    is GameEntry.MulchStored -> roundOf(p(entry.playerId)).mulchStored++
                    is GameEntry.Refresh -> roundOf(p(entry.playerId)).refreshes++
                    is GameEntry.SunlightTokenChanged -> {
                        val r = roundOf(p(entry.playerId))
                        if (entry.change == SunlightTokenChange.GAINED) r.sunlightGained++ else r.sunlightSpent++
                    }
                    is GameEntry.Doom -> entry.dice.forEach { roundOf(p(it.playerId)).doomLost++ }
                    is GameEntry.StrikeResolved -> {
                        entry.winnerIds.forEach { id -> roundOf(p(id)).let { it.strikesWon++; it.strikeVp += entry.vpPerWinner } }
                    }
                    is GameEntry.RoundCompleted -> {
                        entry.playerSummaries.forEach { snap ->
                            val pl = p(snap.playerId)
                            val r = roundOf(pl)
                            r.snapshot = Snapshot(
                                vp = snap.vp,
                                roots = snap.graftedPlants.count { it.type.name == "ROOT" },
                                vines = snap.graftedPlants.count { it.type.name == "VINE" },
                                flowers = snap.graftedPlants.count { it.type.name == "FLOWER" },
                                dice = (snap.supplyDice + snap.discardDice + snap.mulchDice.filterNotNull()).map { it.value }.sorted(),
                                mulchDice = snap.mulchDice.count { it != null },
                                bees = snap.beeCount, worms = snap.wormCount, water = snap.waterCount, wisps = snap.wispCount
                            )
                            if (snap.graftedPlantCount != size[pl.seat - 1]) {
                                mismatches += "round ${entry.roundNumber} seat ${pl.seat}: snapshot ${snap.graftedPlantCount} Plants, events ${size[pl.seat - 1]}"
                                size[pl.seat - 1] = snap.graftedPlantCount
                            }
                        }
                    }
                    is GameEntry.FinalScore -> p(entry.playerId).final = Final(entry.totalVp, entry.existingVp, entry.plantVp,
                        entry.unplayedWispVp, entry.graftedPlantCount)
                    is GameEntry.FinalWinners -> entry.winnerIds.forEach { p(it).won = true; p(it).winShare = 1.0 / entry.winnerIds.size }
                    is GameEntry.GameCompleted -> players.forEach { it.roundsCompleted = entry.roundsCompleted }
                    else -> Unit
                }
            }
            return GameObservation(players, rounds, popEvents, purchases, activations, mismatches)
        }
    }

    data class PlantInfo(val type: String, val title: String, val cost: Int?)

    data class RoundInfo(val round: Int, val battle: Boolean, val battleNumber: Int?, val card: String)

    data class Snapshot(
        val vp: Int, val roots: Int, val vines: Int, val flowers: Int, val dice: List<Int>, val mulchDice: Int,
        val bees: Int, val worms: Int, val water: Int, val wisps: Int
    ) {
        val plants: Int get() = roots + vines + flowers
    }

    data class Final(val totalVp: Int, val existingVp: Int, val plantVp: Int, val wispVp: Int, val plants: Int)

    data class GrowthPopEvent(
        val seat: Int, val player: String, val round: Int, val phase: String, val kind: String, val milestone: Int,
        val plant: String?, val plantType: String?, val creatureSize: Int, val belowMilestone: Boolean
    )

    data class PurchaseEvent(
        val seat: Int, val player: String, val round: Int, val kind: String, val item: String, val title: String,
        val type: String, val cost: Int, val paid: Int, val indexInRound: Int
    )

    data class ActivationEvent(
        val seat: Int, val player: String, val round: Int, val phase: String, val plant: String, val plantType: String,
        val source: String
    )

    class RoundObservation(val round: Int, val battle: Boolean, val battleNumber: Int?) {
        var popsOwnedAtStart = 0
        var sizeAtStart = 0
        val popsAwarded = mutableListOf<Int>()
        val popsUsed = mutableListOf<Int>()
        val popsLegalInCultivation = mutableSetOf<Int>()
        var cultivationPopUses = 0
        var battlePopUses = 0
        val supports = sortedMapOf<String, Int>()
        val activations = sortedMapOf<String, Int>()
        val activatedPlants = sortedMapOf<String, Int>()
        var mainActivations = 0
        val purchases = mutableListOf<PurchaseEvent>()
        var upgrades = 0
        var diceGained = 0
        var diceTrashed = 0
        var mulchStored = 0
        var refreshes = 0
        var sunlightGained = 0
        var sunlightSpent = 0
        var doomLost = 0
        var strikesWon = 0
        var strikeVp = 0
        var snipped = 0
        var flipped = 0
        var supportLimitLifted = false
        var snapshot: Snapshot? = null

        /** Pops that could be used this round: owned at its start or awarded during it. */
        val popsOwnedDuring: Int get() = popsOwnedAtStart + popsAwarded.size
        val popsUnused: Int get() = popsOwnedDuring - popsUsed.distinct().size
        val otherBattleSupports: Int get() =
            if (!battle) 0 else supports.filterKeys { it.startsWith("battle_") && it != "battle_growth_pop" }.values.sum()
    }

    class PlayerObservation(val seat: Int, val name: String) {
        val awards = linkedMapOf<Int, Int>()
        val roundsByNumber = sortedMapOf<Int, RoundObservation>()
        val snippedPlants = mutableListOf<String>()
        var maxCreature = 0
        var final: Final? = null
        var won = false
        var winShare = 0.0
        var roundsCompleted = 0

        fun round(number: Int, info: RoundInfo?): RoundObservation =
            roundsByNumber.getOrPut(number) { RoundObservation(number, info?.battle ?: false, info?.battleNumber) }

        val rounds: List<RoundObservation> get() = roundsByNumber.values.toList()

        /** The snapshot of the round immediately before Battle [battleNumber], or null if there is none. */
        fun beforeBattle(battleNumber: Int): Snapshot? {
            val battleRound = rounds.firstOrNull { it.battleNumber == battleNumber }?.round ?: return null
            return roundsByNumber[battleRound - 1]?.snapshot
        }

        fun battleRound(battleNumber: Int): RoundObservation? = rounds.firstOrNull { it.battleNumber == battleNumber }
    }
}
