package com.letmemidd.lightos.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionTest {

    @Test
    fun newerPatch_isNewer() {
        assertTrue(isNewerVersion("1.0.1", "1.0.0"))
    }

    @Test
    fun newerMinor_isNewer() {
        assertTrue(isNewerVersion("1.1.0", "1.0.9"))
    }

    @Test
    fun sameVersion_isNotNewer() {
        assertFalse(isNewerVersion("1.2.3", "1.2.3"))
    }

    @Test
    fun olderVersion_isNotNewer() {
        assertFalse(isNewerVersion("1.0.0", "1.0.1"))
    }
}
