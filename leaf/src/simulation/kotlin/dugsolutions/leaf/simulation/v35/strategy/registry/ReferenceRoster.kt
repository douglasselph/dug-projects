package dugsolutions.leaf.simulation.v35.strategy.registry

import dugsolutions.leaf.simulation.v35.strategy.StrategyProfile
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferencePlayerRegistry.ReferencePlayerException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Properties

/**
 * A frozen roster for one study (Playground PG-06): named competitive members, each pinned to the candidate,
 * personality and learned weights digest the registry binds its name to, plus diagnostic players kept outside competitive aggregates and the
 * slots the roster could not fill.
 *
 * Loading checks every member against the registry and resolves it (which re-checks its record against the
 * checkout), so a roster never silently plays a different player than it names. [digest] is the SHA-256 of the
 * roster file: a changed member, candidate, personality or role is a different roster.
 */
class ReferenceRoster private constructor(
    val name: String,
    val rules: String,
    val players: Int,
    val mode: String,
    val status: Status,
    val digest: String,
    val members: List<Member>,
    val diagnostics: List<Diagnostic>,
    val gaps: Map<String, String>,
    /** The file this roster was loaded from, and the development registry its members resolved through, if any. */
    val source: Path,
    val development: Path?
) {
    companion object {
        const val DIRECTORY = "data/players/rosters"

        /** Diagnostic players a roster may name; never part of competitive aggregates. */
        private val DIAGNOSTICS: Map<String, () -> StrategyProfile> = mapOf(
            "mechanical-control" to StrategyProfile::mechanicalControl
        )

        private val MEMBER_FIELDS = setOf("role", "candidate", "family", "personality", "weights_sha256", "opening_sha256",
            "relative")
        private val ROSTER_FIELDS = setOf("name", "rules", "players", "mode", "status", "note")

        /** Loads and checks the roster at [path]; members resolve through [registry]. */
        fun load(path: Path, registry: ReferencePlayerRegistry = ReferencePlayerRegistry()): ReferenceRoster {
            val bytes = Files.readAllBytes(path)
            val props = Properties().apply { load(bytes.inputStream()) }
            fun fail(message: String): Nothing = throw ReferencePlayerException("$path: $message")
            val keys = props.stringPropertyNames()
            val roster = keys.filter { it.startsWith("roster.") }.associate { it.removePrefix("roster.") to props.getProperty(it) }
            (roster.keys - ROSTER_FIELDS).takeIf { it.isNotEmpty() }?.let { fail("unknown roster field(s) $it") }
            fun need(field: String) = roster[field] ?: fail("no roster.$field")
            val status = Status.of(need("status")) ?: fail("unknown status '${roster["status"]}'")
            val players = need("players").toIntOrNull() ?: fail("players '${roster["players"]}'")

            val memberFields = grouped(keys.filter { it.startsWith("member.") }, "member.", props, ::fail)
            val members = memberFields.map { (name, f) ->
                (f.keys - MEMBER_FIELDS).takeIf { it.isNotEmpty() }?.let { fail("$name: unknown field(s) $it") }
                if (f["role"] != "competitive") fail("$name: a member's role is competitive; diagnostics go under diagnostic.")
                val entry = registry.entries[name] ?: fail("$name is not a registered reference player")
                fun pinned(field: String, actual: String?) {
                    if (f[field] != actual) fail("$name: roster pins $field=${f[field]} but the registry has $actual")
                }
                pinned("candidate", entry.candidate)
                pinned("family", entry.family)
                pinned("personality", entry.personality)
                pinned("weights_sha256", entry.weightsSha256)
                pinned("opening_sha256", entry.openingSha256)
                if (entry.rules != need("rules")) fail("$name plays rules ${entry.rules}, not ${need("rules")}")
                f["relative"]?.let { if (it !in memberFields) fail("$name: relative $it is not a member") }
                val allowProvisional = status != Status.FROZEN
                if (entry.status == ReferencePlayerRegistry.Status.PROVISIONAL && !allowProvisional) {
                    fail("$name is provisional; only an exploratory roster (or an experimental one) may include it")
                }
                Member(name, entry, f["relative"], registry.resolve(name, players, allowProvisional))
            }
            if (members.isEmpty()) fail("no competitive members")

            val diagnostics = grouped(keys.filter { it.startsWith("diagnostic.") }, "diagnostic.", props, ::fail)
                .map { (name, f) ->
                    if (f["role"] != "diagnostic") fail("$name: role must be diagnostic")
                    val build = DIAGNOSTICS[name] ?: fail("unknown diagnostic player '$name'; known: ${DIAGNOSTICS.keys}")
                    Diagnostic(name, f["note"].orEmpty(), build())
                }
            val gaps = keys.filter { it.startsWith("gap.") }.associate { it.removePrefix("gap.") to props.getProperty(it) }
            if (gaps.isNotEmpty() && status != Status.EXPLORATORY) fail("a roster with unfilled slots is exploratory")
            val unknown = keys.filterNot { it.startsWith("roster.") || it.startsWith("member.") ||
                it.startsWith("diagnostic.") || it.startsWith("gap.") }
            if (unknown.isNotEmpty()) fail("unknown key(s) ${unknown.sorted()}")

            return ReferenceRoster(need("name"), need("rules"), players, need("mode"), status,
                MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
                members, diagnostics, gaps, path, registry.development)
        }

        private fun grouped(
            keys: List<String>,
            prefix: String,
            props: Properties,
            fail: (String) -> Nothing
        ): Map<String, Map<String, String>> {
            val out = sortedMapOf<String, MutableMap<String, String>>()
            keys.forEach { key ->
                val rest = key.removePrefix(prefix)
                val field = rest.substringAfterLast('.', "")
                val name = rest.substringBeforeLast('.', "")
                if (name.isEmpty() || field.isEmpty()) fail("malformed key $key")
                out.getOrPut(name) { mutableMapOf() }[field] = props.getProperty(key)
            }
            return out
        }
    }

    enum class Status(val label: String) {
        /** May include provisional members and unfilled slots, disclosed in its report. */
        EXPLORATORY("exploratory"),
        /** Every member published and every slot filled. */
        FROZEN("frozen"),
        /**
         * A fixed set of players for one experiment (Playground PG-07b.2): every slot filled and the file pinned by its
         * digest like a frozen roster, but provisional members allowed, so research profiles can play a challenge
         * without being published. Its results describe those profiles, never the published reference roster.
         */
        EXPERIMENTAL("experimental");

        companion object {
            fun of(label: String): Status? = entries.firstOrNull { it.label == label }
        }
    }

    /** A competitive member: its registry entry, the member it is a relative of, and its resolved profile. */
    class Member(
        val name: String,
        val entry: ReferencePlayerRegistry.Entry,
        val relative: String?,
        val profile: StrategyProfile
    )

    /** A player kept outside competitive aggregates. */
    class Diagnostic(val name: String, val note: String, val profile: StrategyProfile)

    /** Members grouped by family, so relatives are never counted as independent confirmation. */
    val families: Map<String, List<String>> get() = members.groupBy({ it.entry.family }, { it.name })
}
