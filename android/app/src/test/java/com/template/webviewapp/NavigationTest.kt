package com.template.webviewapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTest {
    @Test
    fun googleSignInRequiresExactHttpsHost() {
        assertTrue(isGoogleSignIn("https", "accounts.google.com"))
        assertTrue(isGoogleSignIn("HTTPS", "ACCOUNTS.GOOGLE.COM"))
        assertFalse(isGoogleSignIn("http", "accounts.google.com"))
        assertFalse(isGoogleSignIn("https", "accounts.google.com.example.org"))
        assertFalse(isGoogleSignIn("https", null))
    }
}
