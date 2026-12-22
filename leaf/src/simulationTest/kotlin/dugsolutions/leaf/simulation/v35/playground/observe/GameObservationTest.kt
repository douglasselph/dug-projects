package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.ChronicleRollRewardPolicy
import dugsolutions.leaf.v35.chronicle.domain.DoomDieSnapshot
import dugsolutions.leaf.v35.chronicle.domain.RollReason
import dugsolutions.leaf.v35.chronicle.domain.StrikeTotalSnapshot
import dugsolutions.leaf.v35.chronicle.domain.TrashDestination
import dugsolutions.leaf.v35.chronicle.domain.UpgradeDestination
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.GraftedPlantSnapshot
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.PlayerRoundSummarySnapshot
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.chronicle.domain.WoundKind
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Growth Pop, Support and attribution measurements read from hand-built chronicles (Playground PG-07a). Each test
 * builds only the entries the measurement reads.
 */
class GameObservationTest {
    companion object {
        private val A = PlayerId(1)
        private val B = PlayerId(2)
        private fun info(name: String) = GameObservation.PlantInfo(name.substringBefore('_'), "$name title", 7)
    }

    /** Builds a chronicle with increasing sequence numbers and the given nesting depth. */
    private class Chronicle {
        val entries = mutableListOf<GameEntry>()
        private var seq = 0L
        private val plants = mutableMapOf(A to mutableListOf<String>(), B to mutableListOf())
        private val vp = mutableMapOf(A to 0, B to 0)
        val supply = mutableMapOf(A to listOf(DieSides.D6, DieSides.D8), B to listOf(DieSides.D6, DieSides.D8))
        val discard = mutableMapOf(A to listOf(DieSides.D4), B to listOf(DieSides.D4))
        val mulch = mutableMapOf<PlayerId, List<DieSides?>>(A to emptyList(), B to emptyList())
        fun next() = ++seq

        fun round(n: Int, battle: Boolean = false, card: String = "Card$n") {
            entries += GameEntry.RoundRevealed(next(), n, card, if (battle) RoundCardType.BATTLE else RoundCardType.CULTIVATION,
                GameEffect.values().first(), GameEffect.values().first())
        }

        fun graft(id: PlayerId, plant: String, count: Int = 1) = repeat(count) { i ->
            val name = if (count == 1) plant else "${plant}_$i"
            plants.getValue(id) += name
            entries += GameEntry.Graft(next(), id, name)
        }

        fun snip(id: PlayerId) {
            val name = plants.getValue(id).removeAt(0)
            entries += GameEntry.Wound(next(), id, WoundKind.SNIPPED, name)
        }

        fun award(id: PlayerId, milestone: Int) { entries += GameEntry.GrowthPop(next(), id, milestone) }

        /** The engine's order: the award is recorded inside the size change, before the Graft entry. */
        fun awardThenGraft(id: PlayerId, milestone: Int, plant: String) {
            award(id, milestone)
            graft(id, plant)
        }

        fun battleOpening(id: PlayerId, vararg rolls: Pair<Int, Int>, declared: Int = rolls.size) {
            rolls.forEach { (sides, value) ->
                entries += GameEntry.DieRolled(next(), id, sides, value, ChronicleRollRewardPolicy.NORMAL, RollReason.DRAW)
            }
            entries += GameEntry.OpeningDrawCompleted(next(), ChroniclePhase.BATTLE, id, declared)
        }

        fun roll(id: PlayerId, sides: Int, value: Int, reason: RollReason) {
            entries += GameEntry.DieRolled(next(), id, sides, value, ChronicleRollRewardPolicy.NORMAL, reason)
        }

        fun strikeTotals(winner: PlayerId, vp: Int, vararg totals: StrikeTotalSnapshot) {
            entries += GameEntry.StrikeResolved(next(), StrikeRow.values().first(), totals.toList(), null, listOf(winner), emptyList(), vp)
        }

        fun strike(winner: PlayerId, vp: Int) {
            entries += GameEntry.StrikeResolved(next(), StrikeRow.values().first(), emptyList(), null, listOf(winner), emptyList(), vp)
        }

        /** A Growth Pop Support activating [plant], recorded as the chronicle nests it, then the Pop's target entry. */
        fun popUse(id: PlayerId, milestone: Int, plant: String, phase: ChroniclePhase) {
            entries += GameEntry.SupportAction(next(), id, phase, SupportActionKind.GROWTH_POP, null)
            entries += GameEntry.EffectResolved(next(), id, GameEffect.values().first(), EffectSourceKind.PLANT, plant, phase, hierarchyDepth = 1)
            entries += GameEntry.GrowthPop(next(), id, milestone, 1, plant)
        }

        fun mainActivation(id: PlayerId, plant: String, chained: String? = null) {
            entries += GameEntry.MainAction(next(), id, ChroniclePhase.CULTIVATION, MainActionKind.ACTIVATE_PLANT, 1, null)
            entries += GameEntry.EffectResolved(next(), id, GameEffect.values().first(), EffectSourceKind.PLANT, plant, ChroniclePhase.CULTIVATION, hierarchyDepth = 1)
            chained?.let { entries += GameEntry.EffectResolved(next(), id, GameEffect.values().first(), EffectSourceKind.PLANT, it, ChroniclePhase.CULTIVATION, hierarchyDepth = 2) }
        }

        fun support(id: PlayerId, kind: SupportActionKind) {
            entries += GameEntry.SupportAction(next(), id, ChroniclePhase.BATTLE, kind, null)
        }

        fun legal(id: PlayerId, vararg milestones: Int) {
            entries += GameEntry.CultivationSupportDecision(next(), id, 1,
                milestones.map { "CULT_SUPPORT:GROWTH_POP:$it:2" } + "CULT_SUPPORT:PASS", null, null)
        }

        fun buy(id: PlayerId, item: String, cost: Int, kind: PurchaseKind = PurchaseKind.PLANT) {
            entries += GameEntry.Purchase(next(), id, kind, item, cost, cost)
        }

        fun complete(n: Int, gain: Map<PlayerId, Int> = emptyMap()) {
            gain.forEach { (id, v) -> vp[id] = vp.getValue(id) + v }
            entries += GameEntry.RoundCompleted(next(), n, "Card$n", RoundCardType.CULTIVATION, listOf(A, B).map { id ->
                PlayerRoundSummarySnapshot(id, vp.getValue(id),
                    plants.getValue(id).map { GraftedPlantSnapshot(PlantType.from(it.substringBefore('_')) ?: PlantType.ROOT, 7) },
                    supply.getValue(id), discard.getValue(id), 0, 0, 1, mulch.getValue(id), 0, emptyList())
            })
        }

        fun finish(winner: PlayerId) {
            listOf(A, B).forEach { id ->
                entries += GameEntry.FinalScore(next(), id, vp.getValue(id), 0, 0, vp.getValue(id), plants.getValue(id).size)
            }
            entries += GameEntry.FinalWinners(next(), listOf(winner))
            entries += GameEntry.GameCompleted(next(), 3)
        }

        fun observe(seatIds: List<PlayerId> = listOf(A, B)) =
            GameObservation.extract(entries, seatIds, listOf("Alpha", "Beta"), ::info)
    }

    @Test
    fun `neither, first only and both Pops are told apart, and unused Pop-rounds counted`() {
        val c = Chronicle()
        c.round(1)
        c.graft(A, "Root", 5); c.award(A, 5)
        c.graft(B, "Root", 4)
        c.complete(1)
        c.round(2)
        c.graft(A, "Vine", 3); c.award(A, 8)
        c.popUse(A, 5, "Root_0", ChroniclePhase.CULTIVATION)
        c.complete(2)
        c.round(3)
        c.complete(3)
        c.finish(A)
        val (a, b) = c.observe().players
        assertEquals(mapOf(5 to 1, 8 to 2), a.awards)
        assertTrue(b.awards.isEmpty())
        // Round 1: 1 owned (awarded), 0 used. Round 2: 2 owned, 1 used. Round 3: 2 owned, 0 used.
        assertEquals(listOf(1, 2, 2), a.rounds.map { it.popsOwnedDuring })
        assertEquals(listOf(1, 1, 2), a.rounds.map { it.popsUnused })
        assertEquals(listOf(0, 0, 0), b.rounds.map { it.popsOwnedDuring })
        assertEquals(8, a.maxCreature)
    }

    @Test
    fun `first-only player keeps one award and its uses`() {
        val c = Chronicle()
        c.round(1); c.graft(B, "Root", 5); c.award(B, 5); c.complete(1)
        c.round(2); c.popUse(B, 5, "Root_1", ChroniclePhase.CULTIVATION); c.complete(2)
        c.finish(B)
        val b = c.observe().players[1]
        assertEquals(mapOf(5 to 1), b.awards)
        assertEquals(listOf(5), b.roundsByNumber.getValue(2).popsUsed)
        assertEquals(0, b.roundsByNumber.getValue(2).popsUnused)
    }

    @Test
    fun `two uses in one round with distinct awards, and a repeated Plant, are each counted`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 8); c.award(A, 5); c.award(A, 8); c.complete(1)
        c.round(2)
        c.popUse(A, 5, "Root_2", ChroniclePhase.CULTIVATION)
        c.popUse(A, 8, "Root_2", ChroniclePhase.CULTIVATION)
        c.mainActivation(A, "Root_2", chained = "Root_3")
        c.complete(2)
        c.finish(A)
        val o = c.observe()
        val r2 = o.players[0].roundsByNumber.getValue(2)
        assertEquals(listOf(5, 8), r2.popsUsed)
        assertEquals(2, r2.cultivationPopUses)
        assertEquals(0, r2.popsUnused)
        assertEquals(mapOf("chained" to 1, "growth_pop" to 2, "main" to 1), r2.activations.toMap())
        assertEquals(3, r2.activatedPlants.getValue("Root_2"))
        assertEquals(listOf("growth_pop", "growth_pop", "main", "chained"), o.activations.map { it.source })
    }

    @Test
    fun `a Pop used after a Snip took the Creature below its milestone is kept and flagged`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 5); c.award(A, 5); c.complete(1)
        c.round(2, battle = true)
        c.snip(A)
        c.popUse(A, 5, "Root_1", ChroniclePhase.BATTLE)
        c.complete(2)
        c.finish(B)
        val o = c.observe()
        val use = o.growthPopEvents.single { it.kind == "use" }
        assertEquals(4, use.creatureSize)
        assertTrue(use.belowMilestone)
        assertEquals("BATTLE", use.phase)
        assertEquals(mapOf(5 to 1), o.players[0].awards)
        assertEquals(1, o.players[0].roundsByNumber.getValue(2).snipped)
        assertEquals(emptyList(), o.creatureMismatches)
    }

    @Test
    fun `Battle Supports split into Growth Pops and others, with the Support limit normal unless lifted`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 5); c.award(A, 5); c.complete(1)
        c.round(2, battle = true)
        c.popUse(A, 5, "Root_1", ChroniclePhase.BATTLE)
        c.support(A, SupportActionKind.WATER_REROLL)
        c.support(B, SupportActionKind.MULCH)
        c.complete(2)
        c.round(3, battle = true)
        c.entries += GameEntry.EffectResolved(c.next(), B, GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND, EffectSourceKind.ROUND, "Swish", ChroniclePhase.BATTLE)
        c.support(B, SupportActionKind.MULCH); c.support(B, SupportActionKind.MULCH); c.support(B, SupportActionKind.WISP)
        c.complete(3)
        c.finish(A)
        val (a, b) = c.observe().players
        val a2 = a.roundsByNumber.getValue(2)
        assertEquals(1, a2.battlePopUses)
        assertEquals(1, a2.otherBattleSupports)
        assertEquals(1, a2.supports["battle_growth_pop"])
        assertFalse(a2.supportLimitLifted)
        assertFalse(b.roundsByNumber.getValue(2).supportLimitLifted)
        assertTrue(b.roundsByNumber.getValue(3).supportLimitLifted)
        assertEquals(3, b.roundsByNumber.getValue(3).otherBattleSupports)
        assertEquals(2, b.roundsByNumber.getValue(3).battleNumber)
    }

    @Test
    fun `Cultivation legal opportunities are recorded per milestone`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 8); c.award(A, 5); c.award(A, 8)
        c.legal(A, 5, 8); c.legal(A, 8)
        c.complete(1)
        c.finish(A)
        assertEquals(setOf(5, 8), c.observe().players[0].roundsByNumber.getValue(1).popsLegalInCultivation)
    }

    @Test
    fun `events go to the seat of the player id they name, whatever the id order`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 5); c.award(A, 5); c.buy(B, "Flower_09_01", 9); c.complete(1)
        c.finish(B)
        val swapped = c.observe(listOf(B, A))
        assertEquals(1, swapped.players[1].awards.size, "A sits in seat 2 here")
        assertTrue(swapped.players[0].awards.isEmpty())
        assertTrue(swapped.players[0].won)
        assertEquals(1, swapped.purchases.single().seat)
        assertFailsWith<IllegalArgumentException> {
            GameObservation.extract(c.entries, listOf(A, PlayerId(9)), listOf("Alpha", "Beta"), ::info)
        }
    }

    @Test
    fun `an award recorded before its Graft takes the Creature size after that Graft`() {
        val c = Chronicle()
        c.round(1)
        c.graft(A, "Root", 4)
        c.awardThenGraft(A, 5, "Vine_09_01")
        c.complete(1)
        c.finish(A)
        val o = c.observe()
        val award = o.awards.single()
        assertEquals("resolved", award.status)
        assertEquals("award_first", award.order)
        assertEquals("Vine_09_01", award.plant)
        assertEquals(4, award.sizeBefore)
        assertEquals(5, award.sizeAfter)
        assertEquals(0, award.entriesBetween)
        assertEquals(5, o.growthPopEvents.single { it.kind == "award" }.creatureSize)
        assertEquals(mapOf(5 to 1), o.players[0].awards)
    }

    @Test
    fun `same-turn extra Grafts after the crossing are not attributed to the award`() {
        val c = Chronicle()
        c.round(2)
        c.graft(A, "Root", 4)
        c.awardThenGraft(A, 5, "Root_x")
        c.graft(A, "Vine_y")
        c.graft(A, "Vine_z")
        c.complete(2)
        c.finish(A)
        val award = c.observe().awards.single()
        assertEquals("Root_x", award.plant)
        assertEquals(5, award.sizeAfter)
        // Graft-first order is matched once, to the crossing Graft, not to a later one.
        val d = Chronicle()
        d.round(1); d.graft(A, "Root", 5); d.award(A, 5); d.graft(A, "Vine_y"); d.complete(1); d.finish(A)
        val other = d.observe().awards.single()
        assertEquals("graft_first", other.order)
        assertEquals("Root_4", other.plant)
        assertEquals(5, other.sizeAfter)
    }

    @Test
    fun `a Snip and recrossing give no second award, and a duplicate or missing award is flagged`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 4); c.awardThenGraft(A, 5, "Root_a"); c.complete(1)
        c.round(2, battle = true); c.snip(A); c.complete(2)
        c.round(3); c.graft(A, "Root_b"); c.complete(3)
        c.finish(A)
        val clean = c.observe()
        assertEquals(listOf("resolved"), clean.awards.map { it.status })
        assertEquals(emptyList(), clean.creatureMismatches)

        val dup = Chronicle()
        dup.round(1); dup.graft(A, "Root", 4); dup.awardThenGraft(A, 5, "Root_a"); dup.complete(1)
        dup.round(2, battle = true); dup.snip(A); dup.complete(2)
        dup.round(3); dup.awardThenGraft(A, 5, "Root_b"); dup.complete(3)
        dup.finish(A)
        val flagged = dup.observe()
        assertEquals(listOf("resolved", "duplicate"), flagged.awards.map { it.status })
        assertEquals(mapOf(5 to 1), flagged.players[0].awards, "the duplicate does not move the award round")

        val missing = Chronicle()
        missing.round(1); missing.graft(B, "Root", 5); missing.complete(1); missing.finish(A)
        assertEquals(listOf("missing"), missing.observe().awards.map { it.status })
    }

    @Test
    fun `an award with no Graft is left unresolved rather than given a size`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 4); c.award(A, 5); c.complete(1)
        c.finish(A)
        val award = c.observe().awards.first()
        assertEquals("unresolved", award.status)
        assertNull(award.sizeAfter)
        assertNull(c.observe().growthPopEvents.single { it.kind == "award" }.creatureSize)
    }

    @Test
    fun `Battle opening draws are kept apart from inventory and compared with the predicted next draw`() {
        val c = Chronicle()
        c.supply[A] = listOf(DieSides.D10, DieSides.D4)
        c.discard[A] = listOf(DieSides.D8, DieSides.D6)
        c.mulch[A] = listOf(DieSides.D20)
        c.round(1); c.complete(1)
        c.round(2, battle = true)
        c.battleOpening(A, 4 to 3, 10 to 7, 6 to 2)
        c.battleOpening(B, 6 to 6, declared = 3)
        c.complete(2)
        c.finish(A)
        val o = c.observe()
        val snap = o.players[0].beforeBattle(1)!!
        assertEquals(listOf(4, 10), snap.supply)
        assertEquals(listOf(6, 8), snap.discard)
        assertEquals(listOf(20), snap.mulch)
        assertEquals(listOf(4, 10, 6), snap.nextDraw(3), "Supply lowest first, then Discard; Mulch never")
        val a = o.battleOpenings.single { it.seat == 1 }
        assertEquals(listOf(4 to 3, 10 to 7, 6 to 2), a.drawn)
        assertEquals(snap.nextDraw(3), a.drawn.map { it.first })
        val b = o.battleOpenings.single { it.seat == 2 }
        assertEquals(1, b.drawn.size)
        assertEquals(3, b.declared)
    }

    @Test
    fun `every die drawn in a Battle is kept with its Strike totals, apart from rerolls and Cultivation draws`() {
        val c = Chronicle()
        c.round(1)
        c.roll(A, 20, 11, RollReason.DRAW)
        c.complete(1)
        c.round(2, battle = true)
        c.battleOpening(A, 4 to 3, 6 to 2)
        c.battleOpening(B, 6 to 6)
        c.roll(B, 8, 5, RollReason.DRAW)
        c.roll(A, 4, 1, RollReason.ROLL)
        c.roll(A, 12, 9, RollReason.DRAW)
        c.strikeTotals(A, 2, StrikeTotalSnapshot(B, 11, 0, 11), StrikeTotalSnapshot(A, 12, 2, 14))
        c.complete(2)
        c.round(3)
        c.roll(A, 10, 10, RollReason.DRAW)
        c.complete(3)
        c.finish(A)
        val dice = c.observe().battleDice
        assertEquals(listOf(1 to 1, 2 to 1), dice.map { it.seat to it.battle })
        assertEquals(listOf(4 to 3, 6 to 2, 12 to 9), dice[0].drawn, "opening, then later draws; not the reroll or Cultivation")
        assertEquals(listOf(6 to 6, 8 to 5), dice[1].drawn)
        assertEquals(listOf(GameObservation.StrikeTotal(12, 2, 14)), dice[0].strikes)
        assertEquals(listOf(GameObservation.StrikeTotal(11, 0, 11)), dice[1].strikes)
    }

    @Test
    fun `dice events count each Doom loss once and keep buys, upgrades, gains and storage`() {
        val c = Chronicle()
        c.round(1)
        c.buy(A, "D8", 3, PurchaseKind.DIE)
        c.entries += GameEntry.Upgrade(c.next(), A, DieSides.D4, DieSides.D6, UpgradeDestination.HAND)
        c.entries += GameEntry.DieGained(c.next(), A, DieSides.D12)
        c.entries += GameEntry.MulchStored(c.next(), A, DieSides.D6, 4, fromDiscard = true)
        c.complete(1)
        c.round(2, battle = true)
        c.entries += GameEntry.Doom(c.next(), listOf(DoomDieSnapshot(A, StrikeRow.values().first(), DieSides.D6, 1, false)))
        c.entries += GameEntry.TrashDie(c.next(), A, DieSides.D6, TrashDestination.OUT_OF_GAME, hierarchyDepth = 1)
        c.entries += GameEntry.TrashDie(c.next(), A, DieSides.D4, TrashDestination.OUT_OF_GAME)
        c.strike(A, 3)
        c.complete(2, gain = mapOf(A to 3))
        c.finish(A)
        val o = c.observe()
        assertEquals(listOf("buy", "upgrade", "gain", "mulch_store", "doom", "trash"), o.diceEvents.map { it.kind })
        assertEquals(8, o.diceEvents.first().sides)
        assertEquals(1, o.players[0].roundsByNumber.getValue(2).doomLost)
        assertEquals(3, o.players[0].roundsByNumber.getValue(2).strikeVp)
    }

    @Test
    fun `Plant counts from events are checked against every round snapshot`() {
        val c = Chronicle()
        c.round(1); c.graft(A, "Root", 2); c.complete(1)
        // An extra Plant in the snapshot that no Graft recorded.
        c.round(2)
        c.graft(A, "Root_x")
        c.entries.removeAt(c.entries.size - 1)
        c.complete(2)
        c.finish(A)
        val o = c.observe()
        assertEquals(listOf("round 2 seat 1: snapshot 3 Plants, events 2"), o.creatureMismatches)
        assertNull(o.players[1].awards[5])
    }
}
