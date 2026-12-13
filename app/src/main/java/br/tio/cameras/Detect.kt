package br.tio.cameras

import android.util.Base64
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest

/** Testa se um endereço RTSP responde (com senha básica ou digest). */
object Rtsp {
    const val OK = 0
    const val AUTH = 1
    const val NO = 2

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray())
        .joinToString("") { "%02x".format(it) }

    fun portOpen(ip: String, port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), 2000) }
        true
    } catch (e: Exception) {
        false
    }

    private fun authHeader(headers: List<String>, url: String, user: String, pass: String): String? {
        val www = headers.filter { it.startsWith("WWW-Authenticate", ignoreCase = true) }
        val digest = www.firstOrNull { it.contains("Digest", ignoreCase = true) }
        if (digest != null) {
            val realm = Regex("realm=\"([^\"]*)\"").find(digest)?.groupValues?.get(1) ?: ""
            val nonce = Regex("nonce=\"([^\"]*)\"").find(digest)?.groupValues?.get(1) ?: ""
            val ha1 = md5("$user:$realm:$pass")
            val ha2 = md5("DESCRIBE:$url")
            val resp = md5("$ha1:$nonce:$ha2")
            return "Digest username=\"$user\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$url\", response=\"$resp\""
        }
        if (www.any { it.contains("Basic", ignoreCase = true) }) {
            return "Basic " + Base64.encodeToString("$user:$pass".toByteArray(), Base64.NO_WRAP)
        }
        return null
    }

    fun probe(ip: String, port: Int, path: String, user: String, pass: String): Int {
        val url = "rtsp://$ip:$port$path"
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, port), 2500)
                s.soTimeout = 3500
                val out = s.getOutputStream()
                val inp = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.ISO_8859_1))

                fun send(cseq: Int, auth: String?) {
                    val sb = StringBuilder()
                    sb.append("DESCRIBE $url RTSP/1.0\r\nCSeq: $cseq\r\nAccept: application/sdp\r\nUser-Agent: CamerasDoTio\r\n")
                    if (auth != null) sb.append("Authorization: $auth\r\n")
                    sb.append("\r\n")
                    out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                    out.flush()
                }

                fun read(): Pair<Int, List<String>> {
                    val first = inp.readLine() ?: return Pair(-1, emptyList())
                    val code = first.split(" ").getOrNull(1)?.toIntOrNull() ?: -1
                    val hs = mutableListOf<String>()
                    while (true) {
                        val l = inp.readLine() ?: break
                        if (l.isEmpty()) break
                        hs.add(l)
                    }
                    val len = hs.firstOrNull { it.startsWith("Content-Length", ignoreCase = true) }
                        ?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0
                    if (len > 0) {
                        val buf = CharArray(len)
                        var r = 0
                        while (r < len) {
                            val n = inp.read(buf, r, len - r)
                            if (n < 0) break
                            r += n
                        }
                    }
                    return Pair(code, hs)
                }

                send(1, null)
                val first = read()
                if (first.first == 200) return OK
                if (first.first != 401) return NO
                val auth = authHeader(first.second, url, user, pass) ?: return AUTH
                send(2, auth)
                return when (read().first) {
                    200 -> OK
                    401, 403 -> AUTH
                    else -> NO
                }
            }
        } catch (e: Exception) {
            return NO
        }
    }
}

/** Descobre sozinho o endereço de vídeo de qualquer câmera que tenha RTSP. */
object Detect {
    data class Result(val path: String, val port: String)

    private val COMMON = listOf(
        "/live/ch00_0", "/live/ch00_1",
        "/cam/realmonitor?channel={c}&subtype=0",
        "/Streaming/Channels/{c}01",
        "/h264/ch1/main/av_stream",
        "/stream1", "/onvif1", "/11", "/12",
        "/user={u}&password={p}&channel={c}&stream=0.sdp",
        "/h264_stream", "/live/main", "/live", "/0", "/1", "/ch0_0.h264",
        "/media/video1", "/videoMain", "/live.sdp", "/Onvif/live/1/1",
        "/profile1", "/mpeg4", "/",
    )

    /** Devolve (resultado ou null, senha recusada?). Rode fora da thread principal. */
    fun run(cam: Camera, xaddr: String?, onStep: (String) -> Unit): Pair<Result?, Boolean> {
        var authFail = false
        val first = cam.porta.ifBlank { "554" }

        fun tryPath(port: String, tpl: String): Boolean {
            val auth = !tpl.contains("{u}")
            val r = Rtsp.probe(cam.ip, port.toInt(), cam.fill(tpl), if (auth) cam.usuario else "", if (auth) cam.senha else "")
            if (r == Rtsp.AUTH) authFail = true
            return r == Rtsp.OK
        }

        onStep("Testando a conexão com a câmera…")
        brandPath(cam.marca)?.let { tpl ->
            if (tryPath(first, tpl)) return Pair(Result(tpl, first), false)
        }

        onStep("Perguntando à câmera o endereço do vídeo…")
        Onvif.streamUri(cam.ip, xaddr, cam.usuario, cam.senha)?.let { (path, port) ->
            return Pair(Result(path, port), false)
        }

        onStep("Testando os modelos de câmera mais comuns…")
        for (port in listOf(first, "554", "8554", "10554").distinct()) {
            if (!Rtsp.portOpen(cam.ip, port.toInt())) continue
            for (tpl in COMMON) {
                if (tryPath(port, tpl)) return Pair(Result(tpl, port), false)
            }
        }
        return Pair(null, authFail)
    }
}
