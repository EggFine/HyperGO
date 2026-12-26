package com.eggfine.hypergo.ui

import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.core.withFlymeSet
import com.eggfine.hypergo.ui.screens.modules.ramp
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.*
import org.junit.Test

class FlymeFeatureTest {
    @Test fun everyCatalogEntryCanBeOpenedInItsOwnSection() {
        val pages = SettingCatalog.onPage(HyperGoSubPage.FLYME).map(::flymeDestination).toSet()
        // The wallpapers keep their choices themselves and have no entry among the module settings.
        assertEquals(HyperGoSubPage.entries.filter { it.flymeDetail }.toSet() - HyperGoSubPage.FLYME_ALIVE, pages)
        assertEquals(7, pages.size)
    }

    @Test fun flymeFollowsTheFourCardsAndExistingShortcutsStillResolve() {
        val page = HyperGoSubPage.FLYME
        assertEquals(HomeCategory.FLYME, HomeCategory.entries[4])
        assertEquals(page, HomeCategory.FLYME.page)
        assertFalse(page in HomeCategory.innerPages)
        assertTrue(page in HomeCategory.settingPages)
        assertTrue(page in HomeCategory.shortcutPages)
        assertEquals(PinnedItem.Page(page), PinnedItem.fromKey("page:FLYME"))
    }

    @Test fun sharedMbackCountsOnceInTheFeatureGrid() {
        val state = HyperGoUiState(system = SystemModulesConfig().withFlymeSet(true))
        assertEquals(5, state.activeCount(HomeCategory.FLYME))
        assertEquals(0, state.activeCount(HomeCategory.HOME_GESTURES))
        assertEquals(1, state.activeCounts[HyperGoSubPage.GESTURE_BAR])
    }

    @Test fun flightEasingStopsAtTheEdges() {
        assertEquals(0f, ramp(.1f, .2f, .8f), 0f)
        assertEquals(.5f, ramp(.5f, .2f, .8f), .001f)
        assertEquals(1f, ramp(1f, .2f, .8f), 0f)
    }
}
