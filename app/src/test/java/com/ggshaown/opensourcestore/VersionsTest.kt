package com.ggshaown.opensourcestore
import org.junit.Assert.*
import org.junit.Test
class VersionsTest {
    @Test fun comparesNumerically() {
        assertEquals(1, Versions.compare("v1.10.0", "1.9.9"))
        assertEquals(0, Versions.compare("1.2", "1.2.0"))
        assertEquals(-1, Versions.compare("1.1", "1.2"))
    }
    @Test fun rejectsUnknownTags() {
        assertNull(Versions.compare("latest", "1.0"))
        assertNull(Versions.compare("1.2-beta", "1.0"))
        assertNull(Versions.compare("999999999999999999999.0", "1.0"))
    }
}
