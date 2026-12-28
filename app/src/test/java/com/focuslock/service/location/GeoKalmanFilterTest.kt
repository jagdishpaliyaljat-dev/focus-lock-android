package com.focuslock.service.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GeoKalmanFilterTest {

    @Test
    fun stationarySamplesConvergeAndReduceUncertainty() {
        val filter = GeoKalmanFilter()
        val baseLat = 28.61400
        val baseLng = 77.20900
        val samples = listOf(
            GeoSample(baseLat + 0.00008, baseLng - 0.00004, 12f, 1_000L, provider = "gps"),
            GeoSample(baseLat - 0.00006, baseLng + 0.00005, 11f, 2_000L, provider = "gps"),
            GeoSample(baseLat + 0.00003, baseLng - 0.00002, 10f, 3_000L, provider = "gps"),
            GeoSample(baseLat - 0.00001, baseLng + 0.00001, 10f, 4_000L, provider = "gps")
        )
        var last = samples.first()
        for (s in samples) {
            last = filter.process(s)
        }
        val drift = LocationStateRefresher.haversineMeters(last.latitude, last.longitude, baseLat, baseLng)
        assertTrue("Expected filtered pin within 6m of center, was ${drift}m", drift < 6f)
        assertTrue("Expected accuracy < 10m after 4 crisp fixes, was ${last.accuracyMeters}", last.accuracyMeters < 10f)
        assertEquals("gps", last.provider)
    }

    @Test
    fun noisyMultipathSpikeDoesNotYankFilterState() {
        val filter = GeoKalmanFilter()
        filter.process(GeoSample(28.61400, 77.20900, 6f, 1_000L, provider = "gps"))
        val afterSpike = filter.process(GeoSample(28.61520, 77.21020, 35f, 2_000L, provider = "network")) // ~177m jump

        val drift = LocationStateRefresher.haversineMeters(afterSpike.latitude, afterSpike.longitude, 28.61400, 77.20900)
        assertTrue("Expected spike to be heavily damped (<10m drift), was ${drift}m", drift < 10f)
    }

    @Test
    fun crispNewLocationResetsAfterWalkingAway() {
        val filter = GeoKalmanFilter()
        filter.process(GeoSample(28.61400, 77.20900, 7f, 1_000L, provider = "gps"))
        val moved = filter.process(GeoSample(28.61460, 77.20900, 8f, 4_000L, provider = "gps")) // ~66m north

        assertTrue(abs(moved.latitude - 28.61460) < 0.00001)
    }

    @Test
    fun dualFrequencyL5BandDetectionMatchesRealGnssFrequencies() {
        assertTrue(LocationStateRefresher.isDualFrequencyL5(1_176_450_000f)) // GPS L5 / Galileo E5a
        assertTrue(LocationStateRefresher.isDualFrequencyL5(1_207_140_000f)) // Galileo E5b / BeiDou B2b
        assertFalse(LocationStateRefresher.isDualFrequencyL5(1_575_420_000f)) // Legacy L1 only
    }
}
