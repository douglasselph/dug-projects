package dugsolutions.leaf.v35.player.decision.baseline.scoring

import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselineSettings
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties
import kotlin.math.roundToInt

/**
 * The one value scale (designer, 17 Dec 2026): drawing a die is worth its average roll, and in
 * Cultivation every choice scores [ORIGIN] plus [POINTS_PER_PIP] points per expected pip gained.
 */
object PipScale {
    const val ORIGIN = LegacyPreferenceBridge.CULTIVATION_DRAW_ORIGIN
    const val POINTS_PER_PIP = LegacyPreferenceBridge.POINTS_PER_EXPECTED_PIP

    fun points(pips: Double): Int = (pips * POINTS_PER_PIP).roundToInt()
}

/**
 * Weights, in pips, for effects with no direct pip value. The values live in
 * `data/ai/human-baseline-pip-equivalents.properties` so the designer can read and edit them;
 * that file documents each weight and the designer scenarios that set it. Every key is required
 * and an unknown key is an error, so the file and the code cannot drift apart.
 */
class PipEquivalents private constructor(private val values: Map<String, Double>) {
    companion object {
        const val FILE = "data/ai/human-baseline-pip-equivalents.properties"

        val KEYS: List<String> = listOf(
            "vp", "vp.last_cultivation_round",
            "buy.new_cost_reached", "buy.plant_uses_per_round", "buy.battle_round_factor", "buy.growth_pop_use_share",
            "buy.die_per_lift_pip", "buy.die_per_pip_below_target", "buy.die_target_average", "buy.dice_minimum",
            "buy.die_short_per_pip", "buy.die_last_battle_share", "buy.close_call_band",
            "water", "water.last",
            "mulch.battle_premium",
            "butterfly", "butterfly.refresh_due", "butterfly.rounds_per_use",
            "bee.held", "worm.held",
            "sunlight", "sunlight.battle_next", "sunlight.per_held", "sunlight.surplus",
            "refresh.last_ready", "refresh.restored_max", "refresh.two_ready", "refresh.two_ready_restored_max",
            "hold_for_battle.max",
            "upgrade.per_power_behind", "upgrade.behind_max", "upgrade.per_later_round", "upgrade.later_rounds_max",
            "worm.flip_cost", "reserve.per_unit",
            "transplant.spent_swap", "transplant.itself_last",
            "shift.ready_later_share",
            "wound.snip_battle", "deny.share",
            "die.gained_per_cultivation_round"
        )

        private val fromFile: PipEquivalents by lazy { load(Path.of(FILE)) }

        /** The weights in [FILE], read once per JVM. */
        fun file(): PipEquivalents = fromFile

        /**
         * The weights the Human Baseline plays with: those of the seat now deciding (see [HumanBaselineSettings]),
         * or [file] outside any seat.
         */
        val current: PipEquivalents get() = HumanBaselineSettings.activeWeights() ?: fromFile

        fun load(path: Path): PipEquivalents {
            require(Files.exists(path)) { "Human Baseline weights file not found: $path (run from leaf/)" }
            val props = Properties()
            Files.newInputStream(path).use(props::load)
            return parse(props.stringPropertyNames().associateWith { props.getProperty(it) })
        }

        fun parse(raw: Map<String, String>): PipEquivalents {
            val unknown = raw.keys - KEYS.toSet()
            require(unknown.isEmpty()) { "Unknown Human Baseline weight(s): ${unknown.sorted()}" }
            val missing = KEYS.filterNot { it in raw }
            require(missing.isEmpty()) { "Missing Human Baseline weight(s): $missing" }
            return PipEquivalents(KEYS.associateWith { key ->
                val value = raw.getValue(key).trim().toDoubleOrNull()
                require(value != null && value.isFinite()) { "Weight '$key' is not a number: ${raw[key]}" }
                value
            })
        }
    }

    operator fun get(key: String): Double = requireNotNull(values[key]) { "Unknown weight '$key'" }

    /** [get] converted to Cultivation points. */
    fun points(key: String): Int = PipScale.points(get(key))

    val vp get() = get("vp")
    val vpLastCultivationRound get() = get("vp.last_cultivation_round")
    val newCostReached get() = get("buy.new_cost_reached")
    val water get() = get("water")
    val waterLast get() = get("water.last")
    val mulchBattlePremium get() = get("mulch.battle_premium")
    val butterfly get() = get("butterfly")
    val butterflyRefreshDue get() = get("butterfly.refresh_due")

    /** A new copy with [overrides] applied; for tests and tuning. */
    fun with(vararg overrides: Pair<String, Double>): PipEquivalents {
        overrides.forEach { (key, _) -> require(key in KEYS) { "Unknown weight '$key'" } }
        return PipEquivalents(values + overrides)
    }
}
