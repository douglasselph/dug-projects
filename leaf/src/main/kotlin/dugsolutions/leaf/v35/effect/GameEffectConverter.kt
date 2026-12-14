package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.error.configurationCheck
import dugsolutions.leaf.v35.error.stateCheck
import java.text.Normalizer

/**
 * Converts the printed effect text from the card CSV files into the
 * corresponding game-level [GameEffect].
 *
 * Card identity is intentionally not part of this conversion. If two cards
 * have the same effect text, they resolve to the same [GameEffect].
 *
 * Matching is normalized only for presentation-level differences:
 * whitespace, case, Unicode compatibility forms, smart quotes, and dash
 * variants. It is intentionally not fuzzy. A materially changed or new
 * effect should fail closed to [GameEffect.UNKNOWN] so that the converter
 * must be updated deliberately.
 */
class GameEffectConverter(
    private val onUnknownEffect: (sourceName: String?, effectText: String) -> Unit = { _, _ -> }
) {

    /**
     * @param effectText effect text read from a CSV effect column.
     * @param sourceName optional card/source name used only for diagnostics.
     */
    operator fun invoke(
        effectText: String,
        sourceName: String? = null
    ): GameEffect {
        val normalized = normalize(effectText)
        // A known obsolete effect is an input error, not an alias for the modern token.
        // Also catch the constant name if it was mistakenly supplied as printed text.
        if (normalized in retiredSunlightTexts) {
            throw IllegalArgumentException(
                "Obsolete Sunlight Raise +3 effect for ${sourceName ?: "CSV input"}: " +
                    "'$effectText'. Use the official 'Gain Sunlight token' card data; " +
                    "do not silently convert historical Raise +3 rules."
            )
        }
        val effect = effectsByText[normalized]
        if (effect != null) return effect

        onUnknownEffect(sourceName, effectText)
        return GameEffect.UNKNOWN
    }

    companion object {
        private val whitespace = Regex("""\s+""")
        private val retiredSunlightTexts = setOf(
            "🎲 raise a die +3", "raise a die +3", "raise any die +3",
            "🎲 raise any die +3", "raise die +3", "raise a die +3.",
            "raise any die +3.", "raise_die_plus_3"
        )

        private fun normalize(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFKC)
                .replace('\u2018', '\'')
                .replace('\u2019', '\'')
                .replace('\u201C', '"')
                .replace('\u201D', '"')
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .replace(whitespace, " ")
                .trim()
                .lowercase()

        private val effectsByText: Map<String, GameEffect> = buildMap {

            // v39-01. Match the exact export wording after presentation normalization.
            register("""Raise x2 one die. If its max, draw 1 die.""", GameEffect.DOUBLE_DIE_DRAW_IF_MAX)
            register("""Raise any die by 1, four times (same die allowed).""", GameEffect.DISTRIBUTE_FOUR_RAISES)
            register("""Gain 1 Water. You may reroll up to 2 dice when using Water. <battle/> Playing a Water costs no Support Action.""", GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT)
            register("""Swap a grafted card for one costing 2 more. Place the new card face up.""", GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY)
            register("""You may discard up to 3 dice from your Dice Supply. <battle/> Withdraw all your dice from one Strike Square. You no longer participate in that strike.""", GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW)
            register("""Draw any die from your Dice Supply""", GameEffect.DRAW_CHOSEN_SUPPLY_DIE)
            register("""Mulch any die from your Dice Discard Bin.""", GameEffect.MULCH_CHOSEN_DISCARD_DIE)
            register("""Flip one of your cards, <battle/> or, flip 1 opponent's Root or Vine card.""", GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE)
            register("""Gain 1 VP if you have a die showing a 1. With a Flower, gain 1 more VP for a second 1.""", GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS)
            register("""Spend a worm or bee to Raise any die by 5""", GameEffect.SPEND_CRITTER_TO_RAISE_FIVE)
            register("""Discard 1 die; draw 2. Activate 1 Ready Root.""", GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT)
            register("""Raise all your D8s +4. Activate 1 Ready Root.""", GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT)
            register("""Raise all your dice +2. Activate 1 Ready Root.""", GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT)
            register("""Set a die up to a D12 to its maximum value. Activate 1 Ready Root.""", GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT)
            register("""Raise all your dice by 2 per grafted Flower""", GameEffect.RAISE_ALL_TWO_PER_FLOWER)
            register("""Raise one die by 2 per grafted Vine. <battle/> Reduce any die by 2 per grafted Vine.""", GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE)
            register("""Flip one of your dice. <battle/> Flip an opponent's die in a later strike.""", GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE)
            register("""Reroll 1 die per distinct die size in your Dice Hand. <battle/> One reroll may instead target an opposing die of your choice.""", GameEffect.REROLL_PER_DISTINCT_SIZE)
            register("""Activate 1 Ready Vine. Draw 1 die for each die showing its maximum value, up to 2 dice.""", GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA)
            register("""Choose any 1 die from your Discard. Use it now. Activate 1 Ready Vine.""", GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE)
            register("""Draw 1 die. Draw 1 more die or activate 1 Ready Vine.""", GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE)
            register("""For the rest of this Round, ignore the limit of 2 Support Actions per Strike""", GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND)
            register("""Upgrade any 1 Die in your Dice Discard Bin. Keep the new die there.""", GameEffect.UPGRADE_DISCARD_IN_PLACE)
            register("""Gain up to a D10. Place in Discard.""", GameEffect.GAIN_UP_TO_D10_TO_DISCARD)
            register("""This round, if Doom would trash your die, spare it. Do not select a replacement.""", GameEffect.SPARE_OWN_DOOMED_DICE)
            register("""Choose 1 player with Wisps. Look at their Wisps, then Steal 1 of your choice.""", GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP)
            register("""Each player with Wisps must give you 1 Wisp of their choice.""", GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR)
            register("""Gain any 2 critters""", GameEffect.GAIN_ANY_TWO_CRITTERS)
            register("""All players reroll their Dice Hand, keeping up to 1 die unchanged (up to 2 for the activating player).""", GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE)
            register("""Swap one of your dice with an opponent’s same-size die (no re-rolls)""", GameEffect.SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE)
            register("""Immediately finish any unresolved Strike: Resolve→Doom→Cleanup""", GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW)

            // Earlier catalog wordings. Preserve old aliases below
            // for explicit historical replay, never as substitute mechanics.
            register("""Upgrade 1 die by 2 steps if it shows 3; otherwise, 1 step. Use the new die now.""", GameEffect.UPGRADE_DIE_CONDITIONAL_TWO_STEPS_AND_USE_NOW)
            register("""Gain 1 worm. Each worm <worm/> is worth 1 more this round. <battle/> Playing a Worm costs no Support Action.""", GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT)
            register("""Raise one die +1 per grafted Flower""", GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER)
            register("""For each Root or Vine, Raise 2 dice +1""", GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE)
            register("""Raise all your D8s +2""", GameEffect.RAISE_ALL_D8S_PLUS_2)
            register("""Gain or steal a Butterfly. Turn all your Butterflies face up. <battle/> Using a Butterfly costs no Support Action.""", GameEffect.GAIN_OR_STEAL_BUTTERFLY_REFRESH_AND_FREE_BATTLE_SUPPORT)
            register("""For each grafted Vine or Flower, Raise all your dice +1""", GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER)
            register("""Gain 2 Sunlight""", GameEffect.GAIN_TWO_SUNLIGHT_TOKENS)
            register("""Gain or Steal a Bee <bee/>. Each of your bees is worth 2 more this round. <battle/> Using a Bee costs no Support Action.""", GameEffect.GAIN_OR_STEAL_BEE_BOOST_AND_FREE_BATTLE_SUPPORT)
            register("""Flip one of your dice. <battle/> Flip an opponent's die.""", GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE)
            register("""Gain a D4. Use it now. Then discard any number of D4's. Draw a die for each D4 discarded.""", GameEffect.GAIN_D4_USE_NOW_THEN_CYCLE_D4S)
            register("""Choose any 1 die from your Discard. Use it now.""", GameEffect.USE_DIE_FROM_DISCARD_NOW)
            register("""Choose 1 player with Wisps. They Trash 1.""", GameEffect.CHOOSE_PLAYER_WITH_WISPS_TRASH_ONE)
            register("""Each player with Wisps Trashes 1""", GameEffect.EACH_PLAYER_WITH_WISPS_TRASH_ONE)
            register("""<battle/> Immediately finish any unresolved Strike: Resolve → Doom → Cleanup.""", GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW)
            register("""Gain up to a D12. Place in Discard.""", GameEffect.GAIN_UP_TO_D12_TO_DISCARD)
            register("""Gain up to a D8. Use it now.""", GameEffect.GAIN_UP_TO_D8_AND_USE_NOW)

            // Explicit aliases for the October/November 2026 card files.
            // Do not replace these with approximate/fuzzy text matching.
            // v38-01 official Plant CSVs (Nov 2026).  These are deliberate text
            // mappings, not a global rule stripping dice symbols from effects.
            // The older strings remain registered for historical research snapshots.
            register("""Raise ×2 one die""", GameEffect.DOUBLE_ONE_DIE)
            register("""Raise a die +4""", GameEffect.RAISE_DIE_PLUS_4)
            register("""Raise any die +1. <battle/> Remove all your dice from one Strike Square, you no longer participate in that strike.""", GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE)
            register("""<cultivation/> Discard up to 2 dice; draw that many. <battle/> Reroll 1 die.""", GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE)
            register("""Raise any die +1""", GameEffect.RAISE_ANY_DIE_PLUS_1)
            register("""Raise all your dice +2""", GameEffect.RAISE_ALL_DICE_PLUS_2)
            register("""Trash a worm or bee to Raise any die by 5""", GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5)
            register("""Raise all your D8s +1""", GameEffect.RAISE_ALL_D8S_PLUS_1)
            register("""For each Root or Vine, Raise any die +1""", GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE)
            register("""For each grafted Vine or Flower, Raise any die +1""", GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER)
            register("""Raise any die +2. <battle/> In its Strike Row, reduce all opposing dice by 2; Raise it by the total reduced.""", GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW)
            register("""Draw 1 die. <battle/> You must swap 2 of your dice; Raise 1 of them +2.""", GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE)
            register("""Raise a die +1. <battle/> Flip each opposing die higher than it in its Strike Row.""", GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW)
            register("""Raise a die +1 then for each die showing its maximum value, draw 1 die""", GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE)

            register("""Gain 1 worm. Each worm <worm/> is worth 1 more this round.""", GameEffect.GAIN_WORM_AND_BOOST_WORMS_PLUS_1_THIS_ROUND)
            register("""Gain 1 VP per 1 showing""", GameEffect.GAIN_VP_PER_ONE_SHOWING)
            register("""<cultivation/> Discard up to 2 dice dice; draw that many. <battle/> Reroll 1 die.""", GameEffect.DISCARD_UP_TO_2_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE)
            register("""<cultivation/> Reroll 1 die. On a 3, draw a die. <battle/> Choose 1 Strike row. Reduce all opponent dice there by 3.""", GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3)
            register("""🎲 Raise all your D8s +1""", GameEffect.RAISE_ALL_D8S_PLUS_1)
            register("""Gain or Steal a Bee <bee/>. Each of your bees is worth 2 more this round.""", GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_PLUS_2_THIS_ROUND)
            register("""Reroll one of your dice. <battle/> In one Strike Row, all opponent dice higher than one die you choose must reroll""", GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW)
            register("""Gain or Steal a D4. Discard any number of D4's. Draw a die for each D4 discarded.""", GameEffect.GAIN_OR_STEAL_D4_THEN_DISCARD_D4S_AND_DRAW)
            register("""Twice you may play another face-up card or flip another card""", GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE)
            register("""Upgrade a die from your hand.""", GameEffect.UPGRADE_DIE_FROM_HAND)
            register("""Gain Sunlight token""", GameEffect.GAIN_SUNLIGHT_TOKEN)

            register(
                """
🎲 Raise ×2 one die
                """,
                GameEffect.DOUBLE_ONE_DIE
            )

            register(
                """
🎲 Raise a die +4
                """,
                GameEffect.RAISE_DIE_PLUS_4
            )

            register(
                """
Reroll a die until it rolls 3+.
Ignore Roll Rewards.
                """,
                GameEffect.REROLL_DIE_UNTIL_3_PLUS_IGNORE_ROLL_REWARDS
            )

            register(
                """
Gain 1 Water.
<battle/> May spend 1 Water to reroll 2 of your dice, or 1 of your opponent's.
                """,
                GameEffect.GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE
            )

            register(
                """
🎲 Raise any die +1.
<battle/> Remove all your dice 
from one Strike Square,
you no longer partipate in that strike.
                """,
                GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE
            )

            register(
                """
Gain 1 worm, 
Each worm <worm/> is worth 2 more this round.
                """,
                GameEffect.GAIN_WORM_AND_BOOST_WORMS_THIS_ROUND
            )

            register(
                """
Set any die showing 2+ to 1;
gain 1 VP per 1 showing.
No Roll Rewards earned.
                """,
                GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE
            )

            register(
                """
<cultivation/> Cultivation Only: Discard 
any number of dice; draw that many.

<battle/> Battle Only: Reroll 1 die.
                """,
                GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE
            )

            register(
                """
Upgrade a die; 
use it now.
                """,
                GameEffect.UPGRADE_DIE_AND_USE_NOW
            )

            register(
                """
Flip one of your dice
to its opposite face
                """,
                GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE
            )

            register(
                """
Set a die to match
the value of another
                """,
                GameEffect.SET_DIE_TO_MATCH_ANOTHER
            )

            register(
                """
Mulch any die
from Dice Discard Bin.
                """,
                GameEffect.MULCH_DIE_FROM_DISCARD
            )

            register(
                """
🎲 Raise any die +2.

<battle/> In it's Strike Row, 
reduce all opposing dice by 2;
Raise it more by the total reduced.
                """,
                GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW
            )

            register(
                """
Steal 1 Butterfly.
Turn all your Butterflies face up.
                """,
                GameEffect.STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES
            )

            register(
                """
Choose 1:
Gain 1 D4 to Hand→ set it to 4, or,
Trash 1 D4 → 🎲 Raise all your dice +4
                """,
                GameEffect.GAIN_D4_SET_TO_4_OR_TRASH_D4_RAISE_ALL_DICE_PLUS_4
            )

            register(
                """
Discard 1 die; 
draw 1 to replace it.
<battle/> You may swap 
two of your dice.
                """,
                GameEffect.DISCARD_ONE_DIE_DRAW_ONE_AND_SWAP_TWO_OWN_DICE_IN_BATTLE
            )

            register(
                """
Gain or Steal a Bee <bee/>.
Each of your bees is worth 4 this round.
                """,
                GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_THIS_ROUND
            )

            register(
                """
For each grafted
Vine or Flower, 
🎲 Raise any die +1
                """,
                GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER
            )

            register(
                """
🎲 Raise a die +1.

<battle/> Flip each opposing die higher than it in its Strike Row.
                """,
                GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW
            )

            register(
                """
Reroll one of your die.

<battle/> In one strike row, 
all opponent dice higher than one of your dice must reroll
                """,
                GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW
            )

            register(
                """
🎲 Raise any die +1
then for each die showing its maximum value,
draw 1 die
                """,
                GameEffect.RAISE_DIE_PLUS_1_AND_DRAW_ONE_PER_MAX_DIE
            )

            register(
                """
Choose any 1 die from your Discard. 
Roll it into your Hand.
                """,
                GameEffect.ROLL_DIE_FROM_DISCARD_INTO_HAND
            )

            register(
                """
Twice you may play another card 
or flip another card
                """,
                GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE
            )

            register(
                """
Draw 2 dice
                """,
                GameEffect.DRAW_TWO_DICE
            )

            register(
                """
🎲 Raise any die +1.
                """,
                GameEffect.RAISE_ANY_DIE_PLUS_1
            )

            register(
                """
Wound 1 card of your choice of an opponent's.
You must choose a face up card first if there is one.
                """,
                GameEffect.WOUND_OPPONENT_PLANT_OF_YOUR_CHOICE
            )

            register(
                """
Use the effect of another spent Root or Vine
                """,
                GameEffect.REUSE_SPENT_ROOT_OR_VINE_EFFECT
            )

            register(
                """
Set a die showing your lowest value
to its maximum
                """,
                GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX
            )

            register(
                """
<cultivation/> May flip 1 of your Plant cards.
<battle/> Each opponent suffers one wound.
                """,
                GameEffect.FLIP_OWN_PLANT_OR_WOUND_EACH_OPPONENT_IN_BATTLE
            )

            register(
                """
🎲 Raise all your dice +2
                """,
                GameEffect.RAISE_ALL_DICE_PLUS_2
            )

            register(
                """
Trash a worm <worm/> or bee <bee/>
to 🎲 Raise any die by 5.
                """,
                GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5
            )

            register(
                """
Discard 1 die; draw 2.

<battle/> Place 1 drawn die in the discarded die's Strike Square.
                """,
                GameEffect.DISCARD_ONE_DIE_DRAW_TWO_AND_PLACE_DRAWN_DIE_IN_STRIKE_SQUARE
            )

            register(
                """
For each Root or Vine,
🎲 Raise any die +1
                """,
                GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE
            )

            register(
                """
<cultivation/> Cultivation Only: 
You may set any die to 3.
<battle/> Choose 1 Strike row. Reduce all opponent dice there by 3.
                """,
                GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3
            )

            register(
                """
Set a die up to a D12 
to its maximum value
                """,
                GameEffect.SET_DIE_UP_TO_D12_TO_MAX
            )

            register(
                """
Gain 1 VP
                """,
                GameEffect.GAIN_ONE_VP
            )

            register(
                """
Gain any 2 critters
(🪱/🐝)
                """,
                GameEffect.GAIN_ANY_TWO_CRITTERS
            )

            register(
                """
Gain or Refresh
Green Butterfly
                """,
                GameEffect.GAIN_OR_REFRESH_GREEN_BUTTERFLY
            )

            register(
                """
Gain or Refresh 
Purple Butterfly
                """,
                GameEffect.GAIN_OR_REFRESH_PURPLE_BUTTERFLY
            )

            register(
                """
Gain or Refresh 
Red Butterfly
                """,
                GameEffect.GAIN_OR_REFRESH_RED_BUTTERFLY
            )

            register(
                """
Gain or Refresh 
Yellow Butterfly
                """,
                GameEffect.GAIN_OR_REFRESH_YELLOW_BUTTERFLY
            )

            register(
                """
Gain Mulch;
Store 1 die from your discard on it.
                """,
                GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD
            )

            register(
                """
(Play immediately)
All players must reroll all their dice.
You may keep one of yours.
                """,
                GameEffect.REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN
            )

            register(
                """
Each opponent keeps up to 3 Wisps; 
You keep 4. 
Trash the rest.
                """,
                GameEffect.LIMIT_WISPS_AND_TRASH_EXCESS
            )

            register(
                """
<battle/> Swap one of your dice
with an opponent’s 
same-size die
(no re-rolls)
                """,
                GameEffect.SWAP_OWN_DIE_WITH_OPPONENT_SAME_SIZE
            )

            register(
                """
Upgrade +2 steps — 
skip missing sizes; 
use gained die now
                """,
                GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW
            )

            register(
                """
<battle/> Battle:
Resolve a Strike immediately.
Then return all dice & critters
from that row.
                """,
                GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW
            )

            register(
                """
<battle/> Battle Only: Immediately finish 1 Strike:
Resolve → Doom → Cleanup.
                """,
                GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW
            )

            register(
                """
Gain 1 Wisp card
                """,
                GameEffect.GAIN_ONE_WISP
            )

            register(
                """
Gain D10.
Place in Discard.
                """,
                GameEffect.GAIN_D10_TO_DISCARD
            )

            register(
                """
Steal 1 Wisp card randomly from any opponent
                """,
                GameEffect.STEAL_RANDOM_WISP_FROM_ONE_OPPONENT
            )

            register(
                """
Gain any die.
Place in Discard.
                """,
                GameEffect.GAIN_ANY_DIE_TO_DISCARD
            )

            register(
                """
Gain 2 Worms
                """,
                GameEffect.GAIN_TWO_WORMS
            )

            register(
                """
Gain D20. 
Place in Discard.
                """,
                GameEffect.GAIN_D20_TO_DISCARD
            )

            register(
                """
Gain D12. 
Place in Discard.
                """,
                GameEffect.GAIN_D12_TO_DISCARD
            )

            register(
                """
Steal 1 Wisp card randomly from all opponents
                """,
                GameEffect.STEAL_RANDOM_WISP_FROM_ALL_OPPONENTS
            )

            register(
                """
Upgrade a die
from your hand
                """,
                GameEffect.UPGRADE_DIE_FROM_HAND
            )

            register(
                """
Mulch a die
from your hand
                """,
                GameEffect.MULCH_DIE_FROM_HAND
            )

            register(
                """
Gain Water token
                """,
                GameEffect.GAIN_WATER_TOKEN
            )

            // Current v36 CSV wording aliases and changed effects.
            register(
                """
🎲 Raise any die +1.
<battle/> Remove all your dice from one Strike Square, you no longer participate in that strike.
                """,
                GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE
            )

            register(
                """
Gain 1 worm.
Each worm <worm/> is worth 2 more this round.
                """,
                GameEffect.GAIN_WORM_AND_BOOST_WORMS_THIS_ROUND
            )

            register(
                """
<cultivation/> Discard any number of dice; draw that many.
<battle/> Reroll 1 die.
                """,
                GameEffect.DISCARD_ANY_NUMBER_OF_DICE_AND_REDRAW_OR_REROLL_ONE_IN_BATTLE
            )

            register(
                """
Mulch any die
from Dice Discard Bin
                """,
                GameEffect.MULCH_DIE_FROM_DISCARD
            )

            register(
                """
Gain or steal a Butterfly.
Turn all your Butterflies face up.
                """,
                GameEffect.GAIN_OR_STEAL_BUTTERFLY_AND_REFRESH_ALL_BUTTERFLIES
            )

            register(
                """
🎲 Raise any die +2.
<battle/> In its Strike Row, reduce all opposing dice by 2; Raise it by the total reduced.
                """,
                GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW
            )

            register(
                """
Draw 1 die.
<battle/> You must swap 2 of your dice; 🎲 Raise 1 of them +2.
                """,
                GameEffect.DRAW_ONE_DIE_AND_SWAP_TWO_OWN_DICE_RAISE_ONE_PLUS_2_IN_BATTLE
            )

            register(
                """
Reroll one of your dice.
<battle/> In one strike row, all opponent dice higher than one of your dice must reroll
                """,
                GameEffect.REROLL_ONE_DIE_AND_REROLL_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW
            )

            register(
                """
🎲 Raise any die +1
                """,
                GameEffect.RAISE_ANY_DIE_PLUS_1
            )

            register(
                """
<cultivation/> Flip one of your cards.
<battle/> Flip 1 opponent’s Root or Vine card.
                """,
                GameEffect.FLIP_OWN_PLANT_OR_FLIP_OPPONENT_ROOT_OR_VINE_IN_BATTLE
            )

            register(
                """
Set a die showing your lowest value to its maximum
                """,
                GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX
            )

            register(
                """
<cultivation/> May flip 1 of your Plant cards.
<battle/> Choose 1 opponent.
They suffer 1 Wound;
you choose the card.
                """,
                GameEffect.FLIP_OWN_PLANT_OR_WOUND_CHOSEN_OPPONENT_CHOOSE_CARD_IN_BATTLE
            )

            register(
                """
Trash a worm or bee
to 🎲 Raise any die by 5
                """,
                GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5
            )

            register(
                """
Discard 1 die; draw 2
                """,
                GameEffect.DISCARD_ONE_DIE_DRAW_TWO
            )

            register(
                """
<cultivation/> You may set any die to 3.
<battle/> Choose 1 Strike row. Reduce all opponent dice there by 3.
                """,
                GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3
            )


            register(
                """
Gain 1 VP per die showing 1.
                """,
                GameEffect.GAIN_VP_PER_ONE_SHOWING
            )

            register(
                """
Gain or Steal a Bee.
Each of your Bees is worth 2 more this round.
                """,
                GameEffect.GAIN_OR_STEAL_BEE_AND_BOOST_BEES_PLUS_2_THIS_ROUND
            )

            register(
                """
Gain or Steal 1 D4. Then discard any number of your D4s; Draw that many dice.
                """,
                GameEffect.GAIN_OR_STEAL_D4_THEN_DISCARD_D4S_AND_DRAW
            )

            register(
                """
Gain or Steal 1 D4 to your Discard (steal from an opponent's Hand). Then discard any number of your Hand D4s; Draw that many dice.
                """,
                GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_ONLY_THEN_CYCLE_D4S
            )

            register(
                """
Gain or Steal 1 D4 to your Hand (steal from an opponent's Hand). Then discard any number of your Hand D4s; Draw that many dice.
                """,
                GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_ONLY_THEN_CYCLE_D4S
            )

            register(
                """
Gain or Steal 1 D4 to your Discard (steal from an opponent's Hand or Discard). Then discard any number of your Hand D4s; Draw that many dice.
                """,
                GameEffect.GAIN_OR_STEAL_D4_TO_DISCARD_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S
            )

            register(
                """
Gain or Steal 1 D4 to your Hand (steal from an opponent's Hand or Discard). Then discard any number of your Hand D4s; Draw that many dice.
                """,
                GameEffect.GAIN_OR_STEAL_D4_TO_HAND_FROM_HAND_OR_DISCARD_THEN_CYCLE_D4S
            )

            register(
                """
<cultivation/> Reroll 1 die. On a 3, Draw 1 die.
<battle/> Choose 1 Strike row. Reduce all opponent dice there by 3.
                """,
                GameEffect.REROLL_DIE_ON_3_DRAW_ONE_CULTIVATION_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3
            )

            register(
                """
Reroll 1 die. On a 3, Draw 1 die.
<battle/> Choose 1 Strike row. Reduce all opponent dice there by 3.
                """,
                GameEffect.REROLL_DIE_ON_3_DRAW_ONE_AND_REDUCE_OPPOSING_STRIKE_ROW_BY_3
            )

            register(
                """
🎲 Raise any die +2.
<battle/> Choose another die in one Strike Row, reduce all opposing dice by 2. Raise it by the total reduced.
                """,
                GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW
            )

            register(
                """
All players must reroll all their dice. The player that pulled the last wisp may keep one of theirs.
                """,
                GameEffect.REROLL_ALL_PLAYERS_DICE_KEEP_ONE_OWN
            )

            register(
                """
You suffer a Wound from a Strike only if you lose by 10+
                """,
                GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS
            )

            register(
                """
Each opponent with wisps must choose 1 Wisp to trash
                """,
                GameEffect.EACH_OPPONENT_TRASH_ONE_WISP
            )

            register(
                """
Gain any Root or Vine
                """,
                GameEffect.GAIN_ANY_ROOT_OR_VINE
            )

            register(
                """
Refresh
                """,
                GameEffect.REFRESH_CREATURE
            )

            register(
                """
Choose 1:
Gain 1 D4 to Hand→ set it to 4, or,
Trash 1 D4 in Hand →
Raise all your dice +4
                """,
                GameEffect.GAIN_D4_SET_TO_4_OR_TRASH_D4_RAISE_ALL_DICE_PLUS_4
            )

            register(
                """
Gain 1 Wisp
                """,
                GameEffect.GAIN_ONE_WISP
            )
        }

        private fun MutableMap<String, GameEffect>.register(
            effectText: String,
            effect: GameEffect
        ) {
            val key = normalize(effectText)
            val previous = put(key, effect)

            configurationCheck(previous == null || previous == effect) {
                "Two GameEffects normalize to the same effect text: $previous and $effect"
            }
        }
    }
}
