package dugsolutions.leaf.simulation.v35.learning

import dugsolutions.leaf.simulation.v35.learning.battle.BattleSupportTrainOptions
import dugsolutions.leaf.simulation.v35.learning.battle.main.BattleMainTrainOptions
import dugsolutions.leaf.simulation.v35.learning.buy.TrainOptions
import dugsolutions.leaf.simulation.v35.learning.cultivation.CultivationTrainOptions
import dugsolutions.leaf.simulation.v35.learning.cultivation.support.CultivationSupportTrainOptions
import dugsolutions.leaf.simulation.v35.learning.mulch.MulchTargetTrainOptions
import dugsolutions.leaf.simulation.v35.learning.plant.PlantEffectTrainOptions
import dugsolutions.leaf.simulation.v35.learning.wisp.WispTrainOptions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** With no arguments, every trainer starts from zero weights at 2 players and reads nothing from data/ai. */
class TrainerDefaultsTest {
    @Test fun `trainers default to zero weights, two players and no data-ai paths`() {
        val defaults: List<Triple<String, Any?, Int>> = listOf(
            TrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) },
            CultivationTrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) },
            CultivationSupportTrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) },
            BattleSupportTrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) },
            BattleMainTrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) },
            WispTrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) },
            PlantEffectTrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) },
            MulchTargetTrainOptions.parse(emptyList()).let { Triple(it.toString(), it.input, it.players) }
        )
        defaults.forEach { (text, input, players) ->
            assertNull(input, text)
            assertEquals(2, players, text)
            assertFalse("data/ai/" in text, text)
        }
    }
}
