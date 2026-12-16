package io.github.linuxpilot.drobe

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateTest {
    @Test fun versionOrder() {
        assertTrue(isNewer("1.1.0", "1.0.0"))
        assertTrue(isNewer("1.10.0", "1.9.2")) // numeric, not text order
        assertTrue(isNewer("2", "1.9.9"))
        assertTrue(isNewer("1.0.1", "1.0"))
        assertFalse(isNewer("1.0.0", "1.0.0"))
        assertFalse(isNewer("1.0", "1.0.0"))
        assertFalse(isNewer("0.9.0", "1.0.0"))
        assertFalse(isNewer("1.0.0-beta", "1.0.0"))
    }
}
