package com.sgr.movil

import android.content.res.ColorStateList
import android.graphics.Color
import android.widget.TextView

/** Colores y textos compartidos por las pantallas, con la misma paleta de insignias que la web. */
object Formato {

    fun fecha(valor: String?): String {
        if (valor.isNullOrEmpty() || valor == "null") return "Sin fecha"
        val partes = valor.take(10).split("-")
        return if (partes.size == 3) "${partes[2]}/${partes[1]}/${partes[0]}" else valor
    }

    fun insignia(vista: TextView, texto: String, color: String, textoOscuro: Boolean = false) {
        vista.text = texto
        vista.backgroundTintList = ColorStateList.valueOf(Color.parseColor(color))
        vista.setTextColor(if (textoOscuro) Color.parseColor("#212529") else Color.WHITE)
    }

    fun estadoCompromiso(vista: TextView, estado: String, texto: String) = when (estado) {
        "PENDIENTE" -> insignia(vista, texto, "#FFC107", true)
        "EN_PROCESO" -> insignia(vista, texto, "#0DCAF0", true)
        "REALIZADO" -> insignia(vista, texto, "#198754")
        else -> insignia(vista, texto, "#6C757D")
    }

    fun estadoActividad(vista: TextView, estado: String) = when (estado) {
        "EN_PROCESO" -> insignia(vista, "En proceso", "#0DCAF0", true)
        "FINALIZADA" -> insignia(vista, "Finalizada", "#198754")
        else -> insignia(vista, "Pendiente", "#FFC107", true)
    }

    fun estadoEvidencia(vista: TextView, estado: String, texto: String) = when (estado) {
        "APROBADO" -> insignia(vista, texto, "#198754")
        "RECHAZADO" -> insignia(vista, texto, "#DC3545")
        "REVISADO" -> insignia(vista, texto, "#0DCAF0", true)
        else -> insignia(vista, texto, "#FFC107", true)
    }
}
