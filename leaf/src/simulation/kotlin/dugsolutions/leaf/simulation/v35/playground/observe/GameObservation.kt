package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.chronicle.domain.RollReason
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
 *
 * Award reconciliation (PG-07b.1): the engine records an award while the Creature reports its size change, before the
 * Graft that caused it, so the award's Creature size is the size after that Graft. Each award is matched to the one
 * Graft of the same player that crossed its milestone, whichever order they appear in, and never counted twice. An
 * award with no such Graft, or a Graft crossing a milestone without its award, is flagged rather than estimated.
 */
class GameObservation private constructor(
    val players: List<PlayerObservation>,
    val rounds: List<RoundInfo>,
    val growthPopEvents: List<GrowthPopEvent>,
    val purchases: List<PurchaseEvent>,
    val activations: List<ActivationEvent>,
    val creatureMismatches: List<String>,
    val awards: List<AwardRecord>,
    val battleOpenings: List<BattleOpening>,
    val diceEvents: List<DiceEvent>,
    val battleDice: List<BattleDice>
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
            val awardRecords = mutableListOf<AwardRecord>()
            val openings = mutableListOf<BattleOpening>()
            val battleDice = mutableListOf<BattleDice>()
            val dice = mutableListOf<DiceEvent>()
            // Award reconciliation state, per seat.
            class Crossing(val index: Int, val sequence: Long, val plant: String, val before: Int, val after: Int, var claimed: Boolean = false)
            val pendingAward = arrayOfNulls<Int>(names.size) // index into awardRecords
            val lastGraft = arrayOfNulls<Crossing>(names.size)
            val firstCrossing = Array(names.size) { linkedMapOf<Int, Int>() } // milestone -> round of first Graft reaching it
            val openingDraw = arrayOfNulls<MutableList<Pair<Int, Int>>>(names.size)

            fun p(id: PlayerId) = players[seat(id)]
            fun info() = rounds.lastOrNull()
            fun roundOf(player: PlayerObservation) = player.round(round, info())

            fun phaseNow() = if (info()?.battle == true) "BATTLE" else "CULTIVATION"
            fun closePending(seatIndex: Int, reason: String) {
                pendingAward[seatIndex]?.let { i -> awardRecords[i] = awardRecords[i].copy(status = "unresolved", note = reason) }
                pendingAward[seatIndex] = null
            }

            for ((index, entry) in entries.withIndex()) {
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
                        players.indices.forEach { closePending(it, "no Graft before the next round") }
                        players.indices.forEach { openingDraw[it] = if (isBattle) mutableListOf() else null }
                        if (isBattle) players.forEach { battleDice += BattleDice(it.seat, it.name, battle, round) }
                        players.forEach { pl ->
                            val r = pl.round(round, info())
                            r.popsOwnedAtStart = pl.awards.size
                            r.sizeAtStart = size[pl.seat - 1]
                        }
                    }
                    is GameEntry.Graft -> {
                        val pl = p(entry.playerId)
                        val s0 = pl.seat - 1
                        val before = size[s0]
                        size[s0]++
                        pl.maxCreature = maxOf(pl.maxCreature, size[s0])
                        MILESTONES.filter { before < it && size[s0] >= it }.forEach { firstCrossing[s0].putIfAbsent(it, round) }
                        val crossing = Crossing(index, entry.sequence, entry.plantName, before, size[s0])
                        lastGraft[s0] = crossing
                        pendingAward[s0]?.let { i ->
                            val award = awardRecords[i]
                            val crosses = before < award.milestone && size[s0] >= award.milestone
                            awardRecords[i] = award.copy(graftSequence = entry.sequence, plant = entry.plantName,
                                sizeBefore = before, sizeAfter = size[s0], entriesBetween = index - award.entryIndex - 1,
                                order = "award_first", status = if (crosses) "resolved" else "inconsistent",
                                note = if (crosses) "" else "the next Graft does not cross the milestone")
                            crossing.claimed = true
                            pendingAward[s0] = null
                        }
                    }
                    is GameEntry.Wound -> {
                        val pl = p(entry.playerId)
                        val r = roundOf(pl)
                        if (entry.kind == WoundKind.SNIPPED) {
                            closePending(pl.seat - 1, "a Snip came before any Graft")
                            lastGraft[pl.seat - 1] = null
                            size[pl.seat - 1] = maxOf(0, size[pl.seat - 1] - 1)
                            r.snipped++
                            pl.snippedPlants += entry.plantName
                        } else r.flipped++
                    }
                    is GameEntry.GrowthPop -> {
                        val pl = p(entry.playerId)
                        val r = roundOf(pl)
                        val phase = phaseNow()
                        val creature = size[pl.seat - 1]
                        if (entry.plantName == null) {
                            val s0 = pl.seat - 1
                            val record = AwardRecord(pl.seat, pl.name, round, phase, entry.milestone, entry.sequence, index,
                                sizeBefore = creature)
                            if (entry.milestone in pl.awards) {
                                awardRecords += record.copy(status = "duplicate", note = "milestone already awarded in round ${pl.awards[entry.milestone]}")
                            } else {
                                pl.awards[entry.milestone] = round
                                r.popsAwarded += entry.milestone
                                closePending(s0, "a second award came before any Graft")
                                val previous = lastGraft[s0]
                                if (previous != null && !previous.claimed && previous.before < entry.milestone && previous.after >= entry.milestone) {
                                    previous.claimed = true
                                    awardRecords += record.copy(graftSequence = previous.sequence, plant = previous.plant,
                                        sizeBefore = previous.before, sizeAfter = previous.after,
                                        entriesBetween = index - previous.index - 1, order = "graft_first", status = "resolved")
                                } else {
                                    awardRecords += record.copy(status = "pending")
                                    pendingAward[s0] = awardRecords.size - 1
                                }
                                popEvents += GrowthPopEvent(pl.seat, pl.name, round, phase, "award", entry.milestone, null, null,
                                    null, belowMilestone = false, awardIndex = awardRecords.size - 1)
                            }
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
                        if ("VP" in entry.effect.name) r.vpEffects += "${entry.sourceName} ${entry.effect.name}"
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
                        if (entry.kind == PurchaseKind.DIE) dice += DiceEvent(pl.seat, pl.name, round, phaseNow(), "buy",
                            entry.itemName.removePrefix("D").toIntOrNull() ?: 0, null, entry.itemName, entry.cost, entry.paymentTotal)
                        purchases += PurchaseEvent(pl.seat, pl.name, round, entry.kind.name, entry.itemName,
                            if (entry.kind == PurchaseKind.PLANT) plantInfo(entry.itemName).title else entry.itemName,
                            type, entry.cost, entry.paymentTotal, r.purchases.size + 1)
                        r.purchases += purchases.last()
                    }
                    is GameEntry.Upgrade -> {
                        val pl = p(entry.playerId)
                        roundOf(pl).upgrades++
                        dice += DiceEvent(pl.seat, pl.name, round, phaseNow(), "upgrade", entry.from.value, entry.to.value,
                            entry.destination.name, null, null)
                    }
                    is GameEntry.DieGained -> {
                        val pl = p(entry.playerId)
                        roundOf(pl).diceGained++
                        dice += DiceEvent(pl.seat, pl.name, round, phaseNow(), "gain", entry.sides.value, null, "", null, null)
                    }
                    is GameEntry.TrashDie -> {
                        val pl = p(entry.playerId)
                        roundOf(pl).diceTrashed++
                        // A die trashed by Doom is counted once, under its Doom entry.
                        if (parent !is GameEntry.Doom) dice += DiceEvent(pl.seat, pl.name, round, phaseNow(), "trash",
                            entry.sides.value, null, entry.destination.name, null, null)
                    }
                    is GameEntry.MulchStored -> {
                        val pl = p(entry.playerId)
                        roundOf(pl).mulchStored++
                        dice += DiceEvent(pl.seat, pl.name, round, phaseNow(), "mulch_store", entry.sides.value, null,
                            if (entry.fromDiscard) "from discard" else "from hand", null, null)
                    }
                    is GameEntry.DieRolled -> {
                        val s0 = seat(entry.playerId)
                        if (entry.reason == RollReason.DRAW) {
                            openingDraw[s0]?.add(entry.sides to entry.value)
                            if (info()?.battle == true) battleDice.last { it.seat == s0 + 1 }.drawn += entry.sides to entry.value
                        }
                    }
                    is GameEntry.OpeningDrawCompleted -> {
                        val s0 = seat(entry.playerId)
                        val drawn = openingDraw[s0]
                        if (entry.phase == ChroniclePhase.BATTLE && drawn != null) {
                            openings += BattleOpening(s0 + 1, players[s0].name, battle, round, drawn.toList(), entry.count)
                            openingDraw[s0] = null
                        }
                    }
                    is GameEntry.Refresh -> roundOf(p(entry.playerId)).refreshes++
                    is GameEntry.SunlightTokenChanged -> {
                        val r = roundOf(p(entry.playerId))
                        if (entry.change == SunlightTokenChange.GAINED) r.sunlightGained++ else r.sunlightSpent++
                    }
                    is GameEntry.Doom -> entry.dice.forEach {
                        val pl = p(it.playerId)
                        roundOf(pl).doomLost++
                        dice += DiceEvent(pl.seat, pl.name, round, phaseNow(), "doom", it.sides.value, null,
                            if (it.returnedToGraftBed) "returned to Graft bed" else "out", null, null)
                    }
                    is GameEntry.StrikeResolved -> {
                        entry.winnerIds.forEach { id -> roundOf(p(id)).let { it.strikesWon++; it.strikeVp += entry.vpPerWinner } }
                        if (info()?.battle == true) entry.totals.forEach { t ->
                            battleDice.last { it.seat == seat(t.playerId) + 1 }.strikes += StrikeTotal(t.diceTotal, t.critterTotal, t.total)
                        }
                    }
                    is GameEntry.RoundCompleted -> {
                        players.indices.forEach { closePending(it, "no Graft before the round ended") }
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
                                supply = snap.supplyDice.map { it.value }.sorted(),
                                discard = snap.discardDice.map { it.value }.sorted(),
                                mulch = snap.mulchDice.filterNotNull().map { it.value }.sorted(),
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
            players.indices.forEach { closePending(it, "no Graft before the game ended") }
            // Every first crossing must have exactly one award, in the same round.
            players.forEachIndexed { s0, pl ->
                firstCrossing[s0].forEach { (milestone, crossedIn) ->
                    val awarded = awardRecords.firstOrNull { it.seat == pl.seat && it.milestone == milestone && it.status != "duplicate" }
                    if (awarded == null) awardRecords += AwardRecord(pl.seat, pl.name, crossedIn, "", milestone, -1, -1,
                        status = "missing", note = "a Graft reached $milestone with no award")
                    else if (awarded.round != crossedIn) mismatches += "seat ${pl.seat}: award $milestone in round ${awarded.round}, first crossing in round $crossedIn"
                }
            }
            val events = popEvents.map { e ->
                e.awardIndex?.let { e.copy(creatureSize = awardRecords[it].sizeAfter) } ?: e
            }
            return GameObservation(players, rounds, events, purchases, activations, mismatches, awardRecords, openings, dice, battleDice)
        }
    }

    data class PlantInfo(val type: String, val title: String, val cost: Int?)

    data class RoundInfo(val round: Int, val battle: Boolean, val battleNumber: Int?, val card: String)

    data class Snapshot(
        val vp: Int, val roots: Int, val vines: Int, val flowers: Int, val dice: List<Int>, val mulchDice: Int,
        val bees: Int, val worms: Int, val water: Int, val wisps: Int,
        val supply: List<Int> = emptyList(), val discard: List<Int> = emptyList(), val mulch: List<Int> = emptyList()
    ) {
        val plants: Int get() = roots + vines + flowers

        /**
         * The sides the next [count] draws would take if nothing changed first: the lowest die in Supply each time,
         * Discard moved to Supply only once Supply is empty. Stored Mulch dice are never drawn.
         */
        fun nextDraw(count: Int): List<Int> {
            val first = supply.take(count)
            return if (first.size >= count) first else first + discard.take(count - first.size)
        }
    }

    /**
     * One Growth Pop award matched to the Graft that earned it. [sizeAfter] is the Creature size immediately after
     * that Graft; null when [status] is not `resolved`.
     */
    data class AwardRecord(
        val seat: Int, val player: String, val round: Int, val phase: String, val milestone: Int,
        val awardSequence: Long, val entryIndex: Int,
        val graftSequence: Long? = null, val plant: String? = null,
        val sizeBefore: Int? = null, val sizeAfter: Int? = null, val entriesBetween: Int? = null,
        val order: String = "", val status: String = "pending", val note: String = ""
    )

    /** The dice a player drew to open a Battle, in draw order, and the count the opening entry declared. */
    data class BattleOpening(
        val seat: Int, val player: String, val battle: Int, val round: Int, val drawn: List<Pair<Int, Int>>, val declared: Int
    )

    /**
     * Every die a player drew in one Battle round, in draw order (the opening draw first, then Main and effect draws; a
     * reroll is not a draw), and the player's total in each Strike resolved. A die drawn, discarded and drawn again counts twice.
     */
    class BattleDice(val seat: Int, val player: String, val battle: Int, val round: Int) {
        val drawn = mutableListOf<Pair<Int, Int>>()
        val strikes = mutableListOf<StrikeTotal>()
    }

    data class StrikeTotal(val dice: Int, val critters: Int, val total: Int)

    /** A change to a player's dice: buy, upgrade, gain, doom, trash (not by Doom) or mulch_store. */
    data class DiceEvent(
        val seat: Int, val player: String, val round: Int, val phase: String, val kind: String, val sides: Int,
        val to: Int?, val detail: String, val cost: Int?, val paid: Int?
    )

    data class Final(val totalVp: Int, val existingVp: Int, val plantVp: Int, val wispVp: Int, val plants: Int)

    data class GrowthPopEvent(
        val seat: Int, val player: String, val round: Int, val phase: String, val kind: String, val milestone: Int,
        val plant: String?, val plantType: String?, val creatureSize: Int?, val belowMilestone: Boolean,
        val awardIndex: Int? = null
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
        /** Resolved effects whose name grants VP, as "source EFFECT"; the VP actually gained is not recorded per effect. */
        val vpEffects = mutableListOf<String>()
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
