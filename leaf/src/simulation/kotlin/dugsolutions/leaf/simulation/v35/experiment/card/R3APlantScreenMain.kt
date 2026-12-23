package dugsolutions.leaf.simulation.v35.experiment.card

import dugsolutions.leaf.simulation.v35.analysis.GameSummaryExtractor
import dugsolutions.leaf.simulation.v35.analysis.PlayerGameSummary
import dugsolutions.leaf.simulation.v35.experiment.baseline.loadCatalogs
import dugsolutions.leaf.simulation.v35.experiment.plant.PlantExperimentConfig
import dugsolutions.leaf.simulation.v35.experiment.plant.PlantExperimentOverride
import dugsolutions.leaf.simulation.v35.learning.buy.BuyEvolutionConfig
import dugsolutions.leaf.simulation.v35.learning.buy.BuyPolicyEvolution
import dugsolutions.leaf.simulation.v35.learning.buy.EvaluatedBuyPolicy
import dugsolutions.leaf.v35.chronicle.domain.ChroniclePhase
import dugsolutions.leaf.v35.chronicle.domain.EffectSourceKind
import dugsolutions.leaf.v35.chronicle.domain.GameEntry
import dugsolutions.leaf.v35.chronicle.domain.PurchaseKind
import dugsolutions.leaf.v35.common.ResearchIdentity
import dugsolutions.leaf.v35.di.appModules
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.game.Game
import dugsolutions.leaf.v35.game.GameConfig
import dugsolutions.leaf.v35.game.BattleStructure
import dugsolutions.leaf.v35.game.GameMode
import dugsolutions.leaf.v35.game.GameRunner
import dugsolutions.leaf.v35.game.PlayerDecisionFactory
import dugsolutions.leaf.v35.game.di.GameFactory
import dugsolutions.leaf.v35.plant.PlantCardManager
import dugsolutions.leaf.v35.plant.PlantCardRegistry
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuy
import dugsolutions.leaf.v35.player.decision.learned.buy.BuyFeature
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyCardCatalog
import dugsolutions.leaf.v35.player.decision.learned.buy.LearnedBuyWeights
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.player.decision.trace.DecisionReasoningSink
import dugsolutions.leaf.v35.round.RoundCardManager
import dugsolutions.leaf.v35.round.RoundCardRegistry
import dugsolutions.leaf.v35.wisp.WispCardManager
import dugsolutions.leaf.v35.wisp.WispCardRegistry
import org.koin.dsl.koinApplication
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.math.max

/**
 * R3A: generic official-card Buy-only population screen.
 * Each invocation fixes exactly one official card and a legal nine-card Grove.
 * Training-only purchase shaping encourages exploration; evaluation rewards only wins.
 * Activation counts are observations, NOT causally credited effect contributions.
 * Non-Buy decisions remain Human Baseline; this is NOT a balance certification.
 *
 * Defaults to the current rules: Three Engagements in Full games. The pre-v38
 * whole-Battle structure runs only when named explicitly, for historical
 * comparison. Every output folder records its [runIdentity] and refuses reuse
 * under a different one.
 *
 * With `--roster` (question schema v2) the companion and extra held-out opponents are named roster members
 * ([QuestionRoster]). Without it nothing changes: the companion is the canonical Human Baseline.
 */
object R3APlantScreenMain {
    const val IDENTITY_FILE = "run-identity.txt"
    val MODE = GameMode.FULL
    /** Added to a run's training seeds to reach its held-out games. */
    private const val HOLDOUT_OFFSET = 1_000_000L

    private val slots = listOf(
        PlantType.ROOT to 5, PlantType.ROOT to 7, PlantType.ROOT to 9,
        PlantType.VINE to 7, PlantType.VINE to 9, PlantType.VINE to 11,
        PlantType.FLOWER to 11, PlantType.FLOWER to 14, PlantType.FLOWER to 17
    )
    private const val SCORES = "generation\tcandidate\twin_share\tpurchaser_game_rate\tbattle_activations_per_game\ttraining_fitness"
    /** Rules edition, mode, approved catalog digest and Battle structure for one output folder. */
    fun runIdentity(battleStructure: BattleStructure): String =
        "${ResearchIdentity.key(MODE)} battle=$battleStructure"

    /** Write the identity into a fresh folder, or fail if the folder holds another identity. */
    fun requireRunIdentity(outputDir: File, battleStructure: BattleStructure, roster: QuestionRoster? = null) {
        val expected = runIdentity(battleStructure) + (roster?.let { " ${it.identity}" } ?: "")
        val file = File(outputDir, IDENTITY_FILE)
        if (file.isFile) {
            val recorded = file.readText().trim()
            require(recorded == expected) {
                "Output ${outputDir.path} belongs to another run identity. Recorded: $recorded. Current: $expected. Use a fresh output folder."
            }
        } else {
            file.writeText(expected + "\n")
        }
    }

    private const val EVAL = "matchup\tsample\trole\tseat\twin_share\tfinal_vp\tstrike_vp\tplant_vp\ttarget_purchases\ttarget_cultivation_resolutions\ttarget_battle_resolutions\ttarget_other_resolutions\ttarget_grafted\tnamed_plant_purchases\tfinal_named_plants\tfinal_dice\tstored_mulch_dice\toutput_immediate_vp\toutput_die_raise_pips\toutput_drawn_dice\toutput_drawn_pips\toutput_resolutions"

    /** [EVAL] and what [TargetCardObserver] saw. */
    internal val observedHeader = (listOf(EVAL) + TargetCardObserver.COLUMNS).joinToString("\t")

    /**
     * In a fixed-specialist countersearch, the learner occupies targetSeat but
     * the experimental effect belongs to the fixed opponent. Giving the
     * challenger the variant would reverse the question being studied.
     */
    fun experimentalTrainingSeat(
        objective: String, fixedOpponent: Boolean, targetSeat: Int
    ): Int {
        require(objective in setOf("targeted", "unrestricted"))
        require(targetSeat in 0..1)
        return if (objective == "unrestricted" && fixedOpponent) 1 - targetSeat else targetSeat
    }

    data class Options(
        val phase: String, val objective: String, val targetId: String,
        val generations: Int, val population: Int, val elites: Int, val games: Int,
        val sigma: Double, val mutations: Int, val evolutionSeed: Long,
        val seed: Long, val strategySeed: Long, val holdoutGames: Int,
        val targetBoost: Double, val targetMinPurchaseRate: Double, val targetPurchaseBonus: Double,
        val flowerEnablerBoost: Double, val effectVariant: String, val effectAudience: String,
        val grove: List<String>, val outputDir: File, val fingerprint: String,
        val targeted: File?, val unrestricted: File?, val fixedOpponent: File?,
        val battleStructure: BattleStructure = BattleStructure.THREE_ENGAGEMENTS,
        /** Question schema v2: a frozen roster file, its SHA-256, and the roles its members play. */
        val roster: File? = null, val rosterSha256: String? = null,
        val companion: String? = null, val heldOut: List<String> = emptyList()
    ) {
        init {
            require(phase in setOf("train", "evaluate"))
            require(effectVariant in setOf("official", "disabled", "root-raise20", "queen-draw4", "research-vp20") || effectVariant.startsWith("effect:"))
            if (effectVariant.startsWith("effect:")) {
                val name = effectVariant.removePrefix("effect:")
                require(name.startsWith("RESEARCH_")) { "Generic effect selection is restricted to research-only effects" }
                require(GameEffect.values().any { it.name == name }) { "Unknown research effect: $name" }
            }
            require(effectAudience in setOf("all", "targeted"))
            require(effectVariant != "root-raise20" || targetId == "Root_05_02")
            require(effectVariant != "queen-draw4" || targetId == "Flower_17_04")
            require(objective in setOf("targeted", "unrestricted"))
            require(targetId.matches(Regex("(?:Root|Vine|Flower)_[0-9]{2}_[0-9]{2}")))
            require(generations > 0 && population >= 3 && elites in 1 until population && games > 0 && holdoutGames > 0)
            require(sigma.isFinite() && sigma > 0 && mutations > 0)
            require(targetBoost.isFinite() && targetBoost >= 0)
            require(targetMinPurchaseRate.isFinite() && targetMinPurchaseRate in 0.0..1.0)
            require(targetPurchaseBonus.isFinite() && targetPurchaseBonus >= 0)
            require(flowerEnablerBoost.isFinite() && flowerEnablerBoost >= 0)
            require(seed >= 0 && strategySeed >= 0)
            require(grove.size == 9 && grove.distinct().size == 9)
            require(fingerprint.length >= 16)
            if (phase == "evaluate") require(targeted?.isFile == true && unrestricted?.isFile == true)
            require((roster != null) == (rosterSha256 != null) && (roster != null) == (companion != null) &&
                (roster != null) == heldOut.isNotEmpty()) {
                "--roster, --roster-sha256, --companion and --held-out go together"
            }
            if (fixedOpponent != null) require(phase == "train" && objective == "unrestricted" && fixedOpponent.isFile)
        }

        companion object {
            fun parse(args: Array<String>): Options {
                val fields = args.associate { arg ->
                    require(arg.startsWith("--") && '=' in arg) { "Expected --key=value: $arg" }
                    arg.substringAfter("--").substringBefore('=') to arg.substringAfter('=')
                }
                val names = setOf("phase", "objective", "target-id", "generations", "population", "elites", "games",
                    "sigma", "mutations", "evolution-seed", "seed", "strategy-seed", "holdout-games",
                    "target-boost", "target-min-purchase-rate", "target-purchase-bonus", "flower-enabler-boost", "effect-variant", "effect-audience", "grove", "output-dir", "fingerprint")
                require(fields.keys - names - setOf("targeted", "unrestricted", "fixed-opponent", "battle-structure",
                    "roster", "roster-sha256", "companion", "held-out") == emptySet<String>())
                require((names - setOf("effect-variant", "effect-audience")).all(fields::containsKey)) { "Missing options: ${names - fields.keys}" }
                return Options(
                    fields.getValue("phase"), fields.getValue("objective"), fields.getValue("target-id"),
                    fields.getValue("generations").toInt(), fields.getValue("population").toInt(),
                    fields.getValue("elites").toInt(), fields.getValue("games").toInt(), fields.getValue("sigma").toDouble(),
                    fields.getValue("mutations").toInt(), fields.getValue("evolution-seed").toLong(),
                    fields.getValue("seed").toLong(), fields.getValue("strategy-seed").toLong(),
                    fields.getValue("holdout-games").toInt(), fields.getValue("target-boost").toDouble(),
                    fields.getValue("target-min-purchase-rate").toDouble(), fields.getValue("target-purchase-bonus").toDouble(),
                    fields.getValue("flower-enabler-boost").toDouble(),
                    fields["effect-variant"] ?: "official", fields["effect-audience"] ?: "all", fields.getValue("grove").split(','),
                    File(fields.getValue("output-dir")), fields.getValue("fingerprint"),
                    fields["targeted"]?.let(::File), fields["unrestricted"]?.let(::File), fields["fixed-opponent"]?.let(::File),
                    fields["battle-structure"]?.let(BattleStructure::valueOf) ?: BattleStructure.THREE_ENGAGEMENTS,
                    fields["roster"]?.let(::File), fields["roster-sha256"], fields["companion"],
                    fields["held-out"]?.split(',') ?: emptyList()
                )
            }
        }
    }

    @JvmStatic fun main(args: Array<String>) = run(Options.parse(args))

    fun run(o: Options) {
        val app = koinApplication { modules(appModules) }
        try {
            val koin = app.koin
            loadCatalogs(koin.get<PlantCardRegistry>(), koin.get<PlantCardManager>(),
                koin.get<WispCardRegistry>(), koin.get<WispCardManager>(),
                koin.get<RoundCardRegistry>(), koin.get<RoundCardManager>())
            val all = koin.get<PlantCardManager>().getAllCards().cards
            val grove = o.grove.mapIndexed { i, id ->
                val card = requireNotNull(koin.get<PlantCardManager>().getCard(id)) { "Missing Grove card $id" }
                require(card.type == slots[i].first && card.cost == slots[i].second) { "Wrong Grove slot $i: ${card.title}" }
                card
            }
            val target = grove.singleOrNull { it.name == o.targetId }
            requireNotNull(target) { "Target ${o.targetId} is not present in the supplied Grove" }
            // R3B calibration modes are strictly research-only: price, VP, and Grove stay canonical.
            val calibratedEffect = when (o.effectVariant) {
                "official" -> null
                "disabled" -> GameEffect.RESEARCH_NO_EFFECT
                "root-raise20" -> GameEffect.RESEARCH_RAISE_DIE_PLUS_20
                "queen-draw4" -> GameEffect.RESEARCH_DRAW_FOUR_DICE
                "research-vp20" -> GameEffect.RESEARCH_GAIN_TWENTY_VP
                else -> if (o.effectVariant.startsWith("effect:")) {
                    GameEffect.valueOf(o.effectVariant.removePrefix("effect:"))
                } else error("Unsupported calibration effect: ${o.effectVariant}")
            }
            val values = if (calibratedEffect == null || o.effectAudience == "targeted") PlantExperimentConfig.EMPTY else
                PlantExperimentConfig.of(o.targetId to PlantExperimentOverride(effect = calibratedEffect))
            val roster = o.roster?.let { QuestionRoster.load(it.toPath(), o.rosterSha256!!, o.companion!!, o.heldOut) }
            roster?.requireUnseenSeeds(heldOutSeeds(o, o.seed), heldOutSeeds(o, o.strategySeed))
            require(o.outputDir.isDirectory || o.outputDir.mkdirs())
            requireRunIdentity(o.outputDir, o.battleStructure, roster)
            val initial = LearnedBuyCardCatalog.prepare(LearnedBuyWeights.zeros(), all)
            println("R3A ${o.phase}: ${o.targetId} / ${target.title} / ${o.objective} / effect=${o.effectVariant} / ${runIdentity(o.battleStructure)} / nine official cards")
            println("Grove: " + grove.joinToString("; ") { it.title })
            roster?.let { println("Roles: discover=Buy (${o.objective}); ${it.identity}") }
            if (o.phase == "train") train(o, initial, grove, values, calibratedEffect, koin.get(), koin.get(), roster)
            else evaluate(o, all, grove, values, calibratedEffect, koin.get(), koin.get(), roster,
                // Schema v2 also reports opportunity; v1 output stays exactly as it was.
                roster?.let { ObservedGames(koin.get(), koin.get()) })
        } finally { app.close() }
    }

    /** The held-out matchups: v1's three, then each held-out roster member against both frozen Buy policies. */
    fun pairings(heldOut: List<String>): List<Triple<String, String, String>> = listOf(
        Triple("targeted_vs_unrestricted", "targeted", "unrestricted"),
        Triple("targeted_vs_baseline", "targeted", "baseline"),
        Triple("unrestricted_vs_baseline", "unrestricted", "baseline")
    ) + heldOut.flatMap { name ->
        listOf(Triple("targeted_vs_$name", "targeted", name), Triple("unrestricted_vs_$name", "unrestricted", name))
    }

    /** The held-out game seeds [evaluate] derives from one stream's [base]. */
    private fun heldOutSeeds(o: Options, base: Long): LongRange =
        (base + HOLDOUT_OFFSET).let { it until it + pairings(o.heldOut).size.toLong() * o.holdoutGames }

    private fun train(o: Options, initial: LearnedBuyWeights, grove: List<PlantCard>, values: PlantExperimentConfig, calibratedEffect: GameEffect?,
                      factory: GameFactory, runner: GameRunner, roster: QuestionRoster?) {
        val companion = roster?.companionFactory ?: PlayerDecisionFactory.humanBaseline()
        val fixedOpponent = o.fixedOpponent?.let { LearnedBuyCardCatalog.prepare(LearnedBuyWeights.load(it.toPath()), grove) }
        val initialTarget = if (o.objective == "targeted") {
            val key = LearnedBuyWeights.cardFeature(o.targetId)
            val boosted = initial.withNamed(key, initial.named(key) + o.targetBoost)
            // Flowers must graft to a Vine. A purchase-only boost is otherwise
            // meaningless when the policy never builds a legal Flower support.
            // Enabling preferences are exploration scaffolding during training;
            // the actual held-out evaluation applies no reward or intervention.
            if (grove.any { it.name == o.targetId && it.type == PlantType.FLOWER })
                boosted.with(BuyFeature.ACTION_IS_VINE_STAGE_1, o.flowerEnablerBoost)
            else boosted
        } else initial
        val config = BuyEvolutionConfig(o.population, o.elites, o.sigma, o.mutations, o.evolutionSeed)
        var population = BuyPolicyEvolution(config).initialPopulation(initialTarget)
        var previousChampion: LearnedBuyWeights? = null
        for (generation in 0 until o.generations) {
            val folder = File(o.outputDir, "generation-%03d".format(generation + 1))
            val records: List<Score>
            if (validGeneration(folder, o.fingerprint, o.population)) {
                population = (0 until o.population).map { LearnedBuyWeights.load(File(folder, "candidate-%03d.weights".format(it)).toPath()) }
                records = parseScores(File(folder, "scores.tsv"))
                println("R3A_PROGRESS target=${o.targetId} objective=${o.objective} generation=${generation+1}/${o.generations} skipped=1")
            } else {
                // Later generations depend on this one's winners/mutations. Invalidate
                // the entire suffix rather than silently mixing incompatible lineages.
                for (later in generation until o.generations) {
                    File(o.outputDir, "generation-%03d".format(later + 1)).deleteRecursively()
                }
                File(o.outputDir, "champion.weights").delete()
                require(folder.mkdirs())
                val scores = population.mapIndexed { ci, weights ->
                    var win = 0.0
                    var purchased = 0
                    var activations = 0
                    repeat(o.games) { sample ->
                        val opponent = if (fixedOpponent != null) fixedOpponent else when (sample % 3) {
                            0 -> null
                            1 -> population[(ci + 1 + (sample / 3) % (o.population - 1)) % o.population]
                            else -> previousChampion ?: population[(ci + 1) % o.population]
                        }
                        val targetSeat = sample % 2
                        val policies = List(2) { seat -> when {
                            seat == targetSeat -> buyFactory(weights)
                            opponent != null -> buyFactory(opponent)
                            else -> companion
                        } }
                        val game = factory(GameConfig(
                            selectedPlantCards = grove, playerDecisionFactories = policies,
                            battleStructure = o.battleStructure,
                            gameMode = MODE,
                            seed = o.seed + sample, strategySeed = o.strategySeed + sample,
                            plantValues = values,
                            researchPlantEffectsBySeat = if (o.effectAudience == "targeted" && calibratedEffect != null)
                                mapOf(experimentalTrainingSeat(o.objective, fixedOpponent != null, targetSeat)
                                    to mapOf(o.targetId to calibratedEffect)) else emptyMap()
                        ))
                        val result = runner.run(game)
                        val player = game.players[targetSeat]
                        win += GameSummaryExtractor.extract(game, result).players[targetSeat].winShare
                        val purchasedNow = game.chronicle.entries.any { e -> e is GameEntry.Purchase && e.playerId == player.id &&
                            e.kind == PurchaseKind.PLANT && e.itemName == o.targetId }
                        if (purchasedNow) purchased++
                        activations += game.chronicle.entries.count { e -> e is GameEntry.EffectResolved && e.playerId == player.id &&
                            e.sourceKind == EffectSourceKind.PLANT && e.sourceName == o.targetId && e.phase == ChroniclePhase.BATTLE }
                    }
                    val winShare = win / o.games
                    val purchaseRate = purchased.toDouble() / o.games
                    // ONLY training has shaping; evaluation rewards wins exclusively.
                    // The targeted search must actually explore the card. Candidates
                    // below the minimum usage rate cannot outrank any nonnegative
                    // win-share policy satisfying that minimum. This penalty is
                    // TRAINING-ONLY and is absent from all held-out matchups.
                    val fitness = if (o.objective == "targeted") {
                        winShare + o.targetPurchaseBonus * purchaseRate -
                            if (purchaseRate < o.targetMinPurchaseRate) 2.0 else 0.0
                    } else winShare
                    Score(generation + 1, ci, winShare, purchaseRate, activations.toDouble() / o.games, fitness)
                }
                population.forEachIndexed { ci, weights ->
                    weights.save(File(folder, "candidate-%03d.weights".format(ci)).toPath())
                }
                val scoreFile = File(folder, "scores.tsv")
                scoreFile.writeText(SCORES + "\n" + scores.joinToString("\n") { it.tsv() } + "\n")
                File(folder, "generation.complete").writeText(generationDigest(folder, o.fingerprint, o.population) + "\n")
                records = scores
                println("R3A_PROGRESS target=${o.targetId} objective=${o.objective} generation=${generation+1}/${o.generations} skipped=0 bestWin=${"%.3f".format(records.maxOf { it.winShare })} bestTrainingFitness=${"%.3f".format(records.maxOf { it.fitness })}")
            }
            val ranked = records.sortedWith(compareByDescending<Score> { it.fitness }.thenBy { it.candidate })
            previousChampion = population[ranked.first().candidate]
            if (generation + 1 < o.generations) {
                val evaluated = records.map { EvaluatedBuyPolicy(population[it.candidate], it.fitness) }
                population = BuyPolicyEvolution(config.copy(evolutionSeed = o.evolutionSeed + generation + 1))
                    .nextPopulation(evaluated)
            }
        }
        val champ = checkNotNull(previousChampion)
        champ.save(File(o.outputDir, "champion.weights").toPath())
        println("R3A_TRAIN_COMPLETE ${o.targetId} ${o.objective} champion=${File(o.outputDir, "champion.weights").absolutePath}")
    }

    private fun evaluate(o: Options, all: List<PlantCard>, grove: List<PlantCard>, values: PlantExperimentConfig, calibratedEffect: GameEffect?,
                         factory: GameFactory, runner: GameRunner, roster: QuestionRoster?, observed: ObservedGames?) {
        val companion = roster?.companionFactory ?: PlayerDecisionFactory.humanBaseline()
        val pairings = pairings(o.heldOut)
        val rows = o.holdoutGames * pairings.size * 2
        val targeted = LearnedBuyCardCatalog.prepare(LearnedBuyWeights.load(requireNotNull(o.targeted).toPath()), all)
        val unrestricted = LearnedBuyCardCatalog.prepare(LearnedBuyWeights.load(requireNotNull(o.unrestricted).toPath()), all)
        val path = File(o.outputDir, "holdout.tsv")
        val marker = File(o.outputDir, "holdout.tsv.complete")
        val evidenceHash = o.fingerprint + ":" + sha256(checkNotNull(o.targeted)) + ":" + sha256(checkNotNull(o.unrestricted))
        if (path.isFile && marker.isFile && marker.readText().trim() == "$evidenceHash:${sha256(path)}" &&
            path.bufferedReader().use { it.lineSequence().count() == 1 + rows }) {
            println("R3A_EVALUATION_COMPLETE ${o.targetId} skipped=1 rows=$rows")
            return
        }
        val temp = File(o.outputDir, "holdout.tsv.tmp")
        marker.delete()
        temp.printWriter().use { out ->
            out.println(if (observed == null) EVAL else observedHeader)
            for ((mi, matchup) in pairings.withIndex()) {
                val (name, a, b) = matchup
                repeat(o.holdoutGames) { sample ->
                    val seatA = sample % 2
                    fun getWeights(role: String): LearnedBuyWeights? = when (role) {
                        "targeted" -> targeted
                        "unrestricted" -> unrestricted
                        else -> null
                    }
                    val roleAt = List(2) { seat -> if (seat == seatA) a else b }
                    val observer = observed?.let { TargetCardObserver(o.targetId) }
                    val game = factory(GameConfig(
                        selectedPlantCards = grove,
                        playerDecisionFactories = roleAt.map { role ->
                            getWeights(role)?.let(::buyFactory) ?: if (role in o.heldOut) roster!!.heldOutFactory(role) else companion
                        }.mapIndexed { seat, player -> observer?.watch(seat, player) ?: player },
                        battleStructure = o.battleStructure,
                        gameMode = MODE,
                        seed = o.seed + HOLDOUT_OFFSET + mi * o.holdoutGames + sample,
                        strategySeed = o.strategySeed + HOLDOUT_OFFSET + mi * o.holdoutGames + sample,
                        plantValues = values,
                        recordResearchEffectOutputs = true,
                        researchPlantEffectsBySeat = if (o.effectAudience == "targeted" && calibratedEffect != null && "targeted" in roleAt)
                            mapOf(roleAt.indexOf("targeted") to mapOf(o.targetId to calibratedEffect)) else emptyMap()
                    ))
                    if (System.getenv("LEAF_TRACE_SUPPRESSED_PLANT_ALTERNATIVES") == o.targetId &&
                        o.effectVariant == "effect:RESEARCH_NO_EFFECT") {
                        println("TRACE_SUPPRESSED_GAME\tmatchup=$name\tsample=$sample\t" +
                            "targetSeat=${roleAt.indexOf("targeted")}\tseed=${o.seed + HOLDOUT_OFFSET + mi * o.holdoutGames + sample}")
                    }
                    val result = if (observer == null) runner.run(game) else observed.run(game, observer)
                    val summaries = GameSummaryExtractor.extract(game, result)
                    for (seat in 0..1) {
                        out.println((listOf(name, sample, roleAt[seat], seat) +
                            seatEvidence(game, summaries.players[seat], seat, o.targetId, grove) +
                            (observer?.seat(seat) ?: emptyList())).joinToString("\t"))
                    }
                }
                println("R3A_EVAL_PROGRESS target=${o.targetId} matchup=${mi+1}/${pairings.size} name=$name")
            }
        }
        Files.move(temp.toPath(), path.toPath(), StandardCopyOption.REPLACE_EXISTING)
        marker.writeText("$evidenceHash:${sha256(path)}\n")
        println("R3A_EVALUATION_COMPLETE ${o.targetId} skipped=0 rows=$rows")
    }

    /** One seat's results and use of the target, in [EVAL] order after the seat. */
    internal fun seatEvidence(game: Game, summary: PlayerGameSummary, seat: Int, targetId: String, grove: List<PlantCard>): List<Any> {
        val player = game.players[seat]
        val entries = game.chronicle.entries
        val purchased = entries.filterIsInstance<GameEntry.Purchase>().filter {
            it.playerId == player.id && it.kind == PurchaseKind.PLANT
        }
        val resolutions = entries.filterIsInstance<GameEntry.EffectResolved>().filter { e ->
            e.playerId == player.id && e.sourceKind == EffectSourceKind.PLANT && e.sourceName == targetId
        }
        val cultivation = resolutions.count { it.phase == ChroniclePhase.CULTIVATION }
        val battle = resolutions.count { it.phase == ChroniclePhase.BATTLE }
        val other = resolutions.size - cultivation - battle
        val dice = player.dice.supply + player.dice.hand + player.dice.discard
        val diceShape = listOf(4,6,8,10,12,20).joinToString("|") { s -> "D$s:${dice.count { it.sides == s }}" }
        val mulchShape = listOf(4,6,8,10,12,20).joinToString("|") { s ->
            "D$s:${player.tokens.mulchTokens.count { it.sides?.value == s } + player.tokens.pendingMulchTokens.count { it.sides?.value == s }}"
        }
        val named = purchased.map { p -> grove.firstOrNull { it.name == p.itemName }?.title ?: p.itemName }
        val outputs = game.researchEffectOutputs.filter { it.playerSeat == seat && it.plantId == targetId }
        return listOf(summary.winShare,
            summary.totalVp, summary.battleStrikeVp, summary.plantVp,
            purchased.count { it.itemName == targetId }, cultivation, battle, other,
            player.creature.cards.count { it.card.name == targetId },
            copies(named), copies(player.creature.cards.map { it.card.title }), diceShape, mulchShape,
            outputs.sumOf { it.immediateVpDelta }, outputs.sumOf { it.existingHandDieValueDelta },
            outputs.sumOf { it.newHandDice }, outputs.sumOf { it.newHandDicePips }, outputs.size
        )
    }

    private data class Score(val generation: Int, val candidate: Int, val winShare: Double,
                             val purchaserRate: Double, val activations: Double, val fitness: Double) {
        fun tsv() = listOf(generation, candidate, winShare, purchaserRate, activations, fitness).joinToString("\t")
    }

    private fun parseScores(file: File): List<Score> = file.readLines().drop(1).filter { it.isNotBlank() }.map { line ->
        val s = line.split('\t')
        require(s.size == 6)
        Score(s[0].toInt(), s[1].toInt(), s[2].toDouble(), s[3].toDouble(), s[4].toDouble(), s[5].toDouble())
    }

    private fun validGeneration(dir: File, fingerprint: String, population: Int): Boolean {
        val score = File(dir, "scores.tsv")
        val marker = File(dir, "generation.complete")
        if (!score.isFile || !marker.isFile) return false
        val files = (0 until population).map { File(dir, "candidate-%03d.weights".format(it)) }
        if (files.any { !it.isFile }) return false
        return runCatching {
            parseScores(score).let { records -> records.size == population &&
                records.map { it.candidate }.toSet() == (0 until population).toSet() &&
                records.all { it.fitness.isFinite() && it.winShare in 0.0..1.0 && it.purchaserRate in 0.0..1.0 } } &&
                marker.readText().trim() == generationDigest(dir, fingerprint, population)
        }.getOrDefault(false)
    }

    private fun generationDigest(folder: File, fingerprint: String, population: Int): String {
        val paths = listOf(File(folder, "scores.tsv")) + (0 until population).map { File(folder, "candidate-%03d.weights".format(it)) }
        return hash((listOf(fingerprint) + paths.map(::sha256)).joinToString(":" ).toByteArray())
    }

    private fun copies(cards: List<String>): String = cards.groupingBy { it }.eachCount().toSortedMap()
        .entries.joinToString("|") { (name, count) -> "${name.replace('\t',' ')}*$count" }

    private fun buyFactory(weights: LearnedBuyWeights): PlayerDecisionFactory = object : PlayerDecisionFactory {
        override fun create() = LearnedBuy.createDirector(weights)
        override fun create(strategyRandomizer: StrategyRandomizer) = LearnedBuy.createDirector(weights, strategyRandomizer)
        override fun create(strategyRandomizer: StrategyRandomizer, reasoningSink: DecisionReasoningSink) =
            LearnedBuy.createDirector(weights, strategyRandomizer)
    }

    private fun sha256(file: File): String = file.inputStream().use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }
    private fun hash(value: ByteArray) = MessageDigest.getInstance("SHA-256").digest(value)
        .joinToString("") { "%02x".format(it) }
}

fun main(args: Array<String>) = R3APlantScreenMain.main(args)
