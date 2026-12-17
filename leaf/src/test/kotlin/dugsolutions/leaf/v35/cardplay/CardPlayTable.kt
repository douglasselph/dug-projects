package dugsolutions.leaf.v35.cardplay

import dugsolutions.leaf.v35.battle.BattleState
import dugsolutions.leaf.v35.battle.domain.StrikeRow
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.common.CardDataFiles
import dugsolutions.leaf.v35.common.FirstGameDefault
import dugsolutions.leaf.v35.effect.DefaultGameEffectExecutor
import dugsolutions.leaf.v35.effect.EffectTestFixture
import dugsolutions.leaf.v35.effect.FixedEffectDie
import dugsolutions.leaf.v35.effect.GameEffectPhase
import dugsolutions.leaf.v35.effect.GameEffectRequest
import dugsolutions.leaf.v35.effect.GameEffectSource
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameEngineTestFixture
import dugsolutions.leaf.v35.player.decision.battle.BattleMainAction
import dugsolutions.leaf.v35.game.round.battle.BattleRound
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.game.round.cultivation.CultivationRound
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.player.Player
import dugsolutions.leaf.v35.player.PlayerId
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.decision.DecisionDirector
import dugsolutions.leaf.v35.player.decision.battle.ChooseBattleFirstMainActionRequest
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DecisionContextFactory
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.random.die.Die
import dugsolutions.leaf.v35.round.domain.RoundCard

/**
 * R-07 per-card decision helper: a real two-player position in which the actor is the real
 * Human Baseline, so a card-play unit test can ask what it actually does with a card.
 *
 * - [buildChoice]: the actor's first Main action from the production Cultivation Build step.
 * - [battleChoice]: the actor's first Main action in a Three Engagements Battle, from the real
 *   legal set and decision context.
 * - [resolve]: resolve a grafted Plant's effect with the actor's own effect choices
 *   (targets, dice, options) and report what changed.
 *
 * Effect mechanics are covered by the `V39*Test` classes; this helper is for decisions.
 * The opponent is Mechanical Control. Grafted Plants must occupy distinct Grove slots and are
 * grafted in list order, so list the Plants a card attaches to before it.
 */
class CardPlayTable(
    val battle: Boolean,
    grafts: List<Graft>,
    /** Extra official Plants for the Grove; remaining slots use the first-game Grove. */
    market: List<String> = emptyList(),
    hand: List<Die> = listOf(FixedEffectDie(8, 3), FixedEffectDie(6, 2)),
    supply: List<Die> = emptyList(),
    discard: List<Die> = emptyList(),
    opponentHand: List<Die> = listOf(FixedEffectDie(8, 7), FixedEffectDie(6, 2)),
    opponentSupply: List<Die> = emptyList(),
    strategySeed: Long = 7L,
    /** Cultivation rounds after this one; 0 makes this the last Cultivation round. */
    laterCultivationRounds: Int = 0,
    /** Research switches; null follows the Full game. */
    features: dugsolutions.leaf.v35.game.GameFeatures? = null,
    /** Plants grafted for the opponent, after the actor's; each needs its own Grove slot too. */
    opponentGrafts: List<Graft> = emptyList()
) {
    companion object {
        val REGISTRY: PlantCardRegistry by lazy {
            PlantCardRegistry().apply {
                loadFromCsv(CardDataFiles.dataPath(CardDataFiles.ROOT_CARD_LIST), CardDataFiles.dataPath(CardDataFiles.VF_CARD_LIST))
            }
        }
    }

    /** A Plant the actor has grafted; [ready] means face up. */
    data class Graft(val id: String, val ready: Boolean = true)

    /** What one resolution changed for the actor. */
    data class Resolution(
        val handBefore: List<Int>,
        val handAfter: List<Int>,
        val vpDelta: Int,
        val newEntries: List<GameEntry>
    )

    private val engine = DefaultGameEffectExecutor()

    val actor: Player = Player(PlayerId(1), DecisionDirector.humanBaseline(StrategyRandomizer.create(strategySeed))).also { p ->
        hand.forEach { p.dice.addToHand(it) }
        supply.forEach { p.dice.addToSupply(it) }
        discard.forEach { p.dice.addToDiscard(it) }
    }

    val opponent: Player = EffectTestFixture.player(2).also { p ->
        opponentHand.forEach { p.dice.addToHand(it) }
        opponentSupply.forEach { p.dice.addToSupply(it) }
    }

    val game: Game = GameEngineTestFixture.game(
        cultivationRounds = if (battle) 0 else 1 + laterCultivationRounds,
        battleRounds = if (battle) 1 else 0,
        battleStructure = BattleStructure.THREE_ENGAGEMENTS,
        players = listOf(actor, opponent),
        // First match per type/cost slot wins: grafts, then market, then the official first-game Grove.
        rootCards = (grafts.map { it.id } + opponentGrafts.map { it.id } + market + FirstGameDefault.PLANT_NAMES)
            .map { checkNotNull(REGISTRY.getCard(it)) { "Unknown Plant $it" } },
        researchFeatures = features
    )

    /** Grafted Plants by card ID, in [grafts] order. */
    val plants: Map<String, CreatureCard> = grafts.associate { graft ->
        val card = checkNotNull(game.grove.plantMarket.stackFor(graft.id)?.take()) { "${graft.id} is not in the Grove" }
        val placement = checkNotNull(actor.creature.legalPlacements(card).firstOrNull()) {
            "No legal placement for ${graft.id}: list the Plants it attaches to earlier in grafts"
        }
        val placed = actor.creature.graft(card, placement)
        if (graft.ready) actor.creature.faceUp(placed.id)
        graft.id to checkNotNull(actor.creature.get(placed.id))
    }

    /** The opponent's grafted Plants by card ID. */
    val opponentPlants: Map<String, CreatureCard> = opponentGrafts.associate { graft ->
        val card = checkNotNull(game.grove.plantMarket.stackFor(graft.id)?.take()) { "${graft.id} is not in the Grove" }
        val placement = checkNotNull(opponent.creature.legalPlacements(card).firstOrNull()) { "No legal placement for ${graft.id}" }
        val placed = opponent.creature.graft(card, placement)
        if (graft.ready) opponent.creature.faceUp(placed.id)
        graft.id to checkNotNull(opponent.creature.get(placed.id))
    }

    val state: BattleState? = if (battle) BattleState(game.players).apply {
        activateThreeEngagements()
        for (owner in game.players) owner.dice.hand.forEachIndexed { index, die ->
            grid.placeDie(owner, StrikeRow.entries[index % StrikeRow.entries.size], die)
        }
    } else null

    val round: RoundCard = checkNotNull(game.roundDeck.next())

    fun plant(id: String): CreatureCard = checkNotNull(actor.creature.get(checkNotNull(plants[id]) { "$id not grafted" }.id))

    fun context(): DecisionContext = DecisionContextFactory.create(game, actor, state)

    fun legalBattleMains(): List<BattleMainAction> {
        val active = checkNotNull(state) { "legalBattleMains needs battle = true" }
        return BattleRound(engine).researchActionCoordinator(game, active).researchLegalMains(game, actor, round, active)
    }

    /** The Human Baseline's first Battle Main action, chosen from the production legal set. */
    fun battleChoice(): BattleMainAction {
        val legal = legalBattleMains()
        return actor.decisions.battle.chooseFirstMainAction(
            ChooseBattleFirstMainActionRequest(roundCard = round, legalChoices = legal, context = context())
        ).also { check(it in legal) { "Human Baseline chose an illegal Main: $it" } }
    }

    /** The Human Baseline's first Main action in a production Cultivation Build step (consumes the step). */
    fun buildChoice(): CultivationMainAction? {
        check(!battle) { "buildChoice needs battle = false" }
        return CultivationRound(engine).executeBuildActions(game, round)
            .actions.firstOrNull { it.playerId == actor.id }?.action
    }

    /** Resolves [id]'s effect for the actor with the Human Baseline's own effect choices. */
    fun resolve(id: String): Resolution {
        val source = plant(id)
        val request = GameEffectRequest(game, actor, game.effectFor(actor, source.card), GameEffectSource.Plant(source),
            if (battle) GameEffectPhase.BATTLE else GameEffectPhase.CULTIVATION, state)
        check(engine.canExecute(request)) { "$id has nothing to perform here" }
        val before = actor.dice.hand.map { it.value }
        val vp = actor.vp
        val mark = game.chronicle.entries.size
        engine.execute(request)
        return Resolution(before, actor.dice.hand.map { it.value }, actor.vp - vp, game.chronicle.entries.drop(mark))
    }
}
