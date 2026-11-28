package com.example.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTrackerHelperCandidateTest {

    @Test
    fun includesAppsThatAreNotForceStopped() {
        assertTrue(AppTrackerHelper.shouldIncludeForceStopCandidate("com.example.active", "com.example.vian", emptySet(), { false }))
    }

    @Test
    fun excludesAppsAlreadyMarkedForceStopped() {
        assertFalse(AppTrackerHelper.shouldIncludeForceStopCandidate("com.example.stopped", "com.example.vian", emptySet(), { true }))
    }

    @Test
    fun excludesVianWorldAndUserWhitelistedPackages() {
        val excluded = setOf("com.example.user-excluded")
        assertFalse(AppTrackerHelper.shouldIncludeForceStopCandidate("com.example.vian", "com.example.vian", excluded, { false }))
        assertFalse(AppTrackerHelper.shouldIncludeForceStopCandidate("com.example.user-excluded", "com.example.vian", excluded, { false }))
    }

    @Test
    fun doesNotApplySpecialExclusionsToSystemAppsOrLaunchers() {
        assertTrue(AppTrackerHelper.shouldIncludeForceStopCandidate("com.android.launcher3", "com.example.vian", emptySet(), { false }))
        assertTrue(AppTrackerHelper.shouldIncludeForceStopCandidate("com.android.settings", "com.example.vian", emptySet(), { false }))
    }

    @Test
    fun rejectsBlankPackageNames() {
        assertFalse(AppTrackerHelper.shouldIncludeForceStopCandidate(" ", "com.example.vian", emptySet(), { false }))
    }
    @Test
    fun doesNotReadStoppedStateForSelfOrExcludedPackages() {
        var stoppedStateRead = false
        val included = AppTrackerHelper.shouldIncludeForceStopCandidate(
            packageName = "com.example.user-excluded",
            ownPackageName = "com.example.vian",
            excludedPackages = setOf("com.example.user-excluded"),
            isStopped = {
                stoppedStateRead = true
                false
            }
        )
        assertFalse(included)
        assertFalse(stoppedStateRead)
    }

}
