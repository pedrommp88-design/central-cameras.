package br.tio.cameras

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.util.UUID

data class Found(val ip: String, val nome: String, val marca: String?)

/** Procura câmeras ONVIF no Wi-Fi (WS-Discovery). Rode fora da thread principal. */
object Onvif {
    private fun probe() = """<?xml version="1.0" encoding="UTF-8"?>
<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope" xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery" xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
<e:Header><w:MessageID>uuid:${UUID.randomUUID()}</w:MessageID><w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To><w:Action e:mustUnderstand="true">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action></e:Header>
<e:Body><d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe></e:Body></e:Envelope>"""

    private fun scope(xml: String, key: String): String? =
        Regex("onvif://www\\.onvif\\.org/$key/([^\\s<]+)").find(xml)?.groupValues?.get(1)?.let {
            try { URLDecoder.decode(it, "UTF-8") } catch (e: Exception) { it }
        }

    fun discover(ctx: Context, millis: Long = 4000): List<Found> {
        val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wifi.createMulticastLock("cameras-onvif").apply { setReferenceCounted(false); acquire() }
        val found = LinkedHashMap<String, Found>()
        try {
            DatagramSocket().use { s ->
                s.soTimeout = 600
                val group = InetAddress.getByName("239.255.255.250")
                repeat(2) {
                    val msg = probe().toByteArray()
                    s.send(DatagramPacket(msg, msg.size, group, 3702))
                }
                val buf = ByteArray(65535)
                val end = System.currentTimeMillis() + millis
                while (System.currentTimeMillis() < end) {
                    try {
                        val pk = DatagramPacket(buf, buf.size)
                        s.receive(pk)
                        val xml = String(pk.data, 0, pk.length)
                        val ip = pk.address.hostAddress ?: continue
                        val name = scope(xml, "name")
                        val hw = scope(xml, "hardware")
                        val label = listOfNotNull(name, hw).distinct().joinToString(" ").ifBlank { "Câmera" }
                        found[ip] = Found(ip, label, guessBrand("$name $hw $xml"))
                    } catch (e: SocketTimeoutException) {
                        // continua ouvindo até o tempo acabar
                    }
                }
            }
        } catch (e: Exception) {
            // sem Wi-Fi ou rede bloqueou multicast: devolve o que achou
        } finally {
            lock.release()
        }
        return found.values.toList()
    }
}
