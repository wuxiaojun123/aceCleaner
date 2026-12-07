package com.nice.aceclean.ui.onboarding

import com.nice.aceclean.ui.main.DeviceScanActivity
import com.nice.aceclean.ui.main.MainActivity
import org.junit.Assert.*
import org.junit.Test

class OnboardingFlowTest {
    @Test fun `each onboarding page has a separate activity destination`() {
        val pages = OnboardingStep.entries.filter { it != OnboardingStep.NOT_STARTED && it != OnboardingStep.COMPLETED }
        assertEquals(11, pages.size)
        assertEquals(pages.size, pages.map(OnboardingNavigator::destination).toSet().size)
    }

    @Test fun `one step takes precedence and the full flow keeps its overlay option`() {
        val firstStep = OverlayPermissionGuideGate::selectFirstStep
        assertEquals(OnboardingStep.ONE_STEP_DEVICE_SCAN, firstStep(true, true))
        assertEquals(OnboardingStep.ONE_STEP_DEVICE_SCAN, firstStep(true, false))
        assertEquals(OnboardingStep.OVERLAY, firstStep(false, true))
        assertEquals(OnboardingStep.DEVICE_SCAN, firstStep(false, false))
    }

    @Test fun `one step resumes on its own page until onboarding is complete`() {
        for (hot in listOf(false, true)) {
            val restored = OnboardingStep.ONE_STEP_DEVICE_SCAN.restored(hot)
            assertEquals(OnboardingStep.ONE_STEP_DEVICE_SCAN, restored)
            assertEquals(DeviceScanActivity::class.java, OnboardingNavigator.destination(restored))
        }
        assertEquals(MainActivity::class.java, OnboardingNavigator.destination(OnboardingStep.COMPLETED))
    }

    @Test fun `restoring a new session defaults to device scan until the overlay guide is selected explicitly`() {
        assertEquals(OnboardingStep.DEVICE_SCAN, OnboardingStep.NOT_STARTED.restored(false))
        assertEquals(OnboardingStep.DEVICE_SCAN, OnboardingStep.NOT_STARTED.restored(true))
        assertEquals(OverlayPermissionGuideActivity::class.java, OnboardingNavigator.destination(OnboardingStep.OVERLAY))
        assertEquals(OnboardingStep.DEVICE_SCAN, OnboardingStep.OVERLAY.restored(false))
        assertEquals(OnboardingStep.COMPLETED, OnboardingStep.COMPLETED.restored(false))
    }

    @Test fun `only campaign-attributed Play installs qualify for the overlay guide`() {
        val eligible = OverlayPermissionGuideGate::isNonOrganic
        assertTrue(eligible("gclid=example"))
        assertTrue(eligible("utm_source=publisher&utm_medium=paid-social"))
        assertTrue(eligible("utm_source=newsletter&utm_medium=email&utm_campaign=launch"))
        assertFalse(eligible("utm_source=google-play&utm_medium=organic"))
        assertFalse(eligible("utm_source=%28not%20set%29&utm_medium=%28not%20set%29"))
        assertFalse(eligible("utm_source=publisher"))
        assertFalse(eligible(null))
    }

    @Test fun `cold start rescans device detail and never resumes stale deletion targets`() {
        assertEquals(OnboardingStep.DEVICE_SCAN, OnboardingStep.DEVICE_DETAIL.restored(false))
        assertEquals(OnboardingStep.DEVICE_DETAIL, OnboardingStep.DEVICE_DETAIL.restored(true))
        for (hot in listOf(false, true)) {
            assertEquals(OnboardingStep.JUNK_SCAN, OnboardingStep.JUNK_RESULT.restored(hot))
            assertEquals(OnboardingStep.JUNK_SCAN, OnboardingStep.CLEANING.restored(hot))
        }
    }

    @Test fun `battery branch restores independently and completed guide remains available`() {
        assertEquals(OnboardingStep.BATTERY_SCAN, OnboardingStep.BATTERY_DETAIL.restored(false))
        assertEquals(OnboardingStep.BATTERY_CHECK, OnboardingStep.BATTERY_CHECK.restored(true))
        assertEquals(OnboardingStep.COMPLETE, OnboardingStep.COMPLETE.restored(false))
    }

    @Test fun `empty scan reports zero and selection excludes unchecked downloads`() {
        val result = FirstRunJunkResult(mutableListOf())
        assertEquals(0L, result.selectedBytes)
        val cache = FirstRunJunkItem("cache", listOf(FirstRunJunkTarget("/cache", 12, FirstRunDeleteMode.FILE)), true)
        val download = FirstRunJunkItem("download", listOf(FirstRunJunkTarget("/download", 50, FirstRunDeleteMode.FILE)), false)
        result.groups += FirstRunJunkGroup(FirstRunJunkCategory.SYSTEM_CACHE, mutableListOf(cache))
        result.groups += FirstRunJunkGroup(FirstRunJunkCategory.DOWNLOADS, mutableListOf(download))
        assertEquals(12L, result.selectedBytes)
        assertEquals(2, result.scannedItems)
        download.selected = true
        assertEquals(62L, result.selectedBytes)
        cache.selected = false
        assertEquals(50L, result.selectedBytes)
    }
}
