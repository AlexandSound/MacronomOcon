package com.example.macronomocon.data.notifications

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PantryReminderWorkTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val owner = User("owner", "owner@example.com", "Owner")

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setMinimumLoggingLevel(Log.DEBUG)
                .setExecutor(SynchronousExecutor())
                .build()
        )
    }

    private fun scheduled(): List<WorkInfo> = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(WorkManagerPantryReminders.WORK_NAME).get()

    private fun active() = scheduled().filter { !it.state.isFinished }

    @Test
    fun signedInUserGetsOneDailyJobThatNeedsNetwork() {
        val reminders = WorkManagerPantryReminders(context)
        reminders.synchronize(owner)
        // Login, preference saves and app restarts all resynchronize; there must still be one job.
        reminders.synchronize(owner)
        val job = active().single()
        assertEquals(WorkInfo.State.ENQUEUED, job.state)
        assertEquals(NetworkType.CONNECTED, job.constraints.requiredNetworkType)
        assertEquals(TimeUnit.DAYS.toMillis(1), job.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun disablingRemindersOrSigningOutCancelsTheJob() {
        val reminders = WorkManagerPantryReminders(context)
        reminders.synchronize(owner)
        reminders.synchronize(
            owner.copy(preferences = UserPreferences(notificationsEnabled = false))
        )
        assertTrue(active().isEmpty())

        reminders.synchronize(owner)
        reminders.synchronize(null)
        assertTrue(active().isEmpty())
    }

    @Test
    fun switchingAccountsLeavesOnlyTheNewOwnersJobAndDelivery() {
        val reminders = WorkManagerPantryReminders(context)
        reminders.synchronize(owner)
        reminders.synchronize(User("other", "other@example.com", "Other"))
        assertEquals(1, active().size)
        val notifications = ExpirationNotifications(context)
        assertTrue(notifications.isActive("other"))
        assertFalse(notifications.isActive("owner"))
    }

    private fun worker(context: Context, userId: String?) =
        TestListenableWorkerBuilder<ExpirationWorker>(context)
            .setInputData(
                userId?.let {
                    workDataOf(ExpirationWorker.USER_ID to it)
                } ?: workDataOf()
            )
            .build()

    @Test
    fun workerWithoutAnAccountFails() = runTest {
        assertEquals(ListenableWorker.Result.failure(), worker(context, null).doWork())
    }

    @Test
    fun jobLeftOverFromAPreviousAccountDoesNothing() = runTest {
        // The signed-in account changed after this job was scheduled.
        ExpirationNotifications(context).setAccount(User("other", "other@example.com", "Other"))
        assertEquals(ListenableWorker.Result.success(), worker(context, "owner").doWork())
    }
}
