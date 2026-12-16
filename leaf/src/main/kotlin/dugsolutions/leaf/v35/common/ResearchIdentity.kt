package dugsolutions.leaf.v35.common

import dugsolutions.leaf.v35.game.GameFeatures
import dugsolutions.leaf.v35.game.GameMode
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/** SHA-256 over the four binary SHA-256 hashes, in Root, VF, Wisp, Round order. */
object ResearchIdentity {
    const val EDITION = "v39-02"
    private const val APPROVED = "298089369cc0e0b9f6f8235ac770a1f96f0016d2c40bea1960a094bbcf2ffa74"

    val catalogDigest: String by lazy {
        val digest = MessageDigest.getInstance("SHA-256")
        with(CardDataFiles) {
            listOf(ROOT_CARD_LIST, VF_CARD_LIST, WISP_LIST, ROUND_CARD_LIST).forEach { name ->
                val bytes = Files.readAllBytes(Path.of(dataPath(name)))
                digest.update(MessageDigest.getInstance("SHA-256").digest(bytes))
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        require(actual == APPROVED) { "Unsupported research catalog for $EDITION. Expected $APPROVED, found $actual" }
        actual
    }

    /** Feature switches appear only when they differ from [mode]'s defaults, so default identities are unchanged. */
    fun key(mode: GameMode, features: GameFeatures = GameFeatures.of(mode)): String {
        val changed = features.differencesFrom(mode)
        return "rules=$EDITION mode=$mode catalog=$catalogDigest" + if (changed.isEmpty()) "" else " features=$changed"
    }

    // File-based learned policies and interventions currently target Full games only.
    fun header(kind: String) = "# leaf-$kind-v1 " + key(GameMode.FULL)

    fun requireWeights(path: Path) {
        val first = Files.newBufferedReader(path).use { it.readLine() }
        require(first == header("weights")) {
            "Unsupported frozen weights $path. Expected ${header("weights")}. Use a compatible policy or the historical checkout."
        }
    }

    fun overlay(content: String, path: String): String {
        val lines = content.lineSequence()
        val rows = lines.map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        // A header-only resync file makes no intervention.
        if (rows.drop(1).any() || lines.any { it.startsWith("# leaf-") }) {
            require(lines.firstOrNull() == header("overlay")) {
                "Unsupported research overlay $path. Rebase against current card meanings. Expected ${header("overlay")}"
            }
        }
        return if (content.startsWith("# leaf-")) content.substringAfter('\n', "") else content
    }
}
