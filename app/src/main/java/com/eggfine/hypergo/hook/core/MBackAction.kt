package com.eggfine.hypergo.hook.core

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/** Stored by name so the choice is independent of the order in either menu. */
enum class MBackAction(@StringRes val labelRes: Int, val statusAction: StatusBarTapAction? = null) {
    BACK(R.string.back),
    HOME(R.string.mback_home),
    RECENTS(R.string.open_recents, StatusBarTapAction.RECENTS),
    NOTIFICATIONS(R.string.open_notification_shade, StatusBarTapAction.EXPAND_NOTIFICATIONS),
    CONTROL_CENTER(R.string.open_control_center, StatusBarTapAction.EXPAND_CONTROL_CENTER),
    LOCK(R.string.lock_turn_off_screen, StatusBarTapAction.LOCK_SCREEN),
    SCREENSHOT(R.string.take_screenshot, StatusBarTapAction.SCREENSHOT),
    ASSISTANT(R.string.mback_assistant),
    CORNER(R.string.fly_corner),
    INDEX(R.string.fly_index),
    HOVER(R.string.fly_hover),
    RECOGNIZE_SCREEN(R.string.taplus_screen_recognition, StatusBarTapAction.RECOGNIZE_SCREEN),
    FREEFORM(R.string.turn_current_app_into_floating_window, StatusBarTapAction.OPEN_MINI_FREEFORM),
    NONE(R.string.no_action_disabled);

    /** Match the disable flags SystemUI receives from StatusBarManager. */
    internal fun allowed(disabled: Int, disabled2: Int): Boolean = when (this) {
        NONE -> false
        HOME -> disabled and 0x00200000 == 0
        BACK -> disabled and 0x00400000 == 0
        RECENTS, FREEFORM, CORNER, INDEX -> disabled and 0x01000000 == 0
        ASSISTANT, RECOGNIZE_SCREEN -> disabled and 0x02000000 == 0
        NOTIFICATIONS -> disabled and 0x00010000 == 0 && disabled2 and 4 == 0
        CONTROL_CENTER -> disabled and 0x00010000 == 0 && disabled2 and 5 == 0
        LOCK, SCREENSHOT, HOVER -> true
    }

    companion object {
        fun read(value: String?, fallback: MBackAction) = entries.firstOrNull { it.name == value } ?: fallback
    }
}
