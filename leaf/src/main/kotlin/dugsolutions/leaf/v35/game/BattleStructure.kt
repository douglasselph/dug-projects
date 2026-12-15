package dugsolutions.leaf.v35.game

import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Selects Battle scheduling and cleanup only. Both structures use current Strike scoring. */
enum class BattleStructure { THREE_ENGAGEMENTS, LEGACY_WHOLE_BATTLE }

/** Optional selection file. A missing file or property selects three engagements. */
object BattleStructureSettings {
    private const val KEY = "battle.structure"

    fun load(path: Path): BattleStructure {
        if (!Files.exists(path)) return BattleStructure.THREE_ENGAGEMENTS
        val properties = Properties()
        Files.newInputStream(path).use(properties::load)
        val raw = properties.getProperty(KEY)?.trim().orEmpty()
        if (raw.isEmpty()) return BattleStructure.THREE_ENGAGEMENTS
        return try {
            BattleStructure.valueOf(raw)
        } catch (error: IllegalArgumentException) {
            val hint = if (raw == "CANONICAL") {
                " (renamed: use LEGACY_WHOLE_BATTLE for the pre-v38 schedule)"
            } else ""
            throw IllegalArgumentException("Unsupported $KEY '$raw' in $path$hint", error)
        }
    }
}
