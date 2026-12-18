package dugsolutions.leaf.v35.player.decision.learned

import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.player.decision.learned.battle.LearnedBattleSupportWeights
import dugsolutions.leaf.v35.player.decision.learned.battle.main.LearnedBattleMainWeights
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyWeights
import dugsolutions.leaf.v35.player.decision.learned.cultivation.LearnedCultivationMainWeights
import dugsolutions.leaf.v35.player.decision.learned.cultivation.support.LearnedCultivationSupportWeights
import dugsolutions.leaf.v35.player.decision.learned.mulch.LearnedMulchTargetWeights
import dugsolutions.leaf.v35.player.decision.learned.plant.LearnedPlantEffectWeights
import dugsolutions.leaf.v35.player.decision.learned.wisp.LearnedWispPlayWeights
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Every learned family accepts fresh v39 weights and rejects the pre-v39 files kept in data/ai/legacy. */
class V39WeightsIdentityTest {
    companion object {
        private val LEGACY = Path.of("data/ai/legacy")

        /** policy= value -> (save fresh zeros, load). */
        private val FAMILIES: Map<String, Pair<(Path) -> Unit, (Path) -> Any>> = mapOf(
            "buy-v1" to Pair({ p -> LearnedBuyWeights.zeros().save(p) }, { p -> LearnedBuyWeights.load(p) }),
            "cultivation-main-v1" to Pair({ p -> LearnedCultivationMainWeights.zeros().save(p) }, { p -> LearnedCultivationMainWeights.load(p) }),
            "cultivation-support-v1" to Pair({ p -> LearnedCultivationSupportWeights.zeros().save(p) }, { p -> LearnedCultivationSupportWeights.load(p) }),
            "battle-support-v1" to Pair({ p -> LearnedBattleSupportWeights.zeros().save(p) }, { p -> LearnedBattleSupportWeights.load(p) }),
            "battle-main-v1" to Pair({ p -> LearnedBattleMainWeights.zeros().save(p) }, { p -> LearnedBattleMainWeights.load(p) }),
            "wisp-play-v1" to Pair({ p -> LearnedWispPlayWeights.zeros().save(p) }, { p -> LearnedWispPlayWeights.load(p) }),
            "plant-effect-v1" to Pair({ p -> LearnedPlantEffectWeights.zeros().save(p) }, { p -> LearnedPlantEffectWeights.load(p) }),
            "mulch-target-v1" to Pair({ p -> LearnedMulchTargetWeights.zeros().save(p) }, { p -> LearnedMulchTargetWeights.load(p) })
        )

        private fun weightFiles(root: Path): List<Path> =
            Files.walk(root).use { s -> s.filter { it.isRegularFile() && it.extension == "weights" }.sorted().collect(Collectors.toList()) }

        private fun policyOf(path: Path): String =
            Files.readAllLines(path).first { it.startsWith("policy=") }.substringAfter('=')
    }

    @Test fun `every family saves fresh weights with the v39 header and loads them back`() {
        val dir = Files.createTempDirectory("v39-weights")
        try {
            FAMILIES.forEach { (policy, family) ->
                val path = dir.resolve("$policy.weights")
                family.first(path)
                assertEquals(ResearchIdentity.header("weights"), Files.readAllLines(path).first(), policy)
                family.second(path)
            }
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test fun `every legacy weights file is rejected by its family loader`() {
        val files = weightFiles(LEGACY)
        assertEquals(10, files.size, "legacy files: $files")
        files.forEach { path ->
            val load = requireNotNull(FAMILIES[policyOf(path)]) { "No loader for $path" }.second
            val error = assertFailsWith<IllegalArgumentException>(path.toString()) { load(path) }
            assertTrue(error.message.orEmpty().contains("Unsupported frozen weights"), "$path: ${error.message}")
        }
    }

    @Test fun `checked-in weights outside legacy carry the v39 header`() {
        weightFiles(Path.of("data/ai")).filterNot { it.startsWith(LEGACY) }.forEach { path ->
            assertEquals(ResearchIdentity.header("weights"), Files.readAllLines(path).first(), path.toString())
        }
    }
}
