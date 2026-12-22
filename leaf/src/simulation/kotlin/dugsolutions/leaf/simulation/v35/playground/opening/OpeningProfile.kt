package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.simulation.v35.strategy.StrategyLevel
import dugsolutions.leaf.simulation.v35.strategy.StrategyProfile
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.DecisionArea
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineDecisionDirector
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Properties

/**
 * A named opening profile (Playground PG-07b.2): HB-v39-02-C's code with an [OpeningPreferenceModifier] on Buy.
 *
 * Its file (`data/players/opening/<id>.properties`) starts `# leaf-opening-profile-v1 rules=<edition>` and states
 * `id`, `preference`, `nudge_pips`, `description`, and the two source files that decide its play, the modifier and
 * this factory, with their SHA-256 (`code`, `code_sha256`, comma-separated in the order of [CODE]). Loading refuses a
 * file without that header, an unknown or missing field, or a changed source file, so a profile never silently plays
 * different code or parameters. The registry binds the profile file itself by SHA-256. Every other input of the player
 * is HB-v39-02-C's record, which the registry checks as for C.
 */
class OpeningProfile private constructor(
    val id: String,
    val rules: String,
    val preference: OpeningPreference,
    val nudgePips: Int,
    val description: String,
    val code: String,
    val codeSha256: List<String>
) {
    companion object {
        const val DIRECTORY = "data/players/opening"
        private const val SOURCE = "src/simulation/kotlin/dugsolutions/leaf/simulation/v35/playground/opening/"
        val CODE = listOf(SOURCE + "OpeningPreferenceModifier.kt", SOURCE + "OpeningProfile.kt")
        private const val HEADER = "# leaf-opening-profile-v1 rules="
        private val FIELDS = setOf("id", "preference", "nudge_pips", "description", "code", "code_sha256")

        /** Loads [path], relative to [root] (the `leaf/` checkout), and checks the modifier's source file. */
        fun load(root: Path, path: String): OpeningProfile {
            val file = root.resolve(path)
            fun fail(message: String): Nothing = throw IllegalStateException("$path: $message")
            if (!Files.isRegularFile(file)) fail("opening profile not found")
            val text = String(Files.readAllBytes(file), Charsets.UTF_8)
            val header = text.lineSequence().firstOrNull().orEmpty()
            if (!header.startsWith(HEADER)) fail("not an opening profile (first line must start '$HEADER')")
            val rules = header.removePrefix(HEADER).trim()
            val props = Properties().apply { load(text.reader()) }
            val keys = props.stringPropertyNames()
            (keys - FIELDS).takeIf { it.isNotEmpty() }?.let { fail("unknown field(s) $it") }
            (FIELDS - keys).takeIf { it.isNotEmpty() }?.let { fail("missing field(s) $it") }
            val code = props.getProperty("code").split(',').map { it.trim() }
            if (code != CODE) fail("code must be ${CODE.joinToString(",")}, not ${code.joinToString(",")}")
            val bound = props.getProperty("code_sha256").split(',').map { it.trim() }
            if (bound.size != code.size) fail("code_sha256 needs one hash per code file")
            val actual = code.map { path ->
                val codeFile = root.resolve(path)
                if (!Files.isRegularFile(codeFile)) fail("source $path not found")
                sha256(Files.readAllBytes(codeFile))
            }
            code.indices.filter { actual[it] != bound[it] }.takeIf { it.isNotEmpty() }?.let { changed ->
                fail("source changed: " + changed.joinToString { "${code[it]} (sha256 ${actual[it]}, profile binds ${bound[it]})" })
            }
            val nudge = props.getProperty("nudge_pips").toIntOrNull() ?: fail("nudge_pips '${props.getProperty("nudge_pips")}' is not a whole number")
            return OpeningProfile(props.getProperty("id"), rules, OpeningPreference.of(props.getProperty("preference")), nudge,
                props.getProperty("description"), code.joinToString(","), actual)
        }

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        /** C's director with [modifier] on Buy; a fresh director per seat, as C's own factory builds. */
        fun decisionFactory(modifier: OpeningPreferenceModifier): PlayerDecisionFactory = object : PlayerDecisionFactory {
            override fun create(): DecisionDirector =
                HumanBaselineDecisionDirector(purchaseScoreModifier = modifier).createDirector()

            override fun create(strategyRandomizer: StrategyRandomizer): DecisionDirector =
                HumanBaselineDecisionDirector(strategyRandomizer = strategyRandomizer, purchaseScoreModifier = modifier).createDirector()

            override fun create(strategyRandomizer: StrategyRandomizer, reasoningSink: DecisionReasoningSink): DecisionDirector =
                HumanBaselineDecisionDirector(strategyRandomizer = strategyRandomizer, reasoningSink = reasoningSink,
                    purchaseScoreModifier = modifier).createDirector()
        }
    }

    val modifier: OpeningPreferenceModifier get() = OpeningPreferenceModifier(preference, nudgePips)

    fun profile(name: String): StrategyProfile = StrategyProfile(
        name = name,
        levels = DecisionArea.entries.associateWith { StrategyLevel.HUMAN_BASELINE },
        decisionFactory = decisionFactory(modifier)
    )
}
