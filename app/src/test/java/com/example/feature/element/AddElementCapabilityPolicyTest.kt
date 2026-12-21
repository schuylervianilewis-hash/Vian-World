package com.example.feature.element

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddElementCapabilityPolicyTest {
    @Test
    fun appsGridHidesBothWidgetChoicesByDestinationPolicy() {
        val capabilities = AddElementCapabilityPolicy.resolve(
            isLauncherHomePicker = false,
            isFloatingTriggerSelection = false,
            isHandleGestureSelection = false,
            isFolderDestination = false,
            isHybridGrid = false
        )

        assertEquals(AddElementDestination.APPS_GRID, capabilities.destination)
        assertFalse(capabilities.showFullSizeWidget)
        assertFalse(capabilities.showPopupWidget)
        assertTrue(capabilities.showFolder)
    }

    @Test
    fun hybridGridKeepsItsSupportedWidgetAndFolderChoices() {
        val capabilities = AddElementCapabilityPolicy.resolve(
            false, false, false, false, true
        )

        assertEquals(AddElementDestination.HYBRID_GRID, capabilities.destination)
        assertTrue(capabilities.showFullSizeWidget)
        assertTrue(capabilities.showPopupWidget)
        assertTrue(capabilities.showFolder)
    }

    @Test
    fun folderOnlyOffersTypesSupportedByFolderPopup() {
        val capabilities = AddElementCapabilityPolicy.resolve(
            false, false, false, true, false
        )

        assertEquals(AddElementDestination.FOLDER, capabilities.destination)
        assertFalse(capabilities.showFullSizeWidget)
        assertFalse(capabilities.showPopupWidget)
        assertFalse(capabilities.showFolder)
        assertFalse(capabilities.showFloatingTrigger)
        assertFalse(capabilities.showQuickCalls)
    }

    @Test
    fun launcherHomeKeepsItsExistingWidgetAndFolderChoices() {
        val capabilities = AddElementCapabilityPolicy.resolve(
            true, false, false, false, false
        )

        assertEquals(AddElementDestination.LAUNCHER_HOME, capabilities.destination)
        assertTrue(capabilities.showFullSizeWidget)
        assertTrue(capabilities.showPopupWidget)
        assertTrue(capabilities.showFolder)
    }

    @Test
    fun floatingTriggerRemainsSingleItemAssociation() {
        val capabilities = AddElementCapabilityPolicy.resolve(
            false, true, false, false, true
        )

        assertEquals(AddElementDestination.FLOATING_TRIGGER, capabilities.destination)
        assertFalse(capabilities.showFullSizeWidget)
        assertFalse(capabilities.showPopupWidget)
        assertFalse(capabilities.showFolder)
        assertFalse(capabilities.showFloatingTrigger)
    }

    @Test
    fun successfulChildSelectionRetainsOrdinaryMultiAddSubpageOnly() {
        assertTrue(shouldReopenAddElementChildPicker(true, false, 200))
        assertTrue(shouldReopenAddElementChildPicker(false, true, 200))
        assertFalse(shouldReopenAddElementChildPicker(false, false, 200))
        assertFalse(shouldReopenAddElementChildPicker(true, false, 700))
        assertFalse(shouldReopenAddElementChildPicker(true, true, 200, isLauncherHomePicker = true))
        assertFalse(shouldReopenAddElementChildPicker(true, true, 200, isFloatingTriggerSelection = true))
        assertFalse(shouldReopenAddElementChildPicker(true, true, 200, isHandleGestureSelection = true))
    }
    
    @Test
    fun privacySecurityPickerIsAvailableForHandleGesturesButNotFloatingTrigger() {
        assertTrue(shouldShowPrivacySecurityPicker(isFloatingTriggerSelection = false))
        assertFalse(shouldShowPrivacySecurityPicker(isFloatingTriggerSelection = true))
    }
}
