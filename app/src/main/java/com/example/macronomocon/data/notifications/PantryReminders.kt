package com.example.macronomocon.data.notifications

import com.example.macronomocon.domain.model.User

/** Scheduling is an infrastructure concern, separate from User's pantry operations. */
fun interface PantryReminders {
    fun synchronize(user: User?)

    companion object {
        val NONE = PantryReminders { }
    }
}
