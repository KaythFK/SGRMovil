package com.sgr.movil

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import cn.pedant.SweetAlert.SweetAlertDialog
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File

class Evidencias : AppCompatActivity() {

    companion object {
        const val ID = "id_actividad"
        const val CODIGO = "codigo"
        const val SOLICITUD = "solicitud"
        const val DETALLE = "detalle"
        const val APROBADA = "aprobada"
        private const val TAMANO_MAXIMO = 10 * 1024 * 1024
        private const val LADO_MAXIMO = 1600
    }

    private lateinit var api: Api
    private var idActividad = 0
    private var fotoUri: Uri? = null

    private val tomarFoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { tomada ->
        val uri = fotoUri
        if (tomada && uri != null) prepararImagen(uri)
    }

    private val elegirArchivo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val tipo = contentResolver.getType(uri) ?: ""
            if (tipo == "application/pdf") prepararPdf(uri) else prepararImagen(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_evidencias)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.evidencias)) { v, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val d = resources.displayMetrics.density
            findViewById<View>(R.id.cabecera).setPadding((4 * d).toInt(), barras.top + (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
            v.setPadding(barras.left, 0, barras.right, barras.bottom)
            insets
        }

        api = Api(this)
        idActividad = intent.getIntExtra(ID, 0)
        findViewById<TextView>(R.id.codigo).text = intent.getStringExtra(CODIGO)
        findViewById<TextView>(R.id.solicitud).text = intent.getStringExtra(SOLICITUD)
        findViewById<TextView>(R.id.detalle).text = intent.getStringExtra(DETALLE)
        findViewById<ImageButton>(R.id.volver).setOnClickListener { finish() }
        findViewById<Button>(R.id.tomarFoto).setOnClickListener { abrirCamara() }
        findViewById<Button>(R.id.elegirArchivo).setOnClickListener {
            elegirArchivo.launch(arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf"))
        }
        if (intent.getBooleanExtra(APROBADA, false)) bloquear()
        cargar()
    }

    private fun bloquear() {
        findViewById<View>(R.id.botones).visibility = View.GONE
        findViewById<View>(R.id.ayuda).visibility = View.GONE
        findViewById<TextView>(R.id.bloqueo).apply {
            text = "Esta actividad ya tiene una evidencia aprobada. No se pueden adjuntar más archivos."
            visibility = View.VISIBLE
        }
    }

    private fun cargar() {
        api.obtenerLista("actividades/$idActividad/evidencias/", { mostrar(it) }, { mensaje ->
            alerta(SweetAlertDialog.ERROR_TYPE, "No se pudieron cargar", mensaje)
        })
    }

    private fun mostrar(evidencias: JSONArray) {
        val contenedor = findViewById<LinearLayout>(R.id.lista)
        contenedor.removeAllViews()
        var aprobada = false
        for (i in 0 until evidencias.length()) {
            val e = evidencias.getJSONObject(i)
            val fila = LayoutInflater.from(this).inflate(R.layout.item_evidencia, contenedor, false)
            fila.findViewById<TextView>(R.id.archivo).text = e.optString("archivo")
            fila.findViewById<TextView>(R.id.fecha).text = "Subida el ${Formato.fecha(e.optString("fecha"))}"
            Formato.estadoEvidencia(fila.findViewById(R.id.estado), e.optString("estado_revision"), e.optString("estado_revision_texto"))
            contenedor.addView(fila)
            if (e.optString("estado_revision") == "APROBADO") aprobada = true
        }
        findViewById<View>(R.id.vacio).visibility = if (evidencias.length() == 0) View.VISIBLE else View.GONE
        if (aprobada) bloquear()
    }

    private fun abrirCamara() {
        val carpeta = File(cacheDir, "fotos").apply { mkdirs() }
        val archivo = File(carpeta, "evidencia_${System.currentTimeMillis()}.jpg")
        fotoUri = FileProvider.getUriForFile(this, "$packageName.archivos", archivo)
        tomarFoto.launch(fotoUri!!)
    }

    /** Reduce la imagen a un lado máximo de 1600 px y la envía como JPEG, para que suba rápido y pese menos de 10 MB. */
    private fun prepararImagen(uri: Uri) {
        try {
            val opciones = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opciones) }
            var muestra = 1
            while (maxOf(opciones.outWidth, opciones.outHeight) / muestra > LADO_MAXIMO * 2) muestra *= 2
            val imagen = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestra })
            } ?: return alerta(SweetAlertDialog.ERROR_TYPE, "Archivo inválido", "No se pudo leer la imagen seleccionada.")
            val escala = minOf(1f, LADO_MAXIMO.toFloat() / maxOf(imagen.width, imagen.height))
            val final = if (escala < 1f) Bitmap.createScaledBitmap(imagen, (imagen.width * escala).toInt(), (imagen.height * escala).toInt(), true) else imagen
            val bytes = ByteArrayOutputStream().also { final.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
            subir("evidencia_${System.currentTimeMillis()}.jpg", "image/jpeg", bytes)
        } catch (e: Exception) {
            alerta(SweetAlertDialog.ERROR_TYPE, "Archivo inválido", "No se pudo leer la imagen seleccionada.")
        }
    }

    private fun prepararPdf(uri: Uri) {
        var nombre = "evidencia.pdf"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) nombre = cursor.getString(0) ?: nombre
        }
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
        when {
            bytes == null -> alerta(SweetAlertDialog.ERROR_TYPE, "Archivo inválido", "No se pudo leer el documento.")
            bytes.size > TAMANO_MAXIMO -> alerta(SweetAlertDialog.WARNING_TYPE, "Archivo muy pesado", "El tamaño máximo permitido es de 10 MB.")
            else -> subir(nombre, "application/pdf", bytes)
        }
    }

    private fun subir(nombre: String, tipo: String, bytes: ByteArray) {
        val dialogo = SweetAlertDialog(this, SweetAlertDialog.PROGRESS_TYPE).apply {
            titleText = "Subiendo evidencia…"
            setCancelable(false)
            show()
        }
        api.subirArchivo("actividades/$idActividad/evidencias/", nombre, tipo, bytes, {
            dialogo.setTitleText("Evidencia registrada").setContentText("Quedó pendiente de revisión del Delegado.")
                .setConfirmText("Cerrar").showCancelButton(false).setConfirmClickListener { it.dismissWithAnimation() }
                .changeAlertType(SweetAlertDialog.SUCCESS_TYPE)
            cargar()
        }, { mensaje ->
            dialogo.setTitleText("No se pudo subir").setContentText(mensaje)
                .setConfirmText("Cerrar").showCancelButton(false).setConfirmClickListener { it.dismissWithAnimation() }
                .changeAlertType(SweetAlertDialog.ERROR_TYPE)
        })
    }

    private fun alerta(tipo: Int, titulo: String, texto: String) {
        SweetAlertDialog(this, tipo).setTitleText(titulo).setContentText(texto).setConfirmText("Cerrar").show()
    }
}
