package dugsolutions.leaf.v35.game.operation

import dugsolutions.leaf.v35.battle.BattlePlacementResolver
import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.Moment
import dugsolutions.leaf.v35.chronicle.domain.SupportActionKind
import dugsolutions.leaf.v35.effect.GameEffectExecutor
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.error.decisionCheck
import dugsolutions.leaf.v35.error.decisionNotNull
import dugsolutions.leaf.v35.error.effectCheck
import dugsolutions.leaf.v35.error.stateCheck
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.decision.context.DecisionContextFactory
import dugsolutions.leaf.v35.player.decision.battle.BattleDiePlacementReason
import dugsolutions.leaf.v35.player.decision.support.ButterflyRollChoice
import dugsolutions.leaf.v35.player.decision.support.ChooseButterflyRollRequest
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.tokens.Critter
import dugsolutions.leaf.v35.tokens.Token

/**
 * Executes the resource-backed support actions shared by Cultivation and
 * Battle. Battle adds Grid-location rules around the same underlying resource
 * actions.
 */
class SupportActionExecutor(
    private val rollResolver: RollResolver,
    private val refreshResolver: RefreshResolver,
    private val effectExecutor: GameEffectExecutor,
    private val battlePlacementResolver: BattlePlacementResolver =
        BattlePlacementResolver()
) {

    fun executeCultivation(
        game: Game,
        player: Player,
        action: SupportAction,
        buildTarget: Die? = null
    ) {
        game.chronicle.scoped(supportMoment(player, action, GameEffectPhase.CULTIVATION)) {
            when (action) {
            is SupportAction.PlayWisp ->
                playWisp(
                    game = game,
                    player = player,
                    action = action,
                    phase = GameEffectPhase.CULTIVATION,
                    battleState = null,
                    buildTarget = buildTarget
                )

            is SupportAction.UseWaterReroll ->
                useWaterReroll(game, player, action)

            SupportAction.UseWaterRefresh ->
                useWaterRefresh(game, player, GameEffectPhase.CULTIVATION)

            is SupportAction.UseMulch ->
                useMulchCultivation(game, player, action)

            is SupportAction.UseGrowthPop -> error("Growth Pops require a Build or Engage activation")
            is SupportAction.UseWormFlip ->
                useWormFlip(game, player, action)

                is SupportAction.UseButterfly ->
                    useButterfly(game, player, null, action)
            }
        }
    }

    fun executeBattle(
        game: Game,
        player: Player,
        battleState: BattleState,
        action: SupportAction
    ) {
        game.chronicle.scoped(supportMoment(player, action, GameEffectPhase.BATTLE)) {
            when (action) {
            is SupportAction.PlayWisp ->
                playWisp(
                    game = game,
                    player = player,
                    action = action,
                    phase = GameEffectPhase.BATTLE,
                    battleState = battleState
                )

            is SupportAction.UseWaterReroll -> {
                val die = resolveHandDie(player, action.die)
                decisionCheck(
                    battleState.grid.locationOf(die)?.playerId == player.id,
                    context = "SupportActionExecutor"
                ) {
                    "Battle Water reroll target is not currently on player ${player.id.value}'s Grid: ${action.die}"
                }
                useWaterReroll(game, player, action, battleState)
            }

            SupportAction.UseWaterRefresh ->
                useWaterRefresh(game, player, GameEffectPhase.BATTLE)

            is SupportAction.UseMulch ->
                useMulchBattle(game, player, battleState, action)

            is SupportAction.UseGrowthPop -> error("Growth Pops require a Build or Engage activation")
            is SupportAction.UseWormFlip ->
                useWormFlip(game, player, action)

                is SupportAction.UseButterfly -> {
                    val die = resolveHandDie(player, action.die)
                    val location = battleState.grid.locationOf(die)
                    decisionCheck(
                        location != null && location.playerId == player.id && !battleState.grid.isRowClosed(location.row),
                        context = "SupportActionExecutor"
                    ) {
                        "Battle Butterfly target is not currently on player ${player.id.value}'s Grid: ${action.die}"
                    }
                    useButterfly(game, player, battleState, action)
                }
            }
        }
    }

    private fun playWisp(
        game: Game,
        player: Player,
        action: SupportAction.PlayWisp,
        phase: GameEffectPhase,
        battleState: BattleState?,
        buildTarget: Die? = null
    ) {
        decisionCheck(game.config.gameMode.wispsEnabled) { "Training excludes Wisps" }
        val card = player.wisps.cards.cards.firstOrNull { it == action.card }
        decisionCheck(card != null) {
            "Wisp is not in player hand: ${action.card.name}"
        }
        decisionCheck(!card.playImmediately) {
            "Immediate-play Wisp cannot be chosen as a normal Support Action: ${card.name}"
        }
        if (phase == GameEffectPhase.CULTIVATION) {
            decisionCheck(!card.battleOnly) {
                "Battle-only Wisp cannot be played during Cultivation: ${card.name}"
            }
        }

        val request = GameEffectRequest(
            game = game,
            actor = player,
            effect = card.effect,
            source = GameEffectSource.Wisp(card),
            phase = phase,
            battleState = battleState,
            buildTarget = buildTarget
        )
        effectCheck(effectExecutor.canExecute(request)) {
            "Wisp effect is not executable during $phase: ${card.name}"
        }
        effectExecutor.execute(request)

        stateCheck(player.wisps.remove(card)) {
            "Resolved Wisp could not be removed from player hand: ${card.name}"
        }
    }

    private fun useWaterReroll(
        game: Game,
        player: Player,
        action: SupportAction.UseWaterReroll,
        battleState: BattleState? = null
    ) {
        decisionCheck(player.tokens.canSpendWater) {
            "Player has no spendable Water this round"
        }
        val targets = listOfNotNull(action.die, action.second)
        decisionCheck(targets.size == 1 || (player.enhancedWater && targets[0].index != targets[1].index)) {
            "A second distinct Water target requires Root Well"
        }
        val dice = targets.map { choice ->
            val die = resolveHandDie(player, choice)
            if (battleState != null) {
                val square = battleState.grid.locationOf(die)
                decisionCheck(square != null && square.playerId == player.id && !battleState.grid.isRowClosed(square.row)) {
                    "Water requires one of your dice on an open Strike"
                }
            }
            die
        }

        stateCheck(player.tokens.pull(Token.WATER) != null) {
            "Validated Water token could not be spent"
        }
        val waterLineageId = game.assetProvenance.consumeWater(player.id)
        for (die in dice) {
            val before = die.value
            val rolled = rollResolver.roll(player, die)
            val phase = if (battleState == null) GameEffectPhase.CULTIVATION else GameEffectPhase.BATTLE
            game.assetProvenance.markWaterReroll(
                lineageId = waterLineageId,
                player = player,
                die = die,
                before = before,
                after = rolled.die.value,
                phase = phase
            )
            battleState?.grid?.placementOf(die)?.let { placement ->
                game.assetProvenance.markBattlePlacement(player.id, die, placement.row)
                game.chronicle.record(
                    Moment.BattleDieRow(
                        rollSequence = rolled.chronicleSequence,
                        playerId = player.id,
                        sides = die.sides,
                        value = die.value,
                        row = placement.row
                    )
                )
            }
        }
        game.grove.tokens.add(Token.WATER)
    }

    private fun useWaterRefresh(
        game: Game,
        player: Player,
        phase: GameEffectPhase
    ) {
        decisionCheck(player.tokens.canSpendWater) {
            "Player has no spendable Water this round"
        }

        val faceDownPlants = player.creature.cards.count { it.isFaceDown }
        val faceDownButterflies = player.butterflies.all.count { player.butterflies.isFaceDown(it) }
        stateCheck(player.tokens.pull(Token.WATER) != null) {
            "Validated Water token could not be spent"
        }
        val waterLineageId = game.assetProvenance.consumeWater(player.id)
        refreshResolver.refresh(player)
        game.assetProvenance.markWaterRefresh(
            lineageId = waterLineageId,
            phase = phase,
            refreshedPlants = faceDownPlants,
            refreshedButterflies = faceDownButterflies
        )
        game.grove.tokens.add(Token.WATER)
    }

    private fun useMulchCultivation(
        game: Game,
        player: Player,
        action: SupportAction.UseMulch
    ) {
        val rolled = consumeMulchAndRoll(
            game, player, action, GameEffectPhase.CULTIVATION
        )
        val die = rolled.die
        // Cultivation Mulch needs no extra location beyond Dice Hand.
        stateCheck(player.dice.hand.any { it === die }) {
            "Rolled Mulch die was not retained in Dice Hand"
        }
    }

    private fun useMulchBattle(
        game: Game,
        player: Player,
        battleState: BattleState,
        action: SupportAction.UseMulch
    ) {
        decisionCheck(
            battlePlacementResolver.legalRows(battleState, player).isNotEmpty(),
            context = "SupportActionExecutor"
        ) {
            "Player ${player.id.value} has no Strike Square with room for Mulch die"
        }

        val rolled = consumeMulchAndRoll(
            game, player, action, GameEffectPhase.BATTLE
        )
        val die = rolled.die
        val placement = battlePlacementResolver.placeNewHandDie(
            battleState = battleState,
            player = player,
            die = die,
            reason = BattleDiePlacementReason.MULCH,
            context = DecisionContextFactory.create(game, player, battleState)
        )
        game.assetProvenance.markBattlePlacement(player.id, die, placement.row)
        game.chronicle.record(
            Moment.BattleDieRow(
                rollSequence = rolled.chronicleSequence,
                playerId = player.id,
                sides = die.sides,
                value = die.value,
                row = placement.row
            )
        )
    }

    private fun consumeMulchAndRoll(
        game: Game,
        player: Player,
        action: SupportAction.UseMulch,
        phase: GameEffectPhase
    ): RollResolution {
        val sides = decisionNotNull(action.token.sides) {
            "Stored Mulch Support Action requires a stored die size"
        }
        decisionCheck(action.token in player.tokens.mulchTokens) {
            "Mulch token is not owned by player: ${action.token}"
        }

        stateCheck(player.tokens.pull(action.token) != null) {
            "Validated Mulch token could not be spent"
        }
        val mulchLineageId = game.assetProvenance.consumeMulch(player.id, sides.value)

        val die = game.dieFactory(sides)
        player.dice.addToHand(die)
        val rolled = rollResolver.roll(player, die)
        game.assetProvenance.markMulchUsed(mulchLineageId, rolled.die, phase)
        game.grove.tokens.add(Token.MULCH())
        return rolled
    }

    private fun useWormFlip(
        game: Game,
        player: Player,
        action: SupportAction.UseWormFlip
    ) {
        val current = decisionNotNull(player.creature.get(action.cardId)) {
            "Worm Flip target is not grafted: ${action.cardId}"
        }
        val worm = spendableWorm(player)
        decisionCheck(worm != null) {
            "Player has no Worm available for Flip"
        }

        stateCheck(player.critters.remove(worm)) {
            "Validated Worm could not be spent"
        }
        stateCheck(player.creature.flip(current.id)) {
            "Validated Worm Flip target could not be flipped: ${current.id}"
        }
        game.grove.critters.add(Critter.WORM)
    }

    private fun useButterfly(
        game: Game,
        player: Player,
        battleState: BattleState?,
        action: SupportAction.UseButterfly
    ) {
        decisionCheck(game.config.gameMode.butterfliesEnabled) { "Training excludes Butterflies" }
        decisionCheck(action.butterfly in player.butterflies.all) {
            "Butterfly is not owned by player: ${action.butterfly}"
        }
        decisionCheck(player.butterflies.isFaceUp(action.butterfly)) {
            "Butterfly is not face up: ${action.butterfly}"
        }
        val die = resolveHandDie(player, action.die)
        val originalValue = die.value

        val rerolled = rollResolver.roll(player, die, RollRewardPolicy.DEFER)
        battleState?.grid?.placementOf(die)?.let { placement ->
            game.chronicle.record(
                Moment.BattleDieRow(
                    rollSequence = rerolled.chronicleSequence,
                    playerId = player.id,
                    sides = die.sides,
                    value = rerolled.die.value,
                    row = placement.row
                )
            )
        }
        val choice = player.decisions.support.chooseButterflyRoll(
            ChooseButterflyRollRequest(
                sides = die.sides,
                originalValue = originalValue,
                rerolledValue = rerolled.die.value,
                context = DecisionContextFactory.create(game, player, battleState)
            )
        )

        when (choice) {
            ButterflyRollChoice.ORIGINAL -> die.adjustTo(originalValue)
            ButterflyRollChoice.REROLLED -> {
                if (die.value != originalValue) rollResolver.resolveDeferredReward(player, die)
            }
        }

        stateCheck(player.butterflies.faceDown(action.butterfly)) {
            "Used Butterfly could not be flipped face down: ${action.butterfly}"
        }
    }

    private fun resolveHandDie(
        player: Player,
        choice: HandDieChoice
    ): Die {
        val die = player.dice.hand.getOrNull(choice.index)
        decisionCheck(
            die != null &&
                die.sides == choice.sides &&
                die.value == choice.value
        ) {
            "Hand die choice is no longer valid: $choice"
        }
        return die
    }

    private fun spendableWorm(player: Player): Critter? =
        Critter.WORM.takeIf {
            player.critters.count(Critter.WORM) > 0
        }

    private fun supportMoment(
        player: Player,
        action: SupportAction,
        phase: GameEffectPhase
    ): Moment.SupportAction =
        Moment.SupportAction(
            playerId = player.id,
            phase = when (phase) {
                GameEffectPhase.CULTIVATION -> ChroniclePhase.CULTIVATION
                GameEffectPhase.BATTLE -> ChroniclePhase.BATTLE
            },
            action = actionKind(action),
            wispUsePercentage = (action as? SupportAction.PlayWisp)?.decisionProbabilityPercent
        )

    private fun actionKind(action: SupportAction): SupportActionKind =
        when (action) {
            is SupportAction.PlayWisp -> SupportActionKind.WISP
            is SupportAction.UseWaterReroll -> SupportActionKind.WATER_REROLL
            SupportAction.UseWaterRefresh -> SupportActionKind.WATER_REFRESH
            is SupportAction.UseMulch -> SupportActionKind.MULCH
            is SupportAction.UseGrowthPop -> SupportActionKind.GROWTH_POP
            is SupportAction.UseWormFlip -> SupportActionKind.WORM_FLIP
            is SupportAction.UseButterfly -> SupportActionKind.BUTTERFLY
        }
}
