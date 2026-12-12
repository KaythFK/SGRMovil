package com.sgr.movil

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity

/** Guarda los tokens y el nombre del profesional en las preferencias privadas de la app. */
class Sesion(context: Context) {

    companion object {
        const val MINUTOS_SIN_USO = 40
        const val AVISO_INACTIVIDAD = "Tu sesión se cerró por inactividad. Ingresa nuevamente."
    }

    private val datos = context.getSharedPreferences("sesion_sgr", Context.MODE_PRIVATE)

    var acceso: String?
        get() = datos.getString("acceso", null)
        set(valor) = datos.edit().putString("acceso", valor).apply()

    var renovacion: String?
        get() = datos.getString("renovacion", null)
        set(valor) = datos.edit().putString("renovacion", valor).apply()

    var nombre: String?
        get() = datos.getString("nombre", null)
        set(valor) = datos.edit().putString("nombre", valor).apply()

    var delegacion: String?
        get() = datos.getString("delegacion", null)
        set(valor) = datos.edit().putString("delegacion", valor).apply()

    private val conTokens: Boolean
        get() = !acceso.isNullOrEmpty() && !renovacion.isNullOrEmpty()

    /** Milisegundos que quedan antes de cerrar la sesión por inactividad. */
    val restante: Long
        get() {
            val limite = MINUTOS_SIN_USO * 60_000L
            val sinUso = System.currentTimeMillis() - datos.getLong("ultimo_uso", 0)
            return if (sinUso in 0 until limite) limite - sinUso else 0
        }

    val inactiva: Boolean
        get() = conTokens && restante == 0L

    val iniciada: Boolean
        get() = conTokens && restante > 0

    fun registrarUso() = datos.edit().putLong("ultimo_uso", System.currentTimeMillis()).apply()

    fun cerrar() = datos.edit().clear().apply()
}

/** Pantalla que exige sesión: la cierra si pasan demasiados minutos sin uso, también con la app en segundo plano. */
abstract class PantallaConSesion : AppCompatActivity() {
    private val reloj = Handler(Looper.getMainLooper())
    private val revision = Runnable { revisarInactividad() }

    override fun onResume() {
        super.onResume()
        revisarInactividad()
        if (!isFinishing) Sesion(this).registrarUso()
    }

    override fun onPause() {
        reloj.removeCallbacks(revision)
        super.onPause()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        val sesion = Sesion(this)
        if (sesion.iniciada) sesion.registrarUso()
    }

    private fun revisarInactividad() {
        val restante = Sesion(this).restante
        if (restante > 0) {
            reloj.postDelayed(revision, restante)
        } else {
            Api(this).salir(Sesion.AVISO_INACTIVIDAD)
            finish()
        }
    }
}
