package com.sgr.movil

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.animation.doOnEnd

@SuppressLint("CustomSplashScreen")
class Carga : AppCompatActivity() {

    private val animaciones = mutableListOf<ValueAnimator>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_carga)

        val marca = findViewById<View>(R.id.marca)
        val textos = listOf(findViewById<View>(R.id.titulo), findViewById<View>(R.id.subtitulo))
        marca.alpha = 0f
        marca.scaleX = 0.8f
        marca.scaleY = 0.8f
        marca.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(DecelerateInterpolator()).start()
        textos.forEach {
            it.alpha = 0f
            it.translationY = 20f
            it.animate().alpha(1f).translationY(0f).setStartDelay(300).setDuration(600).start()
        }

        animaciones += ObjectAnimator.ofFloat(findViewById(R.id.anillo), View.ROTATION, 0f, 360f).apply {
            duration = 1000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator(); start()
        }

        val sesion = Sesion(this)
        val estado = findViewById<TextView>(R.id.estado)
        estado.text = if (sesion.iniciada) "Cargando tus compromisos…" else "Cargando…"
        animaciones += ObjectAnimator.ofInt(findViewById<ProgressBar>(R.id.barra), "progress", 0, 100).apply {
            duration = 1800
            interpolator = DecelerateInterpolator()
            doOnEnd { continuar(sesion) }
            start()
        }
    }

    private fun continuar(sesion: Sesion) {
        if (isFinishing) return
        startActivity(Intent(this, if (sesion.iniciada) Inicio::class.java else Login::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        animaciones.forEach { it.cancel() }
        super.onDestroy()
    }
}
