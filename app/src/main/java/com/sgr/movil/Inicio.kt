package com.sgr.movil

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import cn.pedant.SweetAlert.SweetAlertDialog
import org.json.JSONObject

/** Tubo de compromisos del profesional: cambia su estado y abre las evidencias de cada uno. */
class Inicio : AppCompatActivity() {

    private lateinit var api: Api
    private lateinit var sesion: Sesion
    private lateinit var vacio: TextView
    private lateinit var proximos: TextView
    private val adaptador = Adaptador()

    private val estados = listOf("INGRESADO" to "Ingresado", "PENDIENTE" to "Pendiente", "EN_PROCESO" to "En proceso", "REALIZADO" to "Realizado")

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

        findViewById<TextView>(R.id.saludo).text = "Bienvenido/a, ${sesion.nombre ?: "Profesional"}"
        findViewById<TextView>(R.id.subtitulo).text = sesion.delegacion ?: "Sistema de Gestión de Resultados"
        findViewById<ImageButton>(R.id.salir).setOnClickListener { confirmarSalida() }
    }

    override fun onResume() {
        super.onResume()
        cargar()
    }

    private fun cargar() {
        vacio.visibility = View.GONE
        api.obtener("compromisos/?tamano=100", { json -> mostrar(json) }, { mensaje ->
            adaptador.actualizar(emptyList())
            vacio.text = mensaje
            vacio.visibility = View.VISIBLE
        })
    }

    private fun mostrar(json: JSONObject) {
        val resultados = json.getJSONArray("results")
        val compromisos = (0 until resultados.length()).map { resultados.getJSONObject(it) }
        adaptador.actualizar(compromisos)
        vacio.text = getString(R.string.sin_compromisos)
        vacio.visibility = if (compromisos.isEmpty()) View.VISIBLE else View.GONE

        val vencidos = compromisos.count { it.optBoolean("vencido") }
        proximos.visibility = if (vencidos > 0) View.VISIBLE else View.GONE
        Formato.insignia(proximos, "$vencidos vencido(s)", "#DC3545")
    }

    private fun opciones(compromiso: JSONObject) {
        val codigo = compromiso.optString("codigo_actividad")
        if (compromiso.optBoolean("aprobada")) {
            abrirEvidencias(compromiso, true)
            return
        }
        val actual = compromiso.optString("estado_progreso")
        val cambios = estados.filter { it.first != actual }
        val textos = listOf("Subir o ver evidencias") + cambios.map { "Cambiar a: ${it.second}" }
        AlertDialog.Builder(this)
            .setTitle(codigo)
            .setItems(textos.toTypedArray()) { _, i ->
                if (i == 0) abrirEvidencias(compromiso, false) else confirmarEstado(compromiso, cambios[i - 1])
            }
            .setNegativeButton("Cancelar", null)
            .show()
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
            .putExtra(Evidencias.APROBADA, aprobada))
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
