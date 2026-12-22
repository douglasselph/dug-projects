package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.simulation.v35.playground.observe.ObservationReport.Companion.csv
import dugsolutions.leaf.simulation.v35.playground.observe.ObservationReport.Companion.f1
import dugsolutions.leaf.simulation.v35.playground.observe.ObservationReport.Companion.f2
import dugsolutions.leaf.simulation.v35.playground.observe.ObservationReport.Companion.mean
import dugsolutions.leaf.simulation.v35.playground.observe.ObservationReport.Companion.pct
import java.io.File

/**
 * Opening measurements and corrections (Playground PG-07b.1): Growth Pop awards matched to the Grafts that earned them,
 * Strike VP reconciled with Battle VP and the game summary, and each player's opening (purchases, upgrades, dice by
 * location, what the next draw would take, the actual Battle opening draws) through the first Pop and the Battles.
 *
 * First-Pop timing is one of: `early` (awarded before the Battle 1 round), `between` (from the Battle 1 round to before
 * the Battle 2 round), `later` (from the Battle 2 round on) or `never`.
 */
class OpeningReport(private val result: ChallengeObserver.Result) {
    companion object {
        val TIMINGS = listOf("early", "between", "later", "never")

        fun dice(xs: List<Int>) = xs.joinToString(" ") { "d$it" }
        fun averageRoll(sides: List<Int>) = mean(sides.map { (it + 1) / 2.0 })
        fun rolls(xs: List<Pair<Int, Int>>) = xs.joinToString(" ") { "d${it.first}=${it.second}" }
    }

    private val base = ObservationReport(result)
    val pgs = base.pgs

    fun timing(g: ObservationReport.PG, milestone: Int): String {
        val round = g.award(milestone) ?: return "never"
        val b1 = g.battleRound(1) ?: return "never"
        val b2 = g.battleRound(2) ?: return "never"
        return when {
            round < b1 -> "early"
            round < b2 -> "between"
            else -> "later"
        }
    }

    private fun awardsOf(g: ObservationReport.PG) = g.o.observation.awards.filter { it.seat == g.p.seat }
    private fun diceOf(g: ObservationReport.PG) = g.o.observation.diceEvents.filter { it.seat == g.p.seat }
    private fun openingOf(g: ObservationReport.PG, battle: Int) =
        g.o.observation.battleOpenings.firstOrNull { it.seat == g.p.seat && it.battle == battle }
    private fun strikeVp(g: ObservationReport.PG, battle: Int) = g.p.battleRound(battle)?.strikeVp
    private fun summaryOf(g: ObservationReport.PG) = g.o.summary.players.first { it.seat == g.p.seat - 1 }
    private fun beforeRound(g: ObservationReport.PG, battle: Int) = g.battleRound(battle) ?: Int.MAX_VALUE

    fun awardRows(): List<Map<String, Any?>> = result.observed.flatMap { o ->
        o.observation.awards.map { a ->
            linkedMapOf<String, Any?>("game" to o.game.index, "matchup" to o.game.matchup, "seat" to a.seat,
                "player" to a.player, "milestone" to a.milestone, "round" to a.round, "phase" to a.phase,
                "award_sequence" to a.awardSequence, "graft_sequence" to a.graftSequence, "plant_grafted" to a.plant,
                "size_before_graft" to a.sizeBefore, "size_after_graft" to a.sizeAfter,
                "entries_between" to a.entriesBetween, "order" to a.order, "status" to a.status, "note" to a.note)
        }
    }

    fun strikeRows(): List<Map<String, Any?>> = pgs.sortedWith(compareBy({ it.game }, { it.p.seat })).flatMap { g ->
        (1..3).map { b ->
            val strike = strikeVp(g, b)
            val battleVp = g.battleVp(b)
            linkedMapOf<String, Any?>("game" to g.game, "matchup" to g.o.game.matchup, "seat" to g.p.seat,
                "player" to g.name, "opponent" to g.opp.name, "battle" to b, "round" to g.battleRound(b),
                "strikes_won" to g.p.battleRound(b)?.strikesWon, "strike_vp" to strike, "battle_round_vp_gain" to battleVp,
                "other_vp_in_battle_round" to if (strike != null && battleVp != null) battleVp - strike else null,
                "vp_effects_in_round" to g.p.battleRound(b)?.vpEffects?.groupingBy { it }?.eachCount()?.entries?.joinToString("; ") { "${it.key} x${it.value}" })
        }
    }

    fun playerRows(): List<Map<String, Any?>> = pgs.sortedWith(compareBy({ it.game }, { it.p.seat })).map { g ->
        val b1 = beforeRound(g, 1)
        val b2 = beforeRound(g, 2)
        val opening = g.plantBuys.filter { it.round < b1 }
        val openingDice = g.dieBuys.filter { it.round < b1 }
        val events = diceOf(g)
        val first = awardsOf(g).firstOrNull { it.milestone == 5 && it.status != "duplicate" }
        val summary = summaryOf(g)
        val row = linkedMapOf<String, Any?>(
            "game" to g.game, "matchup" to g.o.game.matchup, "pair" to g.o.game.pair, "order" to g.o.game.order,
            "seat" to g.p.seat, "player" to g.name, "opponent" to g.opp.name,
            "mechanical_seed" to g.o.game.mechanicalSeed, "strategy_seed" to g.o.game.strategySeed,
            "first_pop_timing" to timing(g, 5), "first_pop_round" to g.award(5),
            "first_pop_size_after_graft" to first?.sizeAfter, "first_pop_status" to (first?.status ?: "never"),
            "second_pop_timing" to timing(g, 8), "second_pop_round" to g.award(8),
            "opponent_first_pop_timing" to timing(pgs.first { it.o === g.o && it.p === g.opp }, 5),
            "opening_plant_buys" to opening.size, "opening_die_buys" to openingDice.size,
            "opening_roots" to opening.count { it.type == "Root" }, "opening_vines" to opening.count { it.type == "Vine" },
            "opening_flowers" to opening.count { it.type == "Flower" },
            "opening_plant_cost" to opening.sumOf { it.cost }, "opening_plant_paid" to opening.sumOf { it.paid },
            "opening_die_cost" to openingDice.sumOf { it.cost }, "opening_die_paid" to openingDice.sumOf { it.paid },
            "opening_upgrades" to events.count { it.kind == "upgrade" && it.round < b1 },
            "opening_dice_gained" to events.count { it.kind == "gain" && it.round < b1 },
            "bought_2plus_dice_before_b1" to (openingDice.size >= 2)
        )
        (1 until minOf(b1, 4)).forEach { r ->
            row["round${r}_purchases"] = (g.plantBuys + g.dieBuys).filter { it.round == r }.sortedBy { it.indexInRound }
                .joinToString(" + ") { "${it.item} ${it.cost}/${it.paid}" }
            row["round${r}_upgrades"] = events.filter { it.kind == "upgrade" && it.round == r }.joinToString(" ") { "d${it.sides}>d${it.to}" }
        }
        (1..3).forEach { b ->
            val snap = g.before(b)
            val open = openingOf(g, b)
            row["supply_before_b$b"] = snap?.supply?.let(::dice)
            row["discard_before_b$b"] = snap?.discard?.let(::dice)
            row["mulch_before_b$b"] = snap?.mulch?.let(::dice)
            row["dice_before_b$b"] = snap?.dice?.size
            ObservationReport.DIE_SIZES.forEach { s -> row["d${s}_before_b$b"] = snap?.dice?.count { it == s } }
            row["next_draw_before_b$b"] = if (snap != null && open != null) dice(snap.nextDraw(open.declared)) else null
            row["opening_draw_b$b"] = open?.let { rolls(it.drawn) }
            row["opening_draw_total_b$b"] = open?.drawn?.sumOf { it.second }
            row["opening_draw_matches_next_draw_b$b"] = if (snap != null && open != null) snap.nextDraw(open.declared) == open.drawn.map { it.first } else null
            row["doom_lost_b$b"] = g.p.battleRound(b)?.doomLost
            row["strike_vp_b$b"] = strikeVp(g, b)
            row["battle_round_vp_b$b"] = g.battleVp(b)
        }
        fun replenish(from: Int, until: Int) = events.count { it.round in from until until && it.kind in setOf("buy", "gain") }
        val b3 = beforeRound(g, 3)
        row["dice_bought_or_gained_b1_to_b2"] = replenish(b1 + 1, b2)
        row["dice_bought_or_gained_b2_to_b3"] = replenish(b2 + 1, b3)
        row["upgrades_b1_to_b2"] = events.count { it.kind == "upgrade" && it.round in (b1 + 1) until b2 }
        row["pop_uses_before_b2"] = g.uses.count { it.round < b2 }
        row["pop_uses"] = g.uses.size
        row["strike_vp"] = g.sum { it.strikeVp }
        row["summary_battle_strike_vp"] = summary.battleStrikeVp
        row["accumulated_vp_last_round"] = g.finalSnapshot?.vp
        row["final_existing_vp"] = g.p.final?.existingVp
        row["final_plant_vp"] = g.p.final?.plantVp
        row["final_wisp_vp"] = g.p.final?.wispVp
        row["final_vp"] = g.finalVp
        row["won"] = g.p.won
        row["win_share"] = g.p.winShare
        row["margin"] = g.margin
        row
    }

    fun openingRows(): List<Map<String, Any?>> = result.observed.flatMap { o ->
        o.observation.battleOpenings.map { b ->
            val pl = o.observation.players[b.seat - 1]
            val snap = pl.beforeBattle(b.battle)
            linkedMapOf<String, Any?>("game" to o.game.index, "seat" to b.seat, "player" to b.player, "battle" to b.battle,
                "round" to b.round, "declared" to b.declared, "drawn" to rolls(b.drawn), "total" to b.drawn.sumOf { it.second },
                "supply_before" to snap?.supply?.let(::dice), "discard_before" to snap?.discard?.let(::dice),
                "mulch_before" to snap?.mulch?.let(::dice), "next_draw_from_snapshot" to snap?.nextDraw(b.declared)?.let(::dice),
                "matches" to (snap?.nextDraw(b.declared) == b.drawn.map { it.first }),
                "count_matches_declared" to (b.drawn.size == b.declared))
        }
    }

    /**
     * Dice owned against dice available and drawn, one row per player and Battle. Owned: Supply, Discard and stored Mulch
     * in the snapshot before the Battle. Available to the opening draw: Supply, plus Discard only when Supply holds fewer
     * dice than the draw. Average roll is the mean of (sides + 1) / 2, so quality is separate from luck.
     */
    fun battleDiceRows(): List<Map<String, Any?>> = result.observed.flatMap { o ->
        o.observation.battleDice.map { b ->
            val snap = o.observation.players[b.seat - 1].beforeBattle(b.battle)
            val open = o.observation.battleOpenings.firstOrNull { it.seat == b.seat && it.battle == b.battle }
            val later = b.drawn.drop(open?.drawn?.size ?: 0)
            val reach = if (snap == null || open == null) null
                else if (snap.supply.size >= open.declared) snap.supply else snap.supply + snap.discard
            linkedMapOf<String, Any?>("game" to o.game.index, "matchup" to o.game.matchup, "pair" to o.game.pair,
                "order" to o.game.order, "seat" to b.seat, "player" to b.player, "battle" to b.battle, "round" to b.round,
                "owned" to snap?.dice?.let(::dice), "owned_count" to snap?.dice?.size, "owned_avg_roll" to snap?.dice?.let(::averageRoll),
                "supply_count" to snap?.supply?.size, "supply_avg_roll" to snap?.supply?.let(::averageRoll),
                "discard_count" to snap?.discard?.size, "discard_avg_roll" to snap?.discard?.let(::averageRoll),
                "mulch_count" to snap?.mulch?.size,
                "available_count" to reach?.size, "available_avg_roll" to reach?.let(::averageRoll),
                "opening_drawn" to open?.let { rolls(it.drawn) }, "opening_count" to open?.drawn?.size,
                "opening_avg_roll" to open?.let { averageRoll(it.drawn.map { d -> d.first }) },
                "opening_total" to open?.drawn?.sumOf { it.second },
                "later_drawn" to rolls(later), "later_count" to later.size, "later_avg_roll" to averageRoll(later.map { it.first }),
                "all_count" to b.drawn.size, "all_avg_roll" to averageRoll(b.drawn.map { it.first }),
                "all_total" to b.drawn.sumOf { it.second },
                "strike_dice_total" to b.strikes.sumOf { it.dice }, "strike_critter_total" to b.strikes.sumOf { it.critters },
                "strike_total" to b.strikes.sumOf { it.total }, "strikes_resolved" to b.strikes.size,
                "strikes_won" to o.observation.players[b.seat - 1].battleRound(b.battle)?.strikesWon,
                "strike_vp" to o.observation.players[b.seat - 1].battleRound(b.battle)?.strikeVp)
        }
    }

    /** The nine Plant stacks of each game's Grove, by type and cost slot. */
    fun groveRows(): List<Map<String, Any?>> = result.observed.filter { it.grove.isNotEmpty() }.map { o ->
        linkedMapOf<String, Any?>("game" to o.game.index, "matchup" to o.game.matchup, "pair" to o.game.pair,
            "order" to o.game.order, "mechanical_seed" to o.game.mechanicalSeed) +
            o.grove.sortedWith(compareBy({ it.type.ordinal }, { it.cost })).associate { "${it.type.match.lowercase()}_${it.cost}" to it.name }
    }

    fun diceRows(): List<Map<String, Any?>> = result.observed.flatMap { o ->
        o.observation.diceEvents.map { e ->
            linkedMapOf<String, Any?>("game" to o.game.index, "seat" to e.seat, "player" to e.player, "round" to e.round,
                "phase" to e.phase, "event" to e.kind, "sides" to e.sides, "to" to e.to, "detail" to e.detail,
                "cost" to e.cost, "paid" to e.paid)
        }
    }

    fun roundDiceRows(): List<Map<String, Any?>> = pgs.sortedWith(compareBy({ it.game }, { it.p.seat })).flatMap { g ->
        g.rounds.mapNotNull { r ->
            val snap = r.snapshot ?: return@mapNotNull null
            linkedMapOf<String, Any?>("game" to g.game, "seat" to g.p.seat, "player" to g.name, "round" to r.round,
                "round_type" to if (r.battle) "BATTLE" else "CULTIVATION", "plants" to snap.plants,
                "supply" to dice(snap.supply), "discard" to dice(snap.discard), "mulch" to dice(snap.mulch),
                "dice_owned" to snap.dice.size, "next_three_draws" to dice(snap.nextDraw(3)), "vp" to snap.vp)
        }
    }

    fun write(dir: File) {
        dir.mkdirs()
        File(dir, "awards.csv").writeText(csv(awardRows()))
        File(dir, "strike-vp-reconciliation.csv").writeText(csv(strikeRows()))
        File(dir, "opening-player-results.csv").writeText(csv(playerRows()))
        File(dir, "battle-openings.csv").writeText(csv(openingRows()))
        File(dir, "battle-dice.csv").writeText(csv(battleDiceRows()))
        File(dir, "groves.csv").writeText(csv(groveRows()))
        File(dir, "dice-events.csv").writeText(csv(diceRows()))
        File(dir, "round-dice.csv").writeText(csv(roundDiceRows()))
        File(dir, "opening-tables.md").writeText(render())
    }

    fun render(): String = buildString {
        appendLine("# PG-07b.1 opening measurements and corrections: measured tables")
        appendLine()
        appendLine("Generated by `bin/playground_challenge observe`. Source games: ${result.observed.size}; player-games: ${pgs.size}. Definitions in measurement-definitions.md and below.")
        appendLine()
        awardsSection()
        strikeSection()
        splitSection()
        openingSection()
        pairSection(6, 7)
        appendLine("## Not observed")
        appendLine()
        appendLine("- Ready, Spent and Dormant Plant states; legal Growth Pop offers in Battle; Water acquired.")
        appendLine("- The hand between draws: inventory is the end-of-round snapshot (Supply, Discard, stored Mulch); what was drawn is the opening draw entries.")
    }

    private fun StringBuilder.awardsSection() {
        val all = pgs.distinctBy { it.o }.flatMap { it.o.observation.awards }
        appendLine("## 1. Growth Pop awards matched to their Grafts")
        appendLine()
        appendLine("The engine records an award inside the Creature's size change, before the Graft entry that caused it. PG-07a took the Creature size at the award entry, before that Graft, so its award `creature_size` is one short. Here each award is matched to the Graft that crossed its milestone.")
        appendLine()
        val counts = all.groupingBy { "${it.milestone}:${it.status}" }.eachCount().toSortedMap()
        appendLine("- Awards: ${all.count { it.status != "missing" }} (milestone 5: ${all.count { it.milestone == 5 && it.status != "missing" }}, milestone 8: ${all.count { it.milestone == 8 && it.status != "missing" }}). By milestone and status: ${counts.entries.joinToString { "${it.key} ${it.value}" }}.")
        appendLine("- Order: ${all.groupingBy { it.order.ifEmpty { "-" } }.eachCount().entries.joinToString { "${it.key} ${it.value}" }}. Entries between award and Graft: ${all.mapNotNull { it.entriesBetween }.groupingBy { it }.eachCount().toSortedMap().entries.joinToString { "${it.key}: ${it.value}" }}.")
        val resolved = all.filter { it.status == "resolved" }
        appendLine("- Size immediately after the earning Graft: ${resolved.groupingBy { "${it.milestone}→${it.sizeAfter}" }.eachCount().toSortedMap().entries.joinToString { "milestone ${it.key}: ${it.value}" }}. PG-07a recorded the size before it: ${resolved.groupingBy { "${it.milestone}→${it.sizeBefore}" }.eachCount().toSortedMap().entries.joinToString { "milestone ${it.key}: ${it.value}" }}.")
        appendLine("- Duplicate awards: ${all.count { it.status == "duplicate" }}. Crossings without an award: ${all.count { it.status == "missing" }}. Unresolved or inconsistent: ${all.count { it.status == "unresolved" || it.status == "inconsistent" }}.")
        appendLine("- Awards in Battle rounds: ${all.count { it.phase == "BATTLE" }}. Players whose Creature was Snipped below 5 after their first award and grafted back past 5: ${pgs.count { g -> recrossed(g) }} (no second award in any).")
        appendLine()
    }

    private fun recrossed(g: ObservationReport.PG): Boolean {
        val first = g.award(5) ?: return false
        val sizes = g.rounds.filter { it.round >= first }.mapNotNull { it.snapshot?.plants }
        val dip = sizes.indexOfFirst { it < 5 }
        return dip >= 0 && sizes.drop(dip).any { it >= 5 }
    }

    private fun StringBuilder.strikeSection() {
        appendLine("## 2. Strike VP, Battle VP and final scores")
        appendLine()
        appendLine("Strike VP: VP per winner of each Strike won (Strike result entries). Battle-round VP: VP in the Battle round's snapshot minus the round before. Accumulated VP: VP held at the end of play; the final score adds end-of-game Plant VP and unplayed Wisp VP.")
        appendLine()
        appendLine("| Group | n | Strike VP | Summary Strike VP | Battle-round VP | Accumulated VP | Plant VP | Wisp VP | Final VP |")
        appendLine("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
        val lb = base.players.firstOrNull { result.families[it] == "learned-buy" }
        val groups = base.players.map { n -> "`$n`, all games" to pgs.filter { it.name == n } } +
            (if (lb != null) listOf("`$lb` games: `$lb`" to pgs.filter { it.name == lb },
                "`$lb` games: opponents" to pgs.filter { it.opp.name == lb }) else emptyList())
        groups.forEach { (label, l) ->
            appendLine("| $label | ${l.size} | ${f2(mean(l.map { it.sum { r -> r.strikeVp } }))} | ${f2(mean(l.map { summaryOf(it).battleStrikeVp }))} | " +
                "${f2(mean(l.map { g -> (1..3).sumOf { g.battleVp(it) ?: 0 } }))} | ${f2(mean(l.mapNotNull { it.p.final?.existingVp }))} | " +
                "${f2(mean(l.mapNotNull { it.p.final?.plantVp }))} | ${f2(mean(l.mapNotNull { it.p.final?.wispVp }))} | ${f2(mean(l.map { it.finalVp }))} |")
        }
        val disagree = pgs.count { it.sum { r -> r.strikeVp } != summaryOf(it).battleStrikeVp }
        val accumulated = pgs.count { it.finalSnapshot?.vp != it.p.final?.existingVp }
        val other = pgs.flatMap { g -> (1..3).mapNotNull { b -> g.battleVp(b)?.minus(strikeVp(g, b) ?: 0) } }
        appendLine()
        appendLine("- Strike VP from Strike results disagrees with the game summary in $disagree of ${pgs.size} player-games. Accumulated VP at the last snapshot disagrees with the final score's existing VP in $accumulated.")
        appendLine("- Battle-round VP minus Strike VP (VP from other sources in Battle rounds): ${other.groupingBy { it }.eachCount().toSortedMap().entries.joinToString { "${it.key}: ${it.value}" }} player-Battles.")
        val withOther = pgs.flatMap { g -> (1..3).filter { b -> (g.battleVp(b) ?: 0) != (strikeVp(g, b) ?: 0) }.map { b -> g.p.battleRound(b)?.vpEffects.orEmpty() } }
        appendLine("- Of those ${withOther.size} player-Battles, ${withOther.count { it.isNotEmpty() }} resolved a VP-granting effect in the same round. Effects: " +
            withOther.flatten().map { it.substringAfter(' ') }.groupingBy { it }.eachCount().entries.joinToString { "${it.key} ${it.value}" } + ".")
        appendLine()
    }

    private fun StringBuilder.splitSection() {
        appendLine("## 3. Early first Pops per game")
        appendLine()
        val games = result.observed.map { o -> pgs.filter { it.o === o } }
        fun early(g: ObservationReport.PG) = timing(g, 5) == "early"
        val byCount = games.groupBy { gs -> gs.count(::early) }
        appendLine("| Early qualifiers | Games | C vs D | C vs LB | D vs LB |")
        appendLine("|---:|---:|---:|---:|---:|")
        (0..2).forEach { n ->
            val l = byCount[n].orEmpty()
            val m = l.groupingBy { it.first().o.game.matchup }.eachCount()
            val keys = games.map { it.first().o.game.matchup }.distinct().sorted()
            appendLine("| $n | ${l.size} | " + keys.joinToString(" | ") { (m[it] ?: 0).toString() } + " |")
        }
        val one = byCount[1].orEmpty()
        val laterWon = one.count { gs -> gs.first { !early(it) }.p.let { it.won && it.winShare == 1.0 } }
        appendLine()
        appendLine("- Exactly one early qualifier: ${one.size} games; the later player won $laterWon, the early player ${one.count { gs -> gs.first(::early).p.let { it.won && it.winShare == 1.0 } }}.")
        one.groupBy { it.first().o.game.matchup }.toSortedMap().forEach { (m, l) ->
            appendLine("  - `$m`: ${l.size} games; later player won ${l.count { gs -> gs.first { !early(it) }.p.let { it.won && it.winShare == 1.0 } }}; the early player was " +
                l.groupingBy { gs -> gs.first(::early).name }.eachCount().entries.joinToString { "`${it.key}` ${it.value}" } + ".")
        }
        appendLine()
        appendLine("**First-Pop timing by player** (player-games)")
        appendLine()
        appendLine("| Player | " + TIMINGS.joinToString(" | ") + " | Win share early | between | later |")
        appendLine("|---|" + TIMINGS.joinToString("") { "---:|" } + "---:|---:|---:|")
        base.players.forEach { n ->
            val l = pgs.filter { it.name == n }
            appendLine("| `$n` | " + TIMINGS.joinToString(" | ") { t -> l.count { timing(it, 5) == t }.toString() } + " | " +
                listOf("early", "between", "later").joinToString(" | ") { t -> l.filter { timing(it, 5) == t }.let { s -> if (s.isEmpty()) "n/a" else "${f2(mean(s.map { it.p.winShare }))} (n=${s.size})" } } + " |")
        }
        appendLine()
        val dice2 = pgs.filter { g -> g.dieBuys.count { it.round < beforeRound(g, 1) } >= 2 }
        val between = pgs.filter { timing(it, 5) == "between" }
        val both = dice2.filter { timing(it, 5) == "between" }
        appendLine("- Bought at least two dice before Battle 1: ${pct(dice2.size, pgs.size)}. First Pop between Battles 1 and 2: ${pct(between.size, pgs.size)}. Both: ${pct(both.size, pgs.size)} (" +
            base.players.joinToString { n -> "`$n` ${both.count { it.name == n }}" } + "); win share of those ${if (both.isEmpty()) "n/a" else f2(mean(both.map { it.p.winShare }))}.")
        appendLine()
    }

    private fun StringBuilder.openingSection() {
        appendLine("## 4. Openings by first-Pop timing")
        appendLine()
        appendLine("Means per player-game. Opening = Cultivations before Battle 1. Dice owned = Supply + Discard + stored Mulch in the snapshot before the Battle.")
        appendLine()
        appendLine("| Player | First Pop | n | Plants bought | Dice bought | Upgrades | Plant paid | Dice before B1 (mean size) | B1 opening draw total | Doom B1 | Dice bought/gained B1→B2 | Dice before B2 (mean size) | Strike VP | Win share |")
        appendLine("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
        val rows = playerRows()
        base.players.forEach { n ->
            TIMINGS.forEach { t ->
                val l = rows.filter { it["player"] == n && it["first_pop_timing"] == t }
                if (l.isEmpty()) return@forEach
                fun m(k: String) = f1(mean(l.mapNotNull { (it[k] as? Number) }))
                val size1 = pgs.filter { it.name == n && timing(it, 5) == t }.mapNotNull { it.before(1)?.dice?.takeIf { d -> d.isNotEmpty() }?.average() }
                val size2 = pgs.filter { it.name == n && timing(it, 5) == t }.mapNotNull { it.before(2)?.dice?.takeIf { d -> d.isNotEmpty() }?.average() }
                appendLine("| `$n` | $t | ${l.size} | ${m("opening_plant_buys")} | ${m("opening_die_buys")} | ${m("opening_upgrades")} | ${m("opening_plant_paid")} | " +
                    "${m("dice_before_b1")} (${f1(mean(size1))}) | ${m("opening_draw_total_b1")} | ${m("doom_lost_b1")} | ${m("dice_bought_or_gained_b1_to_b2")} | " +
                    "${m("dice_before_b2")} (${f1(mean(size2))}) | ${m("strike_vp")} | ${f2(mean(l.map { it["win_share"] as Double }))} |")
            }
        }
        val opens = openingRows()
        appendLine()
        appendLine("- Battle opening draws: ${opens.size}; draw count equal to the declared count in ${opens.count { it["count_matches_declared"] == true }}; drawn sides equal to the next draw predicted from the pre-Battle snapshot in ${opens.count { it["matches"] == true }}. A difference means something changed the dice between the snapshot and the draw (for example a Battle card's reveal).")
        appendLine()
    }

    private fun StringBuilder.pairSection(a: Int, b: Int) {
        val pair = result.observed.filter { it.game.index == a || it.game.index == b }
        if (pair.size != 2) return
        appendLine("## 5. Paired example: games $a and $b")
        appendLine()
        appendLine("Same seed pair (${pair[0].game.mechanicalSeed}/${pair[0].game.strategySeed}), seats swapped.")
        appendLine()
        pair.forEach { o ->
            val gs = pgs.filter { it.o === o }
            appendLine("**Game ${o.game.index}:** ${gs.joinToString(" vs ") { "${it.name} (seat ${it.p.seat}) ${it.finalVp} VP" }}; winner ${gs.firstOrNull { it.p.won }?.name ?: "tie"}.")
            appendLine()
            appendLine("| Seat | Player | Round 1 | Round 2 | Round 3 | First Pop | Second Pop |")
            appendLine("|---:|---|---|---|---|---|---|")
            gs.forEach { g ->
                val cells = (1..3).map { r ->
                    val buys = (g.plantBuys + g.dieBuys).filter { it.round == r }.sortedBy { it.indexInRound }.joinToString(" + ") { "${it.item} ${it.cost}/${it.paid}" }
                    val ups = diceOf(g).filter { it.round == r && it.kind == "upgrade" }.joinToString(" ") { "up d${it.sides}>d${it.to}" }
                    listOf(buys, ups).filter { it.isNotEmpty() }.joinToString("; ").ifEmpty { "nothing" }
                }
                appendLine("| ${g.p.seat} | ${g.name} | ${cells.joinToString(" | ")} | round ${g.award(5) ?: "-"} (${timing(g, 5)}) | round ${g.award(8) ?: "-"} |")
            }
            appendLine()
            appendLine("| Round | " + gs.joinToString(" | ") { "${it.name} Supply / Discard / Mulch" } + " |")
            appendLine("|---:|" + gs.joinToString("") { "---|" })
            (1..10).forEach { r ->
                val type = o.observation.rounds.firstOrNull { it.round == r }?.let { if (it.battle) " (B${it.battleNumber})" else "" } ?: ""
                appendLine("| $r$type | " + gs.joinToString(" | ") { g ->
                    g.p.roundsByNumber[r]?.snapshot?.let { "${dice(it.supply)} / ${dice(it.discard)} / ${dice(it.mulch)}" } ?: "-"
                } + " |")
            }
            appendLine()
            appendLine("Battle opening draws: " + gs.joinToString("; ") { g -> "${g.name} " + (1..3).joinToString(", ") { b -> "B$b ${openingOf(g, b)?.let { rolls(it.drawn) } ?: "-"}" } })
            appendLine()
        }
    }
}
