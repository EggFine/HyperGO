package com.eggfine.hypergo.hook.rules.systemui.notifcc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeBadgeLayoutTest {
    @Test fun tracksVisibleButtonAndReturnsToNativeMarginWhenExpanded() {
        // HyperOS 4 collapsed column: 172dp tall, 41dp button, 14dp label margin.
        assertEquals(44, VolumeBadgeLayout.top(14, 41, 3, 14, 134))
        assertEquals(57, VolumeBadgeLayout.top(14, 54, 3, 14, 134))
        assertEquals(14, VolumeBadgeLayout.top(14, null, 3, 14, 134))
        assertEquals(14, VolumeBadgeLayout.top(14, 8, 3, 14, 134))
    }

    @Test fun respectsBottomIconAndLargeText() {
        assertEquals(44, VolumeBadgeLayout.top(14, 41, 3, 21, 68))
        assertEquals(-1, VolumeBadgeLayout.top(14, 41, 3, 22, 68))
    }

    @Test fun usesActualTextCenterForContrast() {
        assertFalse(VolumeBadgeLayout.onFill(.63f, 51f, 172))
        assertTrue(VolumeBadgeLayout.onFill(.8f, 51f, 172))
        assertFalse(VolumeBadgeLayout.onFill(.8f, 21f, 172))
        assertFalse(VolumeBadgeLayout.onFill(1f, 0f, 0))
    }
}
