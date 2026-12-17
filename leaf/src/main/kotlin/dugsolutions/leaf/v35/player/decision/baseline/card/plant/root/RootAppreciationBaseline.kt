package dugsolutions.leaf.v35.player.decision.baseline.card.plant.root

import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.player.decision.baseline.card.ConfiguredCardScorer
import dugsolutions.leaf.v35.player.decision.baseline.influence.BaselineInfluencer
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionCandidate
import dugsolutions.leaf.v35.player.decision.baseline.scoring.DecisionTag
import dugsolutions.leaf.v35.player.decision.baseline.scoring.ScoreAdjustment
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.tokens.Critter

object RootAppreciationBaseline : ConfiguredCardScorer(
    cardNames = setOf("Root_07_02"),
    effect = GameEffect.GAIN_WORM_BOOST_AND_FREE_BATTLE_SUPPORT,
    // Roots C (17 Dec): the Cultivation Draw origin; the card's score is its expected pips gained.
    cultivationPlayBase = dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay.ORIGIN,
    battlePlayBase = 60
), BaselineInfluencer {
    override val influencers: List<BaselineInfluencer>
        get() = listOf(this)

    override fun adjustments(
        context: DecisionContext,
        candidate: DecisionCandidate<*>
    ): List<ScoreAdjustment> = buildList {
        // Roots C (17 Dec), on the pip scale: while Root Appreciation is Ready, a Worm will be worth one
        // more this round, so gaining one is worth a pip more and spending an unboosted one costs a pip.
        val ready = context.self.board.creature.any { it.isFaceUp && it.name in cardNames }
        if (!ready) return@buildList
        val onePip = dugsolutions.leaf.v35.player.decision.baseline.card.RootsCCardPlay.points(1.0)
        if (DecisionTag.ACQUIRE_WORM in candidate.tags) {
            add(ScoreAdjustment(+onePip, "A Ready Root Appreciation makes a Worm worth one more"))
        }
        if (DecisionTag.SPEND_WORM in candidate.tags && context.self.board.wormValue <= Critter.WORM.baseValue) {
            add(ScoreAdjustment(-onePip, "Keep an unboosted Worm for a Ready Root Appreciation"))
        }
    }
}
