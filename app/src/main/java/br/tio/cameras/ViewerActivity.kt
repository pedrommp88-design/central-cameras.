package br.tio.cameras

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ViewerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private var cam: Camera? = null
    private var session: Onvif.Session? = null
    private var sound = false
    private var alarmOn = false
    private var controlsShown = true
    private var talk: Talkback? = null
    private val io: ExecutorService = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewer)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val id = intent.getStringExtra("id")
        val c = CameraStore.load(this).firstOrNull { it.id == id }
        if (c == null) { finish(); return }
        cam = c
        findViewById<TextView>(R.id.name).text = c.nome
        findViewById<View>(R.id.back).setOnClickListener { finish() }
        findViewById<View>(R.id.root).setOnClickListener { toggleControls() }

        val btnSound = findViewById<TextView>(R.id.btnSound)
        btnSound.setOnClickListener {
            sound = !sound
            player?.volume = if (sound) 1f else 0f
            btnSound.text = if (sound) "Ouvir: sim" else "Ouvir: não"
        }

        val btnAlarm = findViewById<TextView>(R.id.btnAlarm)
        btnAlarm.setOnClickListener {
            val s = session ?: return@setOnClickListener
            val want = !alarmOn
            io.execute {
                val ok = Onvif.alarm(s, c.usuario, c.senha, want)
                runOnUiThread {
                    if (ok) {
                        alarmOn = want
                        btnAlarm.text = if (alarmOn) "Desligar alarme" else "Alarme"
                    } else {
                        Toast.makeText(this, "Esta câmera não liberou o alarme para apps de fora.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        bindTalk()

        bindPad(R.id.up, 0f, 0.6f, 0f)
        bindPad(R.id.down, 0f, -0.6f, 0f)
        bindPad(R.id.left, -0.6f, 0f, 0f)
        bindPad(R.id.right, 0.6f, 0f, 0f)
        bindPad(R.id.zin, 0f, 0f, 0.6f)
        bindPad(R.id.zout, 0f, 0f, -0.6f)

        io.execute {
            val s = Onvif.session(c.ip, c.usuario, c.senha)
            runOnUiThread {
                session = s
                val msg = findViewById<TextView>(R.id.ptzMsg)
                if (s != null && s.hasPtz) {
                    findViewById<View>(R.id.pad).visibility = View.VISIBLE
                    msg.visibility = View.GONE
                } else {
                    msg.text = if (s == null) "Esta câmera não aceita comandos de fora (só vídeo)." else "Esta câmera não gira."
                    msg.postDelayed({ msg.visibility = View.GONE }, 4000)
                }
                if (s != null) btnAlarm.visibility = View.VISIBLE
            }
        }
    }

    /** Segurar o botão fala pela câmera; soltar para. */
    @SuppressLint("ClickableViewAccessibility")
    private fun bindTalk() {
        val btn = findViewById<TextView>(R.id.btnTalk)
        btn.setOnTouchListener { v, e ->
            val c = cam ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 7)
                        Toast.makeText(this, "Permita o microfone e segure o botão de novo.", Toast.LENGTH_LONG).show()
                        return@setOnTouchListener true
                    }
                    v.alpha = 0.7f
                    btn.text = "Falando… solte para parar"
                    player?.volume = 0f
                    talk = Talkback(c) { msg ->
                        runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
                    }.also { it.start() }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 1f
                    btn.text = "Segure para falar"
                    talk?.stop()
                    talk = null
                    player?.volume = if (sound) 1f else 0f
                }
            }
            true
        }
    }

    /** Segurar o botão gira; soltar para. */
    @SuppressLint("ClickableViewAccessibility")
    private fun bindPad(id: Int, x: Float, y: Float, z: Float) {
        findViewById<View>(id).setOnTouchListener { v, e ->
            val s = session
            val c = cam
            if (s == null || c == null) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.alpha = 0.6f
                    io.execute { Onvif.move(s, c.usuario, c.senha, x, y, z) }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.alpha = 1f
                    io.execute { Onvif.stop(s, c.usuario, c.senha) }
                }
            }
            true
        }
    }

    private fun toggleControls() {
        controlsShown = !controlsShown
        val vis = if (controlsShown) View.VISIBLE else View.GONE
        findViewById<View>(R.id.top).visibility = vis
        findViewById<View>(R.id.btnTalk).visibility = vis
        if (session?.hasPtz == true) findViewById<View>(R.id.pad).visibility = vis
    }

    override fun onStart() {
        super.onStart()
        val c = cam ?: return
        val status = findViewById<TextView>(R.id.status)
        status.visibility = View.VISIBLE
        status.text = "Conectando…"
        player = Players.create(this, c.rtspUrl()) { problem ->
            if (problem == null) status.visibility = View.GONE
            else { status.text = problem; status.visibility = View.VISIBLE }
        }
        player?.volume = if (sound) 1f else 0f
        findViewById<PlayerView>(R.id.player).player = player
    }

    override fun onStop() {
        super.onStop()
        talk?.stop()
        talk = null
        findViewById<PlayerView>(R.id.player).player = null
        player?.release()
        player = null
    }

    override fun onDestroy() {
        super.onDestroy()
        val s = session
        val c = cam
        if (alarmOn && s != null && c != null) io.execute { Onvif.alarm(s, c.usuario, c.senha, false) }
        io.shutdown()
    }
}
