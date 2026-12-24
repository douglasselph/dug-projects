package dugsolutions.leaf.v35.effect.handler

import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectDiceRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.battle.domain.BattleGridSnapshot
import dugsolutions.leaf.v35.error.unsupportedGameEffect
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.error.stateNotNull
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.effect.SimpleEffectMagnitude
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.player.decision.effect.ChooseEffectDiePairRequest
import dugsolutions.leaf.v35.player.decision.effect.EffectDiePairChoice
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.random.die.DieSides

/**
 * Related effects that directly change visible die values without moving the
 * die between gameplay zones.
 *
 * Phase-combined cards execute their phase-specific branches against the live
 * Battle Grid when a BattleState is present. Value changes never move dice;
 * row-aware effects derive location from the exact selected live Hand die.
 */
class DieValueEffectHandler : EffectHandler {

    private fun modifiableDice(request: GameEffectRequest): List<dugsolutions.leaf.v35.random.die.Die> =
        request.actor.dice.hand.filter { die ->
            val state = request.battleState
            val row = if (request.phase == GameEffectPhase.BATTLE) state?.grid?.locationOf(die)?.row else null
            row == null || state?.grid?.isRowClosed(row) != true
        }

    private fun modifiableChoices(
        request: GameEffectRequest,
        predicate: (dugsolutions.leaf.v35.random.die.Die) -> Boolean = { true }
    ): List<dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice> {
        val eligible = modifiableDice(request)
        return handChoices(request.actor) { die -> eligible.any { it === die } && predicate(die) }
    }

    override fun canExecute(
        request: GameEffectRequest
    ): Boolean =
        when (request.effect) {
            // Designer ruling, 23 Dec 2026: with no die showing 1, no part of Vine Yield can be performed.
            GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS -> modifiableDice(request).any { it.value == 1 }
            GameEffect.DISTRIBUTE_FOUR_RAISES ->
                raiseTargets(request).isNotEmpty()

            // Resolve available parts in printed order: either the optional discard
            // or (Battle only) the withdrawal makes the activation executable.
            GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW ->
                request.actor.dice.supply.isNotEmpty() ||
                    (request.phase == GameEffectPhase.BATTLE && withdrawalRows(request).isNotEmpty())

            GameEffect.DOUBLE_ONE_DIE,
            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20,
            GameEffect.RAISE_ANY_DIE_PLUS_1,
            GameEffect.RAISE_LOWEST_DIE_PLUS_1 ->
                modifiableDice(request).isNotEmpty()

            GameEffect.RAISE_D8_PLUS_1,
            GameEffect.RAISE_ALL_D8S_PLUS_1,
            GameEffect.RAISE_ALL_D8S_PLUS_2 ->
                modifiableDice(request).any { it.sides == 8 }

            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION ->
                        modifiableDice(request).isNotEmpty()

                    GameEffectPhase.BATTLE ->
                        battleHandChoices(request).isNotEmpty() &&
                            actorParticipatingStrikeRows(request).isNotEmpty()
                }

            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW,
            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION -> modifiableDice(request).isNotEmpty()
                    GameEffectPhase.BATTLE -> battleHandChoices(request).isNotEmpty()
                }

            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION -> modifiableDice(request).isNotEmpty()
                    GameEffectPhase.BATTLE -> battleHandChoices(request).size >= 2
                }

            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE ->
                modifiableDice(request).any { it.sides > 4 }

            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION ->
                        modifiableChoices(request) { it.sides > 4 && it.value in 1..it.sides }.isNotEmpty()
                    GameEffectPhase.BATTLE ->
                        battleHandChoices(request).any { it.sides > 4 && it.value in 1..it.sides } &&
                            battleDieChoices(request).any {
                                it.ownerId != request.actor.id && it.die.sides > 4 &&
                                    it.die.value in 1..it.die.sides
                            }
                }

            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE ->
                modifiableDice(request).any { it.value >= 2 }

            GameEffect.GAIN_VP_PER_ONE_SHOWING ->
                modifiableDice(request).any { it.value == 1 }

            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX,
            GameEffect.RAISE_ALL_DICE_PLUS_2 ->
                modifiableDice(request).isNotEmpty()

            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION ->
                        true

                    GameEffectPhase.BATTLE ->
                        openStrikeRows(request).isNotEmpty()
                }

            GameEffect.SET_DIE_TO_MATCH_ANOTHER ->
                kindredChoices(request).isNotEmpty()

            GameEffect.SET_DIE_UP_TO_D12_TO_MAX ->
                modifiableDice(request).any { it.sides <= 12 }

            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER ->
                modifiableDice(request).isNotEmpty() &&
                    request.actor.creature.cards.any { it.card.type == PlantType.FLOWER }

            GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER,
            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER ->
                modifiableDice(request).isNotEmpty() &&
                    request.actor.creature.cards.any {
                        it.card.type == PlantType.VINE ||
                            it.card.type == PlantType.FLOWER
                    }

            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE ->
                modifiableDice(request).isNotEmpty() &&
                    request.actor.creature.cards.any {
                        it.card.type == PlantType.ROOT ||
                            it.card.type == PlantType.VINE
                    }

            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE ->
                (if (request.phase == GameEffectPhase.BATTLE) battleHandChoices(request).isNotEmpty()
                 else modifiableDice(request).isNotEmpty()) &&
                    request.actor.creature.cards.any {
                        it.card.type == PlantType.ROOT ||
                            it.card.type == PlantType.VINE
                    }

            else -> false
        }

    override fun execute(
        request: GameEffectRequest,
        executor: GameEffectExecutor
    ) {
        effectCheck(canExecute(request)) {
            "Die-value handler cannot execute effect: ${request.effect}"
        }

        when (request.effect) {
            GameEffect.GAIN_VP_FOR_ONE_WITH_FLOWER_BONUS -> {
                val ones = modifiableDice(request).count { it.value == 1 }
                val limit = if (request.actor.creature.flowers.isEmpty()) 1 else 2
                if (ones > 0) request.actor.addVp(minOf(ones, limit))
            }

            GameEffect.DISTRIBUTE_FOUR_RAISES -> {
                repeat(4) { step ->
                    val choices = raiseTargets(request)
                    if (choices.isEmpty()) return
                    chooseRequiredHandDie(request, choices, remainingSteps = 4 - step).adjustBy(1)
                }
            }

            GameEffect.DISCARD_SUPPLY_UP_TO_THREE_AND_WITHDRAW -> scoot(request)

            GameEffect.DOUBLE_ONE_DIE -> {
                val die = chooseRequiredHandDie(
                    request,
                    modifiableChoices(request)
                )
                die.adjustBy(die.value)
            }

            GameEffect.RAISE_DIE_PLUS_4,
            GameEffect.RESEARCH_RAISE_DIE_PLUS_20 ->
                raiseOne(request, requireNotNull(SimpleEffectMagnitude.raiseAmount(request.effect)))

            GameEffect.RAISE_ANY_DIE_PLUS_1 ->
                raiseOne(request, 1)

            GameEffect.RAISE_D8_PLUS_1 ->
                raiseD8One(request)

            GameEffect.RAISE_ALL_D8S_PLUS_1 ->
                raiseAllD8s(request, 1)

            GameEffect.RAISE_ALL_D8S_PLUS_2 ->
                raiseAllD8s(request, 2)

            GameEffect.RAISE_LOWEST_DIE_PLUS_1 ->
                raiseLowestOne(request)

            GameEffect.RAISE_DIE_PLUS_1_AND_WITHDRAW_FROM_STRIKE_SQUARE ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION ->
                        raiseOne(request, 1)

                    GameEffectPhase.BATTLE ->
                        rootAndScootBattle(request)
                }

            GameEffect.RAISE_DIE_PLUS_1_AND_FLIP_HIGHER_OPPOSING_DICE_IN_STRIKE_ROW ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION ->
                        raiseOne(request, 1)

                    GameEffectPhase.BATTLE ->
                        bloomBackflipBattle(request)
                }

            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_IN_STRIKE_ROW ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION -> raiseOne(request, 2)
                    GameEffectPhase.BATTLE -> sappingSnapdragonBattle(request)
                }

            GameEffect.RAISE_DIE_PLUS_2_AND_REDUCE_OPPOSING_DICE_AROUND_ANOTHER_DIE_IN_STRIKE_ROW ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION -> raiseOne(request, 2)
                    GameEffectPhase.BATTLE -> sappingSnapdragonEnhancedBattle(request)
                }

            GameEffect.FLIP_OWN_DIE_TO_OPPOSITE_FACE -> {
                chooseRequiredHandDie(
                    request,
                    modifiableChoices(request) { it.sides > 4 }
                ).flip()
            }

            GameEffect.FLIP_OWN_DIE_AND_OPPONENT_DIE_IN_BATTLE -> {
                // Flip is a face change, not a roll: no Roll Rewards.
                // D4 has no opposite face in the existing die model.
                val ownChoices = if (request.phase == GameEffectPhase.BATTLE) {
                    battleHandChoices(request).filter { it.sides > 4 && it.value in 1..it.sides }
                } else {
                    modifiableChoices(request) { it.sides > 4 && it.value in 1..it.sides }
                }
                chooseRequiredHandDie(request, ownChoices).flip()
                if (request.phase == GameEffectPhase.BATTLE) {
                    val opposing = battleDieChoices(request).filter {
                        it.ownerId != request.actor.id && it.die.sides > 4 &&
                            it.die.value in 1..it.die.sides
                    }
                    val choice = chooseRequiredBattleDie(request, opposing)
                    val (_, die) = resolveBattleDieChoice(request, choice)
                    die.flip()
                }
            }

            GameEffect.GAIN_VP_PER_ONE_SHOWING -> {
                val ones = request.actor.dice.hand.count { it.value == 1 }
                if (ones > 0) request.actor.addVp(ones)
            }

            GameEffect.SET_DIE_SHOWING_2_PLUS_TO_1_AND_GAIN_VP_PER_ONE -> {
                chooseRequiredHandDie(
                    request,
                    modifiableChoices(request) { it.value >= 2 }
                ).adjustTo(1)

                val ones = request.actor.dice.hand.count { it.value == 1 }
                if (ones > 0) {
                    request.actor.addVp(ones)
                }
            }

            GameEffect.SET_LOWEST_VALUE_DIE_TO_MAX -> {
                val lowest = modifiableDice(request).minOf { it.value }
                chooseRequiredHandDie(
                    request,
                    modifiableChoices(request) { it.value == lowest }
                ).adjustToMax()
            }

            GameEffect.RAISE_ALL_DICE_PLUS_2 ->
                modifiableDice(request).forEach { it.adjustBy(2) }

            GameEffect.SET_ANY_DIE_TO_3_OR_REDUCE_OPPOSING_STRIKE_ROW_BY_3 ->
                when (request.phase) {
                    GameEffectPhase.CULTIVATION ->
                        chooseOptionalHandDie(
                            request,
                            modifiableChoices(request)
                        )?.adjustTo(3)

                    GameEffectPhase.BATTLE ->
                        vineAndPunishmentBattle(request)
                }

            GameEffect.SET_DIE_TO_MATCH_ANOTHER -> {
                val legalChoices = kindredChoices(request)
                val chosen = request.effectDecisionStrategy().chooseDiePair(
                    ChooseEffectDiePairRequest(
                        effect = request.effect,
                        legalChoices = legalChoices,
                        context = request.decisionContext()
                    )
                )
                decisionCheck(chosen in legalChoices) {
                    "EffectStrategy returned illegal Root Kindred pair: " +
                        "$chosen; legal=$legalChoices"
                }

                /* No state mutates between resolving source and target. */
                val source = resolveHandDie(request.actor, chosen.source)
                val target = resolveHandDie(request.actor, chosen.target)
                target.adjustTo(source.value)
            }

            GameEffect.SET_DIE_UP_TO_D12_TO_MAX ->
                chooseRequiredHandDie(
                    request,
                    modifiableChoices(request) { it.sides <= 12 }
                ).adjustToMax()

            GameEffect.RAISE_ONE_DIE_PLUS_1_PER_GRAFTED_FLOWER -> {
                val count = request.actor.creature.cards.count { it.card.type == PlantType.FLOWER }
                raiseOne(request, count)
            }

            GameEffect.RAISE_ALL_DICE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER -> {
                val count = request.actor.creature.cards.count {
                    it.card.type == PlantType.VINE || it.card.type == PlantType.FLOWER
                }
                modifiableDice(request).forEach { it.adjustBy(count) }
            }

            GameEffect.RAISE_DIE_PLUS_1_PER_GRAFTED_VINE_OR_FLOWER -> {
                val count = request.actor.creature.cards.count {
                    it.card.type == PlantType.VINE ||
                        it.card.type == PlantType.FLOWER
                }
                repeatRaises(request, count)
            }

            GameEffect.RAISE_DIE_PLUS_1_PER_ROOT_OR_VINE -> {
                val count = request.actor.creature.cards.count {
                    it.card.type == PlantType.ROOT ||
                        it.card.type == PlantType.VINE
                }
                repeatRaises(request, count)
            }

            GameEffect.RAISE_TWO_DICE_PLUS_1_PER_ROOT_OR_VINE -> {
                val count = request.actor.creature.cards.count {
                    it.card.type == PlantType.ROOT || it.card.type == PlantType.VINE
                }
                repeat(count) {
                    // A separate pair per graft. Targets must differ within the
                    // iteration, but can be chosen again during the next graft's
                    // iteration. Recompute headroom after every Raise.
                    val firstChoices = saplinkChoices(request)
                    if (firstChoices.isNotEmpty()) {
                        val first = chooseRequiredHandDie(request, firstChoices)
                        first.adjustBy(1)
                        val secondChoices = saplinkChoices(request).filter { choice ->
                            request.actor.dice.hand.getOrNull(choice.index) !== first
                        }
                        if (secondChoices.isNotEmpty()) {
                            chooseRequiredHandDie(request, secondChoices).adjustBy(1)
                        }
                    }
                }
            }

            else -> unsupportedGameEffect(
                "Unsupported effect reached DieValueEffectHandler: ${request.effect}"
            )
        }
    }

    private fun raiseTargets(request: GameEffectRequest) =
        (if (request.phase == GameEffectPhase.BATTLE) battleHandChoices(request)
         else handChoices(request.actor)).filter { it.value < it.sides }

    /**
     * Designer ruling (16 Dec 2026): Root & Scoot may withdraw from any open Strike
     * the actor still participates in, even when that Strike Square holds no dice.
     * Critters in the square return to the Grove and the player cannot rejoin.
     */
    private fun withdrawalRows(request: GameEffectRequest): List<StrikeRow> =
        actorParticipatingStrikeRows(request)

    private fun scoot(request: GameEffectRequest) {
        val dice = request.actor.dice
        val supply = dice.supply.toList()
        val choices = supply.mapIndexed { index, die -> EffectDieChoice(index, die.sides, die.value) }
        val limit = minOf(3, choices.size)
        val selected = if (choices.isEmpty()) emptyList() else request.effectDecisionStrategy().chooseDice(
            ChooseEffectDiceRequest(request.effect, choices, 0, limit, request.decisionContext())
        ).selected
        decisionCheck(selected.size <= limit && selected.all { it in choices } &&
            selected.distinctBy { it.index }.size == selected.size) { "Illegal Root & Scoot Supply selection" }
        val rows = if (request.phase == GameEffectPhase.BATTLE) withdrawalRows(request) else emptyList()
        val row = if (rows.isNotEmpty()) chooseRequiredStrikeRow(request, rows) else null
        for (choice in selected) {
            val die = supply[choice.index]
            check(dice.removeFromSupply(die) === die)
            dice.addToDiscard(die)
        }
        if (row != null) withdraw(request, row)
    }

    private fun rootAndScootBattle(
        request: GameEffectRequest
    ) {
        /* Printed order: first Raise any die +1, then choose the Strike to leave. */
        chooseRequiredHandDie(
            request = request,
            legalChoices = battleHandChoices(request)
        ).adjustBy(1)

        val row = chooseRequiredStrikeRow(
            request = request,
            legalChoices = actorParticipatingStrikeRows(request)
        )
        withdraw(request, row)
    }

    private fun withdraw(request: GameEffectRequest, row: StrikeRow) {
        val battleState = battleStateForEffect(request, "RootAndScoot")
        request.game.chronicle.record(
            Moment.RootAndScootWithdrawal(
                playerId = request.actor.id,
                row = row,
                rowSnapshot = BattleGridSnapshot.row(
                    battleState = battleState,
                    row = row,
                    provenance = request.game.assetProvenance
                )
            )
        )

        val square = battleState.grid.square(request.actor.id, row)
        val diceToDiscard = square.dice
        val crittersToReturn = square.critters

        diceToDiscard.forEach { die ->
            stateCheck(
                battleState.grid.removeDie(die) != null,
                context = "RootAndScoot"
            ) {
                "Root & Scoot could not remove Battle die from row $row: $die"
            }

            val removed = request.actor.dice.removeExactFromHand(die)
            stateCheck(
                removed === die,
                context = "RootAndScoot"
            ) {
                "Root & Scoot could not remove exact Hand die from row $row: $die"
            }
            request.actor.dice.addToDiscard(die)
        }

        crittersToReturn.forEach { critter ->
            stateCheck(
                battleState.grid.removeCritter(
                    playerId = request.actor.id,
                    row = row,
                    critter = critter
                ) != null,
                context = "RootAndScoot"
            ) {
                "Root & Scoot could not remove committed Critter $critter from row $row"
            }
            request.game.grove.critters.add(critter)
        }

        battleState.grid.withdrawPlayer(
            playerId = request.actor.id,
            row = row
        )
    }

    private fun vineAndPunishmentBattle(
        request: GameEffectRequest
    ) {
        val battleState = battleStateForEffect(
            request = request,
            context = "VineAndPunishment"
        )
        val row = chooseRequiredStrikeRow(
            request = request,
            legalChoices = openStrikeRows(request)
        )

        battleState.playersInBattleOrder
            .filter { it.id != request.actor.id }
            .forEach { opponent ->
                battleState.grid.square(
                    opponent.id,
                    row
                ).dice.forEach { die ->
                    die.adjustBy(-3)
                }
            }
    }

    private fun bloomBackflipBattle(
        request: GameEffectRequest
    ) {
        val battleState = battleStateForEffect(
            request = request,
            context = "BloomBackflip"
        )
        val die = chooseRequiredHandDie(
            request = request,
            legalChoices = battleHandChoices(request)
        )

        die.adjustBy(1)

        val location = stateNotNull(
            battleState.grid.locationOf(die),
            context = "BloomBackflip"
        ) {
            "Chosen Battle die lost its Strike Row: $die"
        }

        battleState.playersInBattleOrder
            .filter { it.id != request.actor.id }
            .forEach { opponent ->
                battleState.grid.square(
                    opponent.id,
                    location.row
                ).dice
                    .filter { opposing ->
                        opposing.value > die.value &&
                            opposing.sides > 4
                    }
                    .forEach { opposing ->
                        opposing.flip()
                    }
            }
    }

    private fun sappingSnapdragonBattle(
        request: GameEffectRequest
    ) {
        val battleState = battleStateForEffect(
            request = request,
            context = "SappingSnapdragon"
        )
        val die = chooseRequiredHandDie(
            request = request,
            legalChoices = battleHandChoices(request)
        )

        die.adjustBy(2)

        val location = stateNotNull(
            battleState.grid.locationOf(die),
            context = "SappingSnapdragon"
        ) {
            "Chosen Battle die lost its Strike Row: $die"
        }

        var totalReduced = 0
        battleState.playersInBattleOrder
            .filter { it.id != request.actor.id }
            .forEach { opponent ->
                battleState.grid.square(
                    opponent.id,
                    location.row
                ).dice.forEach { opposing ->
                    val before = opposing.value
                    opposing.adjustBy(-2)
                    totalReduced += before - opposing.value
                }
            }

        die.adjustBy(totalReduced)
    }

    private fun sappingSnapdragonEnhancedBattle(
        request: GameEffectRequest
    ) {
        val battleState = battleStateForEffect(request, "SappingSnapdragonEnhanced")
        val firstChoices = battleHandChoices(request)
        effectCheck(firstChoices.size >= 2) {
            "Enhanced Sapping Snapdragon requires two actor Battle dice"
        }
        val raised = chooseRequiredHandDie(request, firstChoices)
        raised.adjustBy(2)

        val raisedIndex = request.actor.dice.hand.indexOfFirst { it === raised }
        val secondChoices = battleHandChoices(request).filter { it.index != raisedIndex }
        val anchor = chooseRequiredHandDie(request, secondChoices)
        val location = stateNotNull(
            battleState.grid.locationOf(anchor),
            context = "SappingSnapdragonEnhanced"
        ) { "Chosen Battle die lost its Strike Row: $anchor" }

        var totalReduced = 0
        battleState.playersInBattleOrder
            .filter { it.id != request.actor.id }
            .forEach { opponent ->
                battleState.grid.square(opponent.id, location.row).dice.forEach { opposing ->
                    val before = opposing.value
                    opposing.adjustBy(-2)
                    totalReduced += before - opposing.value
                }
            }
        anchor.adjustBy(totalReduced)
    }

    private fun kindredChoices(
        request: GameEffectRequest
    ): List<EffectDiePairChoice> {
        val dice = modifiableChoices(request)
        return dice.flatMap { source ->
            dice.mapNotNull { target ->
                if (
                    source.index == target.index ||
                    source.value > target.sides
                ) {
                    null
                } else {
                    EffectDiePairChoice(
                        source = source,
                        target = target
                    )
                }
            }
        }
    }


    private fun raiseAllD8s(
        request: GameEffectRequest,
        amount: Int
    ) {
        modifiableDice(request)
            .filter { it.sides == 8 }
            .forEach { die ->
                val before = die.value
                die.adjustBy(amount)
                request.game.chronicle.record(
                    Moment.DieValueChanged(
                        playerId = request.actor.id,
                        effect = request.effect,
                        sides = DieSides.from(die.sides),
                        before = before,
                        after = die.value
                    )
                )
            }
    }

    private fun raiseD8One(
        request: GameEffectRequest
    ) {
        val die = chooseRequiredHandDie(
            request = request,
            legalChoices = modifiableChoices(request) { it.sides == 8 }
        )
        val before = die.value
        die.adjustBy(1)
        request.game.chronicle.record(
            Moment.DieValueChanged(
                playerId = request.actor.id,
                effect = request.effect,
                sides = DieSides.from(die.sides),
                before = before,
                after = die.value
            )
        )
    }

    private fun raiseLowestOne(
        request: GameEffectRequest
    ) {
        val lowest = modifiableDice(request).minOf { it.value }
        val die = chooseRequiredHandDie(
            request = request,
            legalChoices = modifiableChoices(request) { it.value == lowest }
        )
        val before = die.value
        die.adjustBy(1)
        request.game.chronicle.record(
            Moment.DieValueChanged(
                playerId = request.actor.id,
                effect = request.effect,
                sides = DieSides.from(die.sides),
                before = before,
                after = die.value
            )
        )
    }

    private fun raiseOne(
        request: GameEffectRequest,
        amount: Int
    ) {
        val die = chooseRequiredHandDie(
            request = request,
            legalChoices = modifiableChoices(request)
        )
        val before = die.value
        die.adjustBy(amount)
        if (request.effect == GameEffect.RAISE_DIE_PLUS_4) {
            val sourceCard = (request.source as? dugsolutions.leaf.v35.effect.GameEffectSource.Plant)?.card?.card?.name ?: request.effect.name
            request.game.assetProvenance.recordImmediateDieEffect(
                request.actor, die, sourceCard, request.effect, before, die.value
            )
        }
        request.game.chronicle.record(
            Moment.DieValueChanged(
                playerId = request.actor.id,
                effect = request.effect,
                sides = DieSides.from(die.sides),
                before = before,
                after = die.value
            )
        )
    }

    private fun saplinkChoices(request: GameEffectRequest): List<dugsolutions.leaf.v35.player.decision.effect.EffectDieChoice> =
        (if (request.phase == GameEffectPhase.BATTLE) battleHandChoices(request)
         else modifiableChoices(request)).filter { it.value < it.sides }

    private fun repeatRaises(
        request: GameEffectRequest,
        count: Int
    ) {
        repeat(count) {
            /* Rebuild choices each time so the strategy sees current values. */
            chooseRequiredHandDie(
                request = request,
                legalChoices = modifiableChoices(request)
            ).adjustBy(1)
        }
    }
}
