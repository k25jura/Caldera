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

    @Test
    fun recognizesFourPartPatchReleases() {
        assertTrue(isNewerRelease("v1.0.2.1", "1.0.2"))
        assertTrue(isNewerRelease("v1.0.2.10", "1.0.2.2"))
        assertFalse(isNewerRelease("v1.0.2", "1.0.2.1"))
        assertFalse(isNewerRelease("v1.0.2.0", "1.0.2"))
        assertTrue(isNewerRelease("v1.0.3", "1.0.2.1"))
    }
}
