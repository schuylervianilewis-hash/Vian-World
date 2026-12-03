package com.example.feature.sidebar

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test

class EditNavigationTest {

    @Test
    fun removesFlagsThatCouldEscapeTheCallerOrReturnTask() {
        val taskFlags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TASK or
            Intent.FLAG_ACTIVITY_TASK_ON_HOME or
            Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
            Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
            Intent.FLAG_ACTIVITY_CLEAR_WHEN_TASK_RESET or
            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
        val retainedFlag = Intent.FLAG_ACTIVITY_NO_ANIMATION

        assertEquals(
            retainedFlag,
            EditNavigation.normalizeTargetFlags(taskFlags or retainedFlag)
        )
    }

    @Test
    fun preservesNonTaskFlagsWhenNormalizingTarget() {
        val flags = Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        assertEquals(flags, EditNavigation.normalizeTargetFlags(flags))
    }
}
