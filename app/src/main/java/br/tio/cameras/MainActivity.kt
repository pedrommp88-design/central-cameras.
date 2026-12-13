package br.tio.cameras

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar

class MainActivity : AppCompatActivity() {
    private lateinit var adapter: CamAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val grid = findViewById<RecyclerView>(R.id.grid)
        val cols = if (resources.configuration.screenWidthDp >= 600) 2 else 1
        grid.layoutManager = GridLayoutManager(this, cols)
        adapter = CamAdapter(
            onOpen = { startActivity(Intent(this, ViewerActivity::class.java).putExtra("id", it.id)) },
            onEdit = { startActivity(Intent(this, AddCameraActivity::class.java).putExtra("id", it.id)) },
            onAdd = { startActivity(Intent(this, AddCameraActivity::class.java)) },
        )
        grid.adapter = adapter
    }

    override fun onStart() {
        super.onStart()
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        findViewById<TextView>(R.id.hello).text = when {
            h < 12 -> "Bom dia"
            h < 18 -> "Boa tarde"
            else -> "Boa noite"
        }
        val list = CameraStore.load(this)
        findViewById<TextView>(R.id.sub).visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        adapter.setItems(list)
        Updater.check(this)
    }

    override fun onStop() {
        super.onStop()
        adapter.releaseAll()
    }
}

class CamAdapter(
    private val onOpen: (Camera) -> Unit,
    private val onEdit: (Camera) -> Unit,
    private val onAdd: () -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var items: List<Camera> = emptyList()
    private val live = mutableSetOf<CamHolder>()

    fun setItems(list: List<Camera>) {
        items = list
        notifyDataSetChanged()
    }

    fun releaseAll() {
        live.forEach { it.release() }
    }

    override fun getItemCount() = items.size + 1
    override fun getItemViewType(position: Int) = if (position < items.size) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == 0) CamHolder(inf.inflate(R.layout.item_camera, parent, false))
        else AddHolder(inf.inflate(R.layout.item_add, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is CamHolder) {
            val cam = items[position]
            live.add(holder)
            holder.bind(cam)
            holder.itemView.setOnClickListener { onOpen(cam) }
            holder.itemView.setOnLongClickListener { onEdit(cam); true }
        } else if (holder is AddHolder) {
            holder.text.text = if (items.isEmpty()) "Adicionar a primeira câmera" else "Adicionar câmera"
            holder.itemView.findViewById<View>(R.id.slot).setOnClickListener { onAdd() }
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        if (holder is CamHolder) {
            holder.release()
            live.remove(holder)
        }
    }
}

class AddHolder(v: View) : RecyclerView.ViewHolder(v) {
    val text: TextView = v.findViewById(R.id.addText)
}

class CamHolder(v: View) : RecyclerView.ViewHolder(v) {
    private val playerView: PlayerView = v.findViewById(R.id.player)
    private val status: TextView = v.findViewById(R.id.status)
    private val name: TextView = v.findViewById(R.id.name)
    private var player: ExoPlayer? = null

    fun bind(cam: Camera) {
        release()
        name.text = cam.nome
        status.text = "Conectando…"
        status.visibility = View.VISIBLE
        player = Players.create(itemView.context, cam.rtspUrl()) { problem ->
            if (problem == null) status.visibility = View.GONE
            else { status.text = problem; status.visibility = View.VISIBLE }
        }
        playerView.player = player
    }

    fun release() {
        playerView.player = null
        player?.release()
        player = null
    }
}
