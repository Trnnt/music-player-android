package com.example

import com.example.data.OnboardingStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingStoreTest {

    @Test
    fun freshInstall_showsOnboarding() {
        assertTrue(OnboardingStore.shouldShow(seenVersion = 0, currentVersion = 1))
    }

    @Test
    fun seenCurrentVersion_hidesOnboarding() {
        assertFalse(OnboardingStore.shouldShow(seenVersion = 1, currentVersion = 1))
    }

    @Test
    fun seenNewerVersion_hidesOnboarding() {
        assertFalse(OnboardingStore.shouldShow(seenVersion = 2, currentVersion = 1))
    }

    @Test
    fun versionBump_reshowsOnce() {
        assertTrue(OnboardingStore.shouldShow(seenVersion = 1, currentVersion = 2))
    }

    @Test
    fun nextPage_advancesAndClampsAtLast() {
        assertEquals(1, OnboardingStore.nextPage(page = 0, pageCount = 4))
        assertEquals(3, OnboardingStore.nextPage(page = 2, pageCount = 4))
        assertEquals(3, OnboardingStore.nextPage(page = 3, pageCount = 4))
    }

    @Test
    fun isLastPage_onlyOnFinalPage() {
        assertFalse(OnboardingStore.isLastPage(page = 0, pageCount = 4))
        assertFalse(OnboardingStore.isLastPage(page = 2, pageCount = 4))
        assertTrue(OnboardingStore.isLastPage(page = 3, pageCount = 4))
    }

    @Test
    fun emptyPages_neverCrash() {
        assertEquals(0, OnboardingStore.nextPage(page = 0, pageCount = 0))
        assertTrue(OnboardingStore.isLastPage(page = 0, pageCount = 0))
    }
}
