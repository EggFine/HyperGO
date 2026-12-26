package com.eggfine.hypergo.hook.rules.security

private const val HOST = "com.miui.securitycenter"
private const val SCREEN = 5
private const val APP = 6
private const val OTHER = 10

internal fun isPowerUi(process: String?) = process == null || process == HOST || process == "$HOST:ui"
internal fun isPowerProcess(process: String?) =
    isPowerUi(process) || process == "$HOST.power" || process == "$HOST.remote"

/**
 * Work on the selected period, never on the service's persistent histogram buckets.
 * A ROM may supply a standalone screen entry or fold its energy into per-app screenPower.
 */
internal class ScreenPowerRows(private val type: Class<*>) {
    private val drain = type.getField("drainType")
    private val value = type.getField("value")
    private val split = runCatching { type.getField("screenPower") }.getOrNull()
    private val copy = type.getConstructor(type)
    private val create = type.getConstructor()

    /** Null means there is no reliable screen data. Never estimate energy from elapsed time. */
    fun separate(input: List<*>): List<*>? {
        if (input.isEmpty() || input.any { !type.isInstance(it) }) return null
        if (input.any { drain.getInt(it) == SCREEN }) return input
        val component = split ?: return null
        var total = 0.0
        var adjusted: MutableList<Any?>? = null
        for ((i, item) in input.withIndex()) {
            if (drain.getInt(item) != APP) continue
            val screen = component.getDouble(item)
            if (screen == 0.0) continue
            val amount = value.getDouble(item)
            if (!screen.isFinite() || !amount.isFinite() || screen < 0 || screen > amount) return null
            val app = copy.newInstance(item)
            component.setDouble(app, 0.0)
            value.setDouble(app, amount - screen)
            if (adjusted == null) adjusted = input.toMutableList()
            adjusted[i] = app
            total += screen
        }
        if (adjusted == null || !total.isFinite()) return null
        val row = create.newInstance()
        drain.setInt(row, SCREEN)
        value.setDouble(row, total)
        adjusted.add(row)
        return adjusted
    }

    /** Security Center folds rows below 0.5% into Other. Only undo that transfer if it balances. */
    fun restoreSmallScreen(input: List<*>, grouped: List<*>): List<*> {
        if (grouped.any { !type.isInstance(it) || drain.getInt(it) == SCREEN }) return grouped
        val screen = input.singleOrNull { drain.getInt(it) == SCREEN } ?: return grouped
        val amount = value.getDouble(screen)
        val total = input.sumOf { value.getDouble(it) }
        if (!amount.isFinite() || amount <= 0 || !total.isFinite() || amount >= total * .005) return grouped
        val other = grouped.singleOrNull { drain.getInt(it) == OTHER } ?: return grouped
        val rest = value.getDouble(other) - amount
        if (!rest.isFinite() || rest < 0) return grouped
        val result = grouped.toMutableList()
        val index = result.indexOf(other)
        if (rest == 0.0) {
            result.removeAt(index)
        } else {
            result[index] = copy.newInstance(other).also { value.setDouble(it, rest) }
        }
        result.add(index, screen)
        return result
    }
}
