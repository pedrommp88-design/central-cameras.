// SPDX-License-Identifier: MIT
package br.tio.cameras.compat

/** Offline, dependency-free test results for a single model and firmware.
 * Group by model, firmware and app version before calling summarize().
 * No addresses, credentials or images are required.
 */
enum class Observation { NOT_TESTED, WORKS, FAILS }
enum class Evidence { UNKNOWN, POSITIVE, NEGATIVE, MIXED }

data class DeviceReport(
    val discovery: Observation = Observation.NOT_TESTED,
    val playback: Observation = Observation.NOT_TESTED,
    val audio: Observation = Observation.NOT_TESTED,
    val movement: Observation = Observation.NOT_TESTED
)

data class FeatureSummary(val works: Int, val fails: Int, val untested: Int) {
    init { require(works >= 0 && fails >= 0 && untested >= 0) }
    val evidence: Evidence get() = when {
        works > 0 && fails > 0 -> Evidence.MIXED
        works > 0 -> Evidence.POSITIVE
        fails > 0 -> Evidence.NEGATIVE
        else -> Evidence.UNKNOWN
    }
}

data class DeviceSummary(
    val discovery: FeatureSummary,
    val playback: FeatureSummary,
    val audio: FeatureSummary,
    val movement: FeatureSummary
)

/** Keeps conflicting reports visible. No report is a certification. */
fun summarize(reports: List<DeviceReport>): DeviceSummary {
    fun count(feature: (DeviceReport) -> Observation): FeatureSummary {
        var works = 0
        var fails = 0
        var untested = 0
        for (report in reports) {
            when (feature(report)) {
                Observation.WORKS -> works++
                Observation.FAILS -> fails++
                Observation.NOT_TESTED -> untested++
            }
        }
        return FeatureSummary(works, fails, untested)
    }
    return DeviceSummary(count { it.discovery }, count { it.playback },
        count { it.audio }, count { it.movement })
}
