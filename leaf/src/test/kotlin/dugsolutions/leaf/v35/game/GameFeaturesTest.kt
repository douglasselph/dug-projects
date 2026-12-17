package dugsolutions.leaf.v35.game

import dugsolutions.leaf.v35.common.ResearchIdentity
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** R-06: per-feature research switches default to the game mode and are named in run identity. */
class GameFeaturesTest {

    private fun config(mode: GameMode, features: GameFeatures? = null) = GameConfig(
        playerDecisionFactories = List(2) { PlayerDecisionFactory.humanBaseline() },
        gameMode = mode,
        researchFeatures = features
    )

    @Test
    fun `defaults follow the mode`() {
        assertEquals(GameFeatures(wisps = true, butterflies = true, growthPops = true, wispquake = true), config(GameMode.FULL).features)
        assertEquals(GameFeatures(wisps = false, butterflies = false, growthPops = false, wispquake = false), config(GameMode.TRAINING).features)
    }

    @Test
    fun `an explicit switch overrides only itself`() {
        val noButterflies = GameFeatures.of(GameMode.FULL).copy(butterflies = false)
        assertEquals(noButterflies, config(GameMode.FULL, noButterflies).features)
        assertEquals("butterflies=off", noButterflies.differencesFrom(GameMode.FULL))
        assertEquals("", GameFeatures.of(GameMode.FULL).differencesFrom(GameMode.FULL))
        assertEquals("wisps=on,wispquake=on",
            GameFeatures.of(GameMode.TRAINING).copy(wisps = true, wispquake = true).differencesFrom(GameMode.TRAINING))
    }

    @Test
    fun `Root Well same-round Water is the rule in both modes and names itself when switched off`() {
        assertTrue(GameFeatures.of(GameMode.FULL).rootWellWaterSameRound)
        assertTrue(GameFeatures.of(GameMode.TRAINING).rootWellWaterSameRound)
        assertEquals("rootWellWaterSameRound=off",
            GameFeatures.of(GameMode.FULL).copy(rootWellWaterSameRound = false).differencesFrom(GameMode.FULL))
    }

    @Test
    fun `Wispquake requires Wisps`() {
        assertThrows<IllegalArgumentException> { GameFeatures.of(GameMode.FULL).copy(wisps = false) }
        GameFeatures.of(GameMode.FULL).copy(wisps = false, wispquake = false)
    }

    @Test
    fun `run identity is unchanged for defaults and names any switch that differs`() {
        val base = "rules=${ResearchIdentity.EDITION} mode=FULL catalog=${ResearchIdentity.catalogDigest}"
        assertEquals(base, ResearchIdentity.key(GameMode.FULL))
        assertEquals(base, ResearchIdentity.key(GameMode.FULL, GameFeatures.of(GameMode.FULL)))
        assertEquals("$base features=growthPops=off,wispquake=off",
            ResearchIdentity.key(GameMode.FULL, GameFeatures.of(GameMode.FULL).copy(growthPops = false, wispquake = false)))
        assertTrue(ResearchIdentity.header("weights").endsWith(base), "frozen weights headers must not change")
    }
}
