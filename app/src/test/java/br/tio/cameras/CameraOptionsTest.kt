package br.tio.cameras

import org.junit.Assert.*
import org.junit.Test

class CameraOptionsTest {
    private fun camera(id: String, name: String, brand: String) =
        Camera(id, name, brand, "", "554", "", "", "1", "")
    private val gate = camera("1", "Portão", "Tapo")
    private val room = camera("2", "Átrio", "Axis")
    private val cameras = listOf(gate, room)

    @Test fun allNamedPresetsHavePaths() {
        assertEquals(14, MARCAS.count { brandPath(it) != null })
        assertEquals(MARCAS.distinct(), MARCAS)
        assertEquals("/Preview_{cc}_main", brandPath("Reolink"))
        assertEquals("/axis-media/media.amp", brandPath("Axis"))
        assertEquals(brandPath("Dahua"), brandPath("Amcrest"))
    }
    @Test fun paddedChannelsKeepTwoOrMoreDigits() {
        assertEquals("01", channelCode("1"))
        assertEquals("03", channelCode("03"))
        assertEquals("12", channelCode("12"))
        assertEquals("101", channelCode("101"))
    }
    @Test fun optionalVideoIsBrandSpecific() {
        assertEquals("/stream2", lightStream("Tapo"))
        assertEquals("/Preview_{cc}_sub", lightStream("Reolink"))
        assertNull(lightStream("Outra"))
        assertNull(lightStream("Axis"))
        assertEquals(8, MARCAS.count { lightStream(it) != null })
    }
    @Test fun checksPortBoundaries() {
        for (v in listOf("1", "554", "65535")) assertTrue(validCameraPort(v))
        for (v in listOf("", "0", "-1", "65536", "abc", "99999999999")) assertFalse(validCameraPort(v))
    }
    @Test fun matchesWithoutCaseOrAccents() {
        assertEquals(listOf(gate), cameraList(cameras, emptySet(), " PORTAO ", false, false))
        assertEquals(listOf(room), cameraList(cameras, emptySet(), "aXiS", false, false))
        assertTrue(cameraList(cameras, emptySet(), "garden", false, false).isEmpty())
    }
    @Test fun filteringByIdWorksWithDuplicateNames() {
        val other = room.copy(nome = gate.nome)
        val list = listOf(gate, other)
        assertEquals(listOf(other), cameraList(list, setOf("2"), "portão", true, true))
        assertTrue(cameraList(list, setOf("1"), "axis", true, false).isEmpty())
    }
    @Test fun sortingDoesNotChangeStorageOrder() {
        assertEquals(listOf(room, gate), cameraList(cameras, emptySet(), "", false, true))
        assertEquals(cameras, cameraList(cameras, emptySet(), "", false, false))
        assertEquals("1", cameras.first().id)
    }
    @Test fun recognizesNewManufacturerNames() {
        for (brand in listOf("Axis", "Amcrest", "Reolink")) assertEquals(brand, guessBrand(brand.lowercase()))
    }
}
