package dugsolutions.leaf.simulation.v35.playground.observe

import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.GraftedPlantSnapshot
import dugsolutions.leaf.v35.chronicle.domain.MainActionKind
import dugsolutions.leaf.v35.chronicle.domain.PlayerRoundSummarySnapshot
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.chronicle.domain.WoundKind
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
                    listOf(DieSides.D6, DieSides.D8), listOf(DieSides.D4), 0, 0, 1, emptyList(), 0, emptyList())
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
