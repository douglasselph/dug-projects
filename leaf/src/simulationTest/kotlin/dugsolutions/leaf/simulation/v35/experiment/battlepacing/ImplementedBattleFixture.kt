package dugsolutions.leaf.simulation.v35.experiment.battlepacing

import dugsolutions.leaf.v35.effect.CardEffectReadiness
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.effect.RoundEffectSlot
import dugsolutions.leaf.v35.plant.PlantValueResolver
import dugsolutions.leaf.v35.round.RoundValueResolver
import dugsolutions.leaf.v35.game.GameRoundSetup
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.domain.WispCard

/**
 * Isolated scheduler inputs only. No official cost-11 Vine and only two Battle
 * pairs are executable at this migration stage. Preserve the physical IDs and
 * quantities for three-opening replay using explicit per-game test overrides.
 */
internal object ImplementedBattleFixture {
    val plantValues = object : PlantValueResolver {
        override fun costFor(card: PlantCard) = if (card.name == "Vine_09_03") 11 else card.cost
        override fun isAvailable(card: PlantCard) = true
    }

    val roundValues = object : RoundValueResolver {
        override fun effectFor(card: RoundCard, slot: RoundEffectSlot): GameEffect =
            if (card.name == "Battle_Swell_Bloom" && slot == RoundEffectSlot.FIRST) {
                GameEffect.GAIN_UP_TO_D12_TO_DISCARD
            } else RoundValueResolver.CANONICAL.effectFor(card, slot)
    }

    fun plants(manager: PlantCardManager): List<PlantCard> = listOf(
        // PlantCardManager.getCard() uses normalized catalog IDs, not display titles.
        // PlantCardRegistry strips the CSV-only `z` sorting prefix from Flower IDs.
        "Root_05_03" to "Root on a Roll",
        "Root_07_02" to "Root Appreciation", // Free Worm Support
        "Root_09_02" to "Root Cause",
        "Vine_07_03" to "Vine and Punishment",
        "Vine_09_01" to "Low & Behold",
        "Vine_09_03" to "Saplink Trellis",
        "Flower_11_01" to "Alluring Nectar", // Free Butterfly Support
        "Flower_14_01" to "Bee-loved Bloom", // Free Bee Support
        "Flower_17_03" to "O Edelweiss"
    ).map { (id, expectedTitle) ->
        val card = requireNotNull(manager.getCard(id)) {
            "Fixture Plant absent: $expectedTitle (CSV name $id)"
        }
        check(card.title == expectedTitle) {
            "Fixture Plant $id changed title: expected '$expectedTitle', actual '${card.title}'"
        }
        plantValues.effectiveCardFor(card)
    }
        .also { selected ->
            check(selected.none { it.effect in CardEffectReadiness.pending }) {
                "Scheduler fixture contains an unfinished Plant effect"
            }
        }

    /** Use current CSV-backed physical Wisps, omitting only not-yet-implemented ones. */
    fun wisps(manager: WispCardManager, includeResolve: Boolean = true): List<WispCard> =
        manager.getAllCards().cards.asSequence()
            .filter { it.effect !in CardEffectReadiness.pending }
            .filter { includeResolve || it.effect != GameEffect.RESOLVE_STRIKE_IMMEDIATELY_AND_CLEAR_ROW }
            .flatMap { card -> List(card.count) { card }.asSequence() }
            .toList()
            .also { check(it.isNotEmpty()) { "Scheduler fixture has no executable Wisps" } }

    /** A physical 3/2/2 deck that never offers a pending Round effect. */
    fun rounds(manager: RoundCardManager): List<RoundCard> {
        val setup = GameRoundSetup.standard()
        val cultivationNames = listOf(
            "Resource_Compost_Mulch",
            "Resource_Sunlight_Compost",
            "Resource_Sunlight_Mulch",
            "Resource_Sunlight_Water",
            "Resource_Water_Compost",
            "Resource_Water_Mulch",
            "Resource_Compost_Mulch" // second physical copy (quantity 2)
        )
        val battleNames = listOf(
            "Battle_Surge_Bath",
            "Battle_Surge_Sunsoak",
            "Battle_Swell_Bloom"
        )
        check(setup.cultivationRounds == cultivationNames.size && setup.battleRounds == battleNames.size)
        val cultivation = cultivationNames.map { name ->
            requireNotNull(manager.getCard(name)) { "Fixture Round absent: $name" }
        }
        val battle = battleNames.map { name ->
            requireNotNull(manager.getCard(name)) { "Fixture Round absent: $name" }
        }
        val chosen = cultivation + battle
        chosen.groupingBy { it.name }.eachCount().forEach { (name, count) ->
            check(count <= requireNotNull(manager.getCard(name)).quantity) {
                "Fixture exceeds physical Round copies of $name"
            }
        }
        check(chosen.map(roundValues::cardFor).all {
            it.firstEffect.effect !in CardEffectReadiness.pending &&
                it.secondEffect.effect !in CardEffectReadiness.pending
        }) { "Scheduler fixture includes unfinished Round effects" }
        var c = 0
        var b = 0
        return setup.roundTypes.map { type ->
            when (type) {
                RoundCardType.CULTIVATION -> cultivation[c++]
                RoundCardType.BATTLE -> battle[b++]
            }
        }
    }
}
