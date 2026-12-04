package io.github.expressivevulcan.updates

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {
    @Test
    fun usesNumericStableVersions() {
        assertTrue(isNewerRelease("v1.0.10", "1.0.2"))
        assertFalse(isNewerRelease("1.0.1", "1.0.2"))
        assertFalse(isNewerRelease("v1.0.2", "1.0.2"))
        assertFalse(isNewerRelease("v2.0.0-beta.1", "1.0.2"))
    }
}
