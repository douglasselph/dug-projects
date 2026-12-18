package dugsolutions.leaf.v35.player.decision.baseline.cultivation

import kotlin.test.assertTrue
import dugsolutions.leaf.v35.player.decision.baseline.card.HumanBaselineCardScorerRegistry
import dugsolutions.leaf.v35.effect.GameEffect
import dugsolutions.leaf.v35.plant.domain.PlantCard
import dugsolutions.leaf.v35.plant.domain.PlantScoringRule
import dugsolutions.leaf.v35.plant.domain.PlantType
import dugsolutions.leaf.v35.player.creature.CreatureCard
import dugsolutions.leaf.v35.player.creature.CreatureCardId
import dugsolutions.leaf.v35.player.creature.CreaturePosition
import dugsolutions.leaf.v35.player.creature.CreatureSide
import dugsolutions.leaf.v35.player.decision.baseline.HumanBaselinePolicy
import dugsolutions.leaf.v35.player.decision.context.CreatureCardView
import dugsolutions.leaf.v35.player.decision.context.DecisionContext
import dugsolutions.leaf.v35.player.decision.context.DieView
import dugsolutions.leaf.v35.player.decision.cultivation.ChooseCultivationActionRequest
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationAction
import dugsolutions.leaf.v35.player.decision.cultivation.CultivationMainAction
import dugsolutions.leaf.v35.player.decision.support.HandDieChoice
import dugsolutions.leaf.v35.player.decision.support.SupportAction
import dugsolutions.leaf.v35.player.decision.random.StrategyRandomizer
import dugsolutions.leaf.v35.random.die.DieSides
import dugsolutions.leaf.v35.round.domain.RoundCard
import dugsolutions.leaf.v35.round.domain.RoundCardEffect
import dugsolutions.leaf.v35.round.domain.RoundCardType
import dugsolutions.leaf.v35.wisp.domain.WispCard
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class HumanBaselineCultivationStrategyTest {

    /**
     * Executable statement of the approved ordinary-human Cultivation behavior.
     *
     * These tests intentionally assert externally visible choices rather than
     * exact internal scores. Scorer-specific arithmetic and policy plumbing live
     * in the lower-level priority/policy tests.
     */
    @Nested
    inner class `Human Baseline Behavior Contract` {

        @Test
        fun `high value Plant activation can beat an early Draw`() {
            val queen = creature("Flower_17_04", GameEffect.DRAW_TWO_DICE, PlantType.FLOWER, 17)
            // Queen's Blossom draws twice (no Ready Vine), so two dice must be there to draw.
            val context = context(
                supply = listOf(DieView(0, 4, 1), DieView(1, 4, 1)),
                hand = listOf(DieView(0, 4, 2))
            )

            val chosen = choose(
                context = context,
                choices = listOf(
                    CultivationAction.Main(CultivationMainAction.Draw),
                    CultivationAction.Main(CultivationMainAction.ActivatePlant(queen))
                )
            )

            assertIs<CultivationMainAction.ActivatePlant>(assertIs<CultivationAction.Main>(chosen).action)
        }

        @Test
        fun `strong Draw beats a weak Plant activation`() {
            val berryImportant = creature("Vine_07_01", GameEffect.RAISE_ANY_DIE_PLUS_1, PlantType.VINE, 7)
            val context = context(
                supply = listOf(DieView(0, 20, 1)),
                hand = listOf(DieView(0, 4, 3))
            )

            val chosen = choose(
                context = context,
                choices = listOf(
                    CultivationAction.Main(CultivationMainAction.Draw),
                    CultivationAction.Main(CultivationMainAction.ActivatePlant(berryImportant))
                )
            )

            assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(chosen).action)
        }

        @Test
        fun `same Plant activation can lose or beat Draw based on current effect value`() {
            val rootFourMore = creature("Root_05_02", GameEffect.DISTRIBUTE_FOUR_RAISES, PlantType.ROOT, 5)
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.ActivatePlant(rootFourMore))
            )
            // R-12: Four More's +4 (51) beats a D4 Draw (45) but gains nothing on a D8 at its max.
            val weakContext = context(
                supply = listOf(DieView(0, 4, 1)),
                hand = listOf(DieView(0, 8, 8))
            )
            val usefulContext = context(
                supply = listOf(DieView(0, 4, 1)),
                hand = listOf(DieView(0, 8, 1))
            )

            val weakChoice = choose(context = weakContext, choices = choices)
            val usefulChoice = choose(context = usefulContext, choices = choices)

            assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(weakChoice).action)
            assertIs<CultivationMainAction.ActivatePlant>(assertIs<CultivationAction.Main>(usefulChoice).action)
        }

        @Test
        fun `meaningful permanent Compost upgrade can beat Draw while no upgrade target cannot`() {
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val round = roundWithEffects(GameEffect.UPGRADE_DIE_FROM_HAND)
            val usefulContext = context(
                supply = listOf(DieView(0, 4, 1)),
                hand = listOf(
                    DieView(0, 12, 1),
                    DieView(1, 20, 5)
                ),
                graftBed = mapOf(DieSides.D20 to 1),
                futureRounds = listOf(RoundCardType.BATTLE)
            )
            val noTargetContext = context(
                supply = listOf(DieView(0, 4, 1)),
                hand = listOf(DieView(0, 4, 4))
            )

            val usefulChoice = choose(
                round = round,
                context = usefulContext,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(0))
            )
            val noTargetChoice = choose(round = round, context = noTargetContext, choices = choices)

            assertEquals(CultivationMainAction.RoundEffect1, assertIs<CultivationAction.Main>(usefulChoice).action)
            assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(noTargetChoice).action)
        }

        @Test
        fun `Compost uses the forecast instead of a random seventy five percent gate`() {
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val context = context(
                supply = listOf(DieView(0, 4, 1)),
                hand = listOf(DieView(0, 12, 1), DieView(1, 20, 5)),
                graftBed = mapOf(DieSides.D20 to 1),
                futureRounds = listOf(RoundCardType.BATTLE)
            )
            val round = roundWithEffects(GameEffect.UPGRADE_DIE_FROM_HAND)
            for (randomizer in listOf(FixedRandomizer(74), FixedRandomizer(75))) {
                val choice = choose(round = round, context = context, choices = choices,
                    strategy = HumanBaselineCultivationStrategy(strategyRandomizer = randomizer))
                val main = assertIs<CultivationAction.Main>(choice)
                assertEquals(CultivationMainAction.RoundEffect1, main.action)
                assertEquals(null, main.decisionProbabilityPercent)
            }
        }

        @Test
        fun `Compost normally preserves cost five buying power even when tendency accepts`() {
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val round = roundWithEffects(GameEffect.UPGRADE_DIE_FROM_HAND)
            val context = context(
                supply = listOf(DieView(0, 4, 1)),
                hand = listOf(
                    DieView(0, 4, 2),
                    DieView(1, 20, 2)
                ),
                graftBed = mapOf(DieSides.D6 to 1)
            )

            val chosen = choose(
                round = round,
                context = context,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(0))
            )

            assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(chosen).action)
        }


        @Test
        fun `Overgrowth is rarely spent on a D4 and uses the five percent boundary`() {
            val overgrowth = overgrowthWisp()
            val choices = listOf(
                CultivationAction.Support(SupportAction.PlayWisp(overgrowth)),
                CultivationAction.Done
            )
            val context = context(
                hand = listOf(DieView(0, 4, 2)),
                graftBed = mapOf(DieSides.D6 to 1, DieSides.D8 to 1)
            )

            val accepts = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(4))
            )
            val declines = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(5))
            )

            val acceptedWisp = assertIs<SupportAction.PlayWisp>(
                assertIs<CultivationAction.Support>(accepts).action
            )
            assertEquals(5, acceptedWisp.decisionProbabilityPercent)
            assertEquals(CultivationAction.Done, declines)
        }

        @Test
        fun `Overgrowth D10 willingness uses the forty percent boundary`() {
            val overgrowth = overgrowthWisp()
            val choices = listOf(
                CultivationAction.Support(SupportAction.PlayWisp(overgrowth)),
                CultivationAction.Done
            )
            val context = context(
                hand = listOf(DieView(0, 10, 2)),
                graftBed = mapOf(DieSides.D12 to 1, DieSides.D20 to 1)
            )

            val accepts = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(39))
            )
            val declines = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(40))
            )

            assertIs<SupportAction.PlayWisp>(assertIs<CultivationAction.Support>(accepts).action)
            assertEquals(CultivationAction.Done, declines)
        }

        @Test
        fun `Pocketed Spark D6 in Cultivation uses the five percent boundary`() {
            val pocketedSpark = pocketedSparkWisp()
            val choices = listOf(
                CultivationAction.Support(SupportAction.PlayWisp(pocketedSpark)),
                CultivationAction.Done
            )
            val context = context(discard = listOf(DieView(0, 6, 1)))

            val accepts = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(4))
            )
            val declines = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(5))
            )

            val acceptedWisp = assertIs<SupportAction.PlayWisp>(
                assertIs<CultivationAction.Support>(accepts).action
            )
            assertEquals(5, acceptedWisp.decisionProbabilityPercent)
            assertEquals(CultivationAction.Done, declines)
        }

        @Test
        fun `Mulch value two includes contextual willingness and carries probability metadata`() {
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val round = roundWithEffects(GameEffect.MULCH_DIE_FROM_HAND)
            val context = context(
                supply = listOf(DieView(0, 4, 1)),
                hand = listOf(DieView(0, 12, 2))
            )

            val accepts = choose(
                round = round,
                context = context,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(79))
            )
            val declines = choose(
                round = round,
                context = context,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(80))
            )

            val acceptedMain = assertIs<CultivationAction.Main>(accepts)
            assertEquals(CultivationMainAction.RoundEffect1, acceptedMain.action)
            assertEquals(80, acceptedMain.decisionProbabilityPercent)
            assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(declines).action)
        }

        @Test
        fun `Mulch can voluntarily store a high sided die showing five when context supports it`() {
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val chosen = choose(
                round = roundWithEffects(GameEffect.MULCH_DIE_FROM_HAND),
                context = context(
                    supply = listOf(DieView(0, 4, 1)),
                    hand = listOf(DieView(0, 20, 5))
                ),
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(strategyRandomizer = FixedRandomizer(0))
            )

            val chosenMain = assertIs<CultivationAction.Main>(chosen)
            assertEquals(CultivationMainAction.RoundEffect1, chosenMain.action)
            assertEquals(30, chosenMain.decisionProbabilityPercent)
        }













        @Test
        fun `first Sunlight token can beat a weak Draw while a healthy reserve does not`() {
            val round = roundWithEffects(GameEffect.GAIN_SUNLIGHT_TOKEN)
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val firstContext = context(supply = listOf(DieView(0, 4, 1)), sunlight = 0).copy(
                progress = DecisionContext.EMPTY.progress.copy(
                    battleRoundsRemaining = 1,
                    upcomingRoundTypes = listOf(RoundCardType.BATTLE)
                )
            )
            val reserveContext = context(supply = listOf(DieView(0, 4, 1)), sunlight = 2).copy(
                progress = DecisionContext.EMPTY.progress.copy(
                    battleRoundsRemaining = 1,
                    upcomingRoundTypes = listOf(RoundCardType.BATTLE)
                )
            )
            val firstToken = choose(
                round = round,
                context = firstContext,
                choices = choices
            )
            val healthyReserve = choose(
                round = round,
                context = reserveContext,
                choices = choices
            )

            assertEquals(CultivationMainAction.RoundEffect1, assertIs<CultivationAction.Main>(firstToken).action)
            assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(healthyReserve).action)
        }

        @Test
        fun `Root Well influence can make Water acquisition beat a strong Draw`() {
            val plainContext = context(
                supply = listOf(DieView(0, 20, 1)),
                water = 0
            )
            val influencedContext = context(
                supply = listOf(DieView(0, 20, 1)),
                water = 0,
                creatureViews = listOf(rootWellView())
            )
            val round = roundWithEffects(GameEffect.GAIN_WATER_TOKEN)
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )

            val plain = choose(round = round, context = plainContext, choices = choices)
            val influenced = choose(round = round, context = influencedContext, choices = choices)

            assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(plain).action)
            assertEquals(CultivationMainAction.RoundEffect1, assertIs<CultivationAction.Main>(influenced).action)
        }

        @Test
        fun `clear Support value can beat Done after both Main Actions`() {
            val action = SupportAction.UseWaterReroll(HandDieChoice(0, 20, 1))
            val chosen = choose(
                context = context(water = 1),
                mainActionsRemaining = 0,
                choices = listOf(
                    CultivationAction.Support(action),
                    CultivationAction.Done
                )
            )

            assertEquals(CultivationAction.Support(action), chosen)
        }

        @Test
        fun `marginal Support value loses to Done after both Main Actions`() {
            val action = SupportAction.UseWaterReroll(HandDieChoice(0, 4, 4))
            val chosen = choose(
                context = context(water = 2),
                mainActionsRemaining = 0,
                choices = listOf(
                    CultivationAction.Support(action),
                    CultivationAction.Done
                )
            )

            assertEquals(CultivationAction.Done, chosen)
        }

        @Test
        fun `protected Support reserve is a soft preference rather than a prohibition`() {
            // R-12 designer scenario: a D20 showing 3 (gain 7.5) is rerolled with 2 Water, not with the last one.
            val action = SupportAction.UseWaterReroll(HandDieChoice(0, 20, 3))
            val choices = listOf(
                CultivationAction.Support(action),
                CultivationAction.Done
            )

            val protectedChoice = choose(
                context = context(water = 1),
                mainActionsRemaining = 0,
                choices = choices
            )
            val surplusChoice = choose(
                context = context(water = 2),
                mainActionsRemaining = 0,
                choices = choices
            )

            assertEquals(CultivationAction.Done, protectedChoice)
            assertEquals(CultivationAction.Support(action), surplusChoice)
        }
    }

    @Nested
    inner class `Policy wiring and implementation seams` {

        @Test
        fun `Plant activation Buy-threshold scoring uses policy normal purchasing power`() {
            val rootFourMore = creature("Root_05_02", GameEffect.DISTRIBUTE_FOUR_RAISES, PlantType.ROOT, 5)
            val context = context(
                supply = listOf(DieView(0, 20, 1)),
                hand = listOf(DieView(0, 10, 5)),
                bees = 2,
                worms = 1,
                graftBed = mapOf(DieSides.D8 to 1)
            )
            val choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.ActivatePlant(rootFourMore))
            )

            fun fourMore(policy: HumanBaselinePolicy) =
                PlantActivationPriority.score(context, rootFourMore, HumanBaselineCardScorerRegistry(), policy)
            val reserveAware = fourMore(HumanBaselinePolicy())
            val allCrittersSpendable = fourMore(object : HumanBaselinePolicy() {
                override fun normalPurchasingPower(context: DecisionContext): Int = 10
            })

            // With normal power 5, Four More's +4 reaches the available cost-8 tier and gets the new-cost
            // bonus. If protected Critters counted as cash, power would start at 10 and there is no bonus.
            assertTrue(reserveAware.adjustments.any { it.reason == "Improves an available Buy tier" }, "$reserveAware")
            assertTrue(allCrittersSpendable.adjustments.none { it.reason == "Improves an available Buy tier" }, "$allCrittersSpendable")
        }

        @Test
        fun `Cultivation Done benchmark comes from the injected Human Baseline policy`() {
            val weakReroll = SupportAction.UseWaterReroll(HandDieChoice(0, 4, 1))
            val choices = listOf(
                CultivationAction.Support(weakReroll),
                CultivationAction.Done
            )
            val context = context(water = 2)

            val defaultChoice = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices
            )
            val supportFriendlyChoice = choose(
                context = context,
                mainActionsRemaining = 0,
                choices = choices,
                strategy = HumanBaselineCultivationStrategy(
                    policy = HumanBaselinePolicy(cultivationDoneScoreValue = 0)
                )
            )

            assertEquals(CultivationAction.Done, defaultChoice)
            assertEquals(CultivationAction.Support(weakReroll), supportFriendlyChoice)
        }
    }


    @Nested
    inner class `Resource Personality Round Acquisition` {
        @Test
        fun `Water Keeper takes Water over D8 Draw while neutral baseline keeps Draw`() {
            val state = context(supply = listOf(DieView(0, 8, 1)), water = 0).copy(
                grove = DecisionContext.EMPTY.grove.copy(water = 4)
            )
            val round = roundWithEffects(GameEffect.GAIN_WATER_TOKEN)
            val offered = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            fun with(personality: dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality) =
                assertIs<CultivationAction.Main>(choose(
                    state, offered, round = round,
                    strategy = HumanBaselineCultivationStrategy(
                        policy = HumanBaselinePolicy(resourcePersonality = personality),
                        strategyRandomizer = FixedRandomizer(0)
                    )
                )).action

            assertEquals(CultivationMainAction.Draw, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.NEUTRAL
            ))
            assertEquals(CultivationMainAction.RoundEffect1, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.WATER_KEEPER
            ))
        }

        @Test
        fun `Battle Preparer favors offered Sunlight but no Battle means Draw`() {
            val round = roundWithEffects(GameEffect.GAIN_SUNLIGHT_TOKEN)
            val offered = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val nextBattle = context(supply = listOf(DieView(0, 12, 1))).copy(
                grove = DecisionContext.EMPTY.grove.copy(sunlight = 4),
                progress = DecisionContext.EMPTY.progress.copy(
                    battleRoundsRemaining = 1,
                    upcomingRoundTypes = listOf(RoundCardType.BATTLE)
                )
            )
            val noBattle = nextBattle.copy(progress = nextBattle.progress.copy(
                battleRoundsRemaining = 0,
                upcomingRoundTypes = emptyList()
            ))
            fun with(context: DecisionContext, profile: dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality) =
                assertIs<CultivationAction.Main>(choose(
                    context, offered, round = round,
                    strategy = HumanBaselineCultivationStrategy(
                        policy = HumanBaselinePolicy(resourcePersonality = profile),
                        strategyRandomizer = FixedRandomizer(0)
                    )
                )).action

            assertEquals(CultivationMainAction.Draw, with(nextBattle,
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.NEUTRAL))
            assertEquals(CultivationMainAction.RoundEffect1, with(nextBattle,
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.BATTLE_PREPARER))
            assertEquals(CultivationMainAction.Draw, with(noBattle,
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.BATTLE_PREPARER))
        }

        @Test
        fun `Mulch avoidance changes a near-tie without removing legal Mulch`() {
            val round = roundWithEffects(GameEffect.MULCH_DIE_FROM_HAND)
            val offered = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val state = context(
                supply = listOf(DieView(0, 12, 1)),
                hand = listOf(DieView(1, 12, 3))
            ).copy(grove = DecisionContext.EMPTY.grove.copy(mulch = 4))
            fun with(profile: dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality) =
                assertIs<CultivationAction.Main>(choose(
                    state, offered, round = round,
                    strategy = HumanBaselineCultivationStrategy(
                        policy = HumanBaselinePolicy(resourcePersonality = profile),
                        strategyRandomizer = FixedRandomizer(0)
                    )
                )).action
            val avoids = dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.NEUTRAL.copy(
                id = "mulch-avoider",
                mulch = dugsolutions.leaf.v35.player.decision.baseline.ResourceGoal(
                    dugsolutions.leaf.v35.player.decision.baseline.ResourceInclination.AVOID, 0
                )
            )

            assertEquals(CultivationMainAction.RoundEffect1, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.NEUTRAL))
            assertEquals(CultivationMainAction.Draw, with(avoids))
        }

        @Test
        fun `Battle Preparer prefers a useful Mulch to a close Draw while neutral keeps Draw`() {
            val round = roundWithEffects(GameEffect.MULCH_DIE_FROM_HAND)
            val offered = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            )
            val state = context(
                supply = listOf(DieView(0, 20, 1)),
                hand = listOf(DieView(1, 12, 2))
            ).copy(grove = DecisionContext.EMPTY.grove.copy(mulch = 4))
            fun with(profile: dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality) =
                assertIs<CultivationAction.Main>(choose(
                    state, offered, round = round,
                    strategy = HumanBaselineCultivationStrategy(
                        policy = HumanBaselinePolicy(resourcePersonality = profile),
                        strategyRandomizer = FixedRandomizer(0)
                    )
                )).action

            assertEquals(CultivationMainAction.Draw, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.NEUTRAL))
            assertEquals(CultivationMainAction.RoundEffect1, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.BATTLE_PREPARER))
        }

        @Test
        fun `paired legal Round effects follow independent Water and Sunlight preferences`() {
            // Official Cultivation Round card: Sunlight/Water in these two slots.
            val round = roundWithEffects(
                GameEffect.GAIN_SUNLIGHT_TOKEN,
                GameEffect.GAIN_WATER_TOKEN
            )
            val state = context(water = 0, sunlight = 0).copy(
                grove = DecisionContext.EMPTY.grove.copy(water = 4, sunlight = 4),
                progress = DecisionContext.EMPTY.progress.copy(
                    battleRoundsRemaining = 1,
                    upcomingRoundTypes = listOf(RoundCardType.BATTLE)
                )
            )
            val offered = listOf(
                CultivationAction.Main(CultivationMainAction.RoundEffect1),
                CultivationAction.Main(CultivationMainAction.RoundEffect2)
            )
            fun with(profile: dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality) =
                assertIs<CultivationAction.Main>(choose(
                    state, offered, round = round,
                    strategy = HumanBaselineCultivationStrategy(
                        policy = HumanBaselinePolicy(resourcePersonality = profile),
                        strategyRandomizer = FixedRandomizer(0)
                    )
                )).action

            assertEquals(CultivationMainAction.RoundEffect2, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.WATER_KEEPER))
            assertEquals(CultivationMainAction.RoundEffect1, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.BATTLE_PREPARER))
            assertEquals(CultivationMainAction.RoundEffect2, with(
                dugsolutions.leaf.v35.player.decision.baseline.ResourcePersonality.WATER_MULCH_NO_SUNLIGHT))
        }
    }

    private fun pocketedSparkWisp(): WispCard =
        WispCard(
            quantity = 1,
            name = "Wisp_Mulch_Die",
            title = "Pocketed Spark",
            count = 1,
            effect = GameEffect.GAIN_MULCH_AND_STORE_DIE_FROM_DISCARD,
            lineIcons = null,
            lineIconsHeight = 0,
            vpIcon = null,
            mainBackdrop = "",
            endGameVp = 1
        )

    private fun overgrowthWisp(): WispCard =
        WispCard(
            quantity = 1,
            name = "Wisp_Upgrade_Die",
            title = "Overgrowth",
            count = 1,
            effect = GameEffect.UPGRADE_DIE_TWO_STEPS_SKIP_MISSING_AND_USE_NOW,
            lineIcons = null,
            lineIconsHeight = 0,
            vpIcon = null,
            mainBackdrop = "",
            endGameVp = 1
        )

    private class SequenceRandomizer(vararg values: Int) : StrategyRandomizer {
        private val values = values.toList()
        private var index = 0

        override fun nextInt(until: Int): Int {
            check(index < values.size) { "No strategy random values remain" }
            val value = values[index++]
            require(value in 0 until until) {
                "Fixed strategy random value $value is invalid for bound $until"
            }
            return value
        }
    }

    private class FixedRandomizer(private val value: Int) : StrategyRandomizer {
        override fun nextInt(until: Int): Int {
            require(value in 0 until until)
            return value
        }
    }

    @Test
    fun `new scoring considers each Compost variant without willingness gates`() {
        val context = context(
            supply = listOf(DieView(7, 4, 1)),
            hand = listOf(DieView(1, 4, 1), DieView(2, 6, 5)),
            graftBed = mapOf(DieSides.D6 to 2, DieSides.D8 to 2)
        )
        val props = java.util.Properties().apply {
            setProperty("compost.base", "375")
        }
        val scoring = dugsolutions.leaf.v35.player.decision.baseline.scoring.HumanScoringConfiguration.fromProperties(props)
        for (variant in listOf(
            GameEffect.UPGRADE_DIE_FROM_HAND,
            GameEffect.UPGRADE_DIE_AND_USE_NOW_NO_REWARDS,
            GameEffect.UPGRADE_DIE_AND_USE_NOW
        )) {
            val modern = HumanBaselineCultivationStrategy(
                strategyRandomizer = FixedRandomizer(0),
                modernScoring = scoring
            )
            val chosen = choose(
                context = context,
                round = roundWithEffects(variant),
                choices = listOf(
                    CultivationAction.Main(CultivationMainAction.Draw),
                    CultivationAction.Main(CultivationMainAction.RoundEffect1)
                ),
                strategy = modern
            )
            assertEquals(CultivationMainAction.RoundEffect1, assertIs<CultivationAction.Main>(chosen).action)
        }
    }

    @Test
    fun `configurable Draw base can override Compost preference`() {
        val context = context(
            supply = listOf(DieView(7, 20, 1)),
            hand = listOf(DieView(1, 4, 1), DieView(2, 6, 5)),
            graftBed = mapOf(DieSides.D6 to 2)
        )
        val props = java.util.Properties().apply {
            setProperty("draw.base", "500")
        }
        val modern = HumanBaselineCultivationStrategy(
            strategyRandomizer = FixedRandomizer(0),
            modernScoring = dugsolutions.leaf.v35.player.decision.baseline.scoring.HumanScoringConfiguration.fromProperties(props)
        )
        val selected = choose(
            context = context,
            round = roundWithEffects(GameEffect.UPGRADE_DIE_FROM_HAND),
            choices = listOf(
                CultivationAction.Main(CultivationMainAction.Draw),
                CultivationAction.Main(CultivationMainAction.RoundEffect1)
            ),
            strategy = modern
        )
        assertEquals(CultivationMainAction.Draw, assertIs<CultivationAction.Main>(selected).action)
    }

    private fun choose(
        context: DecisionContext,
        choices: List<CultivationAction>,
        round: RoundCard = round(RoundCardType.CULTIVATION),
        mainActionsRemaining: Int = 2,
        strategy: HumanBaselineCultivationStrategy = HumanBaselineCultivationStrategy()
    ): CultivationAction = strategy.chooseAction(
        ChooseCultivationActionRequest(
            roundCard = round,
            mainActionsRemaining = mainActionsRemaining,
            legalChoices = choices,
            context = context
        )
    )

    private fun context(
        supply: List<DieView> = emptyList(),
        hand: List<DieView> = emptyList(),
        discard: List<DieView> = emptyList(),
        bees: Int = 0,
        worms: Int = 0,
        water: Int = 0,
        sunlight: Int = 0,
        creatureViews: List<CreatureCardView> = emptyList(),
        graftBed: Map<DieSides, Int> = emptyMap(),
        futureRounds: List<RoundCardType> = emptyList()
    ): DecisionContext = DecisionContext.EMPTY.copy(
        phase = RoundCardType.CULTIVATION,
        progress = DecisionContext.EMPTY.progress.copy(upcomingRoundTypes = futureRounds),
        self = DecisionContext.EMPTY.self.copy(
            board = DecisionContext.EMPTY.self.board.copy(
                supply = supply,
                hand = hand,
                discard = discard,
                bees = bees,
                worms = worms,
                water = water,
                sunlight = sunlight,
                creature = creatureViews
            )
        ),
        grove = DecisionContext.EMPTY.grove.copy(graftBed = graftBed)
    )

    private fun creature(name: String, effect: GameEffect, type: PlantType, cost: Int) = CreatureCard(
        id = CreatureCardId(1),
        card = PlantCard(6, name, name, type, cost, null, "", "", "", "", "", "", "", effect, PlantScoringRule.Fixed(1)),
        side = CreatureSide.LEFT,
        position = CreaturePosition(-1, 0),
        facing = CreatureCard.Facing.FACE_UP
    )

    private fun rootWellView() = CreatureCardView(
        id = CreatureCardId(99),
        name = "Root_05_04",
        title = "Root Well",
        type = PlantType.ROOT,
        cost = 5,
        effect = GameEffect.GAIN_WATER_AND_SPEND_1_TO_REROLL_TWO_OWN_OR_ONE_OPPONENT_BATTLE_DIE,
        scoringRule = PlantScoringRule.Fixed(1),
        side = CreatureSide.LEFT,
        position = CreaturePosition(-1, 0),
        facing = CreatureCard.Facing.FACE_UP,
        isSnippable = true
    )

    private fun roundWithEffects(
        first: GameEffect,
        second: GameEffect = GameEffect.GAIN_ONE_VP
    ) = RoundCard(
        quantity = 1,
        name = "effect test",
        type = RoundCardType.CULTIVATION,
        firstEffect = RoundCardEffect("first", "", "", "", null, first),
        secondEffect = RoundCardEffect("second", "", "", "", null, second),
        backImage = ""
    )

    private fun round(type: RoundCardType) = RoundCard(
        quantity = 1,
        name = "test",
        type = type,
        firstEffect = RoundCardEffect("x", "", "", "", null, GameEffect.GAIN_ONE_VP),
        secondEffect = RoundCardEffect("y", "", "", "", null, GameEffect.GAIN_ONE_VP),
        backImage = ""
    )
}
