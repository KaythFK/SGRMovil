package com.sgr.movil

import android.content.Context

/** Guarda los tokens y el nombre del profesional en las preferencias privadas de la app. */
class Sesion(context: Context) {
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

    val iniciada: Boolean
        get() = !acceso.isNullOrEmpty() && !renovacion.isNullOrEmpty()

    fun cerrar() = datos.edit().clear().apply()
}
