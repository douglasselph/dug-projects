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
    /**
     * Routed for isolated verification. Keep full-game entry closed until the Kotlin suite passes.
     * Released 16 Dec 2026 (Task 17): all seven v39-01 Root routes passed V39RootsTest,
     * including the designer's missing-component rulings. See doc/rules/V39_01_MIGRATION.md.
     */
    internal val awaitingRootVerification: Set<GameEffect> = emptySet()

    /**
     * Released 16 Dec 2026 (Task 17): all seven v39-01 Vine routes passed V39VinesTest,
     * including the Reap What You Roll and cost-11 missing-component rulings.
     */
    internal val awaitingVineVerification: Set<GameEffect> = emptySet()

    val pending: Set<GameEffect> = emptySet()

    /**
     * Released 16 Dec 2026 (Task 17): all seven v39-01 Flower routes passed V39FlowersTest,
     * including the Bursting, Forget-Me-Not, Queen's Blossom and Bloom Backflip rulings.
     */
    internal val awaitingFlowerVerification: Set<GameEffect> = emptySet()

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
