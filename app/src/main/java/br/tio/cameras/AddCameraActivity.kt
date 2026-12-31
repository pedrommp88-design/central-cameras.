package br.tio.cameras

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

class AddCameraActivity : AppCompatActivity() {
    private lateinit var nome: TextInputEditText
    private lateinit var senha: TextInputEditText
    private lateinit var ip: TextInputEditText
    private lateinit var usuario: TextInputEditText
    private lateinit var canal: TextInputEditText
    private lateinit var porta: TextInputEditText
    private lateinit var serial: TextInputEditText
    private lateinit var marca: Spinner
    private lateinit var info: TextView
    private lateinit var more: View
    private var editing: Camera? = null
    private var searching = false
    private var saving = false
    private var xaddr: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add)
        nome = findViewById(R.id.nome)
        senha = findViewById(R.id.senha)
        ip = findViewById(R.id.ip)
        usuario = findViewById(R.id.usuario)
        canal = findViewById(R.id.canal)
        porta = findViewById(R.id.porta)
        serial = findViewById(R.id.serial)
        marca = findViewById(R.id.marca)
        info = findViewById(R.id.info)
        more = findViewById(R.id.more)

        marca.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, MARCAS)

        val id = intent.getStringExtra("id")
        editing = CameraStore.load(this).firstOrNull { it.id == id }
        editing?.let { c ->
            findViewById<TextView>(R.id.title).text = "Editar câmera"
            nome.setText(c.nome); senha.setText(c.senha); ip.setText(c.ip); usuario.setText(c.usuario)
            canal.setText(c.canal); porta.setText(c.porta); serial.setText(c.serial)
            setBrand(c.marca)
            findViewById<View>(R.id.btnDelete).visibility = View.VISIBLE
            info.text = "Endereço da câmera: ${c.ip}"
        }

        findViewById<MaterialButton>(R.id.btnScan).setOnClickListener { scan() }
        findViewById<MaterialButton>(R.id.btnSearch).setOnClickListener { search() }
        findViewById<TextView>(R.id.btnMore).setOnClickListener {
            val show = more.visibility != View.VISIBLE
            more.visibility = if (show) View.VISIBLE else View.GONE
            (it as TextView).text = if (show) "Esconder opções avançadas" else "Mostrar opções avançadas"
        }
        findViewById<MaterialButton>(R.id.btnSave).setOnClickListener { save() }
        findViewById<MaterialButton>(R.id.btnDelete).setOnClickListener { confirmDelete() }
    }

    private fun setBrand(b: String?) {
        val i = MARCAS.indexOf(b ?: return)
        if (i >= 0) marca.setSelection(i)
    }

    private fun scan() {
        val opts = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE, Barcode.FORMAT_CODE_128, Barcode.FORMAT_DATA_MATRIX)
            .build()
        GmsBarcodeScanning.getClient(this, opts).startScan()
            .addOnSuccessListener { code ->
                val q = parseQr(code.rawValue ?: "")
                setBrand(q.marca)
                q.serial?.let { serial.setText(it) }
                q.senha?.let { senha.setText(it) }
                q.ip?.let { ip.setText(it) }
                val got = listOfNotNull(q.marca, q.serial?.let { "série $it" }, q.senha?.let { "senha da etiqueta" }).joinToString(", ")
                info.text = "QR lido: $got. Procurando a câmera no Wi-Fi…"
                if (q.ip == null) {
                    search()
                } else {
                    info.text = "QR lido: $got."
                }
            }
            .addOnFailureListener { info.text = "Não deu para abrir o leitor de QR. Atualize o Google Play Services e tente de novo." }
    }

    private fun search() {
        if (searching) return
        searching = true
        info.text = "Procurando câmeras no Wi-Fi… (uns 4 segundos)"
        Thread {
            val known = CameraStore.load(this).filter { it.id != editing?.id }.map { it.ip }.toSet()
            val all = Onvif.discover(this)
            val found = all.filter { it.ip !in known }
            runOnUiThread {
                searching = false
                when {
                    found.isEmpty() && all.isNotEmpty() ->
                        info.text = "Só achei câmeras que já estão no app. Confira se a nova está ligada no mesmo Wi-Fi."
                    found.isEmpty() ->
                        info.text = "Nenhuma câmera encontrada. Confira se o celular está no mesmo Wi-Fi e se o ONVIF está ligado no app da câmera. Ou digite o IP em Opções avançadas."
                    found.size == 1 -> pick(found[0])
                    else -> MaterialAlertDialogBuilder(this)
                        .setTitle("Câmeras encontradas")
                        .setItems(found.map { "${it.nome}\n${it.ip}" }.toTypedArray()) { _, i -> pick(found[i]) }
                        .setNegativeButton("Cancelar", null)
                        .show()
                }
            }
        }.start()
    }

    private fun pick(f: Found) {
        ip.setText(f.ip)
        xaddr = f.xaddr
        setBrand(f.marca)
        info.text = "Câmera encontrada: ${f.nome} (${f.ip}). Agora é só dar um nome e salvar."
        if (nome.text.isNullOrBlank()) nome.requestFocus()
    }

    private fun save() {
        if (saving) return
        val n = nome.text?.toString()?.trim().orEmpty()
        val i = ip.text?.toString()?.trim().orEmpty()
        if (n.isEmpty()) { nome.error = "Dê um nome para a câmera"; nome.requestFocus(); return }
        if (i.isEmpty()) {
            info.text = "Ainda falta achar a câmera: toque em Procurar câmeras no Wi-Fi."
            return
        }
        val cam = Camera(
            id = editing?.id ?: "c${System.currentTimeMillis()}",
            nome = n,
            marca = marca.selectedItem as String,
            ip = i,
            porta = porta.text?.toString()?.trim().orEmpty().ifBlank { "554" },
            usuario = usuario.text?.toString()?.trim().orEmpty(),
            senha = senha.text?.toString().orEmpty(),
            canal = canal.text?.toString()?.trim().orEmpty().ifBlank { "1" },
            serial = serial.text?.toString()?.trim().orEmpty(),
        )
        if (!validCameraPort(cam.porta)) {
            more.visibility = View.VISIBLE
            porta.error = "Use uma porta entre 1 e 65535"
            porta.requestFocus()
            return
        }
        if (cam.canal.toIntOrNull()?.let { it > 0 } != true) {
            more.visibility = View.VISIBLE
            canal.error = "Informe um número de canal positivo"
            canal.requestFocus()
            return
        }
        val old = editing
        if (old != null && old.copy(nome = cam.nome, path = "") == cam) {
            // A name change should work even when the camera is offline.
            store(old.copy(nome = cam.nome))
            finish()
            return
        }
        if (old != null && old.ip == cam.ip && old.marca == cam.marca && old.canal == cam.canal) {
            cam.path = old.path
        }
        saving = true
        val btn = findViewById<MaterialButton>(R.id.btnSave)
        btn.isEnabled = false
        btn.text = "Conectando…"
        Thread {
            val result = runCatching {
                Detect.run(cam, xaddr) { step -> runOnUiThread { if (!isDestroyed) info.text = step } }
            }
            val (res, authFail) = result.getOrNull() ?: Pair(null, false)
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                saving = false
                btn.isEnabled = true
                btn.text = "Salvar câmera"
                when {
                    res != null -> {
                        cam.path = res.path
                        cam.porta = res.port
                        store(cam)
                        finish()
                    }
                    authFail -> {
                        info.text = "A câmera recusou a senha. Confira o usuário e a senha (às vezes é o código da etiqueta) e tente de novo."
                        more.visibility = View.VISIBLE
                    }
                    else -> MaterialAlertDialogBuilder(this)
                        .setTitle("Não consegui ver a imagem")
                        .setMessage("Achei a câmera, mas ela não liberou o vídeo. Isso acontece quando:\n\n• o RTSP/ONVIF está desligado no app oficial dela;\n• é uma câmera 4G (com chip) ou com bateria/solar, que só funciona pela nuvem do app oficial.\n\nQuer salvar mesmo assim?")
                        .setPositiveButton("Salvar assim mesmo") { _, _ -> store(cam); finish() }
                        .setNegativeButton("Voltar", null)
                        .show()
                }
            }
        }.start()
    }

    private fun store(cam: Camera) {
        val list = CameraStore.load(this)
        val idx = list.indexOfFirst { it.id == cam.id }
        if (idx >= 0) list[idx] = cam else list.add(cam)
        CameraStore.save(this, list)
    }

    private fun confirmDelete() {
        val c = editing ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle("Remover ${c.nome}?")
            .setMessage("A câmera e a última miniatura local serão removidas. Você pode cadastrar a câmera novamente.")
            .setPositiveButton("Remover") { _, _ ->
                CameraStore.save(this, CameraStore.load(this).filter { it.id != c.id })
                getSharedPreferences("display", MODE_PRIVATE).edit().remove("fav_" + c.id).apply()
                snapFile(this, c.id).delete()
                finish()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
