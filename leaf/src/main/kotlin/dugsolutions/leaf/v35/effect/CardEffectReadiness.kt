package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.game.Game

/**
 * Catalog effects recognized but not yet implemented. A newly loaded card must
 * never be silently treated as a legacy effect or a legal no-op. Remove an
 * identity from this set only when its real handler, decisions, and tests pass.
 *
 * This is an implementation checklist, not a game rule or card-data override.
 */
object CardEffectReadiness {
    // Recognition alone does not enable execution. Barkskin still has a deferred handler.
    val pending: Set<GameEffect> = setOf(
        GameEffect.DOUBLE_DIE_DRAW_IF_MAX,
        GameEffect.DISTRIBUTE_FOUR_RAISES,
        GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT,
        GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY,
        GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW,
        GameEffect.DRAW_CHOSEN_SUPPLY_DIE,
        GameEffect.MULCH_CHOSEN_DISCARD_DIE,
        GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE,
        GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS,
        GameEffect.SPEND_CRITTER_TO_RAISE_FIVE,
        GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
        GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT,
        GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT,
        GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
        GameEffect.RAISE_ALL_TWO_PER_FLOWER,
        GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE,
        GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
        GameEffect.REROLL_PER_DISTINCT_SIZE,
        GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA,
        GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE,
        GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE,
        GameEffect.IGNORE_SUPPORT_LIMIT_THIS_ROUND,
        GameEffect.UPGRADE_DISCARD_IN_PLACE,
        GameEffect.GAIN_UP_TO_D10_TO_DISCARD,
        GameEffect.SPARE_OWN_DOOMED_DICE,
        GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP,
        GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR,
        GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE,
        GameEffect.BARKSKIN_WOUND_ONLY_IF_LOSE_BY_10_PLUS
    )

    fun requireImplemented(effect: GameEffect) {
        require(effect !in pending) {
            "v39-01 effect $effect is recognized but not yet implemented"
        }
    }

    /**
     * Guard at the start of a full-game run. This checks the actually chosen
     * Grove and the actual physical Wisp/Round decks (including exact-deck
     * research scenarios), rather than silently omitting unsupported options.
     */
    fun requireExecutableGame(game: Game) {
        val missing = buildList {
            game.grove.plantMarket.stacks.forEach { stack ->
                val card = stack.card
                if (card.effect in pending) add("Plant ${card.name}: ${card.effect}")
                game.players.forEachIndexed { seat, player ->
                    val effective = game.effectFor(player, card)
                    if (effective != card.effect && effective in pending) {
                        add("Plant ${card.name} seat $seat override: $effective")
                    }
                }
            }
            // This event is absent from the physical deck but reachable on its last draw.
            if (!game.grove.wispDeck.isEmpty && GameEffect.LAST_WISP_QUAKE_KEEP_TWO_OR_ONE in pending) {
                add("Wisp_Quake: last-draw event LAST_WISP_QUAKE_KEEP_TWO_OR_ONE")
            }
            game.players.forEach { player ->
                player.wisps.cards.cards.forEach { card ->
                    if (card.effect in pending) add("Held Wisp ${card.name}: ${card.effect}")
                }
            }
            game.grove.wispDeck.cards.cards.forEach { card ->
                if (card.effect in pending) add("Wisp ${card.name}: ${card.effect}")
            }
            game.roundDeck.cards.cards.forEach { card ->
                // Also examine research Round overrides, without allowing an
                // override to disguise unsupported canonical mechanics.
                listOf(card, game.config.roundValues.cardFor(card)).forEach { effective ->
                    if (effective.firstEffect.effect in pending) {
                        add("Round ${card.name}/first: ${effective.firstEffect.effect}")
                    }
                    if (effective.secondEffect.effect in pending) {
                        add("Round ${card.name}/second: ${effective.secondEffect.effect}")
                    }
                }
            }
        }.distinct()
        check(missing.isEmpty()) {
            "Cannot simulate revised card rules: recognized effects lack implementations (v39-01). " +
                "Complete the effect-mechanics tasks before evaluating these cards:\n" +
                missing.joinToString("\n")
        }
    }
}
