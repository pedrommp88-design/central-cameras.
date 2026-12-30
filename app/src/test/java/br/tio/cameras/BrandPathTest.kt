package br.tio.cameras

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrandPathTest {
    @Test fun automaticAndUnknownBrandsHaveNoPreset() {
        for (name in listOf("Automático", "Outra", "", "Unknown")) {
            assertNull(name, brandPath(name))
        }
    }

    @Test fun sharedPresetsKeepTheirChannelPlaceholder() {
        for (name in listOf("Intelbras", "Dahua", "Imou", "Giga")) {
            assertEquals(name, "/cam/realmonitor?channel={c}&subtype=0", brandPath(name))
        }
    }

    @Test fun everyOtherPresetMatchesTheExpectedPath() {
        val expected = mapOf(
            "Hikvision" to "/Streaming/Channels/{c}01",
            "Tapo" to "/stream1",
            "Ezviz" to "/h264/ch1/main/av_stream",
            "Yoosee" to "/onvif1",
            "V380" to "/live/ch00_0",
            "iCSee / XMEye" to "/user={u}&password={p}&channel={c}&stream=0.sdp",
            "CamHi" to "/11",
        )
        expected.forEach { (name, path) -> assertEquals(name, path, brandPath(name)) }
    }
}
