package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.effect.EffectDecisionMechanism
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectDecisionRequirements
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.player.decision.baseline.effect.HumanBaselineEffectStrategy
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.koin.dsl.koinApplication
import java.io.File

/**
 * R-07: how the Human Baseline handles every official card today, generated from the live
 * registries and source so it stays current while the card-play batches (R-08 to R-19) change it.
 *
 * Status per card:
 * - **first legal**: at least one decision the effect asks for falls back to the first legal option;
 * - **card-specific**: the effect is named in Human Baseline decision logic, or its scorer adds influences;
 * - **flat score**: only the card's flat Cultivation/Battle base scores distinguish it.
 *
 * "Named in decision logic" is a source scan for `GameEffect.<EFFECT>` under the Human Baseline
 * package (excluding the one-file-per-card scorers and their registry). It shows where card
 * knowledge lives; it does not judge whether that knowledge is good. The guide records that.
 *
 * Regenerate: `./gradlew runCardPlayInventory`, or run [main] from `leaf/`.
 */
object CardPlayInventory {
    const val OUTPUT = "doc/policies/human-baseline/CARD_PLAY_INVENTORY.md"
    private const val BASELINE_SOURCE = "src/main/kotlin/dugsolutions/leaf/v35/player/decision/baseline"

    /** Card-play batches from TASKS.md *Road to research*. */
    val BATCHES: Map<String, String> = linkedMapOf(
        "R-08" to "Root Transplant|Root Loot|Root Recall|Root & Scoot",
        "R-10" to "Root Double Down|Root Four More|Root Well|Root Kindred",
        "R-11" to "Root on a Roll|Root Awakening|Root Appreciation|Root Cause",
        "R-13" to "Shift Happens|Vine and Again|Vine and Punishment|Vine Yield",
        "R-14" to "Low & Behold|Parting Thorn|Saplink Trellis|Vine and Dine",
        "R-15" to "Reap What You Roll|Berry Tasty|Rise and Vine|Vine's the Limit",
        "R-16" to "Alluring Nectar|Bloom Backbone|Sapping Snapdragon|Someday Sunflower",
        "R-17" to "Bee-loved Bloom|Bloom Backflip|Gust of Petals|Petal To Die 4",
        "R-18" to "Bursting Blossom|Forget-Me-Not|O Edelweiss|Queen's Blossom"
    )

    /** Decision mechanisms answered by an [HumanBaselineEffectStrategy] method, by method name. */
    private val STRATEGY_METHODS: Map<EffectDecisionMechanism, String> = mapOf(
        EffectDecisionMechanism.EFFECT_DIE to "chooseDie",
        EffectDecisionMechanism.EFFECT_BATTLE_DIE to "chooseBattleDie",
        EffectDecisionMechanism.EFFECT_ROOT_WELL_BATTLE to "chooseRootWellBattle",
        EffectDecisionMechanism.EFFECT_CROSS_PLAYER_DIE_SWAP to "chooseCrossPlayerDieSwap",
        EffectDecisionMechanism.EFFECT_OPTIONAL_DIE to "chooseOptionalDie",
        EffectDecisionMechanism.EFFECT_DICE_SET to "chooseDice",
        EffectDecisionMechanism.EFFECT_DIE_PAIR to "chooseDiePair",
        EffectDecisionMechanism.EFFECT_OPTIONAL_DIE_PAIR to "chooseOptionalDiePair",
        EffectDecisionMechanism.EFFECT_CRITTER_AND_DIE to "chooseCritterAndDie",
        EffectDecisionMechanism.EFFECT_PETAL_TO_DIE_4 to "choosePetalToDie4",
        EffectDecisionMechanism.EFFECT_PETAL_D4_SOURCE to "choosePetalD4Source",
        EffectDecisionMechanism.EFFECT_BEE_SOURCE to "chooseBeeSource",
        EffectDecisionMechanism.EFFECT_BUTTERFLY_TARGET to "chooseButterflyTarget",
        EffectDecisionMechanism.EFFECT_OPTIONAL_PLANT to "chooseOptionalPlant",
        EffectDecisionMechanism.EFFECT_OPPONENT_PLANT_WOUND to "chooseOpponentPlantWound",
        EffectDecisionMechanism.EFFECT_PLANT_EFFECT to "choosePlantEffect",
        EffectDecisionMechanism.EFFECT_O_EDELWEISS to "chooseOEdelweiss",
        EffectDecisionMechanism.EFFECT_WISPS_TO_KEEP to "chooseWispsToKeep",
        EffectDecisionMechanism.EFFECT_DIE_SIZE to "chooseDieSize",
        EffectDecisionMechanism.EFFECT_PLAYER to "choosePlayer",
        EffectDecisionMechanism.EFFECT_STRIKE_ROW to "chooseStrikeRow",
        EffectDecisionMechanism.EFFECT_DRAW_OR_VINE to "chooseDrawOrVine",
        EffectDecisionMechanism.EFFECT_WISP_TO_STEAL to "chooseWispTransfer",
        EffectDecisionMechanism.EFFECT_WISP_TO_GIVE to "chooseWispTransfer",
        EffectDecisionMechanism.EFFECT_TRANSPLANT_PAIR to "chooseTransplant",
        EffectDecisionMechanism.EFFECT_SHIFT_TARGET to "chooseShiftTarget"
    )

    data class Row(
        val kind: String,
        val id: String,
        val title: String,
        val batch: String,
        val effects: List<GameEffect>,
        val flatScores: String,
        val decisions: List<EffectDecisionMechanism>,
        val firstLegal: List<EffectDecisionMechanism>,
        val logic: List<String>,
        val status: String
    )

    @JvmStatic
    fun main(args: Array<String>) {
        val out = File(args.firstOrNull() ?: OUTPUT)
        out.writeText(markdown(build()))
        println("CARD_PLAY_INVENTORY ${out.path}")
        val calibration = File(args.getOrNull(1) ?: CardCalibrationTable.OUTPUT)
        calibration.writeText(CardCalibrationTable.markdown(CardCalibrationTable.build()))
        println("CARD_CALIBRATION ${calibration.path}")
    }

    fun build(sourceRoot: File = File(BASELINE_SOURCE)): List<Row> {
        val application = koinApplication { modules(appModules) }
        try {
            val koin = application.koin
            val plants = koin.get<PlantCardRegistry>().apply {
                loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST), CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
            }
            val wisps = koin.get<WispCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.WISP_LIST)) }
            val rounds = koin.get<RoundCardRegistry>().apply { loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)) }
            val scorers = HumanBaselineCardScorerRegistry()
            val logic = effectMentions(sourceRoot)
            val implemented = overriddenChoices(File(sourceRoot, "effect/HumanBaselineEffectStrategy.kt"))
            val batchOf = BATCHES.flatMap { (batch, titles) -> titles.split('|').map { it to batch } }.toMap()

            fun row(kind: String, id: String, title: String, batch: String, effects: List<GameEffect>, flat: String,
                    influences: Boolean): Row {
                val decisions = effects.flatMap { effect ->
                    GameEffectDecisionRequirements.forEffect(effect)?.let { it.cultivation + it.battle }.orEmpty()
                }.distinct().sortedBy { it.name }
                val firstLegal = decisions.filter { mechanism -> STRATEGY_METHODS[mechanism]?.let { it !in implemented } == true }
                val where = effects.flatMap { logic[it].orEmpty() }.distinct().sorted()
                val status = when {
                    firstLegal.isNotEmpty() -> "first legal"
                    where.isNotEmpty() || influences -> "card-specific"
                    else -> "flat score"
                }
                return Row(kind, id, title, batch, effects, flat, decisions, firstLegal, where, status)
            }

            val plantRows = plants.getAllCards().sortedWith(compareBy({ it.type.ordinal }, { it.cost }, { it.name })).map { card ->
                val scorer = scorers.forPlant(card)
                row(card.type.name.lowercase().replaceFirstChar { it.uppercase() }, card.name, card.title,
                    batchOf[card.title] ?: "?", listOf(card.effect),
                    "${scorer.cultivationPlayBase} / ${scorer.battlePlayBase}", scorer.influencers.isNotEmpty())
            }
            val wispRows = wisps.getAllCards().sortedBy { it.name }.map { card ->
                val scorer = scorers.forWisp(card)
                row(if (card.name == "Wisp_Quake") "Wisp event" else "Wisp", card.name, card.title, "R-19",
                    listOf(card.effect), "${scorer.cultivationPlayBase} / ${scorer.battlePlayBase}", scorer.influencers.isNotEmpty())
            }
            val roundRows = rounds.getAllCards().sortedWith(compareBy({ it.type.ordinal }, { it.name })).map { card ->
                row("Round ${card.type.name.lowercase()}", card.name,
                    "${card.firstEffect.title} / ${card.secondEffect.title}", "R-19",
                    listOf(card.firstEffect.effect, card.secondEffect.effect), "—", false)
            }
            return plantRows + wispRows + roundRows
        } finally {
            application.close()
        }
    }

    /**
     * Choice methods [HumanBaselineEffectStrategy] overrides, read from its source: reflection also sees the
     * interface defaults Kotlin compiles into the class, which would hide first-legal fallbacks.
     */
    private fun overriddenChoices(file: File): Set<String> {
        require(file.isFile) { "Missing ${HumanBaselineEffectStrategy::class.simpleName} source: $file" }
        return Regex("""override fun (choose[A-Za-z0-9]*)\(""").findAll(file.readText()).map { it.groupValues[1] }.toSet()
    }

    /** Effect name → Human Baseline source files (simple names) that refer to `GameEffect.<name>`. */
    private fun effectMentions(root: File): Map<GameEffect, Set<String>> {
        require(root.isDirectory) { "Run from leaf/: missing $root" }
        val pattern = Regex("""GameEffect\.([A-Z0-9_]+)""")
        val known = GameEffect.entries.associateBy { it.name }
        val result = mutableMapOf<GameEffect, MutableSet<String>>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .filterNot { file ->
                val path = file.invariantSeparatorsPath
                "/card/plant/" in path || "/card/wisp/" in path || file.name == "HumanBaselineCardScorerRegistry.kt"
            }
            .forEach { file ->
                pattern.findAll(file.readText()).mapNotNull { known[it.groupValues[1]] }.toSet().forEach { effect ->
                    result.getOrPut(effect) { sortedSetOf() } += file.nameWithoutExtension
                }
            }
        return result
    }

    fun markdown(rows: List<Row>): String = buildString {
        appendLine("# Card-play inventory · Human Baseline")
        appendLine()
        appendLine("Generated by `CardPlayInventory` (R-07) from the live registries and source; do not edit by hand. " +
            "Regenerate with `./gradlew runCardPlayInventory`. `CardPlayInventoryTest` fails when this file is stale.")
        appendLine()
        appendLine("Rules: ${ResearchIdentity.EDITION}. The agreed human use for each card lives in " +
            "[CARD_PLAY_GUIDE.md](CARD_PLAY_GUIDE.md).")
        appendLine()
        appendLine("**Status:** *first legal* = a decision the effect asks for takes the first legal option; " +
            "*card-specific* = the effect is named in Human Baseline decision logic or its scorer adds influences; " +
            "*flat score* = only its flat Cultivation / Battle base scores set it apart. " +
            "*Logic* lists the Human Baseline files naming the effect (a pointer to where card knowledge lives, not a judgment of it).")
        appendLine()
        val counts = rows.groupingBy { it.status }.eachCount()
        appendLine("**Totals:** ${rows.size} cards: " + listOf("first legal", "card-specific", "flat score")
            .joinToString(", ") { "${counts[it] ?: 0} $it" } + ".")
        appendLine()
        val sections = listOf("Roots" to "Root", "Vines" to "Vine", "Flowers" to "Flower", "Wisps" to "Wisp", "Round cards" to "Round")
        for ((kind, prefix) in sections) {
            val group = rows.filter { it.kind.startsWith(prefix) }
            appendLine("## $kind")
            appendLine()
            appendLine("| Batch | ID | Card | Effect | Flat C / B | Decisions | Status | Logic |")
            appendLine("|---|---|---|---|---|---|---|---|")
            for (r in group) {
                val decisions = r.decisions.joinToString(", ") { m ->
                    m.name.removePrefix("EFFECT_").lowercase() + if (m in r.firstLegal) " **(first legal)**" else ""
                }.ifEmpty { "—" }
                appendLine("| ${r.batch} | `${r.id}` | ${r.title} | ${r.effects.joinToString(" / ") { "`${it.name}`" }} | " +
                    "${r.flatScores} | $decisions | ${r.status} | ${r.logic.joinToString(", ").ifEmpty { "—" }} |")
            }
            appendLine()
        }
    }
}
