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
import com.example.macronomocon.domain.model.UserPreferences
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ExpirationNotificationsTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val notifications = ExpirationNotifications(app)
    private val today = LocalDate.of(2026, 11, 29)
    private val owner = User("owner", "owner@example.com", "Owner")
    private val milk = item("milk", "Milk")
    private val eggs = item("eggs", "Eggs")

    private fun item(id: String, name: String) =
        PantryItem(Ingredient(id, name), 1.0, "piece", today.plusDays(1), "$id-item")

    private fun posted(): List<Notification> = shadowOf(manager).allNotifications

    private fun postedText(): String =
        posted().single().extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.createChannel()
        notifications.setAccount(owner)
    }

    @Test
    fun deliversOneSummaryNamingEveryDueItem() {
        notifications.deliver("owner", listOf(milk, eggs), today)
        val text = postedText()
        assertTrue("Milk" in text && "Eggs" in text)
    }

    @Test
    fun sameItemsAreNotAlertedAgainOnTheSameDay() {
        notifications.deliver("owner", listOf(milk), today)
        manager.cancelAll()
        // A retry or app restart re-runs the check with the same due items.
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun newDueItemOrNewDayAlertsAgain() {
        notifications.deliver("owner", listOf(milk), today)
        manager.cancelAll()
        notifications.deliver("owner", listOf(milk, eggs), today)
        assertTrue("Eggs" in postedText())
        manager.cancelAll()
        notifications.deliver("owner", listOf(milk), today.plusDays(1))
        assertEquals(1, posted().size)
    }

    @Test
    fun deniedPermissionPostsNothingAndDoesNotMarkItemsSent() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.deliver("owner", listOf(milk), today)
        assertEquals(1, posted().size)
    }

    @Test
    fun notificationsBlockedInSystemSettingsPostNothing() {
        shadowOf(manager).setNotificationsEnabled(false)
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun noDueItemsClearsAnExistingAlert() {
        notifications.deliver("owner", listOf(milk), today)
        notifications.deliver("owner", emptyList(), today)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun signOutAccountSwitchOrDisablingClearsTheAlertAndStopsDelivery() {
        notifications.deliver("owner", listOf(milk), today)
        notifications.setAccount(User("other", "other@example.com", "Other"))
        assertTrue(posted().isEmpty())
        assertFalse(notifications.isActive("owner"))
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())

        notifications.setAccount(owner)
        notifications.setAccount(null)
        assertFalse(notifications.isActive("owner"))

        notifications.setAccount(
            owner.copy(preferences = UserPreferences(notificationsEnabled = false))
        )
        assertFalse(notifications.isActive("owner"))
    }

    @Test
    fun switchingBackStartsAFreshLedger() {
        notifications.deliver("owner", listOf(milk), today)
        notifications.setAccount(User("other", "other@example.com", "Other"))
        notifications.setAccount(owner)
        notifications.deliver("owner", listOf(milk), today)
        assertEquals(1, posted().size)
    }

    @Test
    fun permissionIsRequestedAtMostOncePerAccountEvenAfterSignOut() {
        assertTrue(notifications.mayRequestPermission("owner"))
        assertFalse(notifications.mayRequestPermission("owner"))
        notifications.setAccount(null)
        assertFalse(notifications.mayRequestPermission("owner"))
        assertTrue(notifications.mayRequestPermission("other"))
    }
}
