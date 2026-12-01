package com.example.macronomocon.data.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.macronomocon.MainActivity
import com.example.macronomocon.R
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.User
import java.time.LocalDate

/** A single summary notification and a per-account/day ledger prevent duplicate alerts on retries. */
class ExpirationNotifications(private val context: Context) {
    private val preferences = context.getSharedPreferences("pantry_reminders", Context.MODE_PRIVATE)
    private val manager = NotificationManagerCompat.from(context)

    fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.expiry_channel),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        }
    }

    fun setAccount(user: User?) = synchronized(lock) {
        val active = user?.takeIf { it.preferences.notificationsEnabled }?.userId
        if (preferences.getString(OWNER, null) != active) {
            manager.cancel(NOTIFICATION_ID)
            preferences.edit().clear().putString(OWNER, active).apply()
        }
    }

    fun isActive(userId: String): Boolean = preferences.getString(OWNER, null) == userId

    fun mayRequestPermission(userId: String): Boolean = synchronized(lock) {
        val key = "permission_requested_$userId"
        // Separate storage: sign-out must not reset whether a runtime prompt has been shown.
        val prompts = context.getSharedPreferences("notification_prompts", Context.MODE_PRIVATE)
        if (prompts.getBoolean(key, false)) {
            false
        } else {
            prompts.edit().putBoolean(key, true).apply()
            true
        }
    }

    fun deliver(userId: String, items: List<PantryItem>, today: LocalDate) = synchronized(lock) {
        if (!isActive(userId)) return@synchronized
        if (items.isEmpty()) {
            manager.cancel(NOTIFICATION_ID)
            return@synchronized
        }
        if (!manager.areNotificationsEnabled() ||
            (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) !=
                    PackageManager.PERMISSION_GRANTED
                )
        ) {
            return@synchronized
        }
        val date = today.toString()
        val sent = if (preferences.getString(DAY, null) == date) {
            preferences.getStringSet(SENT, emptySet()).orEmpty()
        } else {
            emptySet()
        }
        fun key(item: PantryItem) = "${item.pantryItemId}:${item.expirationDate}"
        if (items.all { key(it) in sent }) return@synchronized
        val lines = items.map {
            context.getString(
                R.string.expiry_notification_item,
                it.ingredient.name,
                it.expirationDate
            )
        }
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_pantry)
            .setContentTitle(context.getString(R.string.expiry_notification_title))
            .setContentText(lines.joinToString(", "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
            preferences.edit().putString(DAY, date)
                .putStringSet(SENT, sent + items.map(::key)).apply()
        } catch (_: SecurityException) {
            // Permission may have been revoked after the check. Do not mark anything delivered.
        }
    }

    companion object {
        private val lock = Any()
        private const val CHANNEL = "pantry_expiration"
        private const val NOTIFICATION_ID = 13013
        private const val OWNER = "owner"
        private const val DAY = "day"
        private const val SENT = "sent"
    }
}
