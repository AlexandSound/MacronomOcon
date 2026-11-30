package com.example.macronomocon.data.notifications

import com.example.macronomocon.data.mock.MockAppContainer
import com.example.macronomocon.data.mock.MockSeed
import com.example.macronomocon.domain.model.Ingredient
import com.example.macronomocon.domain.model.PantryItem
import com.example.macronomocon.domain.model.User
import com.example.macronomocon.domain.model.UserPreferences
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ExpirationReminderCheckTest {
    private val today = LocalDate.of(2026, 11, 29)
    private val rice = Ingredient("rice", "Rice")
    private fun stock(id: String, days: Long, amount: Double = 1.0) =
        PantryItem(rice, amount, "g", today.plusDays(days), id)

    private fun container() = MockAppContainer(
        MockSeed(
            User("owner", "", ""),
            listOf(rice),
            listOf(
                stock("old", -1),
                stock("today", 0),
                stock("tomorrow", 1),
                stock("later", 2),
                stock("empty", 1, 0.0)
            ),
            emptyList()
        )
    )

    @Test
    fun onlyPositiveStockExpiringTodayOrTomorrowIsDue() = runTest {
        val checker = ExpirationReminderCheck(container().accounts)
        assertEquals(
            listOf("today", "tomorrow"),
            checker.dueItems("owner", today).map {
                it.pantryItemId
            }
        )
    }

    @Test
    fun disabledRemindersAndDifferentOrSignedOutAccountProduceNoAlert() = runTest {
        val accounts = container().accounts
        val checker = ExpirationReminderCheck(accounts)
        assertTrue(checker.dueItems("previous-owner", today).isEmpty())
        accounts.savePreferences(UserPreferences(notificationsEnabled = false))
        assertTrue(checker.dueItems("owner", today).isEmpty())
        accounts.signOut()
        assertTrue(checker.dueItems("owner", today).isEmpty())
    }
}
