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
    fun accuracyAllowanceIsCappedAtFifteenMeters() {
        // 30 m radius + capped 15 m accuracy = 45 m.
        assertTrue(LocationStateRefresher.isInside(44f, 30, 40f))
        assertFalse(LocationStateRefresher.isInside(46f, 30, 40f))
    }

    @Test
    fun outsideRadiusDoesNotActivate() {
        assertFalse(LocationStateRefresher.isInside(60f, 30, 5f))
    }

    @Test
    fun deactivationNeedsClearMargin() {
        // 30 m radius + 5 m accuracy + 25 m margin = 60 m.
        assertFalse("A fix exactly at the margin is still not clearly outside", LocationStateRefresher.isClearlyOutside(60f, 30, 5f))
        assertTrue(LocationStateRefresher.isClearlyOutside(61f, 30, 5f))
    }
}
