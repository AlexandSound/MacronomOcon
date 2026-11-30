package com.example.macronomocon.domain.model

object PasswordPolicy {
    fun isValid(password: String): Boolean = password.length >= 8 &&
        password.any { it in 'a'..'z' } &&
        password.any { it in 'A'..'Z' } &&
        password.any { it in '0'..'9' } &&
        password.any { it in "!@#$%^&*()_+-=[]{};':\"|<>?,./`~" }
}
