package me.kavishdevar.librepods.data

/** Zero is a valid measurement. Unknown/invalid levels and disconnected components are separate. */
fun Battery.hasReportedLevel(): Boolean = status != BatteryStatus.DISCONNECTED && level in 0..100

fun List<Battery>.combinedBudsBattery(): Battery? {
    val buds = filter {
        (it.component == BatteryComponent.LEFT || it.component == BatteryComponent.RIGHT) && it.hasReportedLevel()
    }
    val lowest = buds.minByOrNull { it.level } ?: return null
    return Battery(
        BatteryComponent.LEFT,
        lowest.level,
        if (buds.all { it.status == BatteryStatus.CHARGING }) BatteryStatus.CHARGING else BatteryStatus.NOT_CHARGING
    )
}

/** The level AirPods stop at under the Optimized Charge Limit. */
const val OPTIMIZED_CHARGE_LIMIT = 80

/**
 * The buds hold at about 80 % under the Optimized Charge Limit, drifting a few percent under it
 * between top-ups (77 % seen while held).
 */
val OPTIMIZED_HOLD_RANGE = 70..84

/**
 * On charge in the case: charging, or held at the Optimized Charge Limit, which the buds report
 * as its own status (5) over AACP while the case's advertisement still says charging.
 */
fun Battery.isOnCharge(): Boolean =
    status == BatteryStatus.CHARGING || status == BatteryStatus.OPTIMIZED_CHARGING

/**
 * Whether the buds on charge are held at the Optimized Charge Limit, given that it is on: each
 * reports so or sits around the limit. A bud taken out doesn't count; with none on charge, no.
 */
fun List<Battery>.heldAtOptimizedLimit(): Boolean {
    val onCharge = filter { it.component != BatteryComponent.CASE && it.hasReportedLevel() && it.isOnCharge() }
    return onCharge.isNotEmpty() &&
        onCharge.all { it.status == BatteryStatus.OPTIMIZED_CHARGING || it.level in OPTIMIZED_HOLD_RANGE }
}
