package dugsolutions.leaf.simulation.v35.strategy.roster

import dugsolutions.leaf.simulation.v35.strategy.StrategyProfile
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry.ReferencePlayerException
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineSettings
import dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * The initial roster (Playground PG-06): its members resolve to exactly the registered players, relatives share a
 * family, Mechanical Control stays diagnostic, unfilled slots are disclosed, and the personality variant
 * HB-v39-02-D behaves differently from HB-v39-02-C on matched opportunities.
 */
class InitialRosterTest {
    companion object {
        private val ROSTER = Path.of(ReferenceRoster.DIRECTORY, "initial-v39-02.properties")
        private val REGISTRY = Path.of(ReferencePlayerRegistry.REGISTRY)
        private const val REFERENCE = "HB-v39-02-C"
        private const val VARIANT = "HB-v39-02-D"
        private val MATCHED_SEEDS = (20261241L..20261252L).toList()
        private val REPORT = Path.of("build/playground/pg06-matched-opportunities.txt")
        private val DECISION = Regex("""^\S+\s+P(\d) DECISION (\S+) score=(-?\d+)""")
    }

    @TempDir
    lateinit var temp: Path

    private fun rosterWith(transform: (String) -> String): Path =
        temp.resolve("roster.properties").also { Files.writeString(it, transform(Files.readString(ROSTER))) }

    private fun registryWith(vararg extra: String): ReferencePlayerRegistry {
        val file = temp.resolve("registry.properties")
        Files.writeString(file, Files.readString(REGISTRY) + extra.joinToString("\n", prefix = "\n", postfix = "\n"))
        return ReferencePlayerRegistry(registry = file)
    }

    // The roster

    @Test
    fun `the initial roster names the reference, its personality relative and a diagnostic control`() {
        val roster = ReferenceRoster.load(ROSTER)
        assertEquals("initial-v39-02", roster.name)
        assertEquals(ReferenceRoster.Status.EXPLORATORY, roster.status)
        assertEquals(listOf(REFERENCE, VARIANT), roster.members.map { it.name })
        assertEquals(mapOf("human-baseline" to listOf(REFERENCE, VARIANT)), roster.families)
        assertEquals(REFERENCE, roster.members.single { it.name == VARIANT }.relative)
        assertEquals(listOf("mechanical-control"), roster.diagnostics.map { it.name })
        assertEquals(setOf("learned-buy"), roster.gaps.keys)
        val digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(ROSTER))
            .joinToString("") { "%02x".format(it) }
        assertEquals(digest, roster.digest)
    }

    @Test
    fun `a roster refuses members that differ from the registry or roles it cannot honor`() {
        fun refused(expected: String, transform: (String) -> String) =
            assertContains(assertFailsWith<ReferencePlayerException> { ReferenceRoster.load(rosterWith(transform)) }
                .message!!, expected)
        refused("roster pins candidate") {
            it.replace("member.$VARIANT.candidate=99f0e0c2", "member.$VARIANT.candidate=5fe07931")
        }
        refused("roster pins personality") {
            it.replace("member.$VARIANT.personality=water-mulch-no-sunlight", "member.$VARIANT.personality=water-keeper")
        }
        refused("unknown diagnostic") { it.replace("diagnostic.mechanical-control.", "diagnostic.random-control.") }
        refused("role is competitive") { it.replace("member.$REFERENCE.role=competitive", "member.$REFERENCE.role=diagnostic") }
        // A frozen roster takes only published members: try one whose member is provisional in the registry.
        val provisional = Files.readString(REGISTRY).replace("$VARIANT.status=published", "$VARIANT.status=provisional")
            .replace(Regex("(?m)^$VARIANT\\.approval=.*\n"), "")
        val provisionalRegistry = temp.resolve("provisional.properties").also { Files.writeString(it, provisional) }
        val frozen = rosterWith {
            it.replace("roster.status=exploratory", "roster.status=frozen").replace(Regex("(?m)^gap\\..*$"), "")
        }
        assertContains(assertFailsWith<ReferencePlayerException> {
            ReferenceRoster.load(frozen, ReferencePlayerRegistry(registry = provisionalRegistry))
        }.message!!, "only an exploratory roster")
        // With every member published and no gap, the same roster may be frozen.
        assertEquals(ReferenceRoster.Status.FROZEN, ReferenceRoster.load(frozen).status)
        refused("unfilled slots is exploratory") {
            it.replace("roster.status=exploratory", "roster.status=frozen").replace(Regex("(?m)^member\\.$VARIANT\\..*$"), "")
        }
        refused("not a registered reference player") { it.replace("member.$VARIANT.", "member.HB-v39-02-Z.") }
        refused("unknown key") { "$it\nextra.key=1\n" }
    }

    // Personality entries

    @Test
    fun `HB-v39-02-D is HB-v39-02-C's record with a personality, published on the designer's approval`() {
        val entries = ReferencePlayerRegistry().entries
        assertEquals(entries.getValue(REFERENCE).candidate, entries.getValue(VARIANT).candidate)
        assertEquals("water-mulch-no-sunlight", entries.getValue(VARIANT).personality)
        assertEquals(null, entries.getValue(REFERENCE).personality)
        assertEquals(ReferencePlayerRegistry.Status.PUBLISHED, entries.getValue(VARIANT).status)
        assertContains(entries.getValue(VARIANT).approval!!, "Designer approved")
        assertEquals(VARIANT, StrategyProfile.named(VARIANT, 2).name)
    }

    @Test
    fun `a personality entry must name a known non-neutral personality and be unique with its record`() {
        val record = ReferencePlayerRegistry().entries.getValue(REFERENCE).record
        fun lines(name: String, personality: String) = arrayOf(
            "$name.candidate=${Path.of(record).fileName}", "$name.record=$record", "$name.revision=23d64c87",
            "$name.family=human-baseline", "$name.implementation=human-baseline", "$name.status=provisional",
            "$name.rules=v39-02", "$name.players=2", "$name.purpose=test", "$name.personality=$personality")
        fun refused(expected: String, vararg extra: String) =
            assertContains(assertFailsWith<ReferencePlayerException> { registryWith(*extra).entries }.message!!, expected)
        refused("is registered as", *lines("HB-v39-02-X", "water-mulch-no-sunlight"))
        refused("leave the field out", *lines("HB-v39-02-X", "neutral"))
        refused("Unknown resource personality", *lines("HB-v39-02-X", "sun-lover"))
        assertEquals("water-keeper", registryWith(*lines("HB-v39-02-X", "water-keeper")).entries.getValue("HB-v39-02-X").personality)
    }

    @Test
    fun `the Python registry tool knows the same personalities as the Kotlin player`() {
        val line = Files.readAllLines(Path.of("bin/human_baseline_candidate.py")).single { it.startsWith("PERSONALITIES = ") }
        val python = Regex("\"([a-z0-9-]+)\"").findAll(line).map { it.groupValues[1] }.toSet()
        assertEquals(ResourcePersonality.NAMED.map { it.id }.toSet() - "neutral", python)
    }

    // Behavior on matched opportunities

    private enum class Kind(val label: String) {
        DIRECT_CHOICE("personality changed the choice"),
        DIRECT_SCORE("personality changed the score, same choice"),
        AFTER_RESOURCE_OPPORTUNITY("after an earlier resource opportunity (unprinted tie or draw)")
    }

    private data class Divergence(val seed: Long, val variantSeat: Int, val kind: Kind, val reference: String, val variant: String)

    private fun resourceOpportunity(seat: Int) =
        Regex("""P$seat CULTIVATION ROUND EFFECT OPPORTUNITY .*\d=true:(GAIN_WATER_TOKEN|GAIN_SUNLIGHT_TOKEN|MULCH_DIE_FROM_HAND)""")

    @Test
    fun `HB-v39-02-D departs from HB-v39-02-C only through its personality, on matched opportunities`() {
        val reference = StrategyProfile.named(REFERENCE, 2).decisionFactory
        val variant = StrategyProfile.named(VARIANT, 2).decisionFactory
        // Control: the same per-seat settings path with the neutral personality must replay the reference exactly.
        val neutral = PlayerDecisionFactory.humanBaseline(HumanBaselineSettings.of(PipEquivalents.file()) {
            HumanBaselinePolicy(resourcePersonality = ResourcePersonality.NEUTRAL)
        })

        val divergences = mutableListOf<Divergence>()
        val identical = mutableListOf<String>()
        val personalityLines = sortedMapOf<String, Int>()
        MATCHED_SEEDS.forEach { seed ->
            val base = PlaygroundGames.play(listOf(reference, reference), seed).lines
            listOf(1, 2).forEach { seat ->
                fun seats(player: PlayerDecisionFactory) = if (seat == 1) listOf(player, reference) else listOf(reference, player)
                assertEquals(base, PlaygroundGames.play(seats(neutral), seed).lines,
                    "seed $seed seat $seat: the neutral settings control departed from the reference")
                val other = PlaygroundGames.play(seats(variant), seed).lines
                other.forEach { line ->
                    Regex("""Personality [^,):]*""").find(line)?.let { personalityLines.merge(it.value.trim(), 1, Int::plus) }
                }
                val at = base.indices.firstOrNull { it >= other.size || base[it] != other[it] }
                if (at == null && base.size == other.size) { identical += "seed $seed seat $seat"; return@forEach }
                val baseLine = base[at!!]
                val otherLine = other[at]
                val otherDecision = DECISION.find(otherLine)
                val kind = when {
                    otherDecision != null && otherDecision.groupValues[1] == "$seat" && "Personality" in otherLine ->
                        if (DECISION.find(baseLine)?.groupValues?.get(2) != otherDecision.groupValues[2]) Kind.DIRECT_CHOICE
                        else Kind.DIRECT_SCORE
                    base.take(at).any { resourceOpportunity(seat).containsMatchIn(it) } -> Kind.AFTER_RESOURCE_OPPORTUNITY
                    else -> null
                }
                assertTrue(kind != null, "seed $seed seat $seat: departure with no personality decision or earlier " +
                    "resource opportunity:\n  reference: $baseLine\n  variant:   $otherLine")
                divergences += Divergence(seed, seat, kind!!, baseLine.substringAfter("  "), otherLine.substringAfter("  "))
            }
        }
        assertTrue(divergences.any { it.kind != Kind.AFTER_RESOURCE_OPPORTUNITY }, "the personality never showed directly")

        val report = buildString {
            appendLine("PG-06 matched opportunities: $VARIANT (water-mulch-no-sunlight) against $REFERENCE, 2 players, Full")
            appendLine("Seeds ${MATCHED_SEEDS.first()}..${MATCHED_SEEDS.last()} (strategy seed = seed + 10000). Each seed played C/C, then")
            appendLine("neutral-settings/C and C/neutral-settings (control: all identical to C/C), then D/C and C/D. The first line")
            appendLine("where a D game departs from C/C follows identical positions; later decisions are no longer matched.")
            appendLine("A personality can also change an option D did not choose, which changes tie-breaking draws without a")
            appendLine("printed difference; those departures appear later and are classed as after a resource opportunity.")
            appendLine()
            appendLine("Neutral control: ${MATCHED_SEEDS.size * 2} games identical to the reference.")
            appendLine("D games: ${MATCHED_SEEDS.size * 2}; identical to C/C: ${identical.size} $identical")
            Kind.values().forEach { k -> appendLine("  ${divergences.count { it.kind == k }}  ${k.label}") }
            appendLine()
            divergences.forEach { d ->
                appendLine("seed ${d.seed}, D in seat ${d.variantSeat}: ${d.kind.label}")
                appendLine("  C: ${d.reference}")
                appendLine("  D: ${d.variant}")
            }
            appendLine()
            appendLine("Personality adjustments printed anywhere in the D games (descriptive; games differ after the first departure):")
            personalityLines.forEach { (reason, count) -> appendLine("  $count  $reason") }
        }
        Files.createDirectories(REPORT.parent)
        Files.writeString(REPORT, report)
        println(report)
    }
}
