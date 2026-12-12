package com.sgr.movil

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import androidx.core.widget.doAfterTextChanged
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import cn.pedant.SweetAlert.SweetAlertDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject

/** Tubo de compromisos del profesional: cambia su estado y abre las evidencias de cada uno. */
class Inicio : AppCompatActivity() {

    private lateinit var api: Api
    private lateinit var sesion: Sesion
    private lateinit var vacio: TextView
    private lateinit var proximos: TextView
    private val adaptador = Adaptador()

    private val estados = listOf("INGRESADO" to "Ingresado", "PENDIENTE" to "Pendiente", "EN_PROCESO" to "En proceso", "REALIZADO" to "Realizado")
    private val filtros: List<Pair<String, (JSONObject) -> Boolean>> = listOf(
        "Todos" to { _ -> true },
        "Vencidos" to { c -> c.optBoolean("vencido") },
        "Ingresado" to { c -> !c.optBoolean("aprobada") && c.optString("estado_progreso") == "INGRESADO" },
        "Pendiente" to { c -> !c.optBoolean("aprobada") && c.optString("estado_progreso") == "PENDIENTE" },
        "En proceso" to { c -> !c.optBoolean("aprobada") && c.optString("estado_progreso") == "EN_PROCESO" },
        "Realizado" to { c -> !c.optBoolean("aprobada") && c.optString("estado_progreso") == "REALIZADO" },
        "Aprobada" to { c -> c.optBoolean("aprobada") },
    )
    private var compromisos: List<JSONObject> = emptyList()
    private var filtroActual = 0
    private var busqueda = ""
    private var nombrePeriodo: String? = null
    private var periodos = JSONArray()
    private var periodoElegido: JSONObject? = null
    private var eligioPeriodo = false
    private val chips = mutableListOf<Chip>()
    private val detallesEstado = mapOf(
        "INGRESADO" to ("Recién registrado" to "#6C757D"),
        "PENDIENTE" to ("Aún no se comienza" to "#FFC107"),
        "EN_PROCESO" to ("Se está trabajando en él" to "#0DCAF0"),
        "REALIZADO" to ("El compromiso se cumplió" to "#198754"),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_inicio)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.inicio)) { v, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            findViewById<View>(R.id.cabecera).setPadding(dp(18), barras.top + dp(14), dp(8), dp(14))
            v.setPadding(barras.left, 0, barras.right, barras.bottom)
            insets
        }

        api = Api(this)
        sesion = Sesion(this)
        vacio = findViewById(R.id.vacio)
        proximos = findViewById(R.id.proximos)
        findViewById<RecyclerView>(R.id.lista).apply {
            layoutManager = LinearLayoutManager(this@Inicio)
            adapter = adaptador
        }

        mostrarPerfil()
        crearFiltros()
        findViewById<EditText>(R.id.buscar).doAfterTextChanged {
            busqueda = it?.toString()?.trim()?.lowercase() ?: ""
            aplicarFiltro()
        }
        findViewById<ImageButton>(R.id.salir).setOnClickListener { confirmarSalida() }
        findViewById<View>(R.id.selectorPeriodo).setOnClickListener { elegirPeriodo() }
    }

    private fun mostrarPerfil() {
        findViewById<TextView>(R.id.saludo).text = "Bienvenido/a, ${sesion.nombre ?: "Profesional"}"
        findViewById<TextView>(R.id.subtitulo).text = sesion.delegacion?.let { "Delegación: $it" } ?: "Sistema de Gestión de Resultados"
    }

    override fun onResume() {
        super.onResume()
        cargar()
    }

    private fun cargar() {
        vacio.visibility = View.GONE
        api.obtener("perfil/", { json ->
            sesion.nombre = json.optString("nombre")
            sesion.delegacion = json.optString("delegacion").takeIf { it.isNotEmpty() && it != "null" }
            mostrarPerfil()
            periodos = json.optJSONArray("periodos") ?: JSONArray()
            if (!eligioPeriodo) periodoElegido = json.optJSONObject("periodo")
            mostrarPeriodo(periodoElegido)
            cargarCompromisos(periodoElegido?.optInt("id_periodo"))
        }, { cargarCompromisos(periodoElegido?.optInt("id_periodo")) })
    }

    private fun elegirPeriodo() {
        if (periodos.length() == 0) return
        val hoja = BottomSheetDialog(this)
        val vista = layoutInflater.inflate(R.layout.dialogo_periodos, null)
        val contenedor = vista.findViewById<ViewGroup>(R.id.periodos)
        val actual = periodoElegido?.optInt("id_periodo")

        fun agregar(nombre: String, descripcion: String, color: String, elegido: Boolean, periodo: JSONObject?) {
            val fila = layoutInflater.inflate(R.layout.item_opcion_estado, contenedor, false)
            fila.findViewById<TextView>(R.id.nombre).apply {
                text = nombre
                if (elegido) setTextColor(getColor(R.color.guinda))
            }
            fila.findViewById<TextView>(R.id.descripcion).text = descripcion
            fila.findViewById<View>(R.id.punto).backgroundTintList = ColorStateList.valueOf(Color.parseColor(color))
            fila.findViewById<ImageView>(R.id.flecha).setImageResource(if (elegido) R.drawable.ic_check else R.drawable.ic_flecha)
            fila.setOnClickListener {
                hoja.dismiss()
                eligioPeriodo = true
                periodoElegido = periodo
                mostrarPeriodo(periodo)
                adaptador.actualizar(emptyList())
                cargarCompromisos(periodo?.optInt("id_periodo"))
            }
            contenedor.addView(fila)
        }

        for (i in 0 until periodos.length()) {
            val p = periodos.getJSONObject(i)
            val estado = p.optString("estado")
            agregar(
                p.optString("nombre"),
                "${Formato.fecha(p.optString("fecha_inicio"))} al ${Formato.fecha(p.optString("fecha_termino"))} · $estado",
                colorPeriodo(estado),
                p.optInt("id_periodo") == actual,
                p,
            )
        }
        agregar("Todos los períodos", "Muestra todos tus compromisos", "#ADB5BD", eligioPeriodo && actual == null, null)

        hoja.setContentView(vista)
        hoja.setOnShowListener {
            hoja.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
            val desplazar = vista.findViewById<View>(R.id.desplazar)
            val maximo = (resources.displayMetrics.heightPixels * 0.6).toInt()
            if (desplazar.height > maximo) desplazar.layoutParams = desplazar.layoutParams.apply { height = maximo }
            hoja.behavior.state = BottomSheetBehavior.STATE_EXPANDED
            hoja.behavior.skipCollapsed = true
        }
        hoja.show()
    }

    private fun colorPeriodo(estado: String) = if (estado == "Abierto") "#198754" else "#6C757D"

    private fun mostrarPeriodo(periodo: JSONObject?) {
        val texto = findViewById<TextView>(R.id.periodo)
        val estado = findViewById<TextView>(R.id.estadoPeriodo)
        nombrePeriodo = periodo?.optString("nombre")
        if (periodo == null) {
            texto.text = if (eligioPeriodo) "Todos los períodos" else "Sin período vigente · se muestran todos tus compromisos"
            estado.visibility = View.GONE
            return
        }
        texto.text = "Período ${periodo.optString("nombre")} · ${Formato.fecha(periodo.optString("fecha_inicio"))} al ${Formato.fecha(periodo.optString("fecha_termino"))}"
        val textoEstado = periodo.optString("estado").ifEmpty { "Abierto" }
        Formato.insignia(estado, textoEstado, colorPeriodo(textoEstado))
        estado.visibility = View.VISIBLE
    }

    private fun cargarCompromisos(idPeriodo: Int?) {
        val filtro = if (idPeriodo != null) "&periodo=$idPeriodo" else ""
        api.obtener("compromisos/?tamano=100$filtro", { json -> mostrar(json) }, { mensaje ->
            adaptador.actualizar(emptyList())
            vacio.text = mensaje
            vacio.visibility = View.VISIBLE
        })
    }

    private fun crearFiltros() {
        val grupo = findViewById<ChipGroup>(R.id.filtros)
        filtros.forEachIndexed { i, (nombre, _) ->
            val chip = Chip(this).apply {
                id = View.generateViewId()
                text = nombre
                isCheckable = true
                isCheckedIconVisible = false
                isChecked = i == filtroActual
                chipBackgroundColor = getColorStateList(R.color.fondo_chip)
                chipStrokeColor = getColorStateList(R.color.borde_chip)
                chipStrokeWidth = resources.displayMetrics.density
                setTextColor(getColorStateList(R.color.texto_chip))
                setOnCheckedChangeListener { _, marcado ->
                    if (marcado) {
                        filtroActual = i
                        aplicarFiltro()
                    }
                }
            }
            chips.add(chip)
            grupo.addView(chip)
        }
    }

    private fun coincide(c: JSONObject) = busqueda.isEmpty() ||
        listOf("codigo_actividad", "solicitud", "organizacion_nombre").any { c.optString(it).lowercase().contains(busqueda) }

    private fun aplicarFiltro() {
        val encontrados = compromisos.filter { coincide(it) }
        filtros.forEachIndexed { i, (nombre, condicion) ->
            chips.getOrNull(i)?.text = "$nombre (${encontrados.count(condicion)})"
        }
        val visibles = encontrados.filter(filtros[filtroActual].second)
        adaptador.actualizar(visibles)
        findViewById<RecyclerView>(R.id.lista).scrollToPosition(0)
        vacio.text = when {
            compromisos.isEmpty() -> nombrePeriodo?.let { "No tienes compromisos en el período $it." } ?: getString(R.string.sin_compromisos)
            busqueda.isNotEmpty() -> "No hay compromisos que coincidan con la búsqueda."
            else -> "No hay compromisos en \"${filtros[filtroActual].first}\"."
        }
        vacio.visibility = if (visibles.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun mostrar(json: JSONObject) {
        val resultados = json.getJSONArray("results")
        compromisos = (0 until resultados.length()).map { resultados.getJSONObject(it) }
            .sortedWith(compareByDescending<JSONObject> { it.optString("fecha_comprometida") }.thenByDescending { it.optInt("id_compromiso") })
        aplicarFiltro()

        val vencidos = compromisos.count { it.optBoolean("vencido") }
        proximos.visibility = if (vencidos > 0) View.VISIBLE else View.GONE
        Formato.insignia(proximos, "$vencidos vencido(s)", "#DC3545")
    }

    private fun opciones(compromiso: JSONObject) {
        if (compromiso.optBoolean("aprobada")) {
            abrirEvidencias(compromiso, true)
            return
        }
        val actual = compromiso.optString("estado_progreso")
        val cambios = estados.filter { it.first != actual }
        val hoja = BottomSheetDialog(this)
        val vista = layoutInflater.inflate(R.layout.dialogo_opciones, null)
        vista.findViewById<TextView>(R.id.codigo).text = compromiso.optString("codigo_actividad")
        vista.findViewById<TextView>(R.id.solicitud).text = compromiso.optString("solicitud")
        Formato.estadoCompromiso(vista.findViewById(R.id.estadoActual), actual, compromiso.optString("estado_progreso_texto"))
        vista.findViewById<View>(R.id.botonEvidencias).setOnClickListener {
            hoja.dismiss()
            abrirEvidencias(compromiso, false)
        }
        vista.findViewById<View>(R.id.botonCancelar).setOnClickListener { hoja.dismiss() }
        val contenedor = vista.findViewById<ViewGroup>(R.id.estados)
        cambios.forEach { estado ->
            val (descripcion, color) = detallesEstado.getValue(estado.first)
            val fila = layoutInflater.inflate(R.layout.item_opcion_estado, contenedor, false)
            fila.findViewById<TextView>(R.id.nombre).text = estado.second
            fila.findViewById<TextView>(R.id.descripcion).text = descripcion
            fila.findViewById<View>(R.id.punto).backgroundTintList = ColorStateList.valueOf(Color.parseColor(color))
            fila.setOnClickListener {
                hoja.dismiss()
                confirmarEstado(compromiso, estado)
            }
            contenedor.addView(fila)
        }
        hoja.setContentView(vista)
        hoja.setOnShowListener {
            hoja.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.setBackgroundColor(Color.TRANSPARENT)
            hoja.behavior.state = BottomSheetBehavior.STATE_EXPANDED
            hoja.behavior.skipCollapsed = true
        }
        hoja.show()
    }

    private fun confirmarEstado(compromiso: JSONObject, estado: Pair<String, String>) {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("¿Cambiar el estado?")
            .setContentText("El compromiso pasará a \"${estado.second}\" y se actualizará su actividad.")
            .setConfirmText("Sí, cambiar")
            .setCancelText("Cancelar")
            .setConfirmClickListener { dialogo ->
                dialogo.changeAlertType(SweetAlertDialog.PROGRESS_TYPE)
                dialogo.setTitleText("Guardando…").setContentText("")
                api.publicar("compromisos/${compromiso.getInt("id_compromiso")}/progreso/", JSONObject().put("estado_progreso", estado.first), {
                    dialogo.setTitleText("Compromiso actualizado").setContentText("Quedó en estado ${estado.second}.")
                        .setConfirmText("Cerrar").showCancelButton(false).setConfirmClickListener { it.dismissWithAnimation() }
                        .changeAlertType(SweetAlertDialog.SUCCESS_TYPE)
                    cargar()
                }, { mensaje ->
                    dialogo.setTitleText("No se pudo cambiar").setContentText(mensaje)
                        .setConfirmText("Cerrar").showCancelButton(false).setConfirmClickListener { it.dismissWithAnimation() }
                        .changeAlertType(SweetAlertDialog.ERROR_TYPE)
                })
            }
            .show()
    }

    private fun abrirEvidencias(c: JSONObject, aprobada: Boolean) {
        startActivity(Intent(this, Evidencias::class.java)
            .putExtra(Evidencias.ID, c.getInt("id_actividad"))
            .putExtra(Evidencias.CODIGO, c.optString("codigo_actividad"))
            .putExtra(Evidencias.SOLICITUD, c.optString("solicitud"))
            .putExtra(Evidencias.DETALLE, "Compromiso para el ${Formato.fecha(c.optString("fecha_comprometida"))} · ${c.optString("organizacion_nombre")}")
            .putExtra(Evidencias.APROBADA, aprobada)
            .putExtra(Evidencias.BLOQUEO, c.optString("bloqueo_evidencias")))
    }

    private fun confirmarSalida() {
        SweetAlertDialog(this, SweetAlertDialog.WARNING_TYPE)
            .setTitleText("Cerrar sesión")
            .setContentText("¿Quieres salir de la aplicación?")
            .setConfirmText("Salir")
            .setCancelText("Cancelar")
            .setConfirmClickListener {
                it.dismissWithAnimation()
                sesion.cerrar()
                startActivity(Intent(this, Login::class.java))
                finish()
            }
            .show()
    }

    private fun dp(valor: Int) = (valor * resources.displayMetrics.density).toInt()

    inner class Adaptador : RecyclerView.Adapter<Adaptador.Fila>() {
        private var datos: List<JSONObject> = emptyList()

        fun actualizar(nuevos: List<JSONObject>) {
            datos = nuevos
            notifyDataSetChanged()
        }

        inner class Fila(v: View) : RecyclerView.ViewHolder(v) {
            val franja: View = v.findViewById(R.id.franja)
            val fecha: TextView = v.findViewById(R.id.fecha)
            val estado: TextView = v.findViewById(R.id.estado)
            val solicitud: TextView = v.findViewById(R.id.solicitud)
            val detalle: TextView = v.findViewById(R.id.detalle)
        }

        override fun onCreateViewHolder(padre: ViewGroup, tipo: Int) =
            Fila(LayoutInflater.from(padre.context).inflate(R.layout.item_compromiso, padre, false))

        override fun getItemCount() = datos.size

        override fun onBindViewHolder(fila: Fila, posicion: Int) {
            val c = datos[posicion]
            val vencido = c.optBoolean("vencido")
            fila.fecha.text = "${Formato.fecha(c.optString("fecha_comprometida"))}${if (vencido) "  · Vencido" else ""}"
            fila.fecha.setTextColor(Color.parseColor(if (vencido) "#DC3545" else "#212529"))
            if (c.optBoolean("aprobada")) Formato.insignia(fila.estado, "Aprobada", "#198754")
            else Formato.estadoCompromiso(fila.estado, c.optString("estado_progreso"), c.optString("estado_progreso_texto"))
            fila.solicitud.text = c.optString("solicitud")
            fila.detalle.text = "${c.optString("codigo_actividad")} · ${c.optString("organizacion_nombre")}"
            fila.franja.setBackgroundColor(Color.parseColor(if (vencido) "#DC3545" else "#8B1D19"))
            fila.itemView.setOnClickListener { opciones(c) }
        }
    }
}
