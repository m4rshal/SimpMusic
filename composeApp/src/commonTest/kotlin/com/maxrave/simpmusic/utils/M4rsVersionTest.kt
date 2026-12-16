package com.maxrave.simpmusic.utils

import kotlin.test.Test
import kotlin.test.assertEquals

class M4rsVersionTest {
    @Test fun revisionFormat() {
        assertEquals("2.8.0+m4rs.r1", m4rsDisplayVersion("2.8.0", "1"))
        assertEquals("2.9.0+m4rs.r12", m4rsDisplayVersion("2.9.0", "12"))
    }

    @Test fun preserveUpstreamSuffixes() {
        assertEquals("2.8.0-beta.1+m4rs.r1", m4rsDisplayVersion("2.8.0-beta.1", "1"))
        assertEquals("2.8.0+upstream.m4rs.r1", m4rsDisplayVersion("2.8.0+upstream", "1"))
    }
}
