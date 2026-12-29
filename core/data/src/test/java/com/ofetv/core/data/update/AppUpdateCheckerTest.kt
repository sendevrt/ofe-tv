package com.ofetv.core.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `compares semantic versions accurately`() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.0.0", "0.4.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v0.5.0", "0.4.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("0.4.1", "0.4.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("0.4.0", "0.4.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("0.3.9", "0.4.0"))
    }
}
