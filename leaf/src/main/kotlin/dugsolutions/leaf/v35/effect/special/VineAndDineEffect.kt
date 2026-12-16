package dugsolutions.leaf.v35.effect.special

import dugsolutions.leaf.v35.effect.handler.effectDecisionStrategy
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.handler.EffectHandler
import dugsolutions.leaf.v35.effect.handler.decisionContext
import dugsolutions.leaf.v35.effect.handler.battleHandChoices
import dugsolutions.leaf.v35.effect.handler.handChoices
import dugsolutions.leaf.v35.effect.handler.resolveHandDie
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectCritterDieRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectCritterDieChoice
import dugsolutions.leaf.v35.tokens.Critter

/**
 * Vine and Dine spends an owned Worm or Bee to Raise a die by 5.
 *
 * The decision is deliberately atomic: the strategy chooses both the Critter
 * to spend and the die to Raise in one immutable choice.
 */
class VineAndDineEffect : EffectHandler {

    override fun canExecute(
        request: GameEffectRequest
    ): Boolean =
        (request.effect == GameEffect.TRASH_CRITTER_TO_RAISE_DIE_PLUS_5 ||
            request.effect == GameEffect.SPEND_CRITTER_TO_RAISE_FIVE) &&
            legalChoices(request).isNotEmpty()

    override fun execute(
        request: GameEffectRequest,
        executor: GameEffectExecutor
    ) {
        effectCheck(canExecute(request)) {
            "Vine and Dine cannot execute in the current state"
        }

        val legalChoices = legalChoices(request)
        val chosen = request.effectDecisionStrategy().chooseCritterAndDie(
            ChooseEffectCritterDieRequest(
                effect = request.effect,
                legalChoices = legalChoices,
                context = request.decisionContext()
            )
        )
        decisionCheck(chosen in legalChoices) {
            "EffectStrategy returned illegal Vine and Dine choice: " +
                "$chosen; legal=$legalChoices"
        }

        /* Resolve/validate every target before mutating either resource. */
        val die = resolveHandDie(request.actor, chosen.die)
        decisionCheck(chosen.critter in request.actor.critters.all) {
            "Chosen Vine and Dine Critter is no longer owned: ${chosen.critter}"
        }

        // The historical Trash variant removed the token permanently.
        stateCheck(request.actor.critters.remove(chosen.critter)) {
            "Validated Vine and Dine Critter could not be spent: ${chosen.critter}"
        }
        if (request.effect == GameEffect.SPEND_CRITTER_TO_RAISE_FIVE) {
            request.game.grove.critters.add(chosen.critter)
        }
        die.adjustBy(5)
    }

    private fun legalChoices(
        request: GameEffectRequest
    ): List<EffectCritterDieChoice> {
        // In Candidate B, Hand still includes dice from resolved/locked Strikes.
        // Such dice must not be offered for value changes. Canonical Battles
        // have no locked rows during actions, so their targeting is unchanged.
        val dice = when (request.phase) {
            GameEffectPhase.BATTLE -> battleHandChoices(request)
            GameEffectPhase.CULTIVATION -> handChoices(request.actor)
        }
        if (dice.isEmpty()) return emptyList()

        val critters = request.actor.critters.all
            .filter { it == Critter.BEE || it == Critter.WORM }
            .distinct()

        return critters.flatMap { critter ->
            dice.map { die ->
                EffectCritterDieChoice(
                    critter = critter,
                    die = die
                )
            }
        }
    }
}
