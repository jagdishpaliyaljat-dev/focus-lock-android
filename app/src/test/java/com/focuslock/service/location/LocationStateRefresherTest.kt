package com.focuslock.service.location

import com.focuslock.presentation.ui.rules.recommendedZoomForRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Pure JVM tests for small-radius (10m / 25m) location math, wake-up geofence expansion,
 * accuracy-aware last-known selection, outlier rejection, and map zoom matching.
 */
class LocationStateRefresherTest {

    @Test
    fun insideRadiusWithSmallAccuracy() {
        assertTrue(LocationStateRefresher.isInside(20f, 30, 5f))
        assertTrue(LocationStateRefresher.isInside(30f, 30, 0f))
    }

    @Test
    fun twentyFiveMeterZoneEntryAndExitMargins() {
        // 25m radius + 8m accuracy = 33m entry boundary.
        assertTrue(LocationStateRefresher.isInside(24f, 25, 8f))
        assertTrue(LocationStateRefresher.isInside(33f, 25, 8f))
        assertFalse(LocationStateRefresher.isInside(34f, 25, 8f))

        // Exit boundary = 25m + 8m + 8m = 41m.
        assertFalse(LocationStateRefresher.isClearlyOutside(41f, 25, 8f))
        assertTrue(LocationStateRefresher.isClearlyOutside(42f, 25, 8f))
    }

    @Test
    fun accuracyAllowanceIsCappedAtTenMeters() {
        // 10 m radius + capped 10 m accuracy = 20 m.
        assertTrue(LocationStateRefresher.isInside(19f, 10, 40f))
        assertFalse(LocationStateRefresher.isInside(21f, 10, 40f))
    }

    @Test
    fun outsideRadiusDoesNotActivate() {
        assertFalse(LocationStateRefresher.isInside(60f, 30, 5f))
    }

    @Test
    fun deactivationNeedsClearMargin() {
        // 10 m radius + capped 5 m accuracy + 8 m margin = 23 m.
        assertFalse("A fix exactly at the margin is still not clearly outside", LocationStateRefresher.isClearlyOutside(23f, 10, 5f))
        assertTrue(LocationStateRefresher.isClearlyOutside(24f, 10, 5f))
    }

    @Test
    fun deactivationAccuracyIsCapped() {
        // 10 m radius + capped 10 m accuracy + 8 m margin = 28 m (not 58 m).
        assertFalse(LocationStateRefresher.isClearlyOutside(28f, 10, 40f))
        assertTrue(LocationStateRefresher.isClearlyOutside(29f, 10, 40f))
    }

    @Test
    fun activationRejectsCoarseCellFixesAndStaleFixesFor25mZone() {
        assertTrue(LocationStateRefresher.isAcceptableForActivation(ageMs = 5_000L, accuracyMeters = 12f, radiusMeters = 25))
        assertTrue(LocationStateRefresher.isAcceptableForActivation(ageMs = 20_000L, accuracyMeters = 45f, radiusMeters = 25))
        assertFalse("Cell tower fix must not lock a 25m zone", LocationStateRefresher.isAcceptableForActivation(ageMs = 5_000L, accuracyMeters = 200f, radiusMeters = 25))
        assertFalse("Stale fix must not lock a 25m zone", LocationStateRefresher.isAcceptableForActivation(ageMs = 120_000L, accuracyMeters = 8f, radiusMeters = 25))
    }

    @Test
    fun selectBestLastKnownPrefersAccurateGpsOverNewerCellFix() {
        val now = 100_000L
        val gps = GeoSample(28.6140, 77.2090, accuracyMeters = 8f, timestampMs = now - 5_000L)
        val cell = GeoSample(28.6190, 77.2190, accuracyMeters = 500f, timestampMs = now - 1_000L)

        val chosen = LocationStateRefresher.selectBestLastKnown(listOf(cell, gps), nowMs = now)
        assertNotNull(chosen)
        assertEquals(8f, chosen!!.accuracyMeters, 0.01f)
    }

    @Test
    fun selectBestLastKnownReturnsNullWhenAllFixesAreStale() {
        val now = 200_000L
        val staleGps = GeoSample(28.6140, 77.2090, accuracyMeters = 6f, timestampMs = now - 120_000L)

        assertNull(LocationStateRefresher.selectBestLastKnown(listOf(staleGps), nowMs = now))
    }

    @Test
    fun weightedCentroidPrefersSharpFixesOverNoisyOutlier() {
        val sharp1 = GeoSample(28.6140, 77.2090, accuracyMeters = 5f, timestampMs = 1_000L)
        val sharp2 = GeoSample(28.6140, 77.2090, accuracyMeters = 5f, timestampMs = 2_000L)
        val noisyOutlier = GeoSample(28.6200, 77.2150, accuracyMeters = 60f, timestampMs = 3_000L)

        val result = LocationStateRefresher.computeWeightedCentroid(listOf(sharp1, sharp2, noisyOutlier))!!
        assertTrue(abs(result.latitude - 28.6140) < 0.0001)
        assertTrue(abs(result.longitude - 77.2090) < 0.0001)
        assertTrue(result.accuracyMeters == 5f)
    }

    @Test
    fun weightedCentroidRejectsSpatialMultipathSpike() {
        val a = GeoSample(28.61400, 77.20900, accuracyMeters = 12f, timestampMs = 1_000L)
        val b = GeoSample(28.61405, 77.20905, accuracyMeters = 14f, timestampMs = 2_000L)
        val spike = GeoSample(28.61650, 77.21150, accuracyMeters = 15f, timestampMs = 3_000L) // ~370m away

        val result = LocationStateRefresher.computeWeightedCentroid(listOf(a, b, spike))!!
        val drift = LocationStateRefresher.haversineMeters(result.latitude, result.longitude, 28.61402, 77.20902)
        assertTrue("Expected spike to be rejected, drift was ${drift}m", drift < 15f)
    }

    @Test
    fun deactivationRejectsStaleOrNoisyFixes() {
        assertTrue(LocationStateRefresher.isAcceptableForDeactivation(ageMs = 15_000L, accuracyMeters = 12f))
        assertFalse(LocationStateRefresher.isAcceptableForDeactivation(ageMs = 90_000L, accuracyMeters = 10f))
        assertFalse(LocationStateRefresher.isAcceptableForDeactivation(ageMs = 10_000L, accuracyMeters = 50f))
    }

    @Test
    fun geofenceManagerExpandsSmallRadiiToMinimumOsWakeUpFence() {
        assertEquals(100f, GeofenceManager.outerGeofenceRadiusMeters(10), 0.01f)
        assertEquals(100f, GeofenceManager.outerGeofenceRadiusMeters(25), 0.01f)
        assertEquals(100f, GeofenceManager.outerGeofenceRadiusMeters(50), 0.01f)
        assertEquals(100f, GeofenceManager.outerGeofenceRadiusMeters(100), 0.01f)
        assertEquals(250f, GeofenceManager.outerGeofenceRadiusMeters(250), 0.01f)

        assertTrue(GeofenceManager.requiresExactGpsVerification(10))
        assertTrue(GeofenceManager.requiresExactGpsVerification(25))
        assertTrue(GeofenceManager.requiresExactGpsVerification(50))
        assertFalse(GeofenceManager.requiresExactGpsVerification(100))
        assertFalse(GeofenceManager.requiresExactGpsVerification(200))
    }

    @Test
    fun geofenceManagerValidatesCoordinates() {
        assertFalse(GeofenceManager.isValidCoordinate(0.0, 0.0))
        assertFalse(GeofenceManager.isValidCoordinate(Double.NaN, 77.0))
        assertFalse(GeofenceManager.isValidCoordinate(95.0, 77.0))
        assertFalse(GeofenceManager.isValidCoordinate(28.6, 190.0))
        assertTrue(GeofenceManager.isValidCoordinate(28.6139, 77.2090))
    }

    @Test
    fun mapZoomMatchesSmallRadii() {
        assertEquals(19.5, recommendedZoomForRadius(10), 0.01)
        assertEquals(19.0, recommendedZoomForRadius(25), 0.01)
        assertEquals(18.0, recommendedZoomForRadius(50), 0.01)
        assertEquals(15.0, recommendedZoomForRadius(500), 0.01)
    }

    @Test
    fun computeAgeMsPrefersMonotonicAndClampsSmallFutureSkew() {
        val sample = GeoSample(28.6140, 77.2090, accuracyMeters = 8f, timestampMs = 102_000L, elapsedRealtimeMs = 50_000L)
        assertEquals(3_000L, LocationStateRefresher.computeAgeMs(sample, nowWallMs = 100_000L, nowElapsedMs = 53_000L))

        val skewedWall = GeoSample(28.6140, 77.2090, accuracyMeters = 8f, timestampMs = 102_000L)
        assertEquals(0L, LocationStateRefresher.computeAgeMs(skewedWall, nowWallMs = 100_000L))
    }

    @Test
    fun selectBestLastKnownDoesNotDropSlightlyFutureSkewedFreshFix() {
        val now = 100_000L
        val skewedGps = GeoSample(28.6140, 77.2090, accuracyMeters = 6f, timestampMs = now + 2_000L)
        val chosen = LocationStateRefresher.selectBestLastKnown(listOf(skewedGps), nowMs = now)
        assertNotNull(chosen)
        assertEquals(6f, chosen!!.accuracyMeters, 0.01f)
    }

    @Test
    fun rollingWindowResetsOnRealMovement() {
        val start = GeoSample(28.61400, 77.20900, accuracyMeters = 8f, timestampMs = 1_000L)
        val slightJitter = GeoSample(28.61403, 77.20902, accuracyMeters = 8f, timestampMs = 6_000L)
        val walkedAway = GeoSample(28.61420, 77.20900, accuracyMeters = 8f, timestampMs = 11_000L) // ~22m north
        val movingFast = GeoSample(28.61402, 77.20900, accuracyMeters = 10f, timestampMs = 6_000L, speedMps = 1.4f)

        assertFalse(LocationStateRefresher.shouldResetRollingWindow(start, slightJitter))
        assertTrue(LocationStateRefresher.shouldResetRollingWindow(start, walkedAway))
        assertTrue(LocationStateRefresher.shouldResetRollingWindow(start, movingFast))
    }

    @Test
    fun guaranteedFarOutsideAllowsExitEvenWithWeakerAccuracy() {
        // 150m away with ±45m accuracy from a 25m zone -> 150 - 45 = 105 > 40 => definitely outside.
        assertTrue(LocationStateRefresher.isGuaranteedFarOutside(ageMs = 5_000L, distanceMeters = 150f, radiusMeters = 25, accuracyMeters = 45f))
        // 60m away with ±45m accuracy from a 25m zone -> 60 - 45 = 15 <= 40 => not guaranteed.
        assertFalse(LocationStateRefresher.isGuaranteedFarOutside(ageMs = 5_000L, distanceMeters = 60f, radiusMeters = 25, accuracyMeters = 45f))
        // Stale fix never triggers guaranteed exit.
        assertFalse(LocationStateRefresher.isGuaranteedFarOutside(ageMs = 90_000L, distanceMeters = 200f, radiusMeters = 25, accuracyMeters = 40f))
    }

    @Test
    fun weightedCentroidReportsRealisticEffectiveAccuracy() {
        val sharp = GeoSample(28.61400, 77.20900, accuracyMeters = 6f, timestampMs = 10_000L)
        val coarser = GeoSample(28.61401, 77.20901, accuracyMeters = 18f, timestampMs = 10_000L)
        val result = LocationStateRefresher.computeWeightedCentroid(listOf(sharp, coarser), nowMs = 10_000L)!!
        assertTrue("Effective accuracy should be weighted (>6m and <18m), was ${result.accuracyMeters}", result.accuracyMeters in 6.5f..10f)
    }

    @Test
    fun fifteenMeterZoneZoomGeofenceAndAccuracyHelpers() {
        assertEquals(19.5, recommendedZoomForRadius(15), 0.01)
        assertEquals(100f, GeofenceManager.outerGeofenceRadiusMeters(15), 0.01f)
        assertTrue(GeofenceManager.requiresExactGpsVerification(15))
        assertTrue(LocationStateRefresher.meetsRadiusTarget(12f, 15))
        assertTrue(LocationStateRefresher.meetsRadiusTarget(15f, 15))
        assertFalse(LocationStateRefresher.meetsRadiusTarget(16f, 15))
        assertEquals("±8m · High", LocationStateRefresher.accuracyQualityLabel(8f))
        assertEquals("±14m · Precise", LocationStateRefresher.accuracyQualityLabel(14f))
        assertEquals("±20m · Good", LocationStateRefresher.accuracyQualityLabel(20f))
        assertEquals("±40m · Weak", LocationStateRefresher.accuracyQualityLabel(40f))
    }

    @Test
    fun implausibleJumpRejectsMultipathTeleportButAllowsRealMovement() {
        val good = GeoSample(28.61400, 77.20900, accuracyMeters = 7f, timestampMs = 10_000L, provider = "gps")
        val teleport = GeoSample(28.61560, 77.21020, accuracyMeters = 32f, timestampMs = 11_000L, provider = "network") // ~212m in 1s
        val walked = GeoSample(28.61415, 77.20900, accuracyMeters = 8f, timestampMs = 16_000L, provider = "gps") // ~17m in 6s

        assertTrue(LocationStateRefresher.isImplausibleJump(good, teleport, nowWallMs = 11_000L))
        assertFalse(LocationStateRefresher.isImplausibleJump(good, walked, nowWallMs = 16_000L))
    }

    @Test
    fun weightedCentroidPrefersSatelliteGpsFixesOverNetworkFixes() {
        val gps1 = GeoSample(28.61400, 77.20900, accuracyMeters = 10f, timestampMs = 10_000L, provider = "gps")
        val gps2 = GeoSample(28.61402, 77.20902, accuracyMeters = 11f, timestampMs = 11_000L, provider = "gps")
        val networkDrift = GeoSample(28.61445, 77.20945, accuracyMeters = 14f, timestampMs = 12_000L, provider = "network") // ~66m off

        val result = LocationStateRefresher.computeWeightedCentroid(listOf(gps1, gps2, networkDrift), nowMs = 12_000L)!!
        val drift = LocationStateRefresher.haversineMeters(result.latitude, result.longitude, 28.61401, 77.20901)
        assertEquals("gps", result.provider)
        assertTrue("Expected network drift to be dropped, drift was ${drift}m", drift < 5f)
    }

    @Test
    fun formatAccuracyAndProviderHelpersWorkCleanly() {
        assertEquals("±6.4m", LocationStateRefresher.formatAccuracyMeters(6.4f))
        assertEquals("±14m", LocationStateRefresher.formatAccuracyMeters(14.2f))
        assertEquals("GPS", LocationStateRefresher.shortProviderLabel("gps"))
        assertEquals("Net", LocationStateRefresher.shortProviderLabel("network"))
        assertEquals("", LocationStateRefresher.shortProviderLabel(null))
    }
}
