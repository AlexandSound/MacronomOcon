package com.example.macronomocon.data.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.macronomocon.MacronomoconApplication
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

class ExpirationWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val userId = inputData.getString(USER_ID) ?: return Result.failure()
        val notifications = ExpirationNotifications(applicationContext)
        if (!notifications.isActive(userId)) return Result.success()
        val app = applicationContext as MacronomoconApplication
        if (!app.container.authConfigured) return Result.success()
        return try {
            val today = LocalDate.now()
            val items = ExpirationReminderCheck(app.container.accounts).dueItems(userId, today)
            notifications.createChannel()
            notifications.deliver(userId, items, today)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val USER_ID = "user_id"
        private const val MAX_RETRIES = 3
    }
}
