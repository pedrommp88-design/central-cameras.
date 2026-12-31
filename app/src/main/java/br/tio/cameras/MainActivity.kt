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
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.EditText
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.Normalizer

private val accents = Regex("\\p{M}+")
private fun fold(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(accents, "")

fun cameraList(cameras: List<Camera>, favorites: Set<String>, query: String,
               onlyFavorites: Boolean, alphabetic: Boolean): List<Camera> {
    val term = fold(query.trim())
    val filtered = cameras.filter { (!onlyFavorites || it.id in favorites) &&
        (term.isEmpty() || fold(it.nome).contains(term) || fold(it.marca).contains(term)) }
    return if (alphabetic) filtered.sortedBy { fold(it.nome) } else filtered
}

/** Última imagem de cada câmera, guardada quando ele sai da tela ao vivo. */
fun snapFile(ctx: Context, id: String) = File(ctx.filesDir, "snap_$id.jpg")

class MainActivity : AppCompatActivity() {
    private lateinit var adapter: CamAdapter

    private val prefs by lazy { getSharedPreferences("display", MODE_PRIVATE) }
    private var cameras = emptyList<Camera>()
    private var onlyFavorites = false
    private var query = ""
    private lateinit var star: TextView
    private lateinit var order: TextView
    private lateinit var privacy: TextView
    private lateinit var search: TextView

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun edit(cam: Camera) {
        startActivity(Intent(this, AddCameraActivity::class.java).putExtra("id", cam.id))
    }

    private fun searchDialog() {
        val box = EditText(this).apply {
            hint = "Ex.: portão ou Tapo"
            setSingleLine(true)
            setText(query)
            setSelection(text.length)
        }
        val frame = FrameLayout(this).apply { setPadding(dp(22), dp(8), dp(22), 0); addView(box) }
        MaterialAlertDialogBuilder(this).setTitle("Buscar por nome ou marca").setView(frame)
            .setPositiveButton("Buscar") { _, _ -> query = box.text.toString().trim(); render() }
            .setNeutralButton("Limpar") { _, _ -> query = ""; render() }
            .setNegativeButton("Cancelar", null).show()
    }

    private fun showOptions(c: Camera) {
        val key = "fav_" + c.id
        val marked = prefs.getBoolean(key, false)
        val options = arrayOf(if (marked) "Remover das favoritas" else "Adicionar às favoritas", "Editar câmera")
        MaterialAlertDialogBuilder(this).setTitle(c.nome).setItems(options) { _, index ->
            if (index == 0) { prefs.edit().putBoolean(key, !marked).apply(); render() }
            else edit(c)
        }.setNegativeButton("Voltar", null).show()
    }

    private fun render() {
        val favorites = cameras.filter { prefs.getBoolean("fav_" + it.id, false) }.map { it.id }.toSet()
        if (favorites.isEmpty()) onlyFavorites = false
        val sorted = prefs.getBoolean("az", false)
        val hidden = prefs.getBoolean("private", false)
        val list = cameraList(cameras, favorites, query, onlyFavorites, sorted)
        star.text = if (onlyFavorites) "★ Só favoritas" else "☆ Favoritas (${favorites.size})"
        order.text = if (sorted) "Ordem: A–Z" else "Ordem: cadastro"
        privacy.text = if (hidden) "Mostrar prévias" else "Ocultar prévias"
        search.text = if (query.isEmpty()) "Buscar" else "Buscar: " + query.take(16)
        findViewById<TextView>(R.id.sub).text = when {
            cameras.isEmpty() -> "Adicione a primeira câmera da casa"
            list.isEmpty() -> "Sem resultados. Toque em Buscar para limpar."
            else -> "${list.size} de ${cameras.size} · toque no cartão para abrir"
        }
        adapter.setItems(list, favorites, hidden)
    }

    override fun onSaveInstanceState(state: Bundle) {
        state.putString("query", query)
        state.putBoolean("only", onlyFavorites)
        super.onSaveInstanceState(state)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val grid = findViewById<RecyclerView>(R.id.grid)
        query = savedInstanceState?.getString("query").orEmpty()
        onlyFavorites = savedInstanceState?.getBoolean("only") ?: false
        val root = grid.parent as LinearLayout
        val row = LinearLayout(this).apply { setPadding(dp(12),dp(6),dp(12),0) }
        fun chip(action: () -> Unit): TextView {
            val chip = TextView(this).apply {
                setTextColor(getColor(R.color.ink))
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(14),0,dp(14),0)
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(getColor(R.color.s1)); cornerRadius = dp(18).toFloat()
                }
                isFocusable = true
                setOnClickListener { action() }
            }
            row.addView(chip, LinearLayout.LayoutParams(-2,dp(48)).apply { marginEnd = dp(7) })
            return chip
        }
        search = chip { searchDialog() }
        star = chip {
            if (cameras.none { prefs.getBoolean("fav_" + it.id, false) }) {
                android.widget.Toast.makeText(this,"Toque na estrela do cartão para escolher favoritas",android.widget.Toast.LENGTH_LONG).show()
            } else { onlyFavorites = !onlyFavorites; render() }
        }
        order = chip { prefs.edit().putBoolean("az", !prefs.getBoolean("az", false)).apply(); render() }
        privacy = chip { prefs.edit().putBoolean("private", !prefs.getBoolean("private", false)).apply(); render() }
        val scroll = HorizontalScrollView(this).apply { addView(row) }
        root.addView(scroll,root.indexOfChild(grid),LinearLayout.LayoutParams(-1,-2))
        val cols = if (resources.configuration.screenWidthDp >= 600) 2 else 1
        grid.layoutManager = GridLayoutManager(this, cols)
        adapter = CamAdapter(
            onOpen = { startActivity(Intent(this, ViewerActivity::class.java).putExtra("id", it.id)) },
            onEdit = { edit(it) },
            onOptions = { showOptions(it) },
            onAdd = { startActivity(Intent(this, AddCameraActivity::class.java)) },
        )
        grid.adapter = adapter
        findViewById<View>(R.id.btnAdd).setOnClickListener {
            startActivity(Intent(this, AddCameraActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        cameras = CameraStore.load(this)
        render()
        Updater.check(this)
    }
}

class CamAdapter(
    private val onOpen: (Camera) -> Unit,
    private val onEdit: (Camera) -> Unit,
    private val onOptions: (Camera) -> Unit,
    private val onAdd: () -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var items: List<Camera> = emptyList()

    private var favorites = emptySet<String>()
    private var hidden = false
    fun setItems(list: List<Camera>, starred: Set<String>, hide: Boolean) {
        favorites = starred
        hidden = hide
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
            holder.bind(cam, cam.id in favorites, hidden)
            holder.options.setOnClickListener { onOptions(cam) }
            holder.card.setOnClickListener { onOpen(cam) }
            holder.card.setOnLongClickListener { onEdit(cam); true }
        } else if (holder is AddHolder) {
            holder.text.text = "Adicionar câmera"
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

    val options = TextView(v.context).apply {
        textSize = 26f
        gravity = Gravity.CENTER
        setTextColor(android.graphics.Color.WHITE)
        setBackgroundColor(0x99000000.toInt())
        isFocusable = true
        isClickable = true
        val side = (48 * resources.displayMetrics.density).toInt()
        (card as FrameLayout).addView(this, FrameLayout.LayoutParams(side,side,Gravity.TOP or Gravity.END))
    }

    fun bind(cam: Camera, favorite: Boolean, hidden: Boolean) {
        options.text = if (favorite) "★" else "☆"
        options.contentDescription = "Favoritos e edição de " + cam.nome
        options.setTextColor(if (favorite) 0xFFFFCE64.toInt() else android.graphics.Color.WHITE)
        name.maxLines = 1
        name.ellipsize = android.text.TextUtils.TruncateAt.END
        name.text = cam.nome
        card.contentDescription = "Ver ${cam.nome} ao vivo. Segure para editar."
        val f = snapFile(itemView.context, cam.id)
        if (hidden) {
            snap.setImageDrawable(null)
            whenText.text = "Prévia oculta"
        } else if (f.exists()) {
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
