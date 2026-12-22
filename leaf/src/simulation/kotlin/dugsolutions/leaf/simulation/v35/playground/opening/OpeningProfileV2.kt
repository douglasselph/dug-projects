package dugsolutions.leaf.simulation.v35.playground.opening

import dugsolutions.leaf.simulation.v35.strategy.StrategyLevel
import dugsolutions.leaf.simulation.v35.strategy.StrategyProfile
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.player.decision.DecisionArea
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineDecisionDirector
import dugsolutions.leaf.v35.player.decision.baseline.buy.PurchaseScoreModifier
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * An opening profile in the second file format (Playground PG-07b.2): HB-v39-02-C's code with
 * [DiceLiftPreferenceModifier] on Buy before Battle 1. A separate format, so the first-format profiles (DF-v39-02-A,
 * GF-v39-02-A) and the source files they bind stay unchanged.
 *
 * Its file starts `# leaf-opening-profile-v2 rules=<edition>` and states `id`, `preference` (`dice-lift`),
 * `pips_per_lift_pip`, `description`, and the two source files that decide its play, the modifier and this factory,
 * with their SHA-256 (`code`, `code_sha256`, comma-separated in the order of [CODE]). Loading refuses a missing
 * header, an unknown or missing field, or a changed source. The registry binds the file itself by SHA-256.
 */
class OpeningProfileV2 private constructor(
    val id: String,
    val rules: String,
    val pipsPerLiftPip: Int,
    val description: String
) {
    companion object {
        const val HEADER = "# leaf-opening-profile-v2 rules="
        private const val SOURCE = "src/simulation/kotlin/dugsolutions/leaf/simulation/v35/playground/opening/"
        val CODE = listOf(SOURCE + "DiceLiftPreferenceModifier.kt", SOURCE + "OpeningProfileV2.kt")
        private val FIELDS = setOf("id", "preference", "pips_per_lift_pip", "description", "code", "code_sha256")

        /** True when the file at [path] (relative to [root]) is in this format. */
        fun isV2(root: Path, path: String): Boolean {
            val file = root.resolve(path)
            return Files.isRegularFile(file) && Files.newBufferedReader(file).use { it.readLine().orEmpty() }.startsWith(HEADER)
        }

        /** Loads [path], relative to [root] (the `leaf/` checkout), and checks its source files. */
        fun load(root: Path, path: String): OpeningProfileV2 {
            val file = root.resolve(path)
            fun fail(message: String): Nothing = throw IllegalStateException("$path: $message")
            if (!Files.isRegularFile(file)) fail("opening profile not found")
            val text = String(Files.readAllBytes(file), Charsets.UTF_8)
            val header = text.lineSequence().firstOrNull().orEmpty()
            if (!header.startsWith(HEADER)) fail("not a v2 opening profile (first line must start '$HEADER')")
            val props = Properties().apply { load(text.reader()) }
            val keys = props.stringPropertyNames()
            (keys - FIELDS).takeIf { it.isNotEmpty() }?.let { fail("unknown field(s) $it") }
            (FIELDS - keys).takeIf { it.isNotEmpty() }?.let { fail("missing field(s) $it") }
            if (props.getProperty("preference") != "dice-lift") fail("preference must be dice-lift, not ${props.getProperty("preference")}")
            val code = props.getProperty("code").split(',').map { it.trim() }
            if (code != CODE) fail("code must be ${CODE.joinToString(",")}, not ${code.joinToString(",")}")
            val bound = props.getProperty("code_sha256").split(',').map { it.trim() }
            if (bound.size != code.size) fail("code_sha256 needs one hash per code file")
            code.forEachIndexed { i, source ->
                val codeFile = root.resolve(source)
                if (!Files.isRegularFile(codeFile)) fail("source $source not found")
                val actual = OpeningProfile.sha256(Files.readAllBytes(codeFile))
                if (actual != bound[i]) fail("source changed: $source (sha256 $actual, profile binds ${bound[i]})")
            }
            val pips = props.getProperty("pips_per_lift_pip").toIntOrNull()
                ?: fail("pips_per_lift_pip '${props.getProperty("pips_per_lift_pip")}' is not a whole number")
            return OpeningProfileV2(props.getProperty("id"), header.removePrefix(HEADER).trim(), pips, props.getProperty("description"))
        }

        /** C's director with [modifier] on Buy; a fresh director per seat. */
        fun decisionFactory(modifier: PurchaseScoreModifier): PlayerDecisionFactory = object : PlayerDecisionFactory {
            override fun create(): DecisionDirector =
                HumanBaselineDecisionDirector(purchaseScoreModifier = modifier).createDirector()

            override fun create(strategyRandomizer: StrategyRandomizer): DecisionDirector =
                HumanBaselineDecisionDirector(strategyRandomizer = strategyRandomizer, purchaseScoreModifier = modifier).createDirector()

            override fun create(strategyRandomizer: StrategyRandomizer, reasoningSink: DecisionReasoningSink): DecisionDirector =
                HumanBaselineDecisionDirector(strategyRandomizer = strategyRandomizer, reasoningSink = reasoningSink,
                    purchaseScoreModifier = modifier).createDirector()
        }
    }

    val modifier: DiceLiftPreferenceModifier get() = DiceLiftPreferenceModifier(pipsPerLiftPip)

    fun profile(name: String): StrategyProfile = StrategyProfile(
        name = name,
        levels = DecisionArea.entries.associateWith { StrategyLevel.HUMAN_BASELINE },
        decisionFactory = decisionFactory(modifier)
    )
}
