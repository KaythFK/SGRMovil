package com.sgr.movil

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.util.Log
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.toolbox.JsonObjectRequest
import org.json.JSONObject

class Login : AppCompatActivity() {

    companion object {
        const val AVISO = "aviso"
    }

    private lateinit var sesion: Sesion
    private lateinit var carga: View
    private lateinit var aviso: TextView
    private lateinit var btnEntrar: Button
    private val animaciones = mutableListOf<ValueAnimator>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sesion = Sesion(this)
        if (sesion.iniciada) {
            abrirInicio()
            return
        }
        if (sesion.inactiva) {
            sesion.cerrar()
            intent.putExtra(AVISO, Sesion.AVISO_INACTIVIDAD)
        }
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.login)) { v, insets ->
            val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(barras.left, barras.top, barras.right, barras.bottom)
            insets
        }

        carga = findViewById(R.id.carga)
        aviso = findViewById(R.id.aviso)
        btnEntrar = findViewById(R.id.entrar)
        val etCorreo = findViewById<EditText>(R.id.correo)
        val etClave = findViewById<EditText>(R.id.clave)

        intent.getStringExtra(AVISO)?.let { mostrarAviso(it) }

        btnEntrar.setOnClickListener {
            val correo = etCorreo.text.toString().trim()
            val clave = etClave.text.toString()
            when {
                correo.isEmpty() || clave.isEmpty() -> mostrarAviso("Por favor, ingresa tu usuario y tu contraseña.")
                !Patterns.EMAIL_ADDRESS.matcher(correo).matches() -> mostrarAviso("Ingresa un correo válido.")
                else -> ingresar(correo, clave)
            }
        }

        findViewById<View>(R.id.escena).post { animarEscena() }
    }

    private fun mostrarAviso(texto: String) {
        aviso.text = "⚠  $texto"
        aviso.visibility = View.VISIBLE
    }

    private fun ingresar(correo: String, clave: String) {
        aviso.visibility = View.GONE
        mostrarCarga(true)
        val cuerpo = JSONObject().put("username", correo).put("password", clave)
        val solicitud = JsonObjectRequest(Request.Method.POST, Api.URL + "token/", cuerpo,
            { json ->
                if (json.optString("rol") != "Profesional") {
                    mostrarCarga(false)
                    mostrarAviso("Esta aplicación es solo para el perfil Profesional. Usa el sistema web con tu perfil.")
                    return@JsonObjectRequest
                }
                sesion.acceso = json.getString("access")
                sesion.renovacion = json.getString("refresh")
                sesion.registrarUso()
                cargarPerfil()
            },
            { error ->
                Log.w("SGR", "Error al iniciar sesión", error)
                mostrarCarga(false)
                mostrarAviso(Api.mensaje(error))
            })
        solicitud.retryPolicy = DefaultRetryPolicy(20000, 0, 1f)
        Api.cola(this).add(solicitud)
    }

    private fun cargarPerfil() {
        Api(this).obtener("perfil/", { json ->
            sesion.nombre = json.optString("nombre")
            sesion.delegacion = json.optString("delegacion").takeIf { it != "null" }
            abrirInicio()
        }, { mensaje ->
            sesion.cerrar()
            mostrarCarga(false)
            mostrarAviso(mensaje)
        })
    }

    private fun abrirInicio() {
        startActivity(Intent(this, Inicio::class.java))
        finish()
    }

    private fun mostrarCarga(visible: Boolean) {
        carga.visibility = if (visible) View.VISIBLE else View.GONE
        btnEntrar.isEnabled = !visible
        if (visible) {
            animaciones += ObjectAnimator.ofFloat(carga.findViewById(R.id.anillo), View.ROTATION, 0f, 360f).apply {
                duration = 1000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator(); start()
            }
            animaciones += ObjectAnimator.ofFloat(carga.findViewById(R.id.logoCarga), View.ALPHA, 1f, 0.75f).apply {
                duration = 800; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; start()
            }
        }
    }

    /** Ubica el haz y la luz sobre la lámpara del faro y anima el faro y las olas, como en el login web. */
    private fun animarEscena() {
        val faro = findViewById<ImageView>(R.id.faro)
        val haz = findViewById<ImageView>(R.id.haz)
        val luz = findViewById<View>(R.id.luz)
        val lamparaX = faro.x + faro.width * 0.5f
        val lamparaY = faro.y + faro.height * (41f / 300f)

        haz.x = lamparaX - haz.width
        haz.y = lamparaY - haz.height / 2f
        haz.pivotX = haz.width.toFloat()
        haz.pivotY = haz.height / 2f
        luz.x = lamparaX - luz.width / 2f
        luz.y = lamparaY - luz.height / 2f

        animaciones += ObjectAnimator.ofFloat(haz, View.ROTATION, -10f, 10f).apply {
            duration = 3000; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; start()
        }
        animaciones += ObjectAnimator.ofFloat(haz, View.ALPHA, 0.9f, 0.55f).apply {
            duration = 3000; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; start()
        }
        animaciones += ObjectAnimator.ofFloat(luz, View.ALPHA, 1f, 0.55f).apply {
            duration = 1500; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; start()
        }
        animarOla(R.id.ola1, R.drawable.ola1, 22000, false)
        animarOla(R.id.ola2, R.drawable.ola2, 15000, true)
        animarOla(R.id.ola3, R.drawable.ola3, 10000, false)
    }

    private fun animarOla(id: Int, dibujo: Int, duracion: Long, alReves: Boolean) {
        val contenedor = findViewById<LinearLayout>(id)
        val ancho = contenedor.width
        contenedor.layoutParams = contenedor.layoutParams.apply { width = ancho * 2 }
        repeat(2) {
            contenedor.addView(ImageView(this).apply {
                setImageResource(dibujo)
                scaleType = ImageView.ScaleType.FIT_XY
                layoutParams = LinearLayout.LayoutParams(ancho, LinearLayout.LayoutParams.MATCH_PARENT)
            })
        }
        val (desde, hasta) = if (alReves) -ancho.toFloat() to 0f else 0f to -ancho.toFloat()
        animaciones += ObjectAnimator.ofFloat(contenedor, View.TRANSLATION_X, desde, hasta).apply {
            duration = duracion; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator(); start()
        }
    }

    override fun onDestroy() {
        animaciones.forEach { it.cancel() }
        super.onDestroy()
    }
}
