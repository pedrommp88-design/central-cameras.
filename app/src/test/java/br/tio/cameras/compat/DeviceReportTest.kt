package br.tio.cameras.compat

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceReportTest {
    @Test fun noDataIsNotFailure() {
        assertEquals(Evidence.UNKNOWN, summarize(emptyList()).playback.evidence)
        assertEquals(FeatureSummary(0, 0, 1), summarize(listOf(DeviceReport())).audio)
    }

    @Test fun discoveryAndPlaybackAreIndependent() {
        val report = DeviceReport(Observation.FAILS, Observation.WORKS)
        val result = summarize(listOf(report))
        assertEquals(Evidence.NEGATIVE, result.discovery.evidence)
        assertEquals(Evidence.POSITIVE, result.playback.evidence)
        assertEquals(Evidence.UNKNOWN, result.movement.evidence)
    }

    @Test fun preservesConflictingEvidenceAndMissingData() {
        val rows = listOf(DeviceReport(audio = Observation.WORKS),
            DeviceReport(audio = Observation.FAILS), DeviceReport())
        val result = summarize(rows)
        assertEquals(FeatureSummary(1, 1, 1), result.audio)
        assertEquals(Evidence.MIXED, result.audio.evidence)
        assertEquals(result, summarize(rows.reversed()))
    }

    @Test fun movementDoesNotImplyAudioSupport() {
        val rows = listOf(DeviceReport(movement = Observation.WORKS), DeviceReport())
        assertEquals(FeatureSummary(1, 0, 1), summarize(rows).movement)
        assertEquals(Evidence.UNKNOWN, summarize(rows).audio.evidence)
    }
}
