package com.joker.netgate.platform

import com.joker.netgate.core.platform.OemCompatibilityHelper
import com.joker.netgate.core.platform.OemFamily
import org.junit.Assert.assertEquals
import org.junit.Test

class OemCompatibilityHelperTest {

    @Test
    fun `detects major android oem families accurately`() {
        assertEquals(OemFamily.XIAOMI, OemCompatibilityHelper.detectOemFamily("Xiaomi"))
        assertEquals(OemFamily.XIAOMI, OemCompatibilityHelper.detectOemFamily("POCO"))
        assertEquals(OemFamily.SAMSUNG, OemCompatibilityHelper.detectOemFamily("samsung"))
        assertEquals(OemFamily.OPPO, OemCompatibilityHelper.detectOemFamily("OPPO"))
        assertEquals(OemFamily.OPPO, OemCompatibilityHelper.detectOemFamily("OnePlus"))
        assertEquals(OemFamily.VIVO, OemCompatibilityHelper.detectOemFamily("vivo"))
        assertEquals(OemFamily.HUAWEI, OemCompatibilityHelper.detectOemFamily("HONOR"))
        assertEquals(OemFamily.MOTOROLA, OemCompatibilityHelper.detectOemFamily("motorola"))
        assertEquals(OemFamily.GENERIC, OemCompatibilityHelper.detectOemFamily("Google"))
    }
}
