package br.tio.cameras

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import kotlin.random.Random

/**
 * Fala pela câmera: manda o microfone do celular para o alto-falante dela,
 * pelo "backchannel" do ONVIF (Profile T). Só funciona em câmeras que aceitam.
 */
class Talkback(private val cam: Camera, private val onFail: (String) -> Unit) {
    @Volatile private var running = false
    private var socket: Socket? = null
    private lateinit var out: OutputStream
    private lateinit var inp: BufferedReader
    private var realm = ""
    private var nonce = ""
    private var basic = false
    private var cseq = 0

    private data class Resp(val code: Int, val headers: Map<String, String>, val body: String)

    fun start() {
        if (running) return
        running = true
        Thread {
            try {
                run()
            } catch (e: Exception) {
                if (running) onFail("Não consegui falar por esta câmera. Confira se o celular está no mesmo Wi-Fi.")
            } finally {
                running = false
                try { socket?.close() } catch (e: Exception) { }
            }
        }.start()
    }

    fun stop() {
        running = false
    }

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private fun auth(method: String, uri: String): String? = when {
        nonce.isNotEmpty() -> {
            val ha1 = md5("${cam.usuario}:$realm:${cam.senha}")
            val ha2 = md5("$method:$uri")
            "Digest username=\"${cam.usuario}\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$uri\", response=\"${md5("$ha1:$nonce:$ha2")}\""
        }
        basic -> "Basic " + Base64.encodeToString("${cam.usuario}:${cam.senha}".toByteArray(), Base64.NO_WRAP)
        else -> null
    }

    private fun requestText(method: String, uri: String, extra: List<String>): String {
        val sb = StringBuilder()
        sb.append("$method $uri RTSP/1.0\r\nCSeq: ${++cseq}\r\nUser-Agent: CamerasDoTio\r\n")
        sb.append("Require: www.onvif.org/ver20/backchannel\r\n")
        extra.forEach { sb.append(it).append("\r\n") }
        auth(method, uri)?.let { sb.append("Authorization: ").append(it).append("\r\n") }
        sb.append("\r\n")
        return sb.toString()
    }

    private fun read(): Resp {
        val first = inp.readLine() ?: throw IllegalStateException("conexão fechada")
        val code = first.split(" ").getOrNull(1)?.toIntOrNull() ?: -1
        val h = HashMap<String, String>()
        val www = mutableListOf<String>()
        while (true) {
            val l = inp.readLine() ?: break
            if (l.isEmpty()) break
            val i = l.indexOf(':')
            if (i > 0) {
                val k = l.substring(0, i).trim().lowercase()
                val v = l.substring(i + 1).trim()
                if (k == "www-authenticate") www.add(v)
                h[k] = v
            }
        }
        if (www.isNotEmpty()) h["www-authenticate"] = www.firstOrNull { it.startsWith("Digest", ignoreCase = true) } ?: www[0]
        val len = h["content-length"]?.toIntOrNull() ?: 0
        var body = ""
        if (len > 0) {
            val buf = CharArray(len)
            var r = 0
            while (r < len) {
                val n = inp.read(buf, r, len - r)
                if (n < 0) break
                r += n
            }
            body = String(buf, 0, r)
        }
        return Resp(code, h, body)
    }

    private fun call(method: String, uri: String, extra: List<String> = emptyList()): Resp {
        out.write(requestText(method, uri, extra).toByteArray(Charsets.ISO_8859_1))
        out.flush()
        var r = read()
        if (r.code == 401) {
            val w = r.headers["www-authenticate"] ?: return r
            if (w.startsWith("Digest", ignoreCase = true)) {
                realm = Regex("realm=\"([^\"]*)\"").find(w)?.groupValues?.get(1) ?: ""
                nonce = Regex("nonce=\"([^\"]*)\"").find(w)?.groupValues?.get(1) ?: ""
            } else {
                basic = true
            }
            out.write(requestText(method, uri, extra).toByteArray(Charsets.ISO_8859_1))
            out.flush()
            r = read()
        }
        return r
    }

    private val notSupported = "Esta câmera não aceita fala por apps de fora. Para falar, use o app oficial dela."

    @SuppressLint("MissingPermission")
    private fun run() {
        val port = cam.porta.ifBlank { "554" }.toIntOrNull() ?: 554
        val tpl = cam.path.ifBlank { brandPath(cam.marca) ?: "/" }
        val base = "rtsp://${cam.ip}:$port${cam.fill(tpl)}"

        val s = Socket()
        socket = s
        s.connect(InetSocketAddress(cam.ip, port), 3000)
        s.soTimeout = 5000
        out = s.getOutputStream()
        inp = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.ISO_8859_1))

        val d = call("DESCRIBE", base, listOf("Accept: application/sdp"))
        if (d.code != 200) {
            onFail(if (d.code == 401) "A câmera recusou a senha." else notSupported)
            return
        }
        val aggregate = d.headers["content-base"] ?: base
        val contentBase = if (aggregate.endsWith("/")) aggregate else "$aggregate/"
        val sections = d.body.split(Regex("\r?\nm=")).drop(1).map { "m=$it" }
        val back = sections.firstOrNull { it.startsWith("m=audio") && it.contains("a=recvonly") }
        if (back == null) {
            onFail(notSupported)
            return
        }
        val mline = back.lineSequence().first()
        val pts = mline.split(" ").drop(3).mapNotNull { it.trim().toIntOrNull() }
        val payload = when {
            pts.contains(0) -> 0
            pts.contains(8) -> 8
            else -> { onFail("Esta câmera usa um formato de áudio que o app ainda não fala."); return }
        }
        val ctrl = Regex("a=control:(\\S+)").find(back)?.groupValues?.get(1) ?: ""
        val ctrlUrl = if (ctrl.startsWith("rtsp://", ignoreCase = true)) ctrl else contentBase + ctrl.removePrefix("/")

        val su = call("SETUP", ctrlUrl, listOf("Transport: RTP/AVP/TCP;unicast;interleaved=0-1"))
        if (su.code != 200) { onFail(notSupported); return }
        val session = (su.headers["session"] ?: "").substringBefore(";").trim()
        val channel = Regex("interleaved=(\\d+)").find(su.headers["transport"] ?: "")?.groupValues?.get(1)?.toIntOrNull() ?: 0

        val pl = call("PLAY", aggregate, listOf("Session: $session", "Range: npt=0.000-"))
        if (pl.code != 200) { onFail(notSupported); return }

        // Descarta o que a câmera mandar de volta enquanto falamos.
        s.soTimeout = 0
        Thread {
            try {
                val buf = CharArray(4096)
                while (running && inp.read(buf) >= 0) { /* descarta */ }
            } catch (e: Exception) { }
        }.start()

        val min = AudioRecord.getMinBufferSize(8000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, 8000,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200),
        )
        val pcm = ShortArray(160)
        val pkt = ByteArray(4 + 12 + 160)
        var seq = Random.nextInt(0, 65535)
        var ts = Random.nextInt()
        val ssrc = Random.nextInt()
        try {
            rec.startRecording()
            while (running) {
                var n = 0
                while (n < 160 && running) {
                    val r = rec.read(pcm, n, 160 - n)
                    if (r <= 0) break
                    n += r
                }
                if (n < 160) break
                val len = 12 + 160
                pkt[0] = '$'.code.toByte()
                pkt[1] = channel.toByte()
                pkt[2] = (len shr 8).toByte()
                pkt[3] = (len and 0xFF).toByte()
                pkt[4] = 0x80.toByte()
                pkt[5] = (payload and 0x7F).toByte()
                pkt[6] = (seq shr 8).toByte(); pkt[7] = seq.toByte()
                pkt[8] = (ts shr 24).toByte(); pkt[9] = (ts shr 16).toByte(); pkt[10] = (ts shr 8).toByte(); pkt[11] = ts.toByte()
                pkt[12] = (ssrc shr 24).toByte(); pkt[13] = (ssrc shr 16).toByte(); pkt[14] = (ssrc shr 8).toByte(); pkt[15] = ssrc.toByte()
                for (i in 0 until 160) pkt[16 + i] = if (payload == 0) ulaw(pcm[i]) else alaw(pcm[i])
                out.write(pkt)
                out.flush()
                seq = (seq + 1) and 0xFFFF
                ts += 160
            }
        } finally {
            try { rec.stop() } catch (e: Exception) { }
            rec.release()
        }
        try {
            out.write(requestText("TEARDOWN", aggregate, listOf("Session: $session")).toByteArray(Charsets.ISO_8859_1))
            out.flush()
        } catch (e: Exception) { }
    }

    private fun ulaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = if (s < 0) { s = -s; 0x80 } else 0
        if (s > 32635) s = 32635
        s += 0x84
        var exp = 7
        var mask = 0x4000
        while (exp > 0 && (s and mask) == 0) { exp--; mask = mask shr 1 }
        val mant = (s shr (exp + 3)) and 0x0F
        return (sign or (exp shl 4) or mant).inv().toByte()
    }

    private fun alaw(sample: Short): Byte {
        var s = sample.toInt()
        val sign = if (s >= 0) 0x80 else { s = -s - 1; 0 }
        if (s > 32767) s = 32767
        val v = if (s < 256) {
            s shr 4
        } else {
            var exp = 7
            var mask = 0x4000
            while (exp > 1 && (s and mask) == 0) { exp--; mask = mask shr 1 }
            (exp shl 4) or ((s shr (exp + 3)) and 0x0F)
        }
        return ((sign or v) xor 0x55).toByte()
    }
}
