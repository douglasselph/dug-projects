package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.simulation.v35.experiment.baseline.loadCatalogs
import dugsolutions.leaf.simulation.v35.strategy.registry.ReferenceRoster
import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.GameFeatures
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import org.koin.dsl.koinApplication
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * One condition of the Root Well comparison (Playground PG-09): the same Human Baseline in both seats, one Grove with
 * Root Well, and its same-round Water either `on` (the rule) or `off` (a research condition). `bin/root_well_rule.py`
 * runs both conditions on the same seeds and compares them.
 *
 * Every row carries the rules identity read back from the built game, not from the request. The file appears only
 * once every game is played.
 */
object RootWellRuleMain {
    const val TARGET = "Root_05_04"

    data class Options(val sameRound: Boolean, val games: Int, val seed: Long, val strategySeed: Long,
                       val grove: List<String>, val roster: Path, val player: String, val out: File)

    fun parse(args: Array<String>): Options {
        val fields = args.associate { arg ->
            require(arg.startsWith("--") && '=' in arg) { "Expected --key=value: $arg" }
            arg.substringAfter("--").substringBefore('=') to arg.substringAfter('=')
        }
        val names = setOf("same-round-water", "games", "seed", "strategy-seed", "grove", "roster", "player", "out")
        require(fields.keys == names) { "Needs exactly $names; got ${fields.keys}" }
        return Options(
            sameRound = when (val v = fields.getValue("same-round-water")) {
                "on" -> true
                "off" -> false
                else -> error("--same-round-water is on or off, not $v")
            },
            games = fields.getValue("games").toInt().also { require(it > 0) },
            seed = fields.getValue("seed").toLong(), strategySeed = fields.getValue("strategy-seed").toLong(),
            grove = fields.getValue("grove").split(',').also {
                require(it.size == 9 && it.distinct().size == 9 && TARGET in it) { "The Grove needs nine Plants with $TARGET" }
            },
            roster = Path.of(fields.getValue("roster")), player = fields.getValue("player"),
            out = File(fields.getValue("out"))
        )
    }

    @JvmStatic fun main(args: Array<String>) = run(parse(args))

    fun run(o: Options) {
        val roster = ReferenceRoster.load(o.roster)
        require(roster.status == ReferenceRoster.Status.FROZEN) { "Roster ${roster.name} is not frozen" }
        val player = requireNotNull(roster.members.firstOrNull { it.name == o.player }) { "${o.player} is not in ${roster.name}" }
            .profile.decisionFactory
        val app = koinApplication { modules(appModules) }
        try {
            val koin = app.koin
            loadCatalogs(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
            val grove = o.grove.map { requireNotNull(koin.get<PlantCardManager>().getCard(it)) { "Missing $it" } }
            val factory = koin.get<GameFactory>()
            val games = ObservedGames(koin.get(), koin.get())
            val temp = File(o.out.path + ".tmp")
            o.out.absoluteFile.parentFile.mkdirs()
            temp.printWriter().use { out ->
                out.println("identity\t" + R3APlantScreenMain.observedHeader)
                repeat(o.games) { sample ->
                    val observer = TargetCardObserver(TARGET)
                    val game = factory(GameConfig(
                        selectedPlantCards = grove,
                        playerDecisionFactories = List(2) { observer.watch(it, player) },
                        battleStructure = BattleStructure.THREE_ENGAGEMENTS,
                        seed = o.seed + sample, strategySeed = o.strategySeed + sample,
                        recordResearchEffectOutputs = true,
                        researchFeatures = GameFeatures.of(GameMode.FULL).copy(rootWellWaterSameRound = o.sameRound)
                    ))
                    val built = game.config
                    val identity = "${ResearchIdentity.key(built.gameMode, built.features)} battle=${built.battleStructure}"
                    val summary = GameSummaryExtractor.extract(game, games.run(game, observer))
                    for (seat in 0..1) out.println((listOf(identity, "mirror", sample, o.player, seat) +
                        R3APlantScreenMain.seatEvidence(game, summary.players[seat], seat, TARGET, grove) +
                        observer.seat(seat)).joinToString("\t"))
                    if ((sample + 1) % 50 == 0) println("ROOT_WELL_PROGRESS sameRound=${o.sameRound} ${sample + 1}/${o.games}")
                }
            }
            Files.move(temp.toPath(), o.out.toPath(), StandardCopyOption.REPLACE_EXISTING)
            println("ROOT_WELL_COMPLETE sameRound=${o.sameRound} games=${o.games} ${o.out.path}")
        } finally { app.close() }
    }
}

fun main(args: Array<String>) = RootWellRuleMain.main(args)
