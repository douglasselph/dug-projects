package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.effect.handler.effectDecisionStrategy
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.effect.handler.EffectHandler
import dugsolutions.leaf.v35.effect.handler.decisionContext
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.decision.effect.ChooseOEdelweissRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectPlantChoice
import dugsolutions.leaf.v35.player.decision.effect.OEdelweissChoice

/**
 * O Edelweiss: twice, optionally play another FACE-UP grafted Plant (spending
 * it normally), or flip another grafted Plant in either direction.
 *
 * Rebuild legal choices between steps. Nested effects cannot target an active
 * effect source along the recursion path.
 */
class OEdelweissEffect : EffectHandler {

    private fun accepts(effect: GameEffect) =
        effect == GameEffect.PLAY_OR_FLIP_ANOTHER_CARD_TWICE

    override fun canExecute(
        request: GameEffectRequest
    ): Boolean =
        accepts(request.effect) &&
            flippableCards(request).isNotEmpty()

    override fun execute(
        request: GameEffectRequest,
        executor: GameEffectExecutor
    ) {
        effectCheck(
            accepts(request.effect)
        ) {
            "O Edelweiss received wrong effect: ${request.effect}"
        }

        repeat(2) { zeroBased ->
            val choiceNumber =
                zeroBased + 1
            val legalChoices =
                legalChoices(
                    request = request,
                    executor = executor
                )

            // "Twice, you may..." always permits ending early.
            val offered =
                legalChoices +
                    OEdelweissChoice.Done

            val chosen =
                request.effectDecisionStrategy()
                    .chooseOEdelweiss(
                        ChooseOEdelweissRequest(
                            effect = request.effect,
                            choiceNumber =
                                choiceNumber,
                            legalChoices =
                                offered,
                            context = request.decisionContext()
                        )
                    )

            decisionCheck(
                chosen in offered
            ) {
                "EffectStrategy returned illegal O Edelweiss choice: " +
                    "$chosen; legal=$offered"
            }

            when (chosen) {
                OEdelweissChoice.Done ->
                    return

                is OEdelweissChoice.Flip ->
                    executeFlip(
                        request = request,
                        choice = chosen
                    )

                is OEdelweissChoice.Play ->
                    executePlay(
                        request = request,
                        executor = executor,
                        choice = chosen
                    )
            }
        }
    }

    private fun legalChoices(
        request: GameEffectRequest,
        executor: GameEffectExecutor
    ): List<OEdelweissChoice> {
        val activePath =
            activePath(
                request
            )

        return buildList {
            request.actor.creature.cards
                .filter {
                    it.id !in
                        activePath
                }
                .forEach { card ->
                    // Only face-up, executable Plants can be played.
                    if (card.isFaceUp && canPlay(request, card)) {
                        val nested =
                            nestedRequest(
                                request = request,
                                card = card,
                                activePath =
                                    activePath
                            )

                        if (executor.canExecute(
                                nested
                            )
                        ) {
                            add(
                                OEdelweissChoice.Play(
                                    card.toChoice()
                                )
                            )
                        }
                    }

                    // Any other card may be flipped, regardless of facing.
                    add(
                        OEdelweissChoice.Flip(
                            card.toChoice()
                        )
                    )
                }
        }
    }

    private fun executeFlip(
        request: GameEffectRequest,
        choice: OEdelweissChoice.Flip
    ) {
        val activePath =
            activePath(
                request
            )

        val current =
            request.actor.creature.get(
                choice.card.cardId
            )

        decisionCheck(
            current != null &&
                current.card.name ==
                    choice.card.cardName &&
                current.isFaceUp ==
                    choice.card.isFaceUp &&
                current.id !in activePath
        ) {
            "Chosen O Edelweiss Flip target is stale or illegal: ${choice.card}"
        }

        stateCheck(
            request.actor.creature.flip(
                current.id
            )
        ) {
            "O Edelweiss could not flip Plant target: ${choice.card}"
        }
    }

    private fun canPlay(request: GameEffectRequest, card: CreatureCard): Boolean =
        card.card.name != "Flower_17_03" && !accepts(card.card.effect) &&
            !accepts(request.game.effectFor(request.actor, card.card))

    private fun executePlay(
        request: GameEffectRequest,
        executor: GameEffectExecutor,
        choice: OEdelweissChoice.Play
    ) {
        val activePath =
            activePath(
                request
            )

        val current =
            request.actor.creature.get(
                choice.card.cardId
            )

        decisionCheck(
            current != null &&
                current.card.name ==
                    choice.card.cardName &&
                current.isFaceUp == choice.card.isFaceUp &&
                current.isFaceUp && canPlay(request, current) &&
                current.id !in activePath
        ) {
            "O Edelweiss Play target is stale or not eligible: ${choice.card}"
        }

        val nested =
            nestedRequest(
                request = request,
                card = current,
                activePath = activePath
            )

        decisionCheck(
            executor.canExecute(
                nested
            )
        ) {
            "Chosen O Edelweiss Plant effect is no longer executable: ${choice.card}"
        }

        // Spending is normal for a nested Plant activation, even if the
        // nested handler did not change its facing. Do not flip: force down.
        request.actor.creature.faceDown(current.id)
        executor.execute(nested)
        stateCheck(request.actor.creature.get(current.id) == null || request.actor.creature.faceDown(current.id)) {
            "O Edelweiss could not spend played Plant: ${choice.card}"
        }

    }

    private fun flippableCards(
        request: GameEffectRequest
    ): List<CreatureCard> {
        val activePath =
            activePath(
                request
            )

        return request.actor.creature.cards
            .filter {
                it.id !in activePath
            }
    }

    private fun activePath(
        request: GameEffectRequest
    ): List<CreatureCardId> =
        buildList {
            addAll(
                request.plantEffectPath
            )
            val source =
                request.source
                    as? GameEffectSource.Plant
            if (source != null &&
                source.card.id !in this
            ) {
                add(
                    source.card.id
                )
            }
        }

    private fun nestedRequest(
        request: GameEffectRequest,
        card: CreatureCard,
        activePath: List<CreatureCardId>
    ): GameEffectRequest =
        GameEffectRequest(
            game = request.game,
            actor = request.actor,
            effect = request.game.effectFor(request.actor, card.card),
            source =
                GameEffectSource.Plant(
                    card
                ),
            phase = request.phase,
            battleState = request.battleState,
            plantEffectPath =
                activePath
        )

    private fun CreatureCard.toChoice() =
        EffectPlantChoice(
            cardId = id,
            cardName = card.name,
            isFaceUp = isFaceUp
        )
}
