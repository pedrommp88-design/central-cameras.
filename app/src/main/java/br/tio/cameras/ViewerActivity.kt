package br.tio.cameras

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class ViewerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private var cam: Camera? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewer)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val id = intent.getStringExtra("id")
        cam = CameraStore.load(this).firstOrNull { it.id == id }
        if (cam == null) { finish(); return }
        findViewById<TextView>(R.id.name).text = cam!!.nome
        findViewById<View>(android.R.id.content).setOnClickListener { finish() }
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
        findViewById<PlayerView>(R.id.player).player = player
    }

    override fun onStop() {
        super.onStop()
        findViewById<PlayerView>(R.id.player).player = null
        player?.release()
        player = null
    }
}
