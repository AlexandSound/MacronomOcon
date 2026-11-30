package com.example.macronomocon.data.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.macronomocon.domain.model.User
import java.util.concurrent.TimeUnit

class WorkManagerPantryReminders(context: Context) : PantryReminders {
    private val work = WorkManager.getInstance(context)
    private val notifications = ExpirationNotifications(context)

    override fun synchronize(user: User?) {
        notifications.createChannel()
        notifications.setAccount(user)
        if (user == null || !user.preferences.notificationsEnabled) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ExpirationWorker>(1, TimeUnit.DAYS)
            .setInputData(workDataOf(ExpirationWorker.USER_ID to user.userId))
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .build()
        work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    companion object {
        const val WORK_NAME = "pantry-expiration-daily"
    }
}
