package com.example.macronomocon.data.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.example.macronomocon.MacronomoconApplication
import com.example.macronomocon.data.mock.MockAppContainer
import com.example.macronomocon.data.mock.MockSeed
import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.di.AppContainer
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.User
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * SRS 3.1.13 end to end: the daily ExpirationWorker reads the owner's stored pantry, posts one
 * alert naming what expires within a day, and retries on transient failures.
 */
@RunWith(RobolectricTestRunner::class)
class ExpirationWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<MacronomoconApplication>()
    private val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val owner = User("owner", "owner@example.com", "Owner")
    private val today = LocalDate.now()
    private val milk = Ingredient("milk", "Milk")
    private val rice = Ingredient("rice", "Rice")
    private val stock = listOf(
        PantryItem(milk, 1.0, "cup", today.plusDays(1), "milk-1"),
        PantryItem(rice, 500.0, "g", today.plusDays(30), "rice-1"),
        PantryItem(milk, 1.0, "cup", today.minusDays(1), "milk-old")
    )
    private val mock = MockAppContainer(MockSeed(owner, listOf(milk, rice), stock, emptyList()))

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ExpirationNotifications(app).setAccount(owner)
    }

    /** The app container is a lazy val; tests swap its delegate instead of changing production code. */
    private fun install(container: AppContainer) {
        val delegate = MacronomoconApplication::class.java.getDeclaredField("container\$delegate")
        delegate.isAccessible = true
        delegate.set(app, lazyOf(container))
    }

    private fun failingContainer(): AppContainer = object : AppContainer by mock {
        override val accounts: AccountRepository = object : AccountRepository by mock.accounts {
            override suspend fun findUser(): User? = throw IOException("Offline")
        }
    }

    private fun worker(attempt: Int = 0) = TestListenableWorkerBuilder<ExpirationWorker>(app)
        .setInputData(workDataOf(ExpirationWorker.USER_ID to owner.userId))
        .setRunAttemptCount(attempt)
        .build()

    private fun posted(): List<Notification> = shadowOf(manager).allNotifications

    @Test
    fun dailyCheckPostsOneAlertNamingOnlyStockDueWithinADay() = runTest {
        install(mock)
        assertEquals(ListenableWorker.Result.success(), worker().doWork())
        assertNotNull(manager.getNotificationChannel("pantry_expiration"))
        val text = posted().single().extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString()
        assertEquals("Milk — expires ${today.plusDays(1)}", text)
    }

    @Test
    fun secondRunOnTheSameDayDoesNotAlertAgain() = runTest {
        install(mock)
        worker().doWork()
        manager.cancelAll()
        assertEquals(ListenableWorker.Result.success(), worker().doWork())
        assertTrue(posted().isEmpty())
    }

    @Test
    fun disabledRemindersPostNothing() = runTest {
        install(mock)
        val stored = mock.accounts.findUser()!!
        mock.accounts.saveUser(
            stored.copy(preferences = stored.preferences.copy(notificationsEnabled = false))
        )
        assertEquals(ListenableWorker.Result.success(), worker().doWork())
        assertTrue(posted().isEmpty())
    }

    @Test
    fun transientFailureRetriesThenGivesUpAfterThreeAttempts() = runTest {
        install(failingContainer())
        assertEquals(ListenableWorker.Result.retry(), worker(attempt = 0).doWork())
        assertEquals(ListenableWorker.Result.retry(), worker(attempt = 2).doWork())
        assertEquals(ListenableWorker.Result.failure(), worker(attempt = 3).doWork())
        assertTrue(posted().isEmpty())
    }

    @Test
    fun workerDoesNothingWhenAuthIsNotConfigured() = runTest {
        install(object : AppContainer by mock {
            override val authConfigured = false
        })
        assertEquals(ListenableWorker.Result.success(), worker().doWork())
        assertTrue(posted().isEmpty())
    }
}
