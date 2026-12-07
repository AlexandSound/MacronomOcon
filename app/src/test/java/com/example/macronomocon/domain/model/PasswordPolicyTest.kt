package com.example.macronomocon.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Basis path testing for PasswordPolicy.isValid (SRS 3.1.1 Create account).
 *
 * Flow graph nodes (line numbers in PasswordPolicy.kt; && short-circuits):
 *   4  length >= 8
 *   5  has lowercase
 *   6  has uppercase
 *   7  has digit
 *   8  has symbol
 *   F  return false
 *   T  return true
 * Cyclomatic complexity V(G) = 5 decision nodes + 1 = 6
 *
 * Independent paths:
 *   P1: 4 -> F
 *   P2: 4 -> 5 -> F
 *   P3: 4 -> 5 -> 6 -> F
 *   P4: 4 -> 5 -> 6 -> 7 -> F
 *   P5: 4 -> 5 -> 6 -> 7 -> 8 -> F
 *   P6: 4 -> 5 -> 6 -> 7 -> 8 -> T
 */
class PasswordPolicyTest {
    @Test
    fun p1_tooShort() = assertFalse(PasswordPolicy.isValid("Pa1!"))

    @Test
    fun p2_noLowercase() = assertFalse(PasswordPolicy.isValid("PASSWORD1!"))

    @Test
    fun p3_noUppercase() = assertFalse(PasswordPolicy.isValid("password1!"))

    @Test
    fun p4_noDigit() = assertFalse(PasswordPolicy.isValid("Password!!"))

    @Test
    fun p5_noSymbol() = assertFalse(PasswordPolicy.isValid("Password12"))

    @Test
    fun p6_valid() = assertTrue(PasswordPolicy.isValid("Password1!"))
}
