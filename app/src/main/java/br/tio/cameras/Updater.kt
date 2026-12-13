package br.tio.cameras

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Procura versão nova no GitHub e instala com um toque. */
object Updater {
    private const val API = "https://api.github.com/repos/pedrommp88-design/central-cameras./releases/latest"
    private var checked = false

    private fun current(a: Activity): Long =
        PackageInfoCompat.getLongVersionCode(a.packageManager.getPackageInfo(a.packageName, 0))

    fun check(a: Activity) {
        if (checked) return
        checked = true
        Thread {
            try {
                val c = URL(API).openConnection() as HttpURLConnection
                c.connectTimeout = 5000
                c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode != 200) return@Thread
                val j = JSONObject(c.inputStream.bufferedReader().readText())
                val latest = j.optString("tag_name").removePrefix("v").toLongOrNull() ?: return@Thread
                val assets = j.optJSONArray("assets") ?: return@Thread
                var url: String? = null
                for (i in 0 until assets.length()) {
                    val o = assets.getJSONObject(i)
                    if (o.optString("name").endsWith(".apk")) url = o.optString("browser_download_url")
                }
                val apk = url ?: return@Thread
                if (latest <= current(a)) return@Thread
                a.runOnUiThread {
                    if (a.isFinishing) return@runOnUiThread
                    MaterialAlertDialogBuilder(a)
                        .setTitle("Versão nova disponível")
                        .setMessage("Tem uma atualização do app (versão $latest). Quer instalar agora? Suas câmeras continuam salvas.")
                        .setPositiveButton("Atualizar") { _, _ -> download(a, apk) }
                        .setNegativeButton("Depois", null)
                        .show()
                }
            } catch (e: Exception) {
                // sem internet: tenta de novo na próxima vez
                checked = false
            }
        }.start()
    }

    private fun download(a: Activity, url: String) {
        if (!a.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(a, "Permita instalar apps desta fonte e toque em voltar.", Toast.LENGTH_LONG).show()
            a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
            checked = false
            return
        }
        val dialog = MaterialAlertDialogBuilder(a)
            .setTitle("Baixando atualização…")
            .setMessage("0%")
            .setCancelable(false)
            .show()
        Thread {
            try {
                val dir = File(a.cacheDir, "updates").apply { mkdirs() }
                val file = File(dir, "cameras-do-tio.apk")
                val c = URL(url).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = true
                c.connectTimeout = 10000
                c.readTimeout = 20000
                val total = c.contentLengthLong
                c.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var last = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                if (pct != last) { last = pct; a.runOnUiThread { dialog.setMessage("$pct%") } }
                            }
                        }
                    }
                }
                a.runOnUiThread {
                    dialog.dismiss()
                    val uri = FileProvider.getUriForFile(a, "${a.packageName}.files", file)
                    a.startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            } catch (e: Exception) {
                a.runOnUiThread {
                    dialog.dismiss()
                    Toast.makeText(a, "Não consegui baixar a atualização. Confira a internet e abra o app de novo.", Toast.LENGTH_LONG).show()
                }
                checked = false
            }
        }.start()
    }
}
