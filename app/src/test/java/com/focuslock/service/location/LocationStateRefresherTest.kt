package com.focuslock.service.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Distance math for location-triggered activation. Kept pure so it runs without
 * Android/Play Services and guards the 30 m radius behaviour.
 */
class LocationStateRefresherTest {

    @Test
    fun insideRadiusWithSmallAccuracy() {
        assertTrue(LocationStateRefresher.isInside(20f, 30, 5f))
        assertTrue(LocationStateRefresher.isInside(30f, 30, 0f))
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
}
