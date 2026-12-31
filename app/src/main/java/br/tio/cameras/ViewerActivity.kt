package br.tio.cameras

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.widget.FrameLayout
import android.view.Gravity
import androidx.media3.ui.AspectRatioFrameLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ViewerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private var cam: Camera? = null
    private var session: Onvif.Session? = null
    private var sessionChecked = false
    private var live = false
    private var light = false
    private var zoom = false
    private var generation = 0
    private var timerActive = false
    private val closeViewer = Runnable { timerActive = false; finish() }
    private var listening = false
    private var alarmOn = false
    private var padOpen = false
    private var talk: Talkback? = null
    private val io: ExecutorService = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR"))

    private val tick = object : Runnable {
        override fun run() {
            findViewById<TextView>(R.id.clock).text = if (live) fmt.format(Date()) else ""
            ui.postDelayed(this, 1000)
        }
    }

    private fun color(id: Int) = ContextCompat.getColor(this, id)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewer)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val id = intent.getStringExtra("id")
        val c = CameraStore.load(this).firstOrNull { it.id == id }
        if (c == null) { finish(); return }
        cam = c
        findViewById<TextView>(R.id.name).text = c.nome
        findViewById<View>(R.id.back).setOnClickListener { finish() }

        val frame = findViewById<View>(R.id.back).parent as FrameLayout
        val side = (48 * resources.displayMetrics.density).toInt()
        val title = findViewById<TextView>(R.id.name)
        title.maxLines = 1
        title.ellipsize = android.text.TextUtils.TruncateAt.END
        title.maxWidth = (resources.displayMetrics.widthPixels - 3 * side).coerceAtLeast(side)
        val menu = TextView(this).apply {
            text = "⋮"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            isFocusable = true
            contentDescription = "Opções de vídeo e temporizador"
            setOnClickListener { videoOptions(c) }
        }
        frame.addView(menu, FrameLayout.LayoutParams(side,side,Gravity.END or Gravity.CENTER_VERTICAL))
        findViewById<View>(R.id.status).setOnClickListener { reconnect(c) }

        // Vídeo sempre em 16:9 na largura da tela.
        val video = findViewById<View>(R.id.video)
        video.post {
            video.layoutParams = video.layoutParams.apply { height = minOf(video.width * 9 / 16, (resources.displayMetrics.heightPixels * 0.39f).toInt()) }
        }

        findViewById<View>(R.id.btnListen).setOnClickListener {
            listening = !listening
            player?.volume = if (listening) 1f else 0f
            paint(R.id.icListen, listening)
            findViewById<TextView>(R.id.lbListen).text = if (listening) "Ouvindo" else "Ouvir"
        }

        findViewById<View>(R.id.btnMove).setOnClickListener {
            val s = session
            if (sessionChecked && (s == null || !s.hasPtz)) {
                Toast.makeText(this, "Esta câmera não aceita girar pelo app.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            padOpen = !padOpen
            paint(R.id.icMove, padOpen)
            findViewById<View>(R.id.pad).visibility = if (padOpen) View.VISIBLE else View.GONE
            hint(if (padOpen) "Segure as setas para virar a câmera" else defaultHint())
        }

        findViewById<View>(R.id.btnAlarm).setOnClickListener {
            val s = session
            if (s == null) {
                Toast.makeText(this, if (sessionChecked) "Esta câmera não liberou a sirene para apps de fora." else "Aguarde a câmera conectar.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val want = !alarmOn
            io.execute {
                val ok = Onvif.alarm(s, c.usuario, c.senha, want)
                runOnUiThread {
                    if (!ok) {
                        Toast.makeText(this, "Esta câmera não liberou a sirene para apps de fora.", Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                    alarmOn = want
                    val icon = findViewById<ImageView>(R.id.icAlarm)
                    icon.setBackgroundResource(if (alarmOn) R.drawable.round_red else R.drawable.round_btn)
                    findViewById<TextView>(R.id.lbAlarm).text = if (alarmOn) "Parar" else "Sirene"
                    findViewById<View>(R.id.alarmBadge).visibility = if (alarmOn) View.VISIBLE else View.GONE
                }
            }
        }

        bindPad(R.id.up, 0f, 0.6f, 0f, "Virando para cima")
        bindPad(R.id.down, 0f, -0.6f, 0f, "Virando para baixo")
        bindPad(R.id.left, -0.6f, 0f, 0f, "Virando para a esquerda")
        bindPad(R.id.right, 0.6f, 0f, 0f, "Virando para a direita")
        bindPad(R.id.zin, 0f, 0f, 0.6f, "Aproximando")
        bindPad(R.id.zout, 0f, 0f, -0.6f, "Afastando")
        bindTalk()

        io.execute {
            val s = Onvif.session(c.ip, c.usuario, c.senha)
            runOnUiThread { session = s; sessionChecked = true }
        }
    }

    private fun paint(iconId: Int, on: Boolean) {
        val icon = findViewById<ImageView>(iconId)
        icon.setBackgroundResource(if (on) R.drawable.round_btn_on else R.drawable.round_btn)
        icon.imageTintList = ColorStateList.valueOf(color(if (on) R.color.bg else R.color.ink))
    }

    private fun hint(t: String) { findViewById<TextView>(R.id.hint).text = t }
    private fun defaultHint() = if (live) "Segure o microfone para falar com quem está aí" else "Abrindo a câmera ao vivo…"

    private fun setLive(on: Boolean, problem: String?) {
        live = on
        findViewById<ProgressBar>(R.id.spinner).visibility = if (on || problem != null) View.GONE else View.VISIBLE
        val status = findViewById<TextView>(R.id.status)
        status.visibility = if (problem != null) View.VISIBLE else View.GONE
        status.text = if (problem != null) "Sem imagem. Confira o Wi-Fi e toque para tentar de novo." else ""
        findViewById<View>(R.id.liveDot).visibility = if (on) View.VISIBLE else View.GONE
        val lt = findViewById<TextView>(R.id.liveText)
        lt.text = when {
            on -> if (light) "Ao vivo · Leve" else "Ao vivo"
            problem != null -> "Sem imagem"
            else -> "Conectando…"
        }
        lt.setTextColor(color(if (on) R.color.rec else R.color.mut))
        if (!padOpen && talk == null) hint(if (problem != null) "Abra ⋮ para ajustar o vídeo" else defaultHint())
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindTalk() {
        val btn = findViewById<View>(R.id.btnTalk)
        val label = findViewById<TextView>(R.id.lbTalk)
        btn.setOnTouchListener { _, e ->
            val c = cam ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 7)
                        Toast.makeText(this, "Permita o microfone e segure o botão de novo.", Toast.LENGTH_LONG).show()
                        return@setOnTouchListener true
                    }
                    btn.setBackgroundResource(R.drawable.round_red)
                    label.text = "Falando… solte para parar"
                    hint("Sua voz está saindo no alto-falante da câmera")
                    player?.volume = 0f
                    talk = Talkback(c) { msg ->
                        runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
                    }.also { it.start() }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    btn.setBackgroundResource(R.drawable.round_blue)
                    label.text = "Segure para falar"
                    talk?.stop()
                    talk = null
                    player?.volume = if (listening) 1f else 0f
                    hint(if (padOpen) "Segure as setas para virar a câmera" else defaultHint())
                }
            }
            true
        }
    }

    /** Segurar gira; soltar para. */
    @SuppressLint("ClickableViewAccessibility")
    private fun bindPad(id: Int, x: Float, y: Float, z: Float, text: String) {
        findViewById<View>(id).setOnTouchListener { v, e ->
            val s = session
            val c = cam
            if (s == null || c == null) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.alpha = 0.5f
                    hint(text)
                    io.execute { Onvif.move(s, c.usuario, c.senha, x, y, z) }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 1f
                    hint("Segure as setas para virar a câmera")
                    io.execute { Onvif.stop(s, c.usuario, c.senha) }
                }
            }
            true
        }
    }

    private fun videoOptions(c: Camera) {
        val choices = mutableListOf<String>()
        val actions = mutableListOf<() -> Unit>()
        fun option(name: String, action: () -> Unit) { choices.add(name); actions.add(action) }
        option("Reconectar vídeo") { reconnect(c) }
        if (lightStream(c.marca) != null) {
            option(if (light) "Voltar ao vídeo original" else "Tentar vídeo leve (se disponível)") {
                light = !light
                reconnect(c)
            }
        }
        option(if (zoom) "Mostrar imagem inteira" else "Preencher quadro (pode cortar as bordas)") {
            zoom = !zoom
            findViewById<PlayerView>(R.id.player).resizeMode = if (zoom)
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        option(if (timerActive) "Alterar ou cancelar temporizador" else "Fechar vídeo após…") {
            val minutes = intArrayOf(5, 15, 30, 60, 0)
            MaterialAlertDialogBuilder(this).setTitle("Voltar à lista de câmeras")
                .setItems(arrayOf("5 minutos", "15 minutos", "30 minutos", "1 hora", "Sem temporizador")) { _, i ->
                    ui.removeCallbacks(closeViewer)
                    val m = minutes[i]
                    timerActive = m > 0
                    if (timerActive) ui.postDelayed(closeViewer, m * 60_000L)
                    Toast.makeText(this, if (timerActive) "O vídeo fechará em $m min" else "Temporizador desligado", Toast.LENGTH_SHORT).show()
                }.show()
        }
        val others = CameraStore.load(this).filter { it.id != c.id }
        if (others.isNotEmpty() && !alarmOn) option("Trocar de câmera") {
            MaterialAlertDialogBuilder(this).setTitle("Abrir outra câmera")
                .setItems(others.map { it.nome + " · " + it.marca }.toTypedArray()) { _, index ->
                    startActivity(android.content.Intent(this, ViewerActivity::class.java).putExtra("id", others[index].id))
                    finish()
                }.show()
        }
        MaterialAlertDialogBuilder(this).setTitle(c.nome)
            .setItems(choices.toTypedArray()) { _, i -> actions[i]() }
            .setNegativeButton("Voltar", null).show()
    }

    private fun reconnect(c: Camera) {
        val token = ++generation
        val view = findViewById<PlayerView>(R.id.player)
        view.player = null
        player?.release()
        player = null
        setLive(false, null)
        val alternate = if (light) lightStream(c.marca) else null
        val source = if (alternate != null) c.copy(path = alternate) else c
        player = Players.create(this, source.rtspUrl()) { problem ->
            if (token == generation) {
                if (problem != null && light) {
                    light = false
                    ui.post {
                        if (token == generation && !isFinishing && !isDestroyed) {
                            Toast.makeText(this,"Vídeo leve indisponível. Voltando ao original.",Toast.LENGTH_SHORT).show()
                            reconnect(c)
                        }
                    }
                } else setLive(problem == null, problem)
            }
        }
        player?.volume = if (listening && talk == null) 1f else 0f
        view.player = player
    }

    override fun onStart() {
        super.onStart()
        val c = cam ?: return
        reconnect(c)
        ui.post(tick)
    }

    override fun onStop() {
        super.onStop()
        generation++
        ui.removeCallbacks(tick)
        talk?.stop()
        talk = null
        saveSnapshot()
        findViewById<PlayerView>(R.id.player).player = null
        player?.release()
        player = null
    }

    /** Guarda a última imagem para mostrar na tela inicial. */
    private fun saveSnapshot() {
        val c = cam ?: return
        if (!live || getSharedPreferences("display", MODE_PRIVATE).getBoolean("private", false)) return
        val tv = findViewById<PlayerView>(R.id.player).videoSurfaceView as? TextureView ?: return
        val bmp: Bitmap = tv.bitmap ?: return
        try {
            snapFile(this, c.id).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        } catch (e: Exception) { }
    }

    override fun onDestroy() {
        ui.removeCallbacks(closeViewer)
        super.onDestroy()
        val s = session
        val c = cam
        if (alarmOn && s != null && c != null) io.execute { Onvif.alarm(s, c.usuario, c.senha, false) }
        io.shutdown()
    }
}
