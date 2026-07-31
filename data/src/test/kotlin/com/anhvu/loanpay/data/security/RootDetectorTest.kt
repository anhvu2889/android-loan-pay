package com.anhvu.loanpay.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RootDetectorTest {
    private fun detector(
        existingFiles: Set<String> = emptySet(),
        writablePaths: Set<String> = emptySet(),
        tags: String? = "release-keys",
    ) = RootDetector(
        fileExists = { it in existingFiles },
        pathWritable = { it in writablePaths },
        buildTags = { tags },
    )

    @Test
    fun `a healthy device produces no signal`() {
        assertNull(detector().detect())
    }

    @Test
    fun `an su binary on any known path signals su-binary`() {
        assertEquals("su-binary", detector(existingFiles = setOf("/system/xbin/su")).detect())
        assertEquals("su-binary", detector(existingFiles = setOf("/data/local/bin/su")).detect())
    }

    @Test
    fun `test-keys build tags signal test-keys`() {
        assertEquals("test-keys", detector(tags = "test-keys").detect())
    }

    @Test
    fun `a writable system directory signals writable-system`() {
        assertEquals("writable-system", detector(writablePaths = setOf("/system")).detect())
    }

    @Test
    fun `null build tags do not crash the check`() {
        assertNull(detector(tags = null).detect())
    }
}
