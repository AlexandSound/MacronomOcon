package com.example.macronomocon.data.notifications

import com.example.macronomocon.data.repository.AccountRepository
import com.example.macronomocon.domain.model.PantryItem
import java.time.LocalDate

/** Reads fresh persisted data; never uses the foreground ViewModel's inventory. */
class ExpirationReminderCheck(private val accounts: AccountRepository) {
    suspend fun dueItems(userId: String, today: LocalDate): List<PantryItem> {
        val user = accounts.findUser() ?: return emptyList()
        if (user.userId != userId || !user.preferences.notificationsEnabled) return emptyList()
        return user.pantry.getExpiringWithin(1, today).filter { it.quantity > 0 }
    }
}
