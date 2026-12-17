package dugsolutions.leaf.v35.player.decision.effect

import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.tokens.Butterfly
import dugsolutions.leaf.v35.tokens.Critter

/**
 * Immutable reference to one die in the zone named by the effect request.
 *
 * The executor validates the snapshot against the live PlayerDice zone before
 * mutating anything. Equivalent dice remain intentionally interchangeable; no
 * physical die ID is introduced.
 */
data class EffectDieChoice(
    val index: Int,
    val sides: Int,
    val value: Int
) {
    init {
        require(index >= 0) { "Effect die index cannot be negative: $index" }
        require(sides > 0) { "Effect die sides must be positive: $sides" }
        require(value > 0) { "Effect die value must be positive: $value" }
    }
}

class ChooseEffectDieRequest(
    val effect: GameEffect,
    legalChoices: List<EffectDieChoice>,
    val context: DecisionContext = DecisionContext.EMPTY,
    /** Rule-mandated destination when this die choice will immediately fill one Battle row. */
    val requiredBattleRow: StrikeRow? = null,
    /**
     * Choices of this kind still to make in the same effect, this one included (Root Four More
     * asks once per Raise: 4, 3, 2, 1). Information only, so a policy can plan them together.
     */
    val remainingSteps: Int = 1
) {
    val legalChoices: List<EffectDieChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Effect die decision requires at least one legal choice: $effect"
        }
    }
}

/**
 * Immutable reference to one exact Battle die and the player/row currently
 * controlling it. The nested [EffectDieChoice] index is resolved against that
 * owner's live Dice Hand before the effect mutates anything.
 */
data class EffectBattleDieChoice(
    val ownerId: PlayerId,
    val row: StrikeRow,
    val die: EffectDieChoice
)

/**
 * Complete Battle branch/target choice for Root Well's current effect.
 *
 * OwnDice always contains exactly two distinct actor-controlled Battle dice.
 * OpponentDie always names exactly one die controlled by another player.
 */
sealed interface RootWellBattleChoice {
    data class OwnDice(
        val first: EffectBattleDieChoice,
        val second: EffectBattleDieChoice
    ) : RootWellBattleChoice {
        init {
            require(first.ownerId == second.ownerId) {
                "Root Well own-dice choice requires one owner"
            }
            require(first != second) {
                "Root Well must reroll two distinct own dice"
            }
        }

        val dice: List<EffectBattleDieChoice> get() = listOf(first, second)
    }

    data class OpponentDie(
        val die: EffectBattleDieChoice
    ) : RootWellBattleChoice
}

class ChooseRootWellBattleRequest(
    val effect: GameEffect,
    legalChoices: List<RootWellBattleChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<RootWellBattleChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Root Well Battle decision requires at least one legal choice"
        }
    }
}

class ChooseEffectBattleDieRequest(
    val effect: GameEffect,
    legalChoices: List<EffectBattleDieChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectBattleDieChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Battle-die decision requires at least one legal choice: $effect"
        }
    }
}

/**
 * Complete cross-player swap target for effects such as Pollen Theft.
 *
 * The actor-controlled die and opponent-controlled die are selected together
 * so the strategy sees every legal same-size pairing before any ownership or
 * Battle location changes occur.
 */
data class EffectCrossPlayerDieSwapChoice(
    val ownDie: EffectBattleDieChoice,
    val opponentDie: EffectBattleDieChoice
) {
    init {
        require(ownDie.ownerId != opponentDie.ownerId) {
            "Cross-player die swap requires different owners"
        }
        require(ownDie.die.sides == opponentDie.die.sides) {
            "Cross-player die swap requires same-size dice: " +
                "d${ownDie.die.sides} vs d${opponentDie.die.sides}"
        }
    }
}

class ChooseEffectCrossPlayerDieSwapRequest(
    val effect: GameEffect,
    legalChoices: List<EffectCrossPlayerDieSwapChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectCrossPlayerDieSwapChoice> =
        legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Cross-player die-swap decision requires at least one legal choice: $effect"
        }
    }
}

class ChooseOptionalEffectDieRequest(
    val effect: GameEffect,
    legalChoices: List<EffectDieChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectDieChoice> = legalChoices.toList()
}

/**
 * One decision containing the complete set of dice targeted by an effect.
 *
 * This is used for effects such as Root Recall where selecting which dice are
 * affected is itself the decision. The immutable snapshots make the decision
 * explicit without exposing mutable Die instances to the strategy.
 */
data class EffectDiceChoice(
    val dice: List<EffectDieChoice>
) {
    val selected: List<EffectDieChoice> = dice.toList()

    init {
        require(selected.map { it.index }.distinct().size == selected.size) {
            "Effect dice choice cannot select the same die twice: $selected"
        }
    }
}

class ChooseEffectDiceRequest(
    val effect: GameEffect,
    legalChoices: List<EffectDieChoice>,
    val minChoices: Int = 0,
    val maxChoices: Int = legalChoices.size,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectDieChoice> = legalChoices.toList()

    init {
        require(minChoices >= 0) { "Minimum effect-die choices cannot be negative" }
        require(maxChoices >= minChoices) {
            "Maximum effect-die choices must be >= minimum"
        }
        require(maxChoices <= this.legalChoices.size) {
            "Maximum effect-die choices cannot exceed legal choices"
        }
    }
}

/** A complete source + target decision for two-die effects such as Root Kindred. */
data class EffectDiePairChoice(
    val source: EffectDieChoice,
    val target: EffectDieChoice
) {
    init {
        require(source.index != target.index) {
            "Effect source and target must be different dice"
        }
    }
}

class ChooseEffectDiePairRequest(
    val effect: GameEffect,
    legalChoices: List<EffectDiePairChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectDiePairChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Effect die-pair decision requires at least one legal choice: $effect"
        }
    }
}

class ChooseOptionalEffectDiePairRequest(
    val effect: GameEffect,
    legalChoices: List<EffectDiePairChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectDiePairChoice> = legalChoices.toList()
}

/** A complete Critter-to-trash + die-to-target decision for Vine and Dine. */
data class EffectCritterDieChoice(
    val critter: Critter,
    val die: EffectDieChoice
)

class ChooseEffectCritterDieRequest(
    val effect: GameEffect,
    legalChoices: List<EffectCritterDieChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectCritterDieChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Effect Critter/die decision requires at least one legal choice: $effect"
        }
    }
}



/** Die zone used when Petal To Die 4 steals a D4 from another player. */
enum class EffectOwnedDieZone { SUPPLY, HAND, DISCARD }

/** Exact source for the redesigned Petal To Die 4 D4 acquisition. */
sealed interface PetalD4SourceChoice {
    data object Grove : PetalD4SourceChoice

    data class Opponent(
        val playerId: PlayerId,
        val zone: EffectOwnedDieZone,
        val die: EffectDieChoice
    ) : PetalD4SourceChoice
}

class ChoosePetalD4SourceRequest(
    val effect: GameEffect,
    legalChoices: List<PetalD4SourceChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<PetalD4SourceChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Petal To Die 4 D4 source decision requires at least one legal source"
        }
    }
}

/**
 * Complete branch/target decision for Petal To Die 4.
 *
 * GainD4 has no additional target. TrashD4AndRaiseAll names the exact Hand D4
 * that will be Trashed before all remaining dice are Raised +4.
 */
sealed interface PetalToDie4Choice {
    data object GainD4 : PetalToDie4Choice

    data class TrashD4AndRaiseAll(
        val die: EffectDieChoice
    ) : PetalToDie4Choice
}

class ChoosePetalToDie4Request(
    val effect: GameEffect,
    legalChoices: List<PetalToDie4Choice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<PetalToDie4Choice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Petal To Die 4 requires at least one legal branch"
        }
    }
}

/**
 * Exact source of the Bee gained by Bee-loved Bloom.
 *
 * Opponent identifies the player from whom the Bee will be stolen. The actor
 * is never a legal Opponent source.
 */
sealed interface EffectBeeSourceChoice {
    data object Grove : EffectBeeSourceChoice

    data class Opponent(
        val playerId: PlayerId
    ) : EffectBeeSourceChoice
}

class ChooseBeeSourceRequest(
    val effect: GameEffect,
    legalChoices: List<EffectBeeSourceChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectBeeSourceChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Bee source decision requires at least one legal source: $effect"
        }
    }
}

/**
 * Exact Butterfly source for effects such as Alluring Nectar.
 *
 * [ownerId] is null when the Butterfly is being gained from the Grove;
 * otherwise it identifies the opponent from whom it will be stolen.
 */
data class EffectButterflyTargetChoice(
    val ownerId: PlayerId?,
    val butterfly: Butterfly
)

class ChooseEffectButterflyTargetRequest(
    val effect: GameEffect,
    legalChoices: List<EffectButterflyTargetChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectButterflyTargetChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Butterfly target decision requires at least one legal choice: $effect"
        }
    }
}

/**
 * Immutable reference to one grafted Plant card owned by the effect actor.
 *
 * The runtime card ID is sufficient to identify the exact physical graft.
 * The additional fields are observation data for strategy decisions and allow
 * validation against stale/foreign choices before mutation.
 */
data class EffectPlantChoice(
    val cardId: CreatureCardId,
    val cardName: String,
    val isFaceUp: Boolean
)

/** Both ends of a legal, in-place Transplant. No live market or creature references. */
data class TransplantChoice(val target: EffectPlantChoice, val replacementName: String)

class ChooseTransplantRequest(choices: List<TransplantChoice>, val context: DecisionContext) {
    val legalChoices = choices.toList()
    init { require(legalChoices.isNotEmpty()) }
}

/** IDs are local to a Creature, so a flip must also identify its owner. */
data class ShiftTarget(val ownerId: PlayerId, val plant: EffectPlantChoice)

class ChooseShiftTargetRequest(choices: List<ShiftTarget>, val context: DecisionContext) {
    val legalChoices = choices.toList()
    init { require(legalChoices.isNotEmpty()) }
}

class ChooseOptionalEffectPlantRequest(
    val effect: GameEffect,
    legalChoices: List<EffectPlantChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectPlantChoice> = legalChoices.toList()
}


/**
 * Exact opponent Plant target and the wound operation that will be applied.
 *
 * Snip Happens gives the effect actor control of the wound target rather than
 * asking the wounded player's WoundStrategy. Flip choices are legal whenever
 * that opponent has at least one face-up graft. Snip choices are legal only
 * when that opponent has no face-up grafts and the chosen card is currently
 * snippable.
 */
sealed interface EffectOpponentPlantWoundChoice {
    val ownerId: PlayerId
    val cardId: CreatureCardId
    val cardName: String

    data class Flip(
        override val ownerId: PlayerId,
        override val cardId: CreatureCardId,
        override val cardName: String
    ) : EffectOpponentPlantWoundChoice

    data class Snip(
        override val ownerId: PlayerId,
        override val cardId: CreatureCardId,
        override val cardName: String
    ) : EffectOpponentPlantWoundChoice
}

class ChooseEffectOpponentPlantWoundRequest(
    val effect: GameEffect,
    legalChoices: List<EffectOpponentPlantWoundChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectOpponentPlantWoundChoice> =
        legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Opponent Plant wound decision requires at least one legal choice: $effect"
        }
    }
}


/**
 * One of the actor's grafted Plant cards chosen specifically to execute its
 * effect recursively.
 *
 * Unlike [EffectPlantChoice], this request is required rather than optional.
 */
class ChooseEffectPlantRequest(
    val effect: GameEffect,
    legalChoices: List<EffectPlantChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectPlantChoice> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Plant effect decision requires at least one legal choice: $effect"
        }
    }
}

/**
 * One of O Edelweiss's two repeated choices.
 *
 * Play is only offered for a spent (face-down) Plant whose effect can execute.
 * Flip is offered for any other grafted Plant, regardless of facing.
 * Done ends the remaining optional choices.
 */
sealed interface OEdelweissChoice {
    data class Play(
        val card: EffectPlantChoice
    ) : OEdelweissChoice

    data class Flip(
        val card: EffectPlantChoice
    ) : OEdelweissChoice

    data object Done : OEdelweissChoice
}

class ChooseOEdelweissRequest(
    val effect: GameEffect,
    val choiceNumber: Int,
    legalChoices: List<OEdelweissChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<OEdelweissChoice> = legalChoices.toList()

    init {
        require(choiceNumber in 1..2) {
            "O Edelweiss choice number must be 1 or 2: $choiceNumber"
        }
        require(this.legalChoices.isNotEmpty()) {
            "O Edelweiss decision requires at least one legal choice"
        }
    }
}

/** Immutable reference to one Wisp in the hand being trimmed. */
data class EffectWispChoice(
    val index: Int,
    val name: String,
    val title: String,
    val effect: GameEffect,
    val endGameVp: Int = 0
) {
    init {
        require(index >= 0) {
            "Wisp choice index cannot be negative: $index"
        }
    }
}

/** Only the inspecting actor or the giving donor receives this private list. */
class ChooseWispTransferRequest(
    val effect: GameEffect,
    val donor: PlayerId,
    val recipient: PlayerId,
    legalChoices: List<EffectWispChoice>,
    val context: DecisionContext
) {
    val legalChoices = legalChoices.toList()

    init {
        require(donor != recipient && this.legalChoices.isNotEmpty())
        require(context.self.id == when (effect) {
            GameEffect.INSPECT_AND_STEAL_CHOSEN_WISP -> recipient
            GameEffect.RECEIVE_ONE_WISP_FROM_EACH_DONOR -> donor
            else -> error("Unexpected Wisp transfer: $effect")
        })
    }
}

/** Complete set of Wisps that a player chooses to keep. */
data class EffectWispsChoice(
    val wisps: List<EffectWispChoice>
) {
    val selected: List<EffectWispChoice> = wisps.toList()

    init {
        require(
            selected.map { it.index }.distinct().size ==
                selected.size
        ) {
            "Wisp keep choice cannot select the same Wisp twice: $selected"
        }
    }
}

class ChooseWispsToKeepRequest(
    val effect: GameEffect,
    val playerId: PlayerId,
    val keepLimit: Int,
    legalChoices: List<EffectWispChoice>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<EffectWispChoice> =
        legalChoices.toList()

    init {
        require(keepLimit >= 0) {
            "Wisp keep limit cannot be negative: $keepLimit"
        }
        require(this.legalChoices.size > keepLimit) {
            "Wisp keep decision is only needed when hand exceeds limit: " +
                "size=${this.legalChoices.size}, limit=$keepLimit"
        }
    }
}

/** Choose one currently available Graft Bed die size. */
class ChooseEffectDieSizeRequest(
    val effect: GameEffect,
    legalChoices: List<DieSides>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<DieSides> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Die-size decision requires at least one legal choice: $effect"
        }
    }
}

/** Choose one exact player target. */
class ChooseEffectPlayerRequest(
    val effect: GameEffect,
    legalChoices: List<PlayerId>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<PlayerId> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Player-target decision requires at least one legal choice: $effect"
        }
    }
}

/** Choose one currently legal Strike Row for a Battle effect. */
class ChooseEffectStrikeRowRequest(
    val effect: GameEffect,
    legalChoices: List<StrikeRow>,
    val context: DecisionContext = DecisionContext.EMPTY
) {
    val legalChoices: List<StrikeRow> = legalChoices.toList()

    init {
        require(this.legalChoices.isNotEmpty()) {
            "Strike-row decision requires at least one legal choice: $effect"
        }
    }
}

/** Queen's Blossom branches offered after the first draw has resolved. */
enum class DrawOrVine { DRAW, VINE }

class ChooseDrawOrVineRequest(
    legalChoices: List<DrawOrVine>,
    val context: DecisionContext
) {
    val legalChoices = legalChoices.toList()
}

/** Select from the supplied legal choices. Sequential effects rebuild them after each step. */
interface EffectStrategy {
    fun chooseDrawOrVine(request: ChooseDrawOrVineRequest): DrawOrVine = request.legalChoices.first()

    fun chooseDie(request: ChooseEffectDieRequest): EffectDieChoice

    /** Choose one exact live Battle die, including its current owner and row. */
    fun chooseBattleDie(
        request: ChooseEffectBattleDieRequest
    ): EffectBattleDieChoice = request.legalChoices.first()

    /** Choose Root Well's Battle branch together with all of its die targets. */
    fun chooseRootWellBattle(
        request: ChooseRootWellBattleRequest
    ): RootWellBattleChoice = request.legalChoices.first()

    /** Choose both sides of one legal same-size cross-player Battle swap. */
    fun chooseCrossPlayerDieSwap(
        request: ChooseEffectCrossPlayerDieSwapRequest
    ): EffectCrossPlayerDieSwapChoice = request.legalChoices.first()

    /**
     * Used by effects where choosing no die is explicitly legal, such as
     * Wispquake's "you may keep 1 of yours" instruction.
     */
    fun chooseOptionalDie(
        request: ChooseOptionalEffectDieRequest
    ): EffectDieChoice? = request.legalChoices.firstOrNull()

    /** Choose any legal subset, including none when the request permits it. */
    fun chooseDice(
        request: ChooseEffectDiceRequest
    ): EffectDiceChoice = EffectDiceChoice(request.legalChoices.take(1))

    /** Choose both source and target as one explicit decision. */
    fun chooseDiePair(
        request: ChooseEffectDiePairRequest
    ): EffectDiePairChoice = request.legalChoices.first()

    /** Choose an optional two-die pair, or decline when the effect says "may". */
    fun chooseOptionalDiePair(
        request: ChooseOptionalEffectDiePairRequest
    ): EffectDiePairChoice? = request.legalChoices.firstOrNull()

    /** Choose both the Critter cost and die target as one explicit decision. */
    fun chooseCritterAndDie(
        request: ChooseEffectCritterDieRequest
    ): EffectCritterDieChoice = request.legalChoices.first()


    /** Choose the Grove/opponent source for redesigned Petal To Die 4. */
    fun choosePetalD4Source(
        request: ChoosePetalD4SourceRequest
    ): PetalD4SourceChoice = request.legalChoices.first()

    /** Choose Petal To Die 4's branch, including the D4 target when Trashing. */
    fun choosePetalToDie4(
        request: ChoosePetalToDie4Request
    ): PetalToDie4Choice = request.legalChoices.first()

    /** Choose exactly where Bee-loved Bloom obtains its Bee. */
    fun chooseBeeSource(
        request: ChooseBeeSourceRequest
    ): EffectBeeSourceChoice = request.legalChoices.first()

    /** Choose the exact Grove/opponent Butterfly source. */
    fun chooseButterflyTarget(
        request: ChooseEffectButterflyTargetRequest
    ): EffectButterflyTargetChoice = request.legalChoices.first()

    /** Choose one of the actor's Plants to flip, or decline when the effect says "may". */
    fun chooseOptionalPlant(
        request: ChooseOptionalEffectPlantRequest
    ): EffectPlantChoice? = request.legalChoices.firstOrNull()

    /** Choose the exact opponent Plant that Snip Happens will Wound. */
    fun chooseOpponentPlantWound(
        request: ChooseEffectOpponentPlantWoundRequest
    ): EffectOpponentPlantWoundChoice = request.legalChoices.first()

    /** Choose a spent reuse target or an executable Ready follow-up from the supplied list. */
    fun choosePlantEffect(
        request: ChooseEffectPlantRequest
    ): EffectPlantChoice = request.legalChoices.first()

    /** Choose O Edelweiss's next Play / Flip / Done action. */
    fun chooseOEdelweiss(
        request: ChooseOEdelweissRequest
    ): OEdelweissChoice = request.legalChoices.first()

    fun chooseShiftTarget(request: ChooseShiftTargetRequest): ShiftTarget = request.legalChoices.first()

    fun chooseTransplant(request: ChooseTransplantRequest): TransplantChoice = request.legalChoices.first()

    fun chooseWispTransfer(request: ChooseWispTransferRequest): EffectWispChoice =
        request.legalChoices.first()

    /** Choose exactly which Wisps this player keeps after Wisp Reckoning. */
    fun chooseWispsToKeep(
        request: ChooseWispsToKeepRequest
    ): EffectWispsChoice =
        EffectWispsChoice(
            request.legalChoices.take(
                request.keepLimit
            )
        )

    /** Choose one available die size for a gain effect. */
    fun chooseDieSize(
        request: ChooseEffectDieSizeRequest
    ): DieSides = request.legalChoices.first()

    /** Choose one exact opponent/player target. */
    fun choosePlayer(
        request: ChooseEffectPlayerRequest
    ): PlayerId = request.legalChoices.first()

    /** Choose one exact Strike Row for a Battle effect. */
    fun chooseStrikeRow(
        request: ChooseEffectStrikeRowRequest
    ): StrikeRow = request.legalChoices.first()
}
