package dugsolutions.leaf.v35.player.decision.plant

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.effect.*
import dugsolutions.leaf.v35.random.die.DieSides

/**
 * Strategic policy family for HOW an already-selected Plant effect is executed.
 * Main-action policies own whether/which Plant is activated; the engine owns
 * legality and mutation.
 */
fun interface PlantEffectPolicy {
    fun strategyFor(source: PlantEffectSource, fallback: EffectStrategy): EffectStrategy
}

data class PlantEffectSource(
    /** Stable Plant definition id from PlantCard.name, not per-copy CreatureCardId. */
    val plantId: String,
    val effect: GameEffect,
    val trace: PlantEffectDecisionTrace = PlantEffectDecisionTrace.NONE
)

fun interface PlantEffectDecisionTrace {
    fun record(decision: PlantEffectDecisionRecord)
    companion object { val NONE = PlantEffectDecisionTrace { } }
}

data class PlantEffectDecisionRecord(
    val plantId: String,
    val effect: GameEffect,
    val decisionKind: String,
    val legalChoiceIds: List<String>,
    val selectedChoiceId: String,
    val referenceChoiceId: String?
)

/**
 * Human/mechanical preservation adapter. It delegates the exact existing
 * EffectStrategy decision and records it without changing the result.
 */
class HumanPlantEffectPolicy : PlantEffectPolicy {
    override fun strategyFor(source: PlantEffectSource, fallback: EffectStrategy): EffectStrategy =
        RecordingPlantEffectStrategy(source, fallback)
}

private class RecordingPlantEffectStrategy(
    private val source: PlantEffectSource,
    private val delegate: EffectStrategy
) : EffectStrategy by delegate {
    override fun chooseDie(request: ChooseEffectDieRequest)=record("DIE",request.legalChoices,delegate.chooseDie(request))
    override fun chooseBattleDie(request: ChooseEffectBattleDieRequest)=record("BATTLE_DIE",request.legalChoices,delegate.chooseBattleDie(request))
    override fun chooseRootWellBattle(request: ChooseRootWellBattleRequest)=record("ROOT_WELL",request.legalChoices,delegate.chooseRootWellBattle(request))
    override fun chooseCrossPlayerDieSwap(request: ChooseEffectCrossPlayerDieSwapRequest)=record("CROSS_SWAP",request.legalChoices,delegate.chooseCrossPlayerDieSwap(request))
    override fun chooseOptionalDie(request: ChooseOptionalEffectDieRequest)=recordOptional("OPTIONAL_DIE",request.legalChoices,delegate.chooseOptionalDie(request))
    override fun chooseDice(request: ChooseEffectDiceRequest):EffectDiceChoice{val x=delegate.chooseDice(request);trace("DICE",request.legalChoices.map(::plantEffectChoiceId),plantEffectChoiceId(x),plantEffectChoiceId(x));return x}
    override fun chooseDiePair(request: ChooseEffectDiePairRequest)=record("DIE_PAIR",request.legalChoices,delegate.chooseDiePair(request))
    override fun chooseOptionalDiePair(request: ChooseOptionalEffectDiePairRequest)=recordOptional("OPTIONAL_DIE_PAIR",request.legalChoices,delegate.chooseOptionalDiePair(request))
    override fun chooseCritterAndDie(request: ChooseEffectCritterDieRequest)=record("CRITTER_DIE",request.legalChoices,delegate.chooseCritterAndDie(request))
    override fun choosePetalD4Source(request: ChoosePetalD4SourceRequest)=record("PETAL_SOURCE",request.legalChoices,delegate.choosePetalD4Source(request))
    override fun choosePetalToDie4(request: ChoosePetalToDie4Request)=record("PETAL_BRANCH",request.legalChoices,delegate.choosePetalToDie4(request))
    override fun chooseBeeSource(request: ChooseBeeSourceRequest)=record("BEE_SOURCE",request.legalChoices,delegate.chooseBeeSource(request))
    override fun chooseButterflyTarget(request: ChooseEffectButterflyTargetRequest)=record("BUTTERFLY",request.legalChoices,delegate.chooseButterflyTarget(request))
    override fun chooseOptionalPlant(request: ChooseOptionalEffectPlantRequest)=recordOptional("OPTIONAL_PLANT",request.legalChoices,delegate.chooseOptionalPlant(request))
    override fun chooseOpponentPlantWound(request: ChooseEffectOpponentPlantWoundRequest)=record("OPPONENT_PLANT_WOUND",request.legalChoices,delegate.chooseOpponentPlantWound(request))
    override fun chooseDrawOrVine(request: ChooseDrawOrVineRequest) =
        record("DRAW_OR_VINE", request.legalChoices, delegate.chooseDrawOrVine(request))
    override fun chooseShiftTarget(request: ChooseShiftTargetRequest) =
        record("SHIFT", request.legalChoices, delegate.chooseShiftTarget(request))
    override fun chooseTransplant(request: ChooseTransplantRequest) =
        record("TRANSPLANT", request.legalChoices, delegate.chooseTransplant(request))
    override fun choosePlantEffect(request: ChooseEffectPlantRequest)=record("PLANT_EFFECT",request.legalChoices,delegate.choosePlantEffect(request))
    override fun chooseOEdelweiss(request: ChooseOEdelweissRequest)=record("O_EDELWEISS",request.legalChoices,delegate.chooseOEdelweiss(request))
    override fun chooseWispsToKeep(request: ChooseWispsToKeepRequest):EffectWispsChoice{val x=delegate.chooseWispsToKeep(request);trace("WISPS_KEEP",request.legalChoices.map(::plantEffectChoiceId),plantEffectChoiceId(x),plantEffectChoiceId(x));return x}
    override fun chooseDieSize(request: ChooseEffectDieSizeRequest)=record("DIE_SIZE",request.legalChoices,delegate.chooseDieSize(request))
    override fun choosePlayer(request: ChooseEffectPlayerRequest)=record("PLAYER",request.legalChoices,delegate.choosePlayer(request))
    override fun chooseStrikeRow(request: ChooseEffectStrikeRowRequest)=record("STRIKE_ROW",request.legalChoices,delegate.chooseStrikeRow(request))

    private fun <T:Any> record(kind:String,legal:List<T>,selected:T):T { val id=plantEffectChoiceId(selected);trace(kind,legal.map(::plantEffectChoiceId),id,id);return selected }
    private fun <T:Any> recordOptional(kind:String,legal:List<T>,selected:T?):T? { val id=plantEffectChoiceId(selected);trace(kind,listOf("NONE")+legal.map(::plantEffectChoiceId),id,id);return selected }
    private fun trace(kind:String,legal:List<String>,selected:String,reference:String?)=source.trace.record(PlantEffectDecisionRecord(source.plantId,source.effect,kind,legal,selected,reference))
}

/** Stable, human-readable identities for Chronicle research traces and deterministic tie breaks. */
fun plantEffectChoiceId(v:Any?):String = when(v){
    null -> "NONE"
    is EffectDieChoice -> "DIE:${v.index}:D${v.sides}@${v.value}"
    is EffectBattleDieChoice -> "BDIE:P${v.ownerId.value}:${v.row}:${plantEffectChoiceId(v.die)}"
    is RootWellBattleChoice.OwnDice -> "OWN:${plantEffectChoiceId(v.first)}:${plantEffectChoiceId(v.second)}"
    is RootWellBattleChoice.OpponentDie -> "OPP:${plantEffectChoiceId(v.die)}"
    is EffectCrossPlayerDieSwapChoice -> "SWAP:${plantEffectChoiceId(v.ownDie)}:${plantEffectChoiceId(v.opponentDie)}"
    is EffectDiceChoice -> "DICE:"+v.selected.joinToString("|"){plantEffectChoiceId(it)}
    is EffectDiePairChoice -> "PAIR:${plantEffectChoiceId(v.source)}:${plantEffectChoiceId(v.target)}"
    is EffectCritterDieChoice -> "CRITTER:${v.critter}:${plantEffectChoiceId(v.die)}"
    PetalD4SourceChoice.Grove -> "PETAL_SOURCE:GROVE"
    is PetalD4SourceChoice.Opponent -> "PETAL_SOURCE:P${v.playerId.value}:${v.zone}:${plantEffectChoiceId(v.die)}"
    PetalToDie4Choice.GainD4 -> "PETAL:GAIN"
    is PetalToDie4Choice.TrashD4AndRaiseAll -> "PETAL:TRASH:${plantEffectChoiceId(v.die)}"
    EffectBeeSourceChoice.Grove -> "BEE:GROVE"
    is EffectBeeSourceChoice.Opponent -> "BEE:P${v.playerId.value}"
    is EffectButterflyTargetChoice -> "BUTTERFLY:${v.ownerId?.value?:-1}:${v.butterfly}"
    is DrawOrVine -> "DRAW_OR_VINE:${v.name}"
    is ShiftTarget -> "SHIFT:P${v.ownerId.value}:${plantEffectChoiceId(v.plant)}"
    is TransplantChoice -> "TRANSPLANT:${plantEffectChoiceId(v.target)}:${v.replacementName}"
    is EffectPlantChoice -> "PLANT:${v.cardName}:${v.cardId.value}:${v.isFaceUp}"
    is EffectOpponentPlantWoundChoice.Flip -> "WOUND:FLIP:P${v.ownerId.value}:${v.cardName}:${v.cardId.value}"
    is EffectOpponentPlantWoundChoice.Snip -> "WOUND:SNIP:P${v.ownerId.value}:${v.cardName}:${v.cardId.value}"
    is OEdelweissChoice.Play -> "EDEL:PLAY:${plantEffectChoiceId(v.card)}"
    is OEdelweissChoice.Flip -> "EDEL:FLIP:${plantEffectChoiceId(v.card)}"
    OEdelweissChoice.Done -> "EDEL:DONE"
    is EffectWispsChoice -> "WISPS:"+v.selected.joinToString("|"){"${it.index}:${it.name}"}
    is DieSides -> "DIE_SIZE:${v.name}"
    is dugsolutions.leaf.v35.player.PlayerId -> "PLAYER:${v.value}"
    is dugsolutions.leaf.v35.battle.domain.StrikeRow -> "ROW:${v.name}"
    else -> v.toString()
}
