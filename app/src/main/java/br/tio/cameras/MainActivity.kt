package br.tio.cameras

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

/** Última imagem de cada câmera, guardada quando ele sai da tela ao vivo. */
fun snapFile(ctx: Context, id: String) = File(ctx.filesDir, "snap_$id.jpg")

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
        findViewById<View>(R.id.btnAdd).setOnClickListener {
            startActivity(Intent(this, AddCameraActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        val list = CameraStore.load(this)
        findViewById<TextView>(R.id.sub).text = when (list.size) {
            0 -> "Adicione a primeira câmera da casa"
            1 -> "1 câmera · toque para ver ao vivo"
            else -> "${list.size} câmeras · toque para ver ao vivo"
        }
        adapter.setItems(list)
        Updater.check(this)
    }
}

class CamAdapter(
    private val onOpen: (Camera) -> Unit,
    private val onEdit: (Camera) -> Unit,
    private val onAdd: () -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var items: List<Camera> = emptyList()

    fun setItems(list: List<Camera>) {
        items = list
        notifyDataSetChanged()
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
            holder.bind(cam)
            holder.card.setOnClickListener { onOpen(cam) }
            holder.card.setOnLongClickListener { onEdit(cam); true }
        } else if (holder is AddHolder) {
            holder.text.text = if (items.isEmpty()) "Adicionar a primeira câmera" else "Adicionar câmera"
            holder.itemView.findViewById<View>(R.id.slot).setOnClickListener { onAdd() }
        }
    }
}

class AddHolder(v: View) : RecyclerView.ViewHolder(v) {
    val text: TextView = v.findViewById(R.id.addText)
}

class CamHolder(v: View) : RecyclerView.ViewHolder(v) {
    val card: View = v.findViewById(R.id.card)
    private val snap: ImageView = v.findViewById(R.id.snap)
    private val name: TextView = v.findViewById(R.id.name)
    private val whenText: TextView = v.findViewById(R.id.lastSeen)

    fun bind(cam: Camera) {
        name.text = cam.nome
        card.contentDescription = "Ver ${cam.nome} ao vivo. Segure para editar."
        val f = snapFile(itemView.context, cam.id)
        if (f.exists()) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            snap.setImageBitmap(BitmapFactory.decodeFile(f.absolutePath, opts))
            whenText.text = "Última imagem " + DateUtils.getRelativeTimeSpanString(
                f.lastModified(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
            ).toString().lowercase()
        } else {
            snap.setImageDrawable(null)
            whenText.text = "Toque para ver ao vivo"
        }
    }
}
