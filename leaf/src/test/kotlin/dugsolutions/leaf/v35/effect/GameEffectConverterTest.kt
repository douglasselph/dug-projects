package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.common.CardDataFiles
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class GameEffectConverterTest {

    private val converter = GameEffectConverter()

    @Test
    fun invoke_whenEffectKnown_returnsExpectedGameEffect() {
        // Act
        val result = converter("Gain 1 VP")

        // Assert
        assertEquals(GameEffect.GAIN_ONE_VP, result)
    }

    @Test
    fun invoke_whenFormattingDiffers_stillReturnsExpectedGameEffect() {
        // Arrange
        val effectText = """

            GAIN   1   VP

        """.trimIndent()

        // Act
        val result = converter(effectText)

        // Assert
        assertEquals(GameEffect.GAIN_ONE_VP, result)
    }

    @Test
    fun invoke_whenSmartPunctuationDiffers_stillReturnsExpectedGameEffect() {
        // Arrange
        val effectText = """
            Gain 1 Water.
            <battle/> May spend 1 Water to reroll 2 of your dice, or 1 of your opponent’s.
        """.trimIndent()

        // Act
        val result = converter(effectText)

        // Assert
        assertEquals(
            GameEffect.GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE,
            result
        )
    }

    @Test
    fun invoke_whenSnipHappensUsesCurrentWoundText_returnsExpectedGameEffect() {
        val result = converter(
            """
            Wound 1 card of your choice of an opponent's.
            You must choose a face up card first if there is one.
            """.trimIndent()
        )

        assertEquals(
            GameEffect.WOUND_OPPONENT_PLANT_OF_YOUR_CHOICE,
            result
        )
    }

    @Test
    fun invoke_whenEffectUnknown_returnsUnknownAndReportsSource() {
        // Arrange
        var reportedSource: String? = null
        var reportedText: String? = null
        val converter = GameEffectConverter { sourceName, effectText ->
            reportedSource = sourceName
            reportedText = effectText
        }

        // Act
        val result = converter(
            effectText = "This is not a real Leaf & Let Die effect.",
            sourceName = "Test_Card"
        )

        // Assert
        assertEquals(GameEffect.UNKNOWN, result)
        assertEquals("Test_Card", reportedSource)
        assertEquals("This is not a real Leaf & Let Die effect.", reportedText)
    }

    @Test
    fun novemberV38PlantTextChanges_remainOnTheirExistingMechanics() {
        val expected = listOf(
            "Raise ×2 one die" to GameEffect.DOUBLE_ONE_DIE,
            "Raise a die +4" to GameEffect.RAISE_DIE_PLUS_4,
            "Raise any die +1. <battle/> Remove all your dice from one Strike Square, you no longer participate in that strike." to GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE,
            "<cultivation/> Discard up to 2 dice; draw that many. <battle/> Reroll 1 die." to GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            "<cultivation/> Reroll 1 die. On a 3, draw a die. <battle/> Choose 1 Strike row. Reduce all opponent dice there by 3." to GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3,
            "Raise any die +1" to GameEffect.RAISE_ANY_DIE_PLUS_1,
            "Raise all your dice +2" to GameEffect.RAISE_ALL_DICE_PLUS_2,
            "Trash a worm or bee to Raise any die by 5" to GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5,
            "Raise all your D8s +1" to GameEffect.RAISE_ALL_D8S_PLUS_1,
            "For each Root or Vine, Raise any die +1" to GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE,
            "For each grafted Vine or Flower, Raise any die +1" to GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            "Raise any die +2. <battle/> In its Strike Row, reduce all opposing dice by 2; Raise it by the total reduced." to GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW,
            "Draw 1 die. <battle/> You must swap 2 of your dice; Raise 1 of them +2." to GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE,
            "Raise a die +1. <battle/> Flip each opposing die higher than it in its Strike Row." to GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            "Raise a die +1 then for each die showing its maximum value, draw 1 die" to GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE
        )
        expected.forEach { (wording, effect) ->
            assertEquals(effect, converter(wording), "v38 changed wording: $wording")
        }
    }

    @Test
    fun v38WispResolveText_mapsToTheExistingEarlyStrikeEffect() {
        assertEquals(
            GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW,
            converter("<battle/> Battle Only: Immediately finish 1 Strike: Resolve → Doom → Cleanup.")
        )
    }

    /**
     * Contract test against the v35 CSV source of truth.
     *
     * This deliberately reads the actual card CSV files rather than duplicating
     * their effect strings in test code. It catches both:
     *
     * 1. A CSV effect whose text no longer maps to a GameEffect.
     * 2. An active non-UNKNOWN GameEffect that is no longer represented by any CSV effect.
     *
     * Retired compatibility enums are intentionally excluded while older focused
     * tests/scenarios are migrated; current CSV data never produces them.
     */
    @Test
    fun currentCatalogText_isRecognizedWithoutPretendingToBeImplemented() {
        val newTextByEffect = listOf(
            "Upgrade 1 die by 2 steps if it shows 3; otherwise, 1 step. Use the new die now." to GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
            "Gain 1 worm. Each worm <worm/> is worth 1 more this round. <battle/> Playing a Worm costs no Support Action." to GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT,
            "Raise one die +1 per grafted Flower" to GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER,
            "For each Root or Vine, Raise 2 dice +1" to GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE,
            "Raise all your D8s +2" to GameEffect.RAISE_ALL_D8S_PLUS_2,
            "Gain or steal a Butterfly. Turn all your Butterflies face up. <battle/> Using a Butterfly costs no Support Action." to GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT,
            "For each grafted Vine or Flower, Raise all your dice +1" to GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            "Gain 2 Sunlight" to GameEffect.GAIN_TWO_SUNLIGHT_TOKENS,
            "Gain or Steal a Bee <bee/>. Each of your bees is worth 2 more this round. <battle/> Using a Bee costs no Support Action." to GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT,
            "Flip one of your dice. <battle/> Flip an opponent's die." to GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE,
            "Gain a D4. Use it now. Then discard any number of D4's. Draw a die for each D4 discarded." to GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S,
            "Choose any 1 die from your Discard. Use it now." to GameEffect.USE_DIE_FROM_DISCARD_NOW,
            "Choose 1 player with Wisps. They Trash 1." to GameEffect.CHOOSE_PLAYER_WITH_WISPS_TRASH_ONE,
            "Each player with Wisps Trashes 1" to GameEffect.EACH_PLAYER_WITH_WISPS_TRASH_ONE,
            "<battle/> Immediately finish any unresolved Strike: Resolve → Doom → Cleanup." to GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW,
            "Gain up to a D12. Place in Discard." to GameEffect.GAIN_UP_TO_D12_TO_DISCARD,
            "Gain up to a D8. Use it now." to GameEffect.GAIN_UP_TO_D8_AND_USE_NOW
        )
        assertEquals(17, newTextByEffect.size)
        val executor = DefaultGameEffectExecutor()
        for ((text, effect) in newTextByEffect) {
            assertEquals(effect, converter(text), text)
            if (effect in CardEffectReadiness.pending) {
                assertFalse(executor.supports(effect), "Premature handler for $effect")
            } else {
                assertTrue(executor.supports(effect), "Known compatible handler missing for $effect")
            }
        }
        assertTrue(DefaultGameEffectExecutor().supports(GameEffect.DISTRIBUTE_FOUR_RAISES))
        // Changed quantities or targeting are not approximate legacy aliases.
        assertTrue(converter("Gain up to a D10. Use it now.") == GameEffect.UNKNOWN)
    }

    @Test
    fun csvSources_andGameEffects_areInSync() {
        // Arrange
        val sourceEffects = readAllSourceEffects()

        // Act
        val converted = sourceEffects.map { source ->
            source to converter(
                effectText = source.effectText,
                sourceName = source.cardName
            )
        }

        // Assert
        val unknown = converted.filter { (_, effect) ->
            effect == GameEffect.UNKNOWN
        }

        assertTrue(
            unknown.isEmpty(),
            buildString {
                appendLine("These CSV effects are not recognized by GameEffectConverter:")
                unknown.forEach { (source, _) ->
                    appendLine(
                        "  ${source.fileName} | ${source.cardName} | " +
                            "${source.columnName}: ${source.effectText.singleLine()}"
                    )
                }
            }
        )

        val representedEffects = converted
            .map { (_, effect) -> effect }
            .toSet()

        val retiredCompatibilityEffects = setOf(
            // Superseded by the December exports.
            GameEffect.CHOOSE_PLAYER_WITH_WISPS_TRASH_ONE,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO,
            GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.DOUBLE_ONE_DIE,
            GameEffect.DRAW_TWO_DICE,
            GameEffect.EACH_OPPONENT_TRASH_ONE_WISP,
            GameEffect.EACH_PLAYER_WITH_WISPS_TRASH_ONE,
            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE,
            GameEffect.FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE,
            GameEffect.GAIN_ANY_DIE_TO_DISCARD,
            GameEffect.GAIN_ANY_ROOT_OR_VINE,
            GameEffect.GAIN_D20_TO_DISCARD,
            GameEffect.GAIN_ONE_WISP,
            GameEffect.GAIN_UP_TO_D8_AND_USE_NOW,
            GameEffect.GAIN_VP_PER_ONE_SHOWING,
            GameEffect.GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE,
            GameEffect.MULCH_DIE_FROM_DISCARD,
            GameEffect.RAISE_ALL_D8S_PLUS_2,
            GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.RAISE_ALL_DICE_PLUS_2,
            GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE,
            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE,
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER,
            GameEffect.REFRESH_CREATURE,
            GameEffect.REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN,
            GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.SET_DIE_UP_TO_D12_TO_MAX,
            GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5,
            GameEffect.USE_DIE_FROM_DISCARD_NOW,

            // Historical official text now superseded by authoritative CSV effects.
            GameEffect.UPGRADE_DIE_AND_USE_NOW,
            GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE,
            GameEffect.RAISE_ANY_DIE_PLUS_1,
            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_PLUS_1_THIS_ROUND,
            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE,
            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.RAISE_ALL_D8S_PLUS_1,
            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_PLUS_2_THIS_ROUND,
            GameEffect.GAIN_OR_STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES,
            GameEffect.GAIN_OR_STEAL_D4_THEN_DISCARD_D4S_AND_DRAW,
            GameEffect.ROLL_DIE_FROM_DISCARD_INTO_HAND,
            GameEffect.GAIN_D10_TO_DISCARD,
            GameEffect.GAIN_D12_TO_DISCARD,
            GameEffect.RESEARCH_NO_EFFECT, // calibration-only, never canonical CSV
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20,
            GameEffect.RESEARCH_DRAW_FOUR_DICE,
            GameEffect.RESEARCH_GAIN_TWENTY_VP,
            GameEffect.GAIN_WORM_AND_BOOST_WORMS_THIS_ROUND,
            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE,
            GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE,
            GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_THIS_ROUND,
            GameEffect.GAIN_D4_SET_TO_4_OR_TRASH_D4_RAISE_ALL_DICE_PLUS_4,
            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3,
            retiredSunlightEffect, // retired Sunlight tombstone: historical metadata only

            GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE,
            GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE,
            GameEffect.FLIP_OWN_PLANT_OR_WOUND_EACH_OPPONENT_IN_BATTLE,
            GameEffect.LIMIT_WISPS_AND_TRASH_EXCESS,
            GameEffect.RAISE_D8_PLUS_1, // research-only experimental effect

            GameEffect.DISCARD_UP_TO_3_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE, // research-only Root Recall variant

            GameEffect.UPGRADE_DIE_AND_USE_NOW_NO_REWARDS, // research-only Compost decision-dominance variant

            GameEffect.RAISE_LOWEST_DIE_PLUS_1, // research-only experimental effect

            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_ONLY_THEN_CYCLE_D4S, // research-only Petal To Die 4 variant
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_ONLY_THEN_CYCLE_D4S, // research-only Petal To Die 4 variant
            GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S, // research-only Petal To Die 4 variant
            GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S, // research-only Petal To Die 4 variant

            GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3, // research-only Vine and Punishment variant
            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW, // research-only Sapping Snapdragon variant
            GameEffect.STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES,
            GameEffect.STEAL_RANDOM_WISP_FROM_ALL_OPPONENTS,
            GameEffect.STEAL_RANDOM_WISP_FROM_ONE_OPPONENT,
            GameEffect.WOUND_OPPONENT_PLANT_OF_YOUR_CHOICE
        )
        val expectedEffects = GameEffect.values()
            .filterNot { it == GameEffect.UNKNOWN }
            .toSet() - retiredCompatibilityEffects

        assertEquals(
            expectedEffects,
            representedEffects,
            buildString {
                val missing = expectedEffects - representedEffects
                val unexpected = representedEffects - expectedEffects

                if (missing.isNotEmpty()) {
                    appendLine(
                        "GameEffects not represented by any v35 CSV effect: " +
                            missing.sortedBy { it.name }.joinToString()
                    )
                }
                if (unexpected.isNotEmpty()) {
                    appendLine(
                        "Unexpected converted GameEffects: " +
                            unexpected.sortedBy { it.name }.joinToString()
                    )
                }
            }
        )
    }

    private fun readAllSourceEffects(): List<SourceEffect> {
        return buildList {
            addAll(
                readEffects(
                    Path.of(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST)),
                    "effect"
                )
            )
            addAll(
                readEffects(
                    Path.of(CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST)),
                    "effect"
                )
            )
            addAll(
                readEffects(
                    Path.of(CardDataFiles.dataPath(CardDataFiles.WISP_LIST)),
                    "effect"
                )
            )
            addAll(
                readEffects(
                    Path.of(CardDataFiles.dataPath(CardDataFiles.ROUND_CARD_LIST)),
                    "effect_1_text",
                    "effect_2_text"
                )
            )
        }
    }

    private fun readEffects(
        file: Path,
        vararg effectColumns: String
    ): List<SourceEffect> {
        assertTrue(
            Files.isRegularFile(file),
            "Expected CSV source file at ${file.toAbsolutePath()}"
        )

        val rows = parseCsv(Files.readString(file))

        assertTrue(rows.isNotEmpty(), "CSV file is empty: $file")

        val headers = rows.first()
        val headerIndex = headers
            .mapIndexed { index, name -> name.removePrefix("\uFEFF") to index }
            .toMap()

        val nameIndex = requireNotNull(headerIndex["name"]) {
            "CSV has no 'name' column: $file"
        }

        val effectIndexes = effectColumns.associateWith { column ->
            requireNotNull(headerIndex[column]) {
                "CSV has no '$column' column: $file"
            }
        }

        return rows
            .drop(1)
            .filter { row -> row.any { it.isNotBlank() } }
            .flatMap { row ->
                val cardName = row.getOrElse(nameIndex) { "" }

                effectIndexes.mapNotNull { (columnName, index) ->
                    val effectText = row.getOrElse(index) { "" }.trim()

                    if (effectText.isEmpty()) {
                        null
                    } else {
                        SourceEffect(
                            fileName = file.fileName.toString(),
                            cardName = cardName,
                            columnName = columnName,
                            effectText = effectText
                        )
                    }
                }
            }
    }

    /**
     * Small RFC-4180-style CSV reader kept in the test so this contract test
     * does not depend on whichever CSV library the production loaders use.
     *
     * It supports quoted fields, commas/newlines inside quoted fields, escaped
     * double quotes, CRLF, and LF line endings.
     */
    private fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var index = 0

        fun finishField() {
            row.add(field.toString())
            field.setLength(0)
        }

        fun finishRow() {
            finishField()
            rows.add(row)
            row = mutableListOf()
        }

        while (index < text.length) {
            val char = text[index]

            if (inQuotes) {
                when {
                    char == '"' &&
                        index + 1 < text.length &&
                        text[index + 1] == '"' -> {
                        field.append('"')
                        index++
                    }

                    char == '"' -> {
                        inQuotes = false
                    }

                    else -> {
                        field.append(char)
                    }
                }
            } else {
                when (char) {
                    '"' -> inQuotes = true
                    ',' -> finishField()

                    '\n' -> finishRow()

                    '\r' -> {
                        if (index + 1 < text.length && text[index + 1] == '\n') {
                            index++
                        }
                        finishRow()
                    }

                    else -> field.append(char)
                }
            }

            index++
        }

        check(!inQuotes) {
            "CSV ended while inside a quoted field"
        }

        if (field.isNotEmpty() || row.isNotEmpty()) {
            finishRow()
        }

        return rows
    }

    private fun String.singleLine(): String =
        replace(Regex("""\s+"""), " ").trim()

    private data class SourceEffect(
        val fileName: String,
        val cardName: String,
        val columnName: String,
        val effectText: String
    )
}
