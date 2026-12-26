package com.eggfine.hypergo.hook.rules.security

import org.junit.Assert.*
import org.junit.Test

class ScreenPowerRowsTest {
    class Row(@JvmField var drainType: Int = 0, @JvmField var value: Double = 0.0, @JvmField var screenPower: Double = 0.0) {
        constructor(other: Row) : this(other.drainType, other.value, other.screenPower)
    }
    private val rows = ScreenPowerRows(Row::class.java)

    @Test fun powerWorkersNeverLoadTheUiHooks() {
        for (suffix in listOf(".power", ".remote")) {
            val process = "com.miui.securitycenter" + suffix
            assertTrue(isPowerProcess(process))
            assertFalse(isPowerUi(process))
        }
        assertTrue(isPowerUi("com.miui.securitycenter"))
        assertTrue(isPowerUi("com.miui.securitycenter:ui"))
        assertFalse(isPowerProcess("com.miui.securitycenter.cache"))
        assertFalse(isPowerProcess("com.miui.securitycenter:cache"))
    }

    @Test fun separateOnlyMeasuredComponentsWithoutChangingHistoryOrTotals() {
        val input = listOf(Row(6, 12.0, 2.0), Row(6, 9.0, 3.0), Row(2, 1.0))
        val adjusted = rows.separate(input)!!.filterIsInstance<Row>()
        assertEquals(listOf(10.0, 6.0, 1.0, 5.0), adjusted.map { it.value })
        assertEquals(5, adjusted.last().drainType)
        assertEquals(0.0, adjusted.first().screenPower, 0.0)
        assertEquals(22.0, adjusted.sumOf { it.value }, 0.0)
        assertEquals(12.0, input.first().value, 0.0)
        assertSame(adjusted, rows.separate(adjusted))
        assertNull(rows.separate(listOf(Row(6, 4.0, 5.0))))
        assertNull(rows.separate(listOf(Row(6, 4.0, Double.NaN))))
        assertNull(rows.separate(listOf(Row(6, 4.0))))
    }

    @Test fun ungroupOnlyActualScreenEnergyAndKeepExistingScreen() {
        val input = listOf(Row(6, 99.0), Row(5, .2), Row(10, .8))
        val output = listOf(input[0], Row(10, 1.0))
        val restored = rows.restoreSmallScreen(input, output).filterIsInstance<Row>()
        assertEquals(listOf(6, 5, 10), restored.map { it.drainType })
        assertEquals(100.0, restored.sumOf { it.value }, .0001)
        assertEquals(1.0, output.last().value, 0.0)
        assertSame(input, rows.restoreSmallScreen(input, input))
        assertSame(output, rows.restoreSmallScreen(listOf(Row(5, 5.0)), output))
    }
}
