package com.example.macronomocon.domain.model

import org.junit.Assert.*
import org.junit.Test

class PasswordPolicyTest {
    @Test
    fun requiresLengthLowercaseUppercaseNumberAndSymbol() {
        listOf(
            "short1!",
            "password1",
            "password!",
            "12345678!",
            "password1 ",
            "password1!",
            "PASSWORD1!"
        ).forEach { assertFalse(PasswordPolicy.isValid(it)) }
        assertTrue(PasswordPolicy.isValid("Password1!"))
    }
}
