package app.restvolt.camperlog.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LoadAxleHintsTest {

    private val now = Instant.EPOCH

    private fun vehicle(
        wheelbaseCm: Int? = 400,
        fuelTankDl: Int? = null,
        axles: List<Axle> = listOf(Axle(), Axle()),
    ) = Vehicle(
        id = 1,
        wheelbaseCm = wheelbaseCm,
        fuelTankDl = fuelTankDl,
        axles = axles,
        createdAt = now,
        updatedAt = now,
    )

    private fun item(
        id: Long,
        massGrams: Long,
        quantity: Int = 1,
        positionCm: Int? = null,
        inWeighing: Boolean = false,
    ) = LoadItem(
        id = id,
        vehicleId = 1,
        name = "Item $id",
        category = LoadCategory.EQUIPMENT,
        massGrams = massGrams,
        quantity = quantity,
        positionCm = positionCm,
        inWeighing = inWeighing,
        createdAt = now,
        updatedAt = now,
    )

    private fun plan(
        items: List<LoadItem> = emptyList(),
        itemStates: List<LoadProfileItemState> = emptyList(),
        tankSettings: List<LoadTankSettings> = emptyList(),
        tankLevels: List<LoadProfileTankLevel> = emptyList(),
    ) = LoadPlan(
        vehicleId = 1,
        items = items,
        tankSettings = tankSettings,
        profiles = listOf(LoadProfile(id = 1, vehicleId = 1, name = "Reise")),
        itemStates = itemStates,
        tankLevels = tankLevels,
    )

    private fun active(itemId: Long, active: Boolean = true) = LoadProfileItemState(profileId = 1, itemId = itemId, active = active)

    private fun check(valueKg: Double, limitKg: Int): LoadLimitCheck {
        val reserveKg = limitKg - valueKg
        return LoadLimitCheck(valueKg, limitKg, reserveKg, reserveKg / limitKg * 100.0, reserveKg >= 0)
    }

    private fun forecast(
        frontAxleCheck: LoadLimitCheck? = null,
        rearAxleCheck: LoadLimitCheck? = null,
        frontTireCheck: LoadLimitCheck? = null,
        rearTireCheck: LoadLimitCheck? = null,
    ) = LoadForecast(
        deltaKg = 0.0,
        totalKg = null,
        frontAxleKg = null,
        rearAxleKg = null,
        centerOfGravityCm = null,
        totalCheck = null,
        frontAxleCheck = frontAxleCheck,
        rearAxleCheck = rearAxleCheck,
        frontTireCheck = frontTireCheck,
        rearTireCheck = rearTireCheck,
        warnings = emptyList(),
    )

    private fun contribution(id: Long, frontKg: Double, rearKg: Double, behindRearAxle: Boolean = false) = AxleContribution(
        source = AxleLoadSource.Item(item(id = id, massGrams = 1_000)),
        massKg = frontKg + rearKg,
        axleKg = listOf(frontKg, rearKg),
        behindRearAxle = behindRearAxle,
    )

    @Test
    fun itemBetweenTheAxlesSplitsByTheLeverRule() {
        // 40 kg bei 300 cm, Radstand 400 cm: hinten 40 * 300 / 400 = 30, vorne 10.
        val plan = plan(items = listOf(item(1, 40_000, positionCm = 300)), itemStates = listOf(active(1)))

        val contributions = axleContributions(vehicle(), plan, profileId = 1)

        assertEquals(1, contributions.size)
        val contribution = contributions.single()
        assertEquals(40.0, contribution.massKg, 0.0001)
        assertEquals(10.0, contribution.axleKg[0], 0.0001)
        assertEquals(30.0, contribution.axleKg[1], 0.0001)
        assertFalse(contribution.behindRearAxle)
        assertEquals(AxleLoadSource.Item(plan.items.single()), contribution.source)
    }

    @Test
    fun itemBehindTheRearAxleLoadsItWithMoreThanItsMassAndRelievesTheFrontAxle() {
        // 20 kg bei 500 cm, Radstand 400 cm: hinten 20 * 500 / 400 = 25, vorne -5.
        val plan = plan(items = listOf(item(1, 20_000, positionCm = 500)), itemStates = listOf(active(1)))

        val contribution = axleContributions(vehicle(), plan, profileId = 1).single()

        assertEquals(-5.0, contribution.axleKg[0], 0.0001)
        assertEquals(25.0, contribution.axleKg[1], 0.0001)
        assertTrue(contribution.behindRearAxle)
    }

    @Test
    fun itemOnTheRearAxleIsNotMarkedAsBehindIt() {
        val plan = plan(items = listOf(item(1, 20_000, positionCm = 400)), itemStates = listOf(active(1)))

        val contribution = axleContributions(vehicle(), plan, profileId = 1).single()

        assertFalse(contribution.behindRearAxle)
    }

    @Test
    fun itemMassIsTheTotalOfAllPieces() {
        // 3 x 5 kg bei 200 cm, Radstand 400 cm: je Achse 7,5 kg.
        val plan = plan(items = listOf(item(1, 5_000, quantity = 3, positionCm = 200)), itemStates = listOf(active(1)))

        val contribution = axleContributions(vehicle(), plan, profileId = 1).single()

        assertEquals(15.0, contribution.massKg, 0.0001)
        assertEquals(7.5, contribution.axleKg[0], 0.0001)
        assertEquals(7.5, contribution.axleKg[1], 0.0001)
    }

    @Test
    fun inactiveItemsAreIgnored() {
        val plan = plan(
            items = listOf(
                item(1, 10_000, positionCm = 300, inWeighing = false),
                item(2, 10_000, positionCm = 300, inWeighing = true),
                item(3, 10_000, positionCm = 300, inWeighing = true),
            ),
            itemStates = listOf(active(1, active = false), active(2, active = false)),
        )

        val contributions = axleContributions(vehicle(), plan, profileId = 1)

        // Gegenstand 3 hat keine Profilzeile: Es gilt der Zustand bei der Wiegung (aktiv).
        assertEquals(listOf(plan.items[2]), contributions.map { (it.source as AxleLoadSource.Item).item })
    }

    @Test
    fun stateOfAnotherProfileDoesNotCount() {
        val plan = plan(
            items = listOf(item(1, 10_000, positionCm = 300, inWeighing = false)),
            itemStates = listOf(LoadProfileItemState(profileId = 2, itemId = 1, active = true)),
        )

        assertTrue(axleContributions(vehicle(), plan, profileId = 1).isEmpty())
    }

    @Test
    fun itemWithoutPositionIsIgnored() {
        val plan = plan(items = listOf(item(1, 10_000, positionCm = null)), itemStates = listOf(active(1)))

        assertTrue(axleContributions(vehicle(), plan, profileId = 1).isEmpty())
    }

    @Test
    fun tankContributesItsContentAtTheProfileLevel() {
        // 500 dl = 50 l zu 800 g/l = 40 kg bei 100 cm, Radstand 400 cm: hinten 10, vorne 30.
        val vehicle = vehicle(fuelTankDl = 800)
        val plan = plan(
            tankSettings = listOf(LoadTankSettings(vehicleId = 1, kind = LoadTankKind.FUEL, positionCm = 100, densityGramsPerLitre = 800, weighingLevelDl = 100)),
            tankLevels = listOf(LoadProfileTankLevel(profileId = 1, kind = LoadTankKind.FUEL, levelDl = 500)),
        )

        val contribution = axleContributions(vehicle, plan, profileId = 1).single()

        assertEquals(AxleLoadSource.Tank(LoadTankKind.FUEL), contribution.source)
        assertEquals(40.0, contribution.massKg, 0.0001)
        assertEquals(30.0, contribution.axleKg[0], 0.0001)
        assertEquals(10.0, contribution.axleKg[1], 0.0001)
    }

    @Test
    fun tankWithoutLevelRowUsesTheWeighingLevel() {
        // 20 dl = 2 l zu 1000 g/l = 2 kg bei 400 cm: ganz auf die Hinterachse.
        val vehicle = vehicle(fuelTankDl = 800)
        val plan = plan(
            tankSettings = listOf(LoadTankSettings(vehicleId = 1, kind = LoadTankKind.FUEL, positionCm = 400, densityGramsPerLitre = 1000, weighingLevelDl = 20)),
        )

        val contribution = axleContributions(vehicle, plan, profileId = 1).single()

        assertEquals(2.0, contribution.massKg, 0.0001)
        assertEquals(0.0, contribution.axleKg[0], 0.0001)
        assertEquals(2.0, contribution.axleKg[1], 0.0001)
    }

    @Test
    fun tankWithoutPositionOrCapacityIsIgnored() {
        val noPosition = plan(
            tankSettings = listOf(LoadTankSettings(vehicleId = 1, kind = LoadTankKind.FUEL, positionCm = null, densityGramsPerLitre = 800, weighingLevelDl = 100)),
        )
        val noCapacity = plan(
            tankSettings = listOf(LoadTankSettings(vehicleId = 1, kind = LoadTankKind.FUEL, positionCm = 100, densityGramsPerLitre = 800, weighingLevelDl = 100)),
        )

        assertTrue(axleContributions(vehicle(fuelTankDl = 800), noPosition, profileId = 1).isEmpty())
        assertTrue(axleContributions(vehicle(fuelTankDl = null), noCapacity, profileId = 1).isEmpty())
    }

    @Test
    fun withoutWheelbaseThereAreNoContributions() {
        val plan = plan(items = listOf(item(1, 10_000, positionCm = 300)), itemStates = listOf(active(1)))

        assertTrue(axleContributions(vehicle(wheelbaseCm = null), plan, profileId = 1).isEmpty())
        assertTrue(axleContributions(vehicle(wheelbaseCm = 0), plan, profileId = 1).isEmpty())
    }

    @Test
    fun noReliefWhileAllAxlesKeepAtLeastFivePercentReserve() {
        val forecast = forecast(
            frontAxleCheck = check(1500.0, 2000),
            rearAxleCheck = check(2100.0, 2240),
            rearTireCheck = check(2100.0, 2400),
        )

        assertNull(axleRelief(vehicle(), forecast, listOf(contribution(1, 5.0, 20.0))))
    }

    @Test
    fun noReliefWithoutAnyCheck() {
        assertNull(axleRelief(vehicle(), forecast(), emptyList()))
    }

    @Test
    fun overloadedRearAxleReportsTheOverloadAndTheTopThreeContributorsInOrder() {
        val forecast = forecast(frontAxleCheck = check(1500.0, 2000), rearAxleCheck = check(2382.0, 2240))
        val contributions = listOf(
            contribution(1, frontKg = 0.0, rearKg = 10.0),
            contribution(2, frontKg = 0.0, rearKg = 41.0),
            contribution(3, frontKg = 0.0, rearKg = 25.0),
            contribution(4, frontKg = 0.0, rearKg = 30.0),
            contribution(5, frontKg = 8.0, rearKg = -3.0),
        )

        val relief = checkNotNull(axleRelief(vehicle(), forecast, contributions))

        assertEquals(1, relief.axleIndex)
        assertEquals(-142.0, relief.reserveKg, 0.0001)
        assertEquals(listOf(41.0, 30.0, 25.0), relief.contributors.map { it.axleKg[1] })
    }

    @Test
    fun tightReserveBelowFivePercentTriggersReliefWithPositiveReserve() {
        // 2150 von 2240 kg: 90 kg Reserve, 4,0 %.
        val forecast = forecast(rearAxleCheck = check(2150.0, 2240))

        val relief = checkNotNull(axleRelief(vehicle(), forecast, emptyList()))

        assertEquals(1, relief.axleIndex)
        assertEquals(90.0, relief.reserveKg, 0.0001)
    }

    @Test
    fun tireCheckTighterThanTheAxleLimitDrivesTheRelief() {
        // Achslimit 2240 kg lässt 340 kg Reserve, die Reifen tragen nur 1800 kg und sind um 100 kg überladen.
        val forecast = forecast(rearAxleCheck = check(1900.0, 2240), rearTireCheck = check(1900.0, 1800))

        val relief = checkNotNull(axleRelief(vehicle(), forecast, emptyList()))

        assertEquals(1, relief.axleIndex)
        assertEquals(-100.0, relief.reserveKg, 0.0001)
    }

    @Test
    fun axleLimitTighterThanTheTiresDrivesTheRelief() {
        val forecast = forecast(rearAxleCheck = check(2300.0, 2240), rearTireCheck = check(2300.0, 2400))

        val relief = checkNotNull(axleRelief(vehicle(), forecast, emptyList()))

        assertEquals(-60.0, relief.reserveKg, 0.0001)
    }

    @Test
    fun frontAxleReliefRanksByTheFrontShare() {
        val forecast = forecast(frontAxleCheck = check(2050.0, 2000), rearAxleCheck = check(1500.0, 2240))
        val contributions = listOf(
            contribution(1, frontKg = 5.0, rearKg = 30.0),
            contribution(2, frontKg = 20.0, rearKg = 10.0),
            contribution(3, frontKg = -4.0, rearKg = 24.0),
        )

        val relief = checkNotNull(axleRelief(vehicle(), forecast, contributions))

        assertEquals(0, relief.axleIndex)
        assertEquals(-50.0, relief.reserveKg, 0.0001)
        assertEquals(listOf(20.0, 5.0), relief.contributors.map { it.axleKg[0] })
    }

    @Test
    fun withBothAxlesCriticalTheOneWithTheLessReserveWins() {
        val forecast = forecast(frontAxleCheck = check(2100.0, 2000), rearAxleCheck = check(2300.0, 2240))

        val relief = checkNotNull(axleRelief(vehicle(), forecast, emptyList()))

        assertEquals(0, relief.axleIndex)
        assertEquals(-100.0, relief.reserveKg, 0.0001)
    }

    @Test
    fun contributorMarkedBehindTheRearAxleKeepsItsFlag() {
        val forecast = forecast(rearAxleCheck = check(2300.0, 2240))

        val relief = checkNotNull(axleRelief(vehicle(), forecast, listOf(contribution(1, frontKg = -5.0, rearKg = 25.0, behindRearAxle = true))))

        assertTrue(relief.contributors.single().behindRearAxle)
    }

    @Test
    fun leverRuleShiftsTenKilogramsOverOneMetreByTenTimesHundredOverWheelbase() {
        val forecast = forecast(rearAxleCheck = check(2300.0, 2240))

        val relief = checkNotNull(axleRelief(vehicle(wheelbaseCm = 350), forecast, emptyList()))

        // 10 kg * 100 cm / 350 cm = 2,857 kg
        assertEquals(2.857, relief.shiftKgPerTenKgMetre, 0.001)
    }

    @Test
    fun noReliefWithoutWheelbaseOrForMoreThanTwoAxles() {
        val forecast = forecast(rearAxleCheck = check(2300.0, 2240))

        assertNull(axleRelief(vehicle(wheelbaseCm = null), forecast, emptyList()))
        assertNull(axleRelief(vehicle(axles = listOf(Axle(), Axle(), Axle())), forecast, emptyList()))
        assertNotNull(axleRelief(vehicle(), forecast, emptyList()))
    }
}
