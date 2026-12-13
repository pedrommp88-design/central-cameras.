package br.tio.cameras

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

val MARCAS = listOf("Intelbras", "Hikvision", "Dahua", "Imou", "Tapo", "Ezviz", "Yoosee", "Giga", "Outra")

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
) {
    fun rtspUrl(): String {
        val c = canal.ifBlank { "1" }
        val p = porta.ifBlank { "554" }
        val path = when (marca) {
            "Hikvision" -> "/Streaming/Channels/${c}01"
            "Tapo" -> "/stream1"
            "Ezviz" -> "/h264/ch1/main/av_stream"
            "Yoosee" -> "/onvif1"
            "Outra" -> "/"
            else -> "/cam/realmonitor?channel=$c&subtype=0"
        }
        val auth = if (usuario.isNotBlank()) "${Uri.encode(usuario)}:${Uri.encode(senha)}@" else ""
        return "rtsp://$auth$ip:$p$path"
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("nome", nome).put("marca", marca).put("ip", ip).put("porta", porta)
        .put("usuario", usuario).put("senha", senha).put("canal", canal).put("serial", serial)

    companion object {
        fun fromJson(o: JSONObject) = Camera(
            o.optString("id"), o.optString("nome"), o.optString("marca", "Intelbras"), o.optString("ip"),
            o.optString("porta", "554"), o.optString("usuario", "admin"), o.optString("senha"),
            o.optString("canal", "1"), o.optString("serial"),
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
    var serial = Regex("SN[:=]\\s*([A-Za-z0-9]+)", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)
    var senha = Regex("(?:SC|SAFETY ?CODE)[:=]\\s*([A-Za-z0-9]+)", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)
    if (serial != null || senha != null) marca = if ("DAHUA" in up) "Dahua" else "Imou"

    val toks = t.split(Regex("[\\r\\n,;\\s]+")).filter { it.isNotBlank() }
    if (serial == null) {
        serial = toks.firstOrNull { Regex("^[A-Z0-9]{9}$").matches(it) && it.any(Char::isDigit) && it.any(Char::isLetter) }
            ?: toks.firstOrNull { Regex("^\\d{9}$").matches(it) }
    }
    if (senha == null) {
        toks.firstOrNull { Regex("^[A-Z]{6}$").matches(it) }?.let {
            senha = it
            if (marca == null) marca = if ("HIK" in up) "Hikvision" else "Ezviz"
        }
    }
    if ("INTELBRAS" in up || "MIBO" in up) marca = "Intelbras"
    if ("TAPO" in up || "TP-LINK" in up) marca = "Tapo"
    if ("YOOSEE" in up) marca = "Yoosee"
    val ip = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b").find(t)?.groupValues?.get(1)
    if (serial == null && senha == null && ip == null) serial = t.trim().take(60)
    return QrInfo(marca, serial, senha, ip)
}

fun guessBrand(text: String): String? {
    val u = text.uppercase()
    return when {
        "HIK" in u -> "Hikvision"
        "EZVIZ" in u -> "Ezviz"
        "IMOU" in u -> "Imou"
        "DAHUA" in u -> "Dahua"
        "INTELBRAS" in u || "MIBO" in u -> "Intelbras"
        "TAPO" in u || "TP-LINK" in u -> "Tapo"
        "YOOSEE" in u -> "Yoosee"
        "GIGA" in u -> "Giga"
        else -> null
    }
}
