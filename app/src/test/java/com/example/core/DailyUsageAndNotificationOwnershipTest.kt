package com.example.core

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.R
import eu.faircode.netguard.ShieldNotificationFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DailyUsageAndNotificationOwnershipTest {

    private lateinit var context: Context

    @Before
    fun resetPreferences() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("DailyDataUsagePrefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("sidebar_shield_notification_state", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun correctionSnapshotUpdatesTheReceivingProcessPreferenceState() {
        val snapshot = DailyDataUsageHelper.DailyCorrectionInfo(
            isActive = true,
            offsetBytes = -4096L,
            dateKey = DailyDataUsageHelper.getTodayDateKey(),
            desiredValue = 512.0,
            desiredUnit = "MB"
        )

        assertTrue(DailyDataUsageHelper.applyCorrectionSnapshot(context, snapshot))
        assertEquals(snapshot, DailyDataUsageHelper.getCorrectionInfo(context))

        assertTrue(DailyDataUsageHelper.applyCorrectionSnapshot(context, null))
        assertNull(DailyDataUsageHelper.getCorrectionInfo(context))
    }

    @Test
    fun sidebarAndVpnForegroundServicesShareOneNotificationId() {
        assertEquals(
            "The two foreground services must update one notification record",
            ShieldNotificationFactory.NOTIFICATION_ID,
            ShieldNotificationFactory.VPN_FOREGROUND_NOTIFICATION_ID
        )
    }

    @Test
    fun wireGuardFailureKeepsTheLiveSpeedRowInTheSingleNotification() {
        val sidebarNotification = ShieldNotificationFactory.buildSidebarNotification(
            context,
            R.drawable.ic_speed,
            "Data: 900 MiB • 5m",
            "Down: 2 MB/s   Up: 1 MB/s",
            true
        )

        val notification = ShieldNotificationFactory.buildWireGuardUnavailableNotification(
            context,
            "endpoint unavailable"
        )
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        val body = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

        assertEquals("Data: 900 MiB • 5m", title)
        assertEquals("Down: 2 MB/s   Up: 1 MB/s", body)
        assertNull(notification.group)
        assertEquals(sidebarNotification.extras.getCharSequence(Notification.EXTRA_TITLE), notification.extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    @Test
    fun vpnOnlyNotificationRemainsWhenHandleServiceStops() {
        ShieldNotificationFactory.buildSidebarNotification(
            context, R.drawable.ic_speed, "Data: 12 MiB • 2m", "Down: 1 MB/s   Up: 0 MB/s", true
        )
        ShieldNotificationFactory.buildVpnNotification(
            context, R.drawable.ic_shield_check, "Shield protection active", "Internet protection is running"
        )
        ShieldNotificationFactory.setHandleServiceActive(context, false)

        val notification = ShieldNotificationFactory.buildCurrentNotification(
            context, R.drawable.ic_speed, "Handles Active", "Listening for edge gestures"
        )
        assertEquals(
            "Shield protection active",
            notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        )
    }

    @Test
    fun wireGuardFailureNotificationDoesNotBorrowSidebarDynamicSpeedContent() {
        val sidebarNotification = ShieldNotificationFactory.buildSidebarNotification(
            context,
            R.drawable.ic_speed,
            "Data: 900 MiB • 5m",
            "Down: 2 MB/s   Up: 1 MB/s",
            true
        )

        val notification = ShieldNotificationFactory.buildWireGuardUnavailableNotification(
            context,
            "endpoint unavailable"
        )
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        val body = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

        assertEquals("Shield protection limited", title)
        assertNotEquals(sidebarNotification.group, notification.group)
        assertTrue(body.contains("WireGuard unavailable"))
        assertTrue(body.contains("endpoint unavailable"))
        assertFalse(body.contains("Data: 900 MiB"))
        assertFalse(body.contains("Down: 2 MB/s"))
    }
}
