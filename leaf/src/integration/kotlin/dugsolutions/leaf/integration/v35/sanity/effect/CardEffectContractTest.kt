package dugsolutions.leaf.integration.v35.sanity.effect

import dugsolutions.leaf.integration.v35.support.IntegrationGameHarness
import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectDecisionRequirements
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.round.domain.RoundCardType
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * CSV-to-engine contract audit.
 *
 * This deliberately does not execute every effect in an enormous bespoke game
 * state. Unit tests own individual mechanics. The integration contract instead
 * proves that every real card definition parses to a known GameEffect, has a
 * production route or explicit pending status, and has an explicit decision-surface contract
 * for every phase in which that card can present the effect.
 */
class CardEffectContractTest {

    @Test
    fun `every loaded Plant Wisp and Round effect parses routes and declares decisions`() {
        IntegrationGameHarness().use { harness ->
            val occurrences = buildList {
                harness.catalog.allPlants.forEach { card ->
                    add(
                        EffectOccurrence(
                            source = "Plant ${card.name}",
                            effect = card.effect,
                            phases = setOf(
                                GameEffectPhase.CULTIVATION,
                                GameEffectPhase.BATTLE
                            )
                        )
                    )
                }

                harness.catalog.allWisps.forEach { card ->
                    add(
                        EffectOccurrence(
                            source = "Wisp ${card.name}",
                            effect = card.effect,
                            phases = if (card.battleOnly) {
                                setOf(GameEffectPhase.BATTLE)
                            } else {
                                setOf(
                                    GameEffectPhase.CULTIVATION,
                                    GameEffectPhase.BATTLE
                                )
                            }
                        )
                    )
                }

                harness.catalog.allRounds.forEach { card ->
                    val phase = when (card.type) {
                        RoundCardType.CULTIVATION -> GameEffectPhase.CULTIVATION
                        RoundCardType.BATTLE -> GameEffectPhase.BATTLE
                    }
                    add(
                        EffectOccurrence(
                            source = "Round ${card.name}/FIRST",
                            effect = card.firstEffect.effect,
                            phases = setOf(phase)
                        )
                    )
                    add(
                        EffectOccurrence(
                            source = "Round ${card.name}/SECOND",
                            effect = card.secondEffect.effect,
                            phases = setOf(phase)
                        )
                    )
                }
            }

            // 36 Plant definitions + 12 Wisp definitions + 12x2 Round effects.
            assertEquals(72, occurrences.size)

            occurrences.forEach { occurrence ->
                assertNotEquals(
                    GameEffect.UNKNOWN,
                    occurrence.effect,
                    "${occurrence.source} did not parse to a known GameEffect"
                )
                assertEquals(
                    occurrence.effect !in CardEffectReadiness.pending,
                    harness.effectExecutor.supports(occurrence.effect),
                    "Readiness and routing disagree for ${occurrence.source}: ${occurrence.effect}"
                )

                val contract = GameEffectDecisionRequirements.forEffect(occurrence.effect)
                assertNotNull(
                    contract,
                    "${occurrence.source} parsed as ${occurrence.effect} but has no decision contract"
                )
                occurrence.phases.forEach { phase ->
                    // Calling forPhase is the contract assertion. Empty is a
                    // valid, explicit result for deterministic effects.
                    GameEffectDecisionRequirements.forPhase(
                        effect = occurrence.effect,
                        phase = phase
                    )
                }
            }
        }
    }

    @Test
    fun `official CSV effects are represented while research variants remain optional`() {
        IntegrationGameHarness().use { harness ->
            val loaded = buildSet {
                harness.catalog.allPlants.mapTo(this) { it.effect }
                harness.catalog.allWisps.mapTo(this) { it.effect }
                harness.catalog.allRounds.forEach { card ->
                    add(card.firstEffect.effect)
                    add(card.secondEffect.effect)
                }
            }

            // The GameEffect enum is intentionally a superset of the official
            // CSV catalog: it also contains retired mechanics and controlled
            // Petal/Sapping research variants. Do not require enum equality.
            // The same ID can now denote an entirely different effect.
            val officialExamples = mapOf(
                "Root Double Down" to GameEffect.DOUBLE_DIE_DRAW_IF_MAX,
                "Root Four More" to GameEffect.DISTRIBUTE_FOUR_RAISES,
                "Root on a Roll" to GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS,
                "Root Well" to GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT,
                "Root Awakening" to GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW,
                "Root Appreciation" to GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT,
                "Root Transplant" to GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY,
                "Root Kindred" to GameEffect.SET_DIE_TO_MATCH_ANOTHER,
                "Root & Scoot" to GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW,
                "Root Cause" to GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE,
                "Root Loot" to GameEffect.DRAW_CHOSEN_SUPPLY_DIE,
                "Root Recall" to GameEffect.MULCH_CHOSEN_DISCARD_DIE,
                "Shift Happens" to GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE,
                "Vine and Again" to GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT,
                "Vine and Punishment" to GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3,
                "Vine Yield" to GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS,
                "Low & Behold" to GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX,
                "Parting Thorn" to GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE,
                "Saplink Trellis" to GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE,
                "Vine and Dine" to GameEffect.SPEND_CRITTER_TO_RAISE_FIVE,
                "Reap What You Roll" to GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
                "Berry Tasty" to GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT,
                "Rise and Vine" to GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT,
                "Vine's the Limit" to GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
                "Alluring Nectar" to GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT,
                "Bloom Backbone" to GameEffect.RAISE_ALL_TWO_PER_FLOWER,
                "Sapping Snapdragon" to GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE,
                "Someday Sunflower" to GameEffect.GAIN_TWO_SUNLIGHT_TOKENS,
                "Bee-loved Bloom" to GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT,
                "Bloom Backflip" to GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
                "Gust of Petals" to GameEffect.REROLL_PER_DISTINCT_SIZE,
                "Petal To Die 4" to GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S,
                "Bursting Blossom" to GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA,
                "Forget-Me-Not" to GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE,
                "O Edelweiss" to GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE,
                "Queen's Blossom" to GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE
            )
            officialExamples.forEach { (title, expected) ->
                val card = harness.catalog.requirePlant(title)
                assertEquals(expected, card.effect, "Official effect for $title")
                assertTrue(expected in loaded, "$title is absent from the loaded effect catalog")
            }
            val officialWisps = mapOf(
                "Wisp_Award_VP" to GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP,
                "Wisp_Award_VP2" to GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR,
                "Wisp_Gain_Critters" to GameEffect.GAIN_ANY_TWO_CRITTERS,
                "Wisp_Gain_Green" to GameEffect.GAIN_OR_REFRESH_GREEN_BUTTERFLY,
                "Wisp_Gain_Purple" to GameEffect.GAIN_OR_REFRESH_PURPLE_BUTTERFLY,
                "Wisp_Gain_Red" to GameEffect.GAIN_OR_REFRESH_RED_BUTTERFLY,
                "Wisp_Gain_Yellow" to GameEffect.GAIN_OR_REFRESH_YELLOW_BUTTERFLY,
                "Wisp_Mulch_Die" to GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD,
                "Wisp_Quake" to GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE,
                "Wisp_Swap_Die" to GameEffect.SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE,
                "Wisp_Upgrade_Die" to GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW,
                "Wisps_Last_Word" to GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW
            )
            officialWisps.forEach { (id, expected) ->
                assertEquals(expected, harness.catalog.requireWisp(id).effect, id)
            }
            val roundPairs = mapOf(
                "Battle_Barkskin_Swish" to (GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS to GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND),
                "Battle_Bubble_Burrow" to (GameEffect.UPGRADE_DISCARD_IN_PLACE to GameEffect.GAIN_TWO_WORMS),
                "Battle_Surge_Bath" to (GameEffect.GAIN_UP_TO_D12_TO_DISCARD to GameEffect.GAIN_WATER_TOKEN),
                "Battle_Surge_Sunsoak" to (GameEffect.GAIN_UP_TO_D12_TO_DISCARD to GameEffect.GAIN_SUNLIGHT_TOKEN),
                "Battle_Swell_Bloom" to (GameEffect.GAIN_UP_TO_D10_TO_DISCARD to GameEffect.GAIN_ONE_VP),
                "Battle_Swell_Endure" to (GameEffect.GAIN_UP_TO_D10_TO_DISCARD to GameEffect.SPARE_OWN_DOOMED_DICE),
                "Resource_Compost_Mulch" to (GameEffect.UPGRADE_DIE_FROM_HAND to GameEffect.MULCH_DIE_FROM_HAND),
                "Resource_Sunlight_Compost" to (GameEffect.GAIN_SUNLIGHT_TOKEN to GameEffect.UPGRADE_DIE_FROM_HAND),
                "Resource_Sunlight_Mulch" to (GameEffect.GAIN_SUNLIGHT_TOKEN to GameEffect.MULCH_DIE_FROM_HAND),
                "Resource_Sunlight_Water" to (GameEffect.GAIN_SUNLIGHT_TOKEN to GameEffect.GAIN_WATER_TOKEN),
                "Resource_Water_Compost" to (GameEffect.GAIN_WATER_TOKEN to GameEffect.UPGRADE_DIE_FROM_HAND),
                "Resource_Water_Mulch" to (GameEffect.GAIN_WATER_TOKEN to GameEffect.MULCH_DIE_FROM_HAND)
            )
            roundPairs.forEach { (id, pair) ->
                val card = harness.catalog.requireRound(id)
                assertEquals(pair, card.firstEffect.effect to card.secondEffect.effect, id)
            }

            assertTrue(GameEffect.UNKNOWN !in loaded)
            assertTrue(
                GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW !in loaded,
                "Sapping S2 should remain an opt-in research variant"
            )
        }
    }

    private data class EffectOccurrence(
        val source: String,
        val effect: GameEffect,
        val phases: Set<GameEffectPhase>
    )
}
