package com.eggfine.hypergo.hook.rules.market

import org.junit.Assert.*
import org.junit.Test

class BrowserAdsTest {
    class Detail {
        fun isBrowserSourceFileAdOff() = false
        fun isBrowserMarketAdOff() = false
        fun isSourceFileShowAdStyle() = true
        fun needShowAdsWithSourceFile() = true
        fun isBrowserMarketAdOff(source: Int) = source > 0
        fun showRecommend() = true
        fun isDownloadingOrSubscribed() = true
    }

    @Test fun onlyChangeBrowserAdDecisions() {
        val flags = Detail::class.java.declaredMethods.mapNotNull { method ->
            browserAdFlag(method)?.let { method to it }
        }.toMap()
        assertEquals(4, flags.size)
        assertTrue(flags.keys.all { it.parameterCount == 0 })
        assertEquals(setOf("isBrowserMarketAdOff", "isBrowserSourceFileAdOff"),
            flags.filterValues { it }.keys.map { it.name }.toSet())
        assertEquals(setOf("isSourceFileShowAdStyle", "needShowAdsWithSourceFile"),
            flags.filterValues { !it }.keys.map { it.name }.toSet())
    }
}
