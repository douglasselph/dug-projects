package dugsolutions.leaf.v35.effect

import dugsolutions.leaf.v35.game.Game

/**
 * Catalog effects recognized but not yet implemented. A newly loaded card must
 * never be silently treated as a legacy effect or a legal no-op. Remove an
 * identity from the full-game gate only after its handler, decisions and tests pass.
 *
 * This is an implementation checklist, not a game rule or card-data override.
 */
object CardEffectReadiness {
    /** Routed for isolated verification. Keep full-game entry closed until the Kotlin suite passes. */
    internal val awaitingRootVerification = setOf(
        GameEffect.DOUBLE_DIE_DRAW_IF_MAX,
        GameEffect.DISTRIBUTE_FOUR_RAISES,
        GameEffect.GAIN_WATER_ENHANCE_REROLL_AND_FREE_SUPPORT,
        GameEffect.TRANSPLANT_GRAFT_PLUS_TWO_READY,
        GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW,
        GameEffect.DRAW_CHOSEN_SUPPLY_DIE,
        GameEffect.MULCH_CHOSEN_DISCARD_DIE,
    )

    internal val awaitingVineVerification = setOf(
        GameEffect.FLIP_OWN_OR_OPPOSING_ROOT_OR_VINE,
        GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS,
        GameEffect.SPEND_CRITTER_TO_RAISE_FIVE,
        GameEffect.DISCARD_DRAW_TWO_ACTIVATE_ROOT,
        GameEffect.RAISE_D8S_FOUR_ACTIVATE_ROOT,
        GameEffect.RAISE_ALL_TWO_ACTIVATE_ROOT,
        GameEffect.MAXIMIZE_UP_TO_D12_ACTIVATE_ROOT,
    )

    val pending: Set<GameEffect> = emptySet()

    internal val awaitingFlowerVerification = setOf(
        GameEffect.RAISE_ALL_TWO_PER_FLOWER,
        GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE,
        GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE,
        GameEffect.REROLL_PER_DISTINCT_SIZE,
        GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA,
        GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE,
        GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE,
    )

    internal val blockedForFullGames: Set<GameEffect>
        get() = pending + awaitingRootVerification + awaitingVineVerification + awaitingFlowerVerification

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
        val blocked = blockedForFullGames
        val missing = buildList {
            game.grove.plantMarket.stacks.forEach { stack ->
                val card = stack.card
                if (card.effect in blocked) add("Plant ${card.name}: ${card.effect}")
                game.players.forEachIndexed { seat, player ->
                    val effective = game.effectFor(player, card)
                    if (effective != card.effect && effective in blocked) {
                        add("Plant ${card.name} seat $seat override: $effective")
                    }
                }
            }
            game.players.forEach { player ->
                player.wisps.cards.cards.forEach { card ->
                    if (card.effect in blocked) add("Held Wisp ${card.name}: ${card.effect}")
                }
            }
            game.grove.wispDeck.cards.cards.forEach { card ->
                if (card.effect in blocked) add("Wisp ${card.name}: ${card.effect}")
            }
            game.roundDeck.cards.cards.forEach { card ->
                // Also examine research Round overrides, without allowing an
                // override to disguise unsupported canonical mechanics.
                listOf(card, game.config.roundValues.cardFor(card)).forEach { effective ->
                    if (effective.firstEffect.effect in blocked) {
                        add("Round ${card.name}/first: ${effective.firstEffect.effect}")
                    }
                    if (effective.secondEffect.effect in blocked) {
                        add("Round ${card.name}/second: ${effective.secondEffect.effect}")
                    }
                }
            }
        }.distinct()
        check(missing.isEmpty()) {
            "Cannot simulate revised card rules: effects need implementation or verification (v39-01). " +
                "Complete the effect-mechanics tasks before evaluating these cards:\n" +
                missing.joinToString("\n")
        }
    }
}
