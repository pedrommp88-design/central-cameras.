package br.tio.cameras

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** "Automático" descobre sozinho; as outras já sabem o caminho do vídeo. */
val MARCAS = listOf(
    "Automático", "Intelbras", "Hikvision", "Dahua", "Imou", "Tapo", "Ezviz", "Yoosee",
    "V380", "iCSee / XMEye", "CamHi", "Giga", "Reolink", "Axis", "Amcrest", "Outra",
)

/** Caminho RTSP conhecido de cada marca. {u}=usuário, {p}=senha, {c}=canal. */
fun brandPath(marca: String): String? = when (marca) {
    "Intelbras", "Dahua", "Imou", "Giga", "Amcrest" -> "/cam/realmonitor?channel={c}&subtype=0"
    "Hikvision" -> "/Streaming/Channels/{c}01"
    "Tapo" -> "/stream1"
    "Ezviz" -> "/h264/ch1/main/av_stream"
    "Yoosee" -> "/onvif1"
    "V380" -> "/live/ch00_0"
    "iCSee / XMEye" -> "/user={u}&password={p}&channel={c}&stream=0.sdp"
    "Reolink" -> "/Preview_{cc}_main"
    "Axis" -> "/axis-media/media.amp"
    "CamHi" -> "/11"
    else -> null
}

fun channelCode(channel: String): String = (channel.toIntOrNull()?.takeIf { it > 0 } ?: 1).toString().padStart(2, '0')

fun validCameraPort(raw: String): Boolean = raw.toIntOrNull()?.let { it in 1..65535 } == true

/** Optional secondary video. The saved original path is never overwritten. */
fun lightStream(brand: String): String? = when (brand) {
    "Tapo" -> "/stream2"
    "Reolink" -> "/Preview_{cc}_sub"
    "Amcrest", "Intelbras", "Dahua", "Imou", "Giga" -> "/cam/realmonitor?channel={c}&subtype=1"
    "Hikvision" -> "/Streaming/Channels/{c}02"
    else -> null
}

data class Camera(
    val id: String,
    var nome: String,
    var marca: String,
    var ip: String,
    var porta: String,
    var usuario: String,
    var senha: String,
    var canal: String,
    var serial: String,
    /** Caminho que funcionou no teste (tem prioridade sobre o da marca). */
    var path: String = "",
) {
    fun fill(template: String): String = template
        .replace("{u}", Uri.encode(usuario))
        .replace("{p}", Uri.encode(senha))
        .replace("{cc}", channelCode(canal))
        .replace("{c}", canal.ifBlank { "1" })

    fun rtspUrl(): String {
        val p = porta.ifBlank { "554" }
        val tpl = path.ifBlank { brandPath(marca) ?: "/" }
        val auth = if (usuario.isNotBlank() && !tpl.contains("{u}")) "${Uri.encode(usuario)}:${Uri.encode(senha)}@" else ""
        return "rtsp://$auth$ip:$p${fill(tpl)}"
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("nome", nome).put("marca", marca).put("ip", ip).put("porta", porta)
        .put("usuario", usuario).put("senha", senha).put("canal", canal).put("serial", serial)
        .put("path", path)

    companion object {
        fun fromJson(o: JSONObject) = Camera(
            o.optString("id"), o.optString("nome"), o.optString("marca", "Automático"), o.optString("ip"),
            o.optString("porta", "554"), o.optString("usuario", "admin"), o.optString("senha"),
            o.optString("canal", "1"), o.optString("serial"), o.optString("path", ""),
        )
    }
}

object CameraStore {
    private const val PREFS = "cameras"
    private const val KEY = "lista"

    fun load(ctx: Context): MutableList<Camera> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { Camera.fromJson(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun save(ctx: Context, list: List<Camera>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}

/** O que dá para tirar do QR code da etiqueta. */
data class QrInfo(val marca: String?, val serial: String?, val senha: String?, val ip: String?)

fun parseQr(t: String): QrInfo {
    val up = t.uppercase()
    var marca: String? = null
    var serial: String? = Regex("SN[:=]\\s*([A-Za-z0-9]+)", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)
    var senha: String? = Regex("(?:SC|SAFETY ?CODE)[:=]\\s*([A-Za-z0-9]+)", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)
    if (serial != null || senha != null) marca = if ("DAHUA" in up) "Dahua" else "Imou"

    val toks = t.split(Regex("[\\r\\n,;\\s]+")).filter { it.isNotBlank() }
    if (serial == null) {
        serial = toks.firstOrNull { Regex("^[A-Z0-9]{9}$").matches(it) && it.any(Char::isDigit) && it.any(Char::isLetter) }
            ?: toks.firstOrNull { Regex("^\\d{9}$").matches(it) }
    }
    if (senha == null) {
        val v = toks.firstOrNull { Regex("^[A-Z]{6}$").matches(it) }
        if (v != null) {
            senha = v
            if (marca == null) marca = if ("HIK" in up) "Hikvision" else "Ezviz"
        }
    }
    guessBrand(t)?.let { if (it != "Hikvision" && it != "Ezviz") marca = it }
    val ip = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b").find(t)?.groupValues?.get(1)
    if (serial == null && senha == null && ip == null) serial = t.trim().take(60)
    return QrInfo(marca, serial, senha, ip)
}

fun guessBrand(text: String): String? {
    val u = text.uppercase()
    return when {
        "REOLINK" in u -> "Reolink"
        "AMCREST" in u -> "Amcrest"
        "AXIS" in u -> "Axis"
        "HIK" in u -> "Hikvision"
        "EZVIZ" in u -> "Ezviz"
        "IMOU" in u -> "Imou"
        "DAHUA" in u -> "Dahua"
        "INTELBRAS" in u || "MIBO" in u -> "Intelbras"
        "TAPO" in u || "TP-LINK" in u -> "Tapo"
        "YOOSEE" in u || "GWELL" in u -> "Yoosee"
        "V380" in u || "MACRO" in u -> "V380"
        "XMEYE" in u || "ICSEE" in u || "XIONGMAI" in u -> "iCSee / XMEye"
        "CAMHI" in u || "HICHIP" in u -> "CamHi"
        "GIGA" in u -> "Giga"
        else -> null
    }
}
