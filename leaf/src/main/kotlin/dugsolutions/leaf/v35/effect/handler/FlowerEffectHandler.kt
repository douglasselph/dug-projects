package dugsolutions.leaf.v35.effect.handler

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.effect.ChooseDrawOrVineRequest
import dugsolutions.leaf.v35.player.decision.effect.DrawOrVine

internal class FlowerEffectHandler(
    engine: GameEffectExecutor,
    private val draws: DrawEffectHandler = DrawEffectHandler()
) : EffectHandler {
    private val vines = ReadyPlantFollowUp(engine, PlantType.VINE)

    private fun hand(request: GameEffectRequest) =
        if (request.phase == GameEffectPhase.BATTLE) battleHandChoices(request) else handChoices(request.actor)

    private fun ownFlips(request: GameEffectRequest) =
        hand(request).filter { it.sides > 4 && it.value in 1..it.sides }

    private fun laterFlips(request: GameEffectRequest) =
        if (request.phase != GameEffectPhase.BATTLE) emptyList() else {
            // Early completion can leave gaps. The first unresolved row is the current Strike.
            val later = openStrikeRows(request).drop(1)
            battleDieChoices(request).filter {
                it.row in later && it.ownerId != request.actor.id &&
                    it.die.sides > 4 && it.die.value in 1..it.die.sides
            }
        }

    private fun canDraw(request: GameEffectRequest) =
        request.actor.dice.run { supplySize + discardSize > 0 } &&
            draws.hasBattlePlacementCapacity(request, 1)

    private fun maxima(request: GameEffectRequest) = hand(request).count { it.value == it.sides }

    override fun canExecute(request: GameEffectRequest): Boolean = when (request.effect) {
        GameEffect.RAISE_ALL_TWO_PER_FLOWER ->
            request.actor.creature.flowers.isNotEmpty() && hand(request).isNotEmpty()
        GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE ->
            request.actor.creature.vines.isNotEmpty() && hand(request).isNotEmpty()
        GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE -> ownFlips(request).isNotEmpty() || laterFlips(request).isNotEmpty()
        GameEffect.REROLL_PER_DISTINCT_SIZE -> hand(request).isNotEmpty()
        GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA ->
            vines.choices(request).isNotEmpty() || (maxima(request) > 0 && canDraw(request))
        GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE -> draws.canExecute(request) || vines.choices(request).isNotEmpty()
        GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE -> canDraw(request) || vines.choices(request).isNotEmpty()
        else -> false
    }

    override fun execute(request: GameEffectRequest, executor: GameEffectExecutor) {
        val actor = request.actor
        when (request.effect) {
            GameEffect.RAISE_ALL_TWO_PER_FLOWER -> {
                val amount = 2 * actor.creature.flowers.size
                hand(request).forEach { resolveHandDie(actor, it).adjustBy(amount) }
            }
            GameEffect.RAISE_AND_REDUCE_TWO_PER_VINE -> {
                val amount = 2 * actor.creature.vines.size
                chooseRequiredHandDie(request, hand(request)).adjustBy(amount)
                if (request.phase == GameEffectPhase.BATTLE) {
                    val target = chooseRequiredBattleDie(request, battleDieChoices(request))
                    resolveBattleDieChoice(request, target).second.adjustBy(-amount)
                }
            }
            GameEffect.FLIP_OWN_AND_LATER_OPPONENT_DIE -> {
                val own = ownFlips(request)
                if (own.isNotEmpty()) chooseRequiredHandDie(request, own).flip()
                val later = laterFlips(request)
                if (later.isNotEmpty()) {
                    resolveBattleDieChoice(request, chooseRequiredBattleDie(request, later)).second.flip()
                }
            }
            GameEffect.REROLL_PER_DISTINCT_SIZE -> gust(request, executor)
            GameEffect.ACTIVATE_VINE_DRAW_UP_TO_TWO_MAXIMA -> {
                vines.activate(request, executor)
                repeat(minOf(2, maxima(request))) { draw(request, executor) }
            }
            GameEffect.USE_DISCARD_NOW_ACTIVATE_VINE -> {
                if (draws.canExecute(request)) draws.execute(request, executor)
                vines.activate(request, executor)
            }
            GameEffect.DRAW_THEN_DRAW_OR_ACTIVATE_VINE -> {
                draw(request, executor)
                val legal = buildList {
                    if (canDraw(request)) add(DrawOrVine.DRAW)
                    if (vines.choices(request).isNotEmpty()) add(DrawOrVine.VINE)
                }
                if (legal.isEmpty()) return
                val choice = request.effectDecisionStrategy().chooseDrawOrVine(
                    ChooseDrawOrVineRequest(legal, request.decisionContext())
                )
                decisionCheck(choice in legal) { "Illegal Queen's Blossom continuation: $choice" }
                when (choice) {
                    DrawOrVine.DRAW -> draw(request, executor)
                    DrawOrVine.VINE -> vines.activate(request, executor)
                }
            }
            else -> error("Unexpected Flower effect: ${request.effect}")
        }
    }

    private fun draw(request: GameEffectRequest, executor: GameEffectExecutor) {
        if (canDraw(request)) draws.drawAndPlaceIfBattle(request, draws.rollResolver(request, executor))
    }

    private fun gust(request: GameEffectRequest, executor: GameEffectExecutor) {
        val roller = draws.rollResolver(request, executor)
        val count = hand(request).distinctBy { it.sides }.size
        var usedOpponent = false
        repeat(count) {
            if (request.phase == GameEffectPhase.BATTLE) {
                val legal = battleDieChoices(request).filter { !usedOpponent || it.ownerId == request.actor.id }
                if (legal.isEmpty()) return
                val (owner, die) = resolveBattleDieChoice(request, chooseRequiredBattleDie(request, legal))
                if (owner.id != request.actor.id) usedOpponent = true
                roller.roll(owner, die)
            } else {
                roller.roll(request.actor, chooseRequiredHandDie(request, hand(request)))
            }
        }
    }
}
