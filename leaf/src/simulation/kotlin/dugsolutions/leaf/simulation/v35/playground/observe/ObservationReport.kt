package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.simulation.v35.playground.observe.GameObservation.PlayerObservation
import java.io.File

/**
 * Writes the observational diagnostics of a [ChallengeObserver.Result]: per-game, per-round and per-event CSV files,
 * player and matchup summaries, measurement definitions and a report of measured tables (Playground PG-07a).
 *
 * Every average states its denominator. A milestone never reached has no round: it is counted as never reached and
 * left out of timing averages. The two players of a game share its seeds, so they are not independent observations;
 * game-level comparisons count games, not player-games.
 */
class ObservationReport(private val result: ChallengeObserver.Result) {
    companion object {
        val DIE_SIZES = listOf(4, 6, 8, 10, 12, 20)

        fun csv(rows: List<Map<String, Any?>>): String {
            if (rows.isEmpty()) return ""
            val header = rows.flatMap { it.keys }.distinct()
            fun cell(v: Any?): String {
                val s = when (v) {
                    null -> ""
                    is Double -> if (v.isNaN()) "" else "%.4f".format(v).trimEnd('0').trimEnd('.')
                    else -> v.toString()
                }
                return if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
            }
            return (listOf(header.joinToString(",")) + rows.map { r -> header.joinToString(",") { cell(r[it]) } })
                .joinToString("\n", postfix = "\n")
        }

        fun mean(xs: Collection<Number>): Double = if (xs.isEmpty()) Double.NaN else xs.sumOf { it.toDouble() } / xs.size
        fun f1(x: Double) = if (x.isNaN()) "n/a" else "%.1f".format(x)
        fun f2(x: Double) = if (x.isNaN()) "n/a" else "%.2f".format(x)
        fun pct(n: Int, d: Int) = if (d == 0) "n/a" else "%.0f%% (%d/%d)".format(100.0 * n / d, n, d)
        fun range(xs: Collection<Int>) = if (xs.isEmpty()) "n/a" else "${xs.minOrNull()}–${xs.maxOrNull()}"
    }

    /** One player in one game, with the game context needed for every table. */
    inner class PG(val o: ChallengeObserver.Observed, val p: PlayerObservation) {
        val opp: PlayerObservation get() = o.observation.players.first { it !== p }
        val game get() = o.game.index
        val name get() = p.name
        val family get() = result.families[p.name] ?: "?"
        val finalVp get() = p.final?.totalVp ?: 0
        val margin get() = finalVp - (opp.final?.totalVp ?: 0)
        val battleRounds get() = o.observation.rounds.filter { it.battle }.map { it.round }
        fun battleRound(b: Int) = battleRounds.getOrNull(b - 1)
        fun award(m: Int): Int? = p.awards[m]
        /** Reached milestone [m] before Battle [b]: awarded in a round before that Battle round. */
        fun reachedBefore(m: Int, b: Int): Boolean? = battleRound(b)?.let { br -> award(m)?.let { it < br } ?: false }
        val uses get() = o.observation.growthPopEvents.filter { it.seat == p.seat && it.kind == "use" }
        val rounds get() = p.rounds
        val plantBuys get() = o.observation.purchases.filter { it.seat == p.seat && it.kind == "PLANT" }
        val dieBuys get() = o.observation.purchases.filter { it.seat == p.seat && it.kind == "DIE" }
        val acts get() = o.observation.activations.filter { it.seat == p.seat }
        fun sum(f: (GameObservation.RoundObservation) -> Int) = rounds.sumOf(f)
        fun supports(suffix: String) = rounds.sumOf { r -> r.supports.filterKeys { it.endsWith(suffix) }.values.sum() }
        fun before(b: Int) = p.beforeBattle(b)
        fun battleVp(b: Int): Int? {
            val br = battleRound(b) ?: return null
            val after = p.roundsByNumber[br]?.snapshot?.vp ?: return null
            val before = p.roundsByNumber[br - 1]?.snapshot?.vp ?: return null
            return after - before
        }
        val finalSnapshot get() = rounds.lastOrNull { it.snapshot != null }?.snapshot
        val popRoundsOwned get() = sum { it.popsOwnedDuring }
        val popRoundsUsed get() = sum { it.popsUsed.distinct().size }
        fun phasePopRounds(battle: Boolean) = rounds.filter { it.battle == battle }.let { rs ->
            rs.sumOf { it.popsOwnedDuring } to rs.sumOf { it.popsUsed.distinct().size }
        }
        val cultivationLegalPopRounds get() = rounds.filter { !it.battle }.sumOf { r -> r.popsLegalInCultivation.size }
    }

    val pgs: List<PG> = result.observed.flatMap { o -> o.observation.players.map { PG(o, it) } }
    val players: List<String> = pgs.map { it.name }.distinct().sorted()

    fun gamePlayerRows(): List<Map<String, Any?>> = pgs.sortedWith(compareBy({ it.game }, { it.p.seat })).map { g ->
        val p = g.p
        val fin = g.finalSnapshot
        linkedMapOf<String, Any?>(
            "game" to g.game, "matchup" to g.o.game.matchup, "pair" to g.o.game.pair, "order" to g.o.game.order,
            "seat" to p.seat, "player" to p.name, "family" to g.family, "opponent" to g.opp.name,
            "mechanical_seed" to g.o.game.mechanicalSeed, "strategy_seed" to g.o.game.strategySeed,
            "won" to p.won, "win_share" to p.winShare, "final_vp" to g.finalVp, "opponent_vp" to g.opp.final?.totalVp,
            "margin" to g.margin, "plant_vp" to p.final?.plantVp, "existing_vp" to p.final?.existingVp,
            "wisp_vp" to p.final?.wispVp, "final_plants" to p.final?.plants, "max_creature" to p.maxCreature,
            "rounds" to p.roundsCompleted,
            "first_round_5" to g.award(5), "first_round_8" to g.award(8),
            "reached_5_before_b1" to g.reachedBefore(5, 1), "reached_5_before_b2" to g.reachedBefore(5, 2),
            "reached_5_before_b3" to g.reachedBefore(5, 3), "reached_8_before_b2" to g.reachedBefore(8, 2),
            "reached_8_before_b3" to g.reachedBefore(8, 3),
            "pop_awards" to p.awards.size, "pop_uses" to g.uses.size,
            "pop_uses_cultivation" to g.uses.count { it.phase == "CULTIVATION" },
            "pop_uses_battle" to g.uses.count { it.phase == "BATTLE" },
            "pop_uses_m5" to g.uses.count { it.milestone == 5 }, "pop_uses_m8" to g.uses.count { it.milestone == 8 },
            "pop_uses_below_milestone" to g.uses.count { it.belowMilestone },
            "pop_rounds_owned" to g.popRoundsOwned, "pop_rounds_used" to g.popRoundsUsed,
            "pop_rounds_unused" to g.popRoundsOwned - g.popRoundsUsed,
            "cultivation_pop_rounds_owned" to g.phasePopRounds(false).first,
            "cultivation_pop_rounds_used" to g.phasePopRounds(false).second,
            "cultivation_pop_rounds_legal" to g.cultivationLegalPopRounds,
            "battle_pop_rounds_owned" to g.phasePopRounds(true).first,
            "battle_pop_rounds_used" to g.phasePopRounds(true).second,
            "distinct_plants_popped" to g.uses.mapNotNull { it.plant }.distinct().size,
            "plant_purchases" to g.plantBuys.size,
            "roots_bought" to g.plantBuys.count { it.type == "Root" }, "vines_bought" to g.plantBuys.count { it.type == "Vine" },
            "flowers_bought" to g.plantBuys.count { it.type == "Flower" },
            "roots_cost5" to g.plantBuys.count { it.type == "Root" && it.cost == 5 },
            "roots_cost7" to g.plantBuys.count { it.type == "Root" && it.cost == 7 },
            "roots_cost9" to g.plantBuys.count { it.type == "Root" && it.cost == 9 },
            "inexpensive_roots" to g.plantBuys.count { it.type == "Root" && it.cost <= 7 },
            "plant_spend" to g.plantBuys.sumOf { it.cost },
            "multi_plant_buys" to g.rounds.count { r -> r.purchases.count { it.kind == "PLANT" } >= 2 },
            "die_purchases" to g.dieBuys.size, "die_spend" to g.dieBuys.sumOf { it.cost },
            "upgrades" to g.sum { it.upgrades }, "dice_gained" to g.sum { it.diceGained },
            "dice_trashed" to g.sum { it.diceTrashed }, "doom_lost" to g.sum { it.doomLost },
            "snipped_taken" to g.sum { it.snipped }, "flipped_taken" to g.sum { it.flipped },
            "activations_total" to g.acts.size, "activations_main" to g.acts.count { it.source == "main" },
            "activations_growth_pop" to g.acts.count { it.source == "growth_pop" },
            "activations_chained" to g.acts.count { it.source == "chained" },
            "activations_other" to g.acts.count { it.source.startsWith("other") },
            "refreshes" to g.sum { it.refreshes }, "water_refresh" to g.supports("_water_refresh"),
            "water_reroll" to g.supports("_water_reroll"), "mulch_used" to g.supports("_mulch"),
            "mulch_stored" to g.sum { it.mulchStored }, "sunlight_gained" to g.sum { it.sunlightGained },
            "sunlight_spent" to g.sum { it.sunlightSpent }, "wisp_supports" to g.supports("_wisp"),
            "strikes_won" to g.sum { it.strikesWon }, "strike_vp" to g.sum { it.strikeVp },
            "final_dice" to fin?.dice?.size, "final_water" to fin?.water
        ).also { row ->
            DIE_SIZES.forEach { s -> row["final_d$s"] = fin?.dice?.count { it == s } }
            (1..3).forEach { b ->
                val snap = g.before(b)
                row["plants_before_b$b"] = snap?.plants
                row["dice_before_b$b"] = snap?.dice?.size
                row["mean_die_before_b$b"] = snap?.dice?.takeIf { it.isNotEmpty() }?.average()
                row["pops_owned_before_b$b"] = g.battleRound(b)?.let { br -> p.awards.values.count { it < br } }
                row["vp_before_b$b"] = snap?.vp
                row["battle_vp_b$b"] = g.battleVp(b)
            }
        }
    }

    fun roundRows(): List<Map<String, Any?>> = pgs.sortedWith(compareBy({ it.game }, { it.p.seat })).flatMap { g ->
        var previousVp = 0
        g.rounds.map { r ->
            val snap = r.snapshot
            val row = linkedMapOf<String, Any?>(
                "game" to g.game, "seat" to g.p.seat, "player" to g.name, "round" to r.round,
                "round_type" to if (r.battle) "BATTLE" else "CULTIVATION", "battle_number" to r.battleNumber,
                "card" to g.o.observation.rounds.firstOrNull { it.round == r.round }?.card,
                "vp" to snap?.vp, "vp_gained" to snap?.vp?.minus(previousVp),
                "plants" to snap?.plants, "roots" to snap?.roots, "vines" to snap?.vines, "flowers" to snap?.flowers,
                "dice" to snap?.dice?.size, "dice_sides" to snap?.dice?.joinToString(" ") { "d$it" },
                "mean_die" to snap?.dice?.takeIf { it.isNotEmpty() }?.average(), "mulch_dice" to snap?.mulchDice,
                "water" to snap?.water, "bees" to snap?.bees, "worms" to snap?.worms, "wisps" to snap?.wisps,
                "pops_owned_start" to r.popsOwnedAtStart, "pops_awarded" to r.popsAwarded.joinToString(" "),
                "pops_used" to r.popsUsed.joinToString(" "), "pops_unused" to r.popsUnused,
                "pops_legal_cultivation" to r.popsLegalInCultivation.sorted().joinToString(" "),
                "plant_purchases" to r.purchases.count { it.kind == "PLANT" },
                "plant_spend" to r.purchases.filter { it.kind == "PLANT" }.sumOf { it.cost },
                "die_purchases" to r.purchases.count { it.kind == "DIE" },
                "activations_main" to (r.activations["main"] ?: 0), "activations_growth_pop" to (r.activations["growth_pop"] ?: 0),
                "activations_chained" to (r.activations["chained"] ?: 0), "activations_other" to (r.activations["other"] ?: 0),
                "supports" to r.supports.entries.joinToString(" ") { "${it.key}=${it.value}" },
                "strikes_won" to r.strikesWon, "strike_vp" to r.strikeVp, "doom_lost" to r.doomLost,
                "snipped" to r.snipped, "flipped" to r.flipped, "refreshes" to r.refreshes, "upgrades" to r.upgrades,
                "support_limit_lifted" to r.supportLimitLifted
            )
            snap?.let { previousVp = it.vp }
            row
        }
    }

    fun battleRows(): List<Map<String, Any?>> = pgs.sortedWith(compareBy({ it.game }, { it.p.seat })).flatMap { g ->
        g.rounds.filter { it.battle }.map { r ->
            val b = r.battleNumber!!
            val snap = g.before(b)
            linkedMapOf(
                "game" to g.game, "matchup" to g.o.game.matchup, "seat" to g.p.seat, "player" to g.name,
                "opponent" to g.opp.name, "battle" to b, "round" to r.round,
                "card" to g.o.observation.rounds.firstOrNull { it.round == r.round }?.card,
                "support_limit_lifted" to r.supportLimitLifted, "vp_before" to snap?.vp, "vp_after" to r.snapshot?.vp,
                "vp_gained" to g.battleVp(b), "strikes_won" to r.strikesWon, "strike_vp" to r.strikeVp,
                "snipped" to r.snipped, "flipped" to r.flipped, "pop_uses" to r.battlePopUses,
                "pops_owned" to r.popsOwnedDuring, "other_supports" to r.otherBattleSupports,
                "supports" to r.supports.filterKeys { it.startsWith("battle_") }.entries.joinToString(" ") { "${it.key.removePrefix("battle_")}=${it.value}" },
                "plants_before" to snap?.plants, "dice_before" to snap?.dice?.size,
                "mean_die_before" to snap?.dice?.takeIf { it.isNotEmpty() }?.average(), "doom_lost" to r.doomLost
            )
        }
    }

    fun eventRows(): Triple<List<Map<String, Any?>>, List<Map<String, Any?>>, List<Map<String, Any?>>> {
        val pops = result.observed.flatMap { o -> o.observation.growthPopEvents.map { e ->
            linkedMapOf<String, Any?>("game" to o.game.index, "matchup" to o.game.matchup, "seat" to e.seat, "player" to e.player,
                "round" to e.round, "phase" to e.phase, "event" to e.kind, "milestone" to e.milestone, "plant" to e.plant,
                "plant_type" to e.plantType, "creature_size" to e.creatureSize, "below_milestone" to e.belowMilestone)
        } }
        val buys = result.observed.flatMap { o -> o.observation.purchases.map { e ->
            linkedMapOf<String, Any?>("game" to o.game.index, "matchup" to o.game.matchup, "seat" to e.seat, "player" to e.player,
                "round" to e.round, "kind" to e.kind, "item" to e.item, "title" to e.title, "type" to e.type,
                "cost" to e.cost, "paid" to e.paid, "index_in_round" to e.indexInRound)
        } }
        val acts = result.observed.flatMap { o -> o.observation.activations.map { e ->
            linkedMapOf<String, Any?>("game" to o.game.index, "matchup" to o.game.matchup, "seat" to e.seat, "player" to e.player,
                "round" to e.round, "phase" to e.phase, "plant" to e.plant, "plant_type" to e.plantType, "source" to e.source)
        } }
        return Triple(pops, buys, acts)
    }

    fun verificationRows(): List<Map<String, Any?>> = result.verifications.sortedBy { it.game.index }.map { v ->
        val (one, two) = v.replayed?.players?.sortedBy { it.seat }?.let { it[0] to it[1] } ?: (null to null)
        linkedMapOf("game" to v.game.index, "matchup" to v.game.matchup, "pair" to v.game.pair, "order" to v.game.order,
            "seat1" to v.game.seat1, "seat2" to v.game.seat2, "mechanical_seed" to v.game.mechanicalSeed,
            "strategy_seed" to v.game.strategySeed,
            "recorded_seat1_vp" to v.recorded?.get("seat1_vp"), "replayed_seat1_vp" to one?.totalVp,
            "recorded_seat2_vp" to v.recorded?.get("seat2_vp"), "replayed_seat2_vp" to two?.totalVp,
            "recorded_winner" to v.recorded?.get("winner"),
            "replayed_winner" to v.replayed?.let { s -> if (s.winnerIds.size > 1) "tie" else if (one?.won == true) "seat1" else "seat2" },
            "recorded_rounds" to v.recorded?.get("rounds"), "replayed_rounds" to v.replayed?.roundsCompleted,
            "status" to v.status, "detail" to v.detail)
    }

    private fun summaryFor(list: List<PG>): Map<String, Any?> {
        val n = list.size
        fun reached(m: Int) = list.mapNotNull { it.award(m) }
        val r5 = reached(5); val r8 = reached(8)
        val row = linkedMapOf<String, Any?>(
            "player_games" to n, "wins" to list.count { it.p.won && it.p.winShare == 1.0 },
            "ties" to list.count { it.p.won && it.p.winShare < 1.0 }, "win_share" to mean(list.map { it.p.winShare }),
            "mean_final_vp" to mean(list.map { it.finalVp }), "mean_margin" to mean(list.map { it.margin }),
            "reached_5" to r5.size, "never_5" to n - r5.size, "mean_round_5" to mean(r5),
            "min_round_5" to r5.minOrNull(), "max_round_5" to r5.maxOrNull(),
            "reached_8" to r8.size, "never_8" to n - r8.size, "mean_round_8" to mean(r8),
            "min_round_8" to r8.minOrNull(), "max_round_8" to r8.maxOrNull(),
            "pct_5_before_b1" to mean(list.map { if (it.reachedBefore(5, 1) == true) 1 else 0 }),
            "pct_5_before_b2" to mean(list.map { if (it.reachedBefore(5, 2) == true) 1 else 0 }),
            "pct_5_before_b3" to mean(list.map { if (it.reachedBefore(5, 3) == true) 1 else 0 }),
            "pct_8_before_b2" to mean(list.map { if (it.reachedBefore(8, 2) == true) 1 else 0 }),
            "pct_8_before_b3" to mean(list.map { if (it.reachedBefore(8, 3) == true) 1 else 0 }),
            "mean_pop_uses" to mean(list.map { it.uses.size }),
            "mean_pop_uses_cultivation" to mean(list.map { g -> g.uses.count { it.phase == "CULTIVATION" } }),
            "mean_pop_uses_battle" to mean(list.map { g -> g.uses.count { it.phase == "BATTLE" } }),
            "cultivation_pop_round_use" to list.sumOf { it.phasePopRounds(false).second }.toDouble() /
                list.sumOf { it.phasePopRounds(false).first }.coerceAtLeast(1),
            "battle_pop_round_use" to list.sumOf { it.phasePopRounds(true).second }.toDouble() /
                list.sumOf { it.phasePopRounds(true).first }.coerceAtLeast(1),
            "mean_roots_bought" to mean(list.map { g -> g.plantBuys.count { it.type == "Root" } }),
            "mean_vines_bought" to mean(list.map { g -> g.plantBuys.count { it.type == "Vine" } }),
            "mean_flowers_bought" to mean(list.map { g -> g.plantBuys.count { it.type == "Flower" } }),
            "mean_inexpensive_roots" to mean(list.map { g -> g.plantBuys.count { it.type == "Root" && it.cost <= 7 } }),
            "mean_plant_spend" to mean(list.map { g -> g.plantBuys.sumOf { it.cost } }),
            "mean_die_purchases" to mean(list.map { it.dieBuys.size }),
            "mean_die_spend" to mean(list.map { g -> g.dieBuys.sumOf { it.cost } }),
            "mean_doom_lost" to mean(list.map { g -> g.sum { it.doomLost } }),
            "mean_strike_vp" to mean(list.map { g -> g.sum { it.strikeVp } }),
            "mean_plant_vp" to mean(list.mapNotNull { it.p.final?.plantVp })
        )
        (1..3).forEach { b ->
            row["mean_plants_before_b$b"] = mean(list.mapNotNull { it.before(b)?.plants })
            row["mean_dice_before_b$b"] = mean(list.mapNotNull { it.before(b)?.dice?.size })
            row["mean_die_size_before_b$b"] = mean(list.mapNotNull { it.before(b)?.dice?.takeIf { d -> d.isNotEmpty() }?.average() })
            row["mean_battle_vp_b$b"] = mean(list.mapNotNull { it.battleVp(b) })
            DIE_SIZES.forEach { s -> row["mean_d${s}_before_b$b"] = mean(list.mapNotNull { g -> g.before(b)?.dice?.count { it == s } }) }
        }
        val maxRound = list.maxOfOrNull { it.rounds.size } ?: 0
        (1..maxRound).forEach { r -> row["mean_vp_round_$r"] = mean(list.mapNotNull { it.p.roundsByNumber[r]?.snapshot?.vp }) }
        return row
    }

    fun playerSummary(): List<Map<String, Any?>> = players.map { name ->
        linkedMapOf<String, Any?>("player" to name, "family" to result.families[name]) + summaryFor(pgs.filter { it.name == name })
    }

    fun matchupSummary(): List<Map<String, Any?>> = pgs.groupBy { it.o.game.matchup to it.name }.toSortedMap(compareBy({ it.first }, { it.second }))
        .map { (key, list) -> linkedMapOf<String, Any?>("matchup" to key.first, "player" to key.second,
            "opponent" to list.first().opp.name) + summaryFor(list) }

    fun write(dir: File) {
        dir.mkdirs()
        val (pops, buys, acts) = eventRows()
        File(dir, "game-player-results.csv").writeText(csv(gamePlayerRows()))
        File(dir, "round-player-results.csv").writeText(csv(roundRows()))
        File(dir, "growth-pop-events.csv").writeText(csv(pops))
        File(dir, "plant-purchases.csv").writeText(csv(buys.filter { it["kind"] == "PLANT" }))
        File(dir, "die-purchases.csv").writeText(csv(buys.filter { it["kind"] == "DIE" }))
        File(dir, "plant-activations.csv").writeText(csv(acts))
        File(dir, "battle-summary.csv").writeText(csv(battleRows()))
        File(dir, "replay-verification.csv").writeText(csv(verificationRows()))
        File(dir, "player-summary.csv").writeText(csv(playerSummary()))
        File(dir, "matchup-summary.csv").writeText(csv(matchupSummary()))
        File(dir, "measurement-definitions.md").writeText(DEFINITIONS)
        File(dir, "measured-tables.md").writeText(ObservationTables(this, result).render())
    }

    val DEFINITIONS = """
# Measurement definitions (PG-07a observational diagnostics)

Source: each recorded challenge game replayed with the recorded roster, schedule and seeds, verified against its recorded result, then read from the finished game's structured chronicle (`GameEntry` values). Observation happens after the game; nothing is added to play.

## Boundaries and attribution
- **Round.** Events belong to the most recently revealed round. Standard Full: Cultivation 1–3, Battle 4, Cultivation 5–6, Battle 7, Cultivation 8–9, Battle 10.
- **Round state** is the `RoundCompleted` snapshot, after that round's cleanup.
- **Before Battle b** is the snapshot of the round immediately before that Battle round, i.e. rounds 3, 6 and 9.
- **Battle VP b** is the VP in the Battle round's snapshot minus that in the round before.
- **Seat** 1 or 2 is the game's player order. Events are attributed by the player id they name.

## Plant Creature
- **Plants** are grafted Plant cards in the round snapshot, by type.
- **Creature size during a round** is a running count: +1 per Graft, −1 per Snip. It is checked against every round snapshot; a disagreement is listed in `replay-verification.csv` notes and the snapshot value is used.
- **Max creature** is the largest running count.
- **Ready, Spent and Dormant Plants: not available.** The chronicle does not record Plant states.

## Growth Pops
- **Award.** A Growth Pop entry without a target, recorded when 5 or 8 grafted Plants is first reached.
- **First round 5 / 8** is the round of that award. Unreached milestones have no round; they are counted as never reached.
- **Reached before Battle b:** awarded in a round before the Battle round.
- **Owned:** from its award to game end; a shrinking Creature does not remove it.
- **Available:** owned and not yet used this round. Each Pop is used at most once per round; uses reset at round cleanup.
- **Use.** A Growth Pop entry with a target, recorded after the activation it paid for. **Below milestone:** the creature size at the use is below that Pop's milestone, which happens after a Snip.
- **Pop-rounds owned** for a round: Pops owned at its start plus Pops awarded during it. **Pop-rounds used:** distinct milestones used in it. **Unused** is the difference. An unused Pop-round is not necessarily a missed opportunity.
- **Legal opportunity** is observed in Cultivation only: a milestone counts as legal in a round if any Cultivation Support decision that round listed it. Battle legal offers are not recorded, so Battle has no legal-opportunity measure.
- **Support consumed by a Pop.** In Battle a Pop use is a Battle Support action (`battle_growth_pop`). This shows a Support was spent, not that another useful Support was displaced.
- **Support limit lifted** if the player resolved `IGNORE_SUPPORT_LIMIT_THIS_ROUND` (Swish) that round; otherwise the normal limit of 2 Support Actions per Strike applied.

## Activations
- **Plant activation:** each resolved Plant effect (`EffectResolved`, source PLANT). Its source is its direct parent in the chronicle:
  - `main`: a Main Action Activate Plant;
  - `growth_pop`: a Growth Pop Support;
  - `chained`: inside another Plant's effect, e.g. a Vine activating a Root;
  - `other`: anything else, with the parent's type named.
- **Refreshes:** Refresh entries. **Water refresh / reroll:** Support actions of those kinds.

## Purchases and dice
- **Purchases:** Purchase entries, with printed cost and amount paid. **Inexpensive Root:** a Root with printed cost 5 or 7; costs 5, 7 and 9 are also reported separately.
- **Multi-Plant buy:** a round with two or more Plant purchases by the player.
- **Dice owned** at a boundary: supply + discard + stored Mulch dice in the snapshot. Hand and grid are empty after cleanup, so no die is counted twice. **Mean die size** is the average number of sides.
- **Doom lost:** dice named in Doom entries for the player. Upgrades, Dice gained (non-Buy effects) and Trash entries are counted as recorded.
- **Mulch used:** Mulch Support actions. **Mulch stored:** Mulch-stored entries.
- **Water held** is in the snapshot. **Water acquired: not measured;** only uses (Supports) and holdings are.
- **Sunlight:** gained and spent token entries.

## Results
- **Win share:** 1 for a win, split equally on a tie, 0 for a loss. **Margin:** own final VP minus the opponent's.
- **Strike VP:** VP per winner of each Strike the player won (from Strike results).
- **Pairing.** The two players of a game share its seeds, and each seed pair is played in both seat orders. Game-level comparisons count games, not player-games. Player-level averages pool games from different matchups and are labelled with their denominators.
""".trimStart()
}
