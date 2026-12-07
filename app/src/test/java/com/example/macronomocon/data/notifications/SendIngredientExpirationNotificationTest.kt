package com.example.macronomocon.data.notifications

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.macronomocon.BuildConfig
import com.example.macronomocon.MainActivity
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.User
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** SRS 3.1.13 Send Ingredient Expiration Notification: channel, content and duplicate rules. */
@RunWith(RobolectricTestRunner::class)
class SendIngredientExpirationNotificationTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val notifications = ExpirationNotifications(app)
    private val today = LocalDate.of(2026, 12, 6)
    private val owner = User("owner", "owner@example.com", "Owner")
    private val milk =
        PantryItem(Ingredient("milk", "Milk"), 1.0, "cup", today.plusDays(1), "milk-1")
    private val eggs = PantryItem(Ingredient("eggs", "Eggs"), 6.0, "piece", today, "eggs-1")

    private fun posted(): List<Notification> = shadowOf(manager).allNotifications

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifications.createChannel()
        notifications.setAccount(owner)
    }

    @Test
    fun channelIsRegisteredWithDefaultImportance() {
        val registered = manager.getNotificationChannel("pantry_expiration")
        assertNotNull(registered)
        assertEquals("Pantry expiration reminders", registered.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, registered.importance)
    }

    @Test
    fun notificationIsPrivateOpensTheAppAndClearsWhenTapped() {
        notifications.deliver("owner", listOf(milk), today)
        val notification = posted().single()
        assertEquals("pantry_expiration", notification.channelId)
        assertEquals(
            "Use these ingredients soon",
            notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        )
        assertEquals(
            "Milk — expires ${milk.expirationDate}",
            notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        )
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, notification.visibility)
        assertTrue(notification.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertTrue(notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        val intent = shadowOf(notification.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
    }

    @Test
    fun laterDeliveryReplacesTheAlertInsteadOfStacking() {
        notifications.deliver("owner", listOf(milk), today)
        notifications.deliver("owner", listOf(milk, eggs), today)
        val text = posted().single().extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        assertTrue("Milk" in text && "Eggs" in text)
    }

    @Test
    fun resyncingTheSameOwnerKeepsTheLedgerSoNothingIsRepeated() {
        notifications.deliver("owner", listOf(milk), today)
        manager.cancelAll()
        // Every preference save calls synchronize, which calls setAccount again.
        notifications.setAccount(owner)
        notifications.deliver("owner", listOf(milk), today)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun changedExpirationDateOnTheSameItemAlertsAgain() {
        notifications.deliver("owner", listOf(milk), today)
        manager.cancelAll()
        notifications.deliver("owner", listOf(milk.copy(expirationDate = today)), today)
        assertEquals(1, posted().size)
    }

    @Test
    fun userThatWasNeverRegisteredGetsNothing() {
        notifications.deliver("stranger", listOf(milk), today)
        assertTrue(posted().isEmpty())
    }

    @Test
    fun workerDoesNothingWhenAuthIsNotConfigured() = runTest {
        // Only meaningful in builds without a Supabase key, such as CI and fresh clones.
        assumeTrue(BuildConfig.SUPABASE_PUBLISHABLE_KEY.isBlank())
        val worker = TestListenableWorkerBuilder<ExpirationWorker>(app)
            .setInputData(workDataOf(ExpirationWorker.USER_ID to "owner"))
            .build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        assertTrue(posted().isEmpty())
    }
}
