package com.cocplus.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppVersionTest {

    @Test
    fun parsesExpectedTagFormats() {
        assertEquals(3_003, AppVersion.codeFromTag("v0.3.3"))
        assertEquals(3_003, AppVersion.codeFromTag("0.3.3"))
        assertEquals(1_002_004, AppVersion.codeFromTag("v1.2.4"))
    }

    @Test
    fun rejectsUnexpectedTags() {
        assertNull(AppVersion.codeFromTag("latest"))
        assertNull(AppVersion.codeFromTag("v0.3"))
        assertNull(AppVersion.codeFromTag("v0.3.3-beta"))
        assertNull(AppVersion.codeFromTag("v0.1000.1"))
        assertNull(AppVersion.codeFromTag("v0.3.1000"))
        assertNull(AppVersion.codeFromTag("v9999.0.0"))
    }
}
