package com.example.macronomocon.data.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.User
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowNotificationManager

/**
 * Basis path testing for ExpirationNotifications.deliver (SRS 3.1.13 Send Ingredient
 * Expiration Notification), the step that turns the due-soon items into one summary alert.
 *
 * Flow graph nodes (line numbers in ExpirationNotifications.kt; || and && short-circuit,
 * so each operand on lines 65-72 is its own decision):
 *   60   user is not the active reminder owner      true -> R, false -> 61
 *   61   items is empty                             true -> C, false -> 65
 *   65   notifications disabled in system settings  true -> R, false -> 67
 *   67   SDK_INT >= TIRAMISU                        false -> 77, true -> 68
 *   68   POST_NOTIFICATIONS not granted (68-72)     true -> R, false -> 77
 *   77   date = today
 *   78   ledger DAY == today                        true -> 79, false -> 81
 *   79   sent = today's ledger
 *   81   sent = empty (new day)
 *   84   every item already in sent                 true -> R, false -> 85
 *   85   build lines, intent and notification (85-109)
 *   110  try: notify and record items in the ledger (111-113)
 *   114  catch SecurityException                    thrown -> E (ledger untouched)
 *   R    return (nothing posted)
 *   C    cancel the existing alert and return (62-63)
 *   E    end (117)
 * Cyclomatic complexity V(G) = 8 decision nodes + 1 = 9
 *
 * Independent paths:
 *   P1: 60 -> R                                                          -> p1_inactiveUser
 *   P2: 60 -> 61 -> C                                                    -> p2_noDueItems
 *   P3: 60 -> 61 -> 65 -> R                                -> p3_systemNotificationsDisabled
 *   P4: 60 -> 61 -> 65 -> 67 -> 77 -> 78 -> 81 -> 84 -> 85 -> 110 -> E
 *                                                       -> p4_preTiramisuSkipsPermissionCheck
 *   P5: 60 -> 61 -> 65 -> 67 -> 68 -> R                              -> p5_permissionDenied
 *   P6: 60 -> 61 -> 65 -> 67 -> 68 -> 77 -> 78 -> 81 -> 84 -> 85 -> 110 -> E
 *                                                                -> p6_firstAlertOfTheDay
 *   P7: 60 -> 61 -> 65 -> 67 -> 68 -> 77 -> 78 -> 79 -> 84 -> R
 *                                                         -> p7_allItemsAlreadyAlertedToday
 *   P8: 60 -> 61 -> 65 -> 67 -> 68 -> 77 -> 78 -> 79 -> 84 -> 85 -> 110 -> E
 *                                                            -> p8_newItemSameDayAlertsAgain
 *   P9: 60 -> 61 -> 65 -> 67 -> 68 -> 77 -> 78 -> 81 -> 84 -> 85 -> 110 -> 114 -> E
 *                                                -> p9_securityExceptionDoesNotMarkItemsSent
 */
@RunWith(RobolectricTestRunner::class)
class ExpirationNotificationsDeliverBasisPathTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val notifications = ExpirationNotifications(app)
    private val ledger = app.getSharedPreferences("pantry_reminders", Context.MODE_PRIVATE)
    private val today = LocalDate.of(2026, 12, 6)
    private val owner = User("owner", "owner@example.com", "Owner")
    private val milk = item("milk", "Milk")
    private val eggs = item("eggs", "Eggs")

    private fun item(id: String, name: String) =
        PantryItem(Ingredient(id, name), 1.0, "piece", today.plusDays(1), "$id-item")

    private fun posted(): List<Notification> = shadowOf(manager).allNotifications

    private fun sent(): Set<String>? = ledger.getStringSet("sent", null)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.createChannel()
        notifications.setAccount(owner)
    }

    @Test
    fun p1_inactiveUser() {
        notifications.deliver("stranger", listOf(milk), today)
        assertTrue(posted().isEmpty())
        assertNull(sent())
    }

    @Test
    fun p2_noDueItems() {
        notifications.deliver("owner", listOf(milk), today)
        assertEquals(1, posted().size)
        notifications.deliver("owner", emptyList(), today)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun p3_systemNotificationsDisabled() {
        shadowOf(manager).setNotificationsEnabled(false)
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
        assertNull(sent())
    }

    @Test
    @Config(sdk = [32])
    fun p4_preTiramisuSkipsPermissionCheck() {
        // Below API 33 there is no POST_NOTIFICATIONS runtime permission to check.
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.deliver("owner", listOf(milk), today)
        assertEquals(1, posted().size)
        assertEquals(setOf("milk-item:${milk.expirationDate}"), sent())
    }

    @Test
    @Config(sdk = [35])
    fun p5_permissionDenied() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
        assertNull(sent())
    }

    @Test
    @Config(sdk = [35])
    fun p6_firstAlertOfTheDay() {
        notifications.deliver("owner", listOf(milk), today)
        assertEquals(1, posted().size)
        assertEquals(today.toString(), ledger.getString("day", null))
        assertEquals(setOf("milk-item:${milk.expirationDate}"), sent())
    }

    @Test
    @Config(sdk = [35])
    fun p7_allItemsAlreadyAlertedToday() {
        notifications.deliver("owner", listOf(milk), today)
        manager.cancelAll()
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
    }

    @Test
    @Config(sdk = [35])
    fun p8_newItemSameDayAlertsAgain() {
        notifications.deliver("owner", listOf(milk), today)
        manager.cancelAll()
        notifications.deliver("owner", listOf(milk, eggs), today)
        val text = posted().single().extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        assertTrue("Milk" in text && "Eggs" in text)
        assertEquals(
            setOf("milk-item:${milk.expirationDate}", "eggs-item:${eggs.expirationDate}"),
            sent()
        )
    }

    @Test
    @Config(sdk = [35], shadows = [ThrowingNotificationManager::class])
    fun p9_securityExceptionDoesNotMarkItemsSent() {
        // Permission revoked between the check and notify(): nothing is recorded as delivered.
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
        assertNull(sent())
        assertNull(ledger.getString("day", null))
    }

    /** Simulates the platform rejecting notify() after the permission check passed. */
    @Implements(NotificationManager::class)
    class ThrowingNotificationManager : ShadowNotificationManager() {
        @Implementation
        override fun notify(tag: String?, id: Int, notification: Notification): Unit =
            throw SecurityException("POST_NOTIFICATIONS revoked")
    }
}
