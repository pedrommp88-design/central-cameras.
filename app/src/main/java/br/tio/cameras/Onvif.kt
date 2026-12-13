package br.tio.cameras

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Base64
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class Found(val ip: String, val nome: String, val marca: String?, val xaddr: String?)

object Onvif {
    private fun probe() = """<?xml version="1.0" encoding="UTF-8"?>
<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope" xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery" xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
<e:Header><w:MessageID>uuid:${UUID.randomUUID()}</w:MessageID><w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To><w:Action e:mustUnderstand="true">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action></e:Header>
<e:Body><d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe></e:Body></e:Envelope>"""

    private fun scope(xml: String, key: String): String? =
        Regex("onvif://www\\.onvif\\.org/$key/([^\\s<]+)").find(xml)?.groupValues?.get(1)?.let {
            try { URLDecoder.decode(it, "UTF-8") } catch (e: Exception) { it }
        }

    /** Procura câmeras ONVIF no Wi-Fi (WS-Discovery). Rode fora da thread principal. */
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
                        val xaddr = Regex("<[^>]*XAddrs>([^<]+)<").find(xml)?.groupValues?.get(1)
                            ?.split(" ")?.firstOrNull { it.startsWith("http") }
                        found[ip] = Found(ip, label, guessBrand("$name $hw"), xaddr)
                    } catch (e: SocketTimeoutException) {
                        // continua ouvindo até o tempo acabar
                    }
                }
            }
        } catch (e: Exception) {
            // sem Wi-Fi ou a rede bloqueou multicast: devolve o que achou
        } finally {
            lock.release()
        }
        return found.values.toList()
    }

    private fun security(user: String, pass: String): String {
        val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val created = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
        val sha = MessageDigest.getInstance("SHA-1")
        sha.update(nonce); sha.update(created.toByteArray()); sha.update(pass.toByteArray())
        val digest = Base64.encodeToString(sha.digest(), Base64.NO_WRAP)
        val n = Base64.encodeToString(nonce, Base64.NO_WRAP)
        return "<s:Header><Security s:mustUnderstand=\"1\" xmlns=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-secext-1.0.xsd\">" +
            "<UsernameToken><Username>${xmlEsc(user)}</Username>" +
            "<Password Type=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-username-token-profile-1.0#PasswordDigest\">$digest</Password>" +
            "<Nonce EncodingType=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-soap-message-security-1.0#Base64Binary\">$n</Nonce>" +
            "<Created xmlns=\"http://docs.oasis-open.org/wss/2004/01/oasis-200401-wss-wssecurity-utility-1.0.xsd\">$created</Created>" +
            "</UsernameToken></Security></s:Header>"
    }

    private fun xmlEsc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun post(url: String, envelope: String): String? = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 2500
        c.readTimeout = 4000
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/soap+xml; charset=utf-8")
        c.outputStream.use { it.write(envelope.toByteArray()) }
        val text = if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null
        c.disconnect()
        text
    } catch (e: Exception) {
        null
    }

    fun soap(url: String, body: String, user: String, pass: String): String? {
        val open = "<s:Envelope xmlns:s=\"http://www.w3.org/2003/05/soap-envelope\">"
        return post(url, "$open${security(user, pass)}<s:Body>$body</s:Body></s:Envelope>")
            ?: post(url, "$open<s:Body>$body</s:Body></s:Envelope>")
    }

    /** Pergunta à câmera o endereço exato do vídeo. Devolve (caminho, porta) ou null. */
    fun streamUri(ip: String, xaddr: String?, user: String, pass: String): Pair<String, String>? {
        val endpoints = (listOfNotNull(xaddr) + listOf("", ":8899", ":8000", ":2020", ":5000", ":8080")
            .map { "http://$ip$it/onvif/device_service" }).distinct()
        for (ep in endpoints) {
            val caps = soap(ep, "<GetCapabilities xmlns=\"http://www.onvif.org/ver10/device/wsdl\"><Category>Media</Category></GetCapabilities>", user, pass)
                ?: continue
            val media = Regex("<[^>/]*Media>\\s*<[^>]*XAddr>([^<]+)<").find(caps)?.groupValues?.get(1)?.trim() ?: ep
            val prof = soap(media, "<GetProfiles xmlns=\"http://www.onvif.org/ver10/media/wsdl\"/>", user, pass) ?: continue
            val token = Regex("Profiles[^>]*token=\"([^\"]+)\"").find(prof)?.groupValues?.get(1) ?: continue
            val body = "<GetStreamUri xmlns=\"http://www.onvif.org/ver10/media/wsdl\"><StreamSetup>" +
                "<Stream xmlns=\"http://www.onvif.org/ver10/schema\">RTP-Unicast</Stream>" +
                "<Transport xmlns=\"http://www.onvif.org/ver10/schema\"><Protocol>RTSP</Protocol></Transport>" +
                "</StreamSetup><ProfileToken>${xmlEsc(token)}</ProfileToken></GetStreamUri>"
            val su = soap(media, body, user, pass) ?: continue
            val uri = Regex("<[^>]*Uri>([^<]+)<").find(su)?.groupValues?.get(1)?.trim()?.replace("&amp;", "&") ?: continue
            val m = Regex("^rtsp://(?:[^@/]*@)?[^/:]+(?::(\\d+))?(/.*)?$").find(uri) ?: continue
            return Pair(m.groupValues[2].ifBlank { "/" }, m.groupValues[1].ifBlank { "554" })
        }
        return null
    }

    data class Session(val device: String, val media: String, val ptz: String, val token: String, val hasPtz: Boolean)

    private fun endpoints(ip: String) = listOf("", ":8899", ":8000", ":2020", ":5000", ":8080")
        .map { "http://$ip$it/onvif/device_service" }

    /** Conecta no ONVIF da câmera e descobre onde ficam vídeo, PTZ e alarme. */
    fun session(ip: String, user: String, pass: String): Session? {
        for (ep in endpoints(ip)) {
            val caps = soap(ep, "<GetCapabilities xmlns=\"http://www.onvif.org/ver10/device/wsdl\"><Category>All</Category></GetCapabilities>", user, pass)
                ?: continue
            fun addr(tag: String) = Regex("<[^>/]*:?$tag>\\s*<[^>]*XAddr>([^<]+)<").find(caps)?.groupValues?.get(1)?.trim()
            val media = addr("Media") ?: ep
            val ptz = addr("PTZ")
            val device = addr("Device") ?: ep
            val prof = soap(media, "<GetProfiles xmlns=\"http://www.onvif.org/ver10/media/wsdl\"/>", user, pass) ?: continue
            val token = Regex("Profiles[^>]*token=\"([^\"]+)\"").find(prof)?.groupValues?.get(1) ?: continue
            return Session(device, media, ptz ?: media, token, ptz != null || prof.contains("PTZConfiguration"))
        }
        return null
    }

    /** Gira a câmera: x = esquerda(-1)/direita(1), y = baixo(-1)/cima(1), z = zoom. */
    fun move(s: Session, user: String, pass: String, x: Float, y: Float, z: Float): Boolean {
        val body = "<ContinuousMove xmlns=\"http://www.onvif.org/ver20/ptz/wsdl\"><ProfileToken>${xmlEsc(s.token)}</ProfileToken>" +
            "<Velocity><PanTilt xmlns=\"http://www.onvif.org/ver10/schema\" x=\"$x\" y=\"$y\"/>" +
            "<Zoom xmlns=\"http://www.onvif.org/ver10/schema\" x=\"$z\"/></Velocity></ContinuousMove>"
        return soap(s.ptz, body, user, pass) != null
    }

    fun stop(s: Session, user: String, pass: String): Boolean {
        val body = "<Stop xmlns=\"http://www.onvif.org/ver20/ptz/wsdl\"><ProfileToken>${xmlEsc(s.token)}</ProfileToken>" +
            "<PanTilt>true</PanTilt><Zoom>true</Zoom></Stop>"
        return soap(s.ptz, body, user, pass) != null
    }

    /** Liga/desliga a saída de alarme (sirene/luz) quando a câmera tem. */
    fun alarm(s: Session, user: String, pass: String, on: Boolean): Boolean {
        val outs = soap(s.device, "<GetRelayOutputs xmlns=\"http://www.onvif.org/ver10/device/wsdl\"/>", user, pass) ?: return false
        val token = Regex("RelayOutputs[^>]*token=\"([^\"]+)\"").find(outs)?.groupValues?.get(1) ?: return false
        val body = "<SetRelayOutputState xmlns=\"http://www.onvif.org/ver10/device/wsdl\"><RelayOutputToken>${xmlEsc(token)}</RelayOutputToken>" +
            "<LogicalState>${if (on) "active" else "inactive"}</LogicalState></SetRelayOutputState>"
        return soap(s.device, body, user, pass) != null
    }
}
