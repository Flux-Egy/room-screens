package com.roomscreens.app

import android.view.View
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityLaunchTest {

    @get:Rule
    val scenarioRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun activityLaunchesWithSpatialSurface() {
        scenarioRule.scenario.onActivity { activity ->
            assertNotNull(activity.findViewById<View>(R.id.spatialGlView))
            assertNotNull(activity.findViewById<View>(R.id.recenterButton))
        }
    }
}
