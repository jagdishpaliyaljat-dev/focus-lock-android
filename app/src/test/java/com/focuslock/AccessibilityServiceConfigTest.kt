package com.focuslock

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/**
 * Regression guard for the lock system bug where an empty packageNames attribute made
 * the accessibility service receive zero app events, so blocking never triggered.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, sdk = [33])
class AccessibilityServiceConfigTest {

    private val androidNs = "http://schemas.android.com/apk/res/android"

    @Test
    fun configListensToAllPackages() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = context.resources.getXml(R.xml.accessibility_service_config)
        var packageNames: String? = null
        var found = false

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                found = true
                packageNames = parser.getAttributeValue(androidNs, "packageNames")
                break
            }
        }

        assertFalse("Accessibility config must exist", !found)
        assertNull(
            "packageNames must be omitted/null so events come from every app",
            packageNames
        )
    }

    @Test
    fun configDoesNotRequestTouchExplorationOrKeyFiltering() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = context.resources.getXml(R.xml.accessibility_service_config)
        var flags = ""
        var touchExploration = ""
        var keyFiltering = ""

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                flags = parser.getAttributeValue(androidNs, "accessibilityFlags") ?: ""
                touchExploration =
                    parser.getAttributeValue(androidNs, "canRequestTouchExplorationMode") ?: ""
                keyFiltering = parser.getAttributeValue(androidNs, "canRequestFilterKeyEvents") ?: ""
                break
            }
        }

        assertFalse(flags.contains("flagRequestTouchExplorationMode"))
        assertFalse(flags.contains("flagRequestFilterKeyEvents"))
        assertFalse(touchExploration == "true")
        assertFalse(keyFiltering == "true")
    }
}
