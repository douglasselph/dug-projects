package dugsolutions.leaf.simulation.v35.strategy.registry

import dugsolutions.leaf.simulation.v35.learning.interaction.modularFactory
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningProfile
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningProfileV2
import dugsolutions.leaf.simulation.v35.playground.opening.OpeningProfileV3
import dugsolutions.leaf.simulation.v35.strategy.StrategyLevel
import dugsolutions.leaf.simulation.v35.strategy.StrategyProfile
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.DecisionArea
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineSettings
import dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality
import dugsolutions.leaf.v35.player.decision.baseline.scoring.PipEquivalents
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyCardCatalog
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyWeights
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * Resolves a named reference player (Playground PG-04) to a [StrategyProfile], verifying on every load that the
 * running checkout still holds exactly the inputs of the candidate record the name is bound to.
 *
 * - The registry ([REGISTRY]) binds a name to one candidate ID and record folder, plus an optional named resource
 *   personality, written by `bin/human_baseline_candidate.py register`. A repeated field, a second name for one
 *   candidate and personality, or an unknown field is an error: a name is never reused for different contents.
 * - Only a published name resolves by default. A provisional name (awaiting the designer's approval) resolves only
 *   with `allowProvisional`. An archive-only or retired name never resolves here: it replays at its own revision
 *   (`bin/human_baseline_candidate.py verify --replay`).
 * - Loading is rejected when the record's `identity.json` does not hash to its ID, or any recorded input (decision
 *   code, build files, card data, weights, Battle-structure file) differs from the checkout, including a file added
 *   to or removed from `src/main`, or the player count lies outside the record's evidence.
 * - A `learned-buy` entry also binds a trained Buy weights file by its SHA-256: it plays the record's code in every
 *   area except Buy, which the weights decide, exactly as the held-out evaluator builds the learned seat. A changed or
 *   missing weights file is rejected like any other changed input.
 * - An `opening-profile` entry (Playground PG-07b.2) binds an opening profile file by its SHA-256: the record's Human
 *   Baseline with that profile's opening Buy preference, which acts only before Battle 1. The profile file in turn
 *   binds its modifier source by SHA-256 ([OpeningProfile]), so neither can change under the name.
 * - The registry and this resolver sit outside the candidate's inputs, so registering another name never changes an
 *   existing candidate. The profile's factory builds a fresh director per seat.
 *
 * Paths are relative to [root], the `leaf/` checkout, as every runtime input is.
 */
class ReferencePlayerRegistry(
    private val root: Path = Path.of(""),
    private val registry: Path = root.resolve(REGISTRY),
    /**
     * An optional development registry (Playground PG-07b.2): research candidates such as an opening-weight sweep,
     * read beside [registry] under the same rules. Its names must be new and provisional; it never changes an entry of
     * [registry].
     */
    val development: Path? = null
) {
    companion object {
        const val REGISTRY = "data/players/reference-players.properties"
        private val FIELDS = setOf("candidate", "record", "revision", "family", "implementation", "status", "rules",
            "players", "parent", "purpose", "registered", "approval", "archived", "personality",
            "weights", "weights_sha256", "opening", "opening_sha256")
        private val REQUIRED = listOf("candidate", "record", "revision", "family", "implementation", "status",
            "rules", "players", "purpose")
        private const val CODE_DIR = "src/main"
        private const val HUMAN_BASELINE = "human-baseline"
        private const val LEARNED_BUY = "learned-buy"
        private const val OPENING_PROFILE = "opening-profile"

        /**
         * Implementations a registry entry may name, each building a fresh director per seat. A Human Baseline entry
         * with a [Entry.personality] plays the recorded code with that named resource personality as its own
         * per-seat settings; without one it is the unmodified path.
         */
        private val IMPLEMENTATIONS: Map<String, (Entry, Path) -> StrategyProfile> = mapOf(
            HUMAN_BASELINE to { entry, _ ->
                StrategyProfile(
                    name = entry.name,
                    levels = DecisionArea.entries.associateWith { StrategyLevel.HUMAN_BASELINE },
                    decisionFactory = entry.personality?.let { id ->
                        val personality = personality(id)
                        PlayerDecisionFactory.humanBaseline(HumanBaselineSettings.of(PipEquivalents.file()) {
                            HumanBaselinePolicy(resourcePersonality = personality)
                        })
                    } ?: PlayerDecisionFactory.humanBaseline()
                )
            },
            // The record's Human Baseline in every area but Buy; the same construction as the held-out evaluator.
            LEARNED_BUY to { entry, root ->
                val plants = PlantCardRegistry().apply {
                    loadFromCsv(root.resolve(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST)).toString(),
                        root.resolve(CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST)).toString())
                }.getAllCards()
                val weights = LearnedBuyCardCatalog.prepare(LearnedBuyWeights.load(root.resolve(entry.weights!!)), plants)
                StrategyProfile(
                    name = entry.name,
                    levels = DecisionArea.entries.associateWith {
                        if (it == DecisionArea.BUY) StrategyLevel.LEARNED_ADAPTIVE else StrategyLevel.HUMAN_BASELINE
                    },
                    decisionFactory = modularFactory(buyWeights = weights, cultivationWeights = null,
                        cultivationSupportWeights = null, wispWeights = null, plantEffectWeights = null,
                        supportWeights = null, battleMainWeights = null)
                )
            },
            // The record's Human Baseline with an opening Buy preference before Battle 1 (PG-07b.2).
            // The file's first line names its format: v1 (OpeningProfile) or v2 (OpeningProfileV2, moderate Dice First).
            OPENING_PROFILE to { entry, root ->
                val path = entry.opening!!
                val (rules, profile) = if (OpeningProfileV3.isV3(root, path)) {
                    OpeningProfileV3.load(root, path).let { it.rules to it.profile(entry.name) }
                } else if (OpeningProfileV2.isV2(root, path)) {
                    OpeningProfileV2.load(root, path).let { it.rules to it.profile(entry.name) }
                } else {
                    OpeningProfile.load(root, path).let { it.rules to it.profile(entry.name) }
                }
                if (rules != entry.rules) throw ReferencePlayerException(
                    "${entry.name}: opening profile $path is for rules $rules, not ${entry.rules}")
                profile
            }
        )

        /** A named resource personality other than neutral (an entry without one is already neutral). */
        private fun personality(id: String): ResourcePersonality {
            val personality = ResourcePersonality.NAMED.firstOrNull { it.id == id }
                ?: throw ReferencePlayerException("Unknown resource personality '$id'; named: " +
                    ResourcePersonality.NAMED.map { it.id })
            if (personality == ResourcePersonality.NEUTRAL) throw ReferencePlayerException(
                "personality=neutral is the unmodified player; leave the field out")
            return personality
        }

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }

    enum class Status(val label: String) {
        PROVISIONAL("provisional"), PUBLISHED("published"), ARCHIVE_ONLY("archive-only"), RETIRED("retired");

        companion object {
            fun of(label: String): Status =
                entries.firstOrNull { it.label == label } ?: throw ReferencePlayerException("Unknown status '$label'")
        }
    }

    data class Entry(
        val name: String,
        val candidate: String,
        val record: String,
        val revision: String,
        val family: String,
        val implementation: String,
        val status: Status,
        val rules: String,
        val players: Set<Int>,
        val parent: String?,
        val purpose: String,
        val approval: String? = null,
        /** A named [ResourcePersonality] id played as per-seat settings, or null for the unmodified policy. */
        val personality: String? = null,
        /** For `learned-buy`: the trained Buy weights file, relative to the checkout, and its SHA-256. */
        val weights: String? = null,
        val weightsSha256: String? = null,
        /** For `opening-profile`: the opening profile file, relative to the checkout, and its SHA-256. */
        val opening: String? = null,
        val openingSha256: String? = null
    )

    class ReferencePlayerException(message: String) : IllegalStateException(message)

    val entries: Map<String, Entry> by lazy { read() }

    /** The profile for [name], after checking its status, the player count and every recorded input. */
    fun resolve(name: String, players: Int, allowProvisional: Boolean = false): StrategyProfile {
        val entry = entries[name]
            ?: throw ReferencePlayerException("Unknown reference player '$name'; registered: ${entries.keys.sorted()}")
        when (entry.status) {
            Status.PUBLISHED -> Unit
            Status.PROVISIONAL -> if (!allowProvisional) throw ReferencePlayerException(
                "$name is provisional: not published until the designer approves it")
            Status.ARCHIVE_ONLY, Status.RETIRED -> throw ReferencePlayerException(
                "$name is ${entry.status.label}: it replays only at revision ${entry.revision} " +
                    "(python3 bin/human_baseline_candidate.py verify --replay ${entry.record})")
        }
        if (players !in entry.players) throw ReferencePlayerException(
            "$name has evidence for ${entry.players.sorted()} players, not $players")
        verify(entry)
        val build = IMPLEMENTATIONS[entry.implementation]
            ?: throw ReferencePlayerException("$name names unknown implementation '${entry.implementation}'")
        return build(entry, root)
    }

    /** Throws unless the checkout holds exactly the inputs recorded for [entry]. */
    fun verify(entry: Entry) {
        val folder = root.resolve(entry.record)
        val identityFile = folder.resolve("identity.json")
        if (!Files.isRegularFile(identityFile)) throw ReferencePlayerException(
            "${entry.name}: record not found at ${entry.record}")
        val bytes = Files.readAllBytes(identityFile)
        val id = sha256(bytes)
        if (id != entry.candidate || folder.fileName.toString() != entry.candidate) throw ReferencePlayerException(
            "${entry.name}: record ${entry.record} does not hash to candidate ${entry.candidate}")
        val identity = RecordJson.parse(String(bytes, Charsets.UTF_8)) as Map<*, *>
        val player = identity["player"] as Map<*, *>
        val rules = identity["rules"] as Map<*, *>
        // A learned buyer's record is the Human Baseline code it plays outside Buy.
        val recordFamily = if (entry.implementation == LEARNED_BUY) HUMAN_BASELINE else entry.family
        if (player["family"] != recordFamily || rules["edition"] != entry.rules) throw ReferencePlayerException(
            "${entry.name}: registry family/rules ($recordFamily/${entry.rules}) disagree with its record " +
                "(${player["family"]}/${rules["edition"]})")
        val inputs = identity["inputs"] as Map<*, *>
        val recorded = listOf("build", "runtime_assets", "code")
            .flatMap { group -> (inputs[group] as Map<*, *>).map { (path, hash) -> path as String to hash as String } }
            .toMap()
        val differences = mutableListOf<String>()
        recorded.forEach { (path, hash) ->
            val file = root.resolve(path)
            when {
                !Files.isRegularFile(file) -> differences += "missing $path"
                sha256(Files.readAllBytes(file)) != hash -> differences += "changed $path"
            }
        }
        val codeRoot = root.resolve(CODE_DIR)
        if (Files.isDirectory(codeRoot)) Files.walk(codeRoot).use { paths ->
            paths.filter { Files.isRegularFile(it) }
                .map { root.relativize(it).toString().replace('\\', '/') }
                .filter { it !in recorded }
                .sorted()
                .forEach { differences += "added $it" }
        }
        entry.weights?.let { path ->
            val file = root.resolve(path)
            when {
                !Files.isRegularFile(file) -> differences += "missing weights $path"
                sha256(Files.readAllBytes(file)) != entry.weightsSha256 -> differences += "changed weights $path"
            }
        }
        entry.opening?.let { path ->
            val file = root.resolve(path)
            when {
                !Files.isRegularFile(file) -> differences += "missing opening profile $path"
                sha256(Files.readAllBytes(file)) != entry.openingSha256 -> differences += "changed opening profile $path"
            }
        }
        if (differences.isNotEmpty()) throw ReferencePlayerException(
            "${entry.name}: incompatible loading, ${differences.size} input(s) differ from candidate " +
                "${entry.candidate.take(12)} (revision ${entry.revision.take(8)}): " +
                differences.take(5).joinToString("; ") + if (differences.size > 5) "; ..." else "")
    }

    private fun read(): Map<String, Entry> {
        if (!Files.isRegularFile(registry)) return emptyMap()
        val fields = rawFields(registry)
        val developmentNames = development?.let { path ->
            if (!Files.isRegularFile(path)) throw ReferencePlayerException("development registry $path not found")
            val extra = rawFields(path)
            extra.keys.filter { it in fields }.takeIf { it.isNotEmpty() }?.let {
                throw ReferencePlayerException("$path: ${it.sorted()} already in $registry; a development name must be new")
            }
            extra.forEach { (name, f) ->
                if (f["status"] != Status.PROVISIONAL.label) throw ReferencePlayerException(
                    "$path: $name is ${f["status"]}; a development candidate is provisional")
            }
            fields.putAll(extra)
            extra.keys
        }.orEmpty()
        val entries = buildEntries(fields)
        // A v3 opening profile is its parent's code with one reweighting: the parent must be a plain Human Baseline
        // entry on the same candidate record.
        entries.filter { it.opening != null && OpeningProfileV3.isV3(root, it.opening) }.forEach { entry ->
            val parent = entries.firstOrNull { it.name == entry.parent } ?: throw ReferencePlayerException(
                "$registry: ${entry.name} is a v3 opening profile without a registered parent")
            if (parent.implementation != HUMAN_BASELINE || parent.personality != null || parent.candidate != entry.candidate)
                throw ReferencePlayerException("$registry: ${entry.name}'s parent ${parent.name} must be a plain " +
                    "Human Baseline entry on the same candidate record")
        }
        check(developmentNames.all { name -> entries.any { it.name == name } })
        return entries.associateBy { it.name }
    }

    /** Names in the development registry, if one is in use. */
    val developmentNames: Set<String> by lazy { development?.let { rawFields(it).keys.toSet() }.orEmpty() }

    private fun rawFields(registry: Path): LinkedHashMap<String, MutableMap<String, String>> {
        val fields = LinkedHashMap<String, MutableMap<String, String>>()
        Files.readAllLines(registry).forEachIndexed { index, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) return@forEachIndexed
            val split = line.indexOf('=')
            if (split <= 0) throw ReferencePlayerException("$registry:${index + 1}: not a key=value line")
            val key = line.substring(0, split).trim()
            val value = line.substring(split + 1).trim()
            val dot = key.indexOf('.')
            if (dot <= 0) throw ReferencePlayerException("$registry:${index + 1}: key '$key' has no field")
            val name = key.substring(0, dot)
            val field = key.substring(dot + 1)
            if (field !in FIELDS) throw ReferencePlayerException("$registry:${index + 1}: unknown field '$field'")
            val entry = fields.getOrPut(name) { LinkedHashMap() }
            if (entry.put(field, value) != null) throw ReferencePlayerException(
                "$registry:${index + 1}: $key is repeated; a name is never reused for different contents")
        }
        return fields
    }

    private fun buildEntries(fields: Map<String, Map<String, String>>): List<Entry> {
        val entries = fields.map { (name, f) ->
            REQUIRED.firstOrNull { it !in f }?.let {
                throw ReferencePlayerException("$registry: $name has no '$it'")
            }
            Entry(
                name = name,
                candidate = f.getValue("candidate"),
                record = f.getValue("record"),
                revision = f.getValue("revision"),
                family = f.getValue("family"),
                implementation = f.getValue("implementation"),
                status = Status.of(f.getValue("status")),
                rules = f.getValue("rules"),
                players = f.getValue("players").split(',').map {
                    it.trim().toIntOrNull() ?: throw ReferencePlayerException("$registry: $name players '$it'")
                }.toSet(),
                parent = f["parent"],
                purpose = f.getValue("purpose"),
                approval = f["approval"],
                personality = f["personality"],
                weights = f["weights"],
                weightsSha256 = f["weights_sha256"],
                opening = f["opening"],
                openingSha256 = f["opening_sha256"]
            ).also {
                it.personality?.let(::personality)
                when (it.implementation) {
                    LEARNED_BUY -> {
                        if (it.weights == null || it.weightsSha256 == null) throw ReferencePlayerException(
                            "$registry: $name is a learned buyer without 'weights' and 'weights_sha256'")
                        if (it.personality != null) throw ReferencePlayerException(
                            "$registry: $name is a learned buyer; a personality acts only on the baseline")
                    }
                    OPENING_PROFILE -> {
                        if (it.opening == null || it.openingSha256 == null) throw ReferencePlayerException(
                            "$registry: $name is an opening profile without 'opening' and 'opening_sha256'")
                        if (it.personality != null || it.weights != null) throw ReferencePlayerException(
                            "$registry: $name is an opening profile; it takes no personality or weights")
                        if (it.family != HUMAN_BASELINE) throw ReferencePlayerException(
                            "$registry: $name is an opening profile of the Human Baseline; family must be $HUMAN_BASELINE")
                    }
                    else -> if (it.weights != null || it.weightsSha256 != null) throw ReferencePlayerException(
                        "$registry: $name binds weights but is not a learned buyer")
                }
                if (it.implementation != OPENING_PROFILE && (it.opening != null || it.openingSha256 != null))
                    throw ReferencePlayerException("$registry: $name binds an opening profile but is not an opening-profile entry")
                if (!Regex("[A-Za-z]+-${Regex.escape(it.rules)}-[A-Z]+").matches(name)) throw ReferencePlayerException(
                    "$registry: $name must carry its rules version and a letter, e.g. HB-${it.rules}-A")
                if (it.status == Status.PUBLISHED && it.approval.isNullOrBlank()) throw ReferencePlayerException(
                    "$registry: $name is published without a recorded approval")
            }
        }
        // A player is its candidate plus its settings: the same code with another personality is another player.
        entries.groupBy { listOf(it.candidate, it.personality, it.weightsSha256, it.openingSha256) }.filterValues { it.size > 1 }
            .forEach { (key, named) ->
                throw ReferencePlayerException("$registry: candidate ${key[0]!!.take(12)}" +
                    (key[1]?.let { " with personality $it" } ?: "") +
                    (key[2]?.let { " with weights ${it.take(12)}" } ?: "") +
                    (key[3]?.let { " with opening profile ${it.take(12)}" } ?: "") + " is registered as ${named.map { it.name }}")
            }
        entries.forEach { entry ->
            if (entry.parent != null && entry.parent !in fields) throw ReferencePlayerException(
                "$registry: ${entry.name} names unknown parent '${entry.parent}'")
        }
        return entries
    }
}
