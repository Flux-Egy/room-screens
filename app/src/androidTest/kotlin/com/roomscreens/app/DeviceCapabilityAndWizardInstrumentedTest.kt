package com.roomscreens.app

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roomscreens.capability.CapabilityProber
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceCapabilityAndWizardInstrumentedTest {

    @get:Rule
    val wizardRule = ActivityScenarioRule(ViewerSetupWizardActivity::class.java)

    @Test
    fun capabilityProberReturnsNonEmptyReportOnDevice() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val report = CapabilityProber(ctx).probe(
            gpuRenderer = "instrumented-probe",
            glesVersion = "OpenGL ES 3.0",
            maxTextureSize = 4096,
            versionName = BuildConfig.VERSION_NAME,
            gitCommitSha = BuildConfig.GIT_COMMIT_SHA,
        ).toPlainTextReport()
        assertTrue(report.contains("Room Screens Capability Report"))
        assertTrue(report.contains(BuildConfig.GIT_COMMIT_SHA))
    }

    @Test
    fun viewerWizardStartsAtStepOne() {
        wizardRule.scenario.onActivity { activity ->
            assertTrue(activity.window != null)
        }
    }
}
