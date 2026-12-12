package com.sgr.movil

import android.content.Context
import android.content.Intent
import com.android.volley.DefaultRetryPolicy
import com.android.volley.NetworkResponse
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.Response
import com.android.volley.VolleyError
import com.android.volley.toolbox.HttpHeaderParser
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.toolbox.Volley
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Conexión con la API del SGR. Agrega el token a cada solicitud y, si vence,
 * lo renueva una vez con el refresh token antes de volver a intentar.
 */
class Api(private val context: Context) {

    private val sesion = Sesion(context)

    companion object {
        private var cola: RequestQueue? = null
        val URL = BuildConfig.API_URL

        fun cola(context: Context): RequestQueue =
            cola ?: Volley.newRequestQueue(context.applicationContext).also { cola = it }

        /** Mensaje legible de un error de la API, que siempre responde en JSON. */
        fun mensaje(error: VolleyError): String {
            val respuesta = error.networkResponse ?: return "No se pudo conectar con el servidor. Revisa tu conexión a internet."
            return try {
                val json = JSONObject(String(respuesta.data, Charsets.UTF_8))
                val detalle = json.opt("detalle")
                when {
                    detalle is JSONObject -> primerMensaje(detalle)
                    detalle is JSONArray && detalle.length() > 0 -> detalle.getString(0)
                    else -> json.optString("mensaje", "Error ${respuesta.statusCode}.")
                }
            } catch (e: Exception) {
                "Error ${respuesta.statusCode} del servidor."
            }
        }

        private fun primerMensaje(detalle: JSONObject): String {
            val clave = detalle.keys().asSequence().firstOrNull() ?: return "La solicitud tiene datos inválidos."
            val valor = detalle.get(clave)
            return if (valor is JSONArray && valor.length() > 0) valor.getString(0) else valor.toString()
        }
    }

    fun obtener(ruta: String, ok: (JSONObject) -> Unit, error: (String) -> Unit) =
        enviar(Request.Method.GET, ruta, null, ok, error, true)

    fun obtenerLista(ruta: String, ok: (JSONArray) -> Unit, error: (String) -> Unit) {
        val solicitud = object : Request<JSONArray>(Method.GET, URL + ruta, Response.ErrorListener { e ->
            manejarError(e, { obtenerLista(ruta, ok, error) }, error, true)
        }) {
            override fun parseNetworkResponse(respuesta: NetworkResponse): Response<JSONArray> =
                Response.success(JSONArray(String(respuesta.data, Charsets.UTF_8)), HttpHeaderParser.parseCacheHeaders(respuesta))

            override fun deliverResponse(lista: JSONArray) = ok(lista)
            override fun getHeaders() = cabeceras()
        }
        cola(context).add(solicitud)
    }

    fun publicar(ruta: String, cuerpo: JSONObject, ok: (JSONObject) -> Unit, error: (String) -> Unit) =
        enviar(Request.Method.POST, ruta, cuerpo, ok, error, true)

    fun subirArchivo(ruta: String, nombre: String, tipo: String, bytes: ByteArray, ok: (JSONObject) -> Unit, error: (String) -> Unit) {
        val limite = "sgr" + System.currentTimeMillis()
        val cuerpo = ByteArrayOutputStream().apply {
            write("--$limite\r\n".toByteArray())
            write("Content-Disposition: form-data; name=\"archivo\"; filename=\"$nombre\"\r\n".toByteArray())
            write("Content-Type: $tipo\r\n\r\n".toByteArray())
            write(bytes)
            write("\r\n--$limite--\r\n".toByteArray())
        }.toByteArray()

        val solicitud = object : Request<JSONObject>(Method.POST, URL + ruta, Response.ErrorListener { e ->
            manejarError(e, { subirArchivo(ruta, nombre, tipo, bytes, ok, error) }, error, true)
        }) {
            override fun getBodyContentType() = "multipart/form-data; boundary=$limite"
            override fun getBody() = cuerpo
            override fun getHeaders() = cabeceras()
            override fun parseNetworkResponse(respuesta: NetworkResponse): Response<JSONObject> =
                Response.success(JSONObject(String(respuesta.data, Charsets.UTF_8)), HttpHeaderParser.parseCacheHeaders(respuesta))

            override fun deliverResponse(json: JSONObject) = ok(json)
        }
        solicitud.retryPolicy = DefaultRetryPolicy(60000, 0, 1f)
        cola(context).add(solicitud)
    }

    private fun enviar(metodo: Int, ruta: String, cuerpo: JSONObject?, ok: (JSONObject) -> Unit, error: (String) -> Unit, reintentar: Boolean) {
        val solicitud = object : JsonObjectRequest(metodo, URL + ruta, cuerpo, Response.Listener { ok(it) }, Response.ErrorListener { e ->
            manejarError(e, { enviar(metodo, ruta, cuerpo, ok, error, false) }, error, reintentar)
        }) {
            override fun getHeaders() = cabeceras()
        }
        solicitud.retryPolicy = DefaultRetryPolicy(20000, 0, 1f)
        cola(context).add(solicitud)
    }

    private fun cabeceras(): MutableMap<String, String> {
        val mapa = mutableMapOf("Accept" to "application/json")
        sesion.acceso?.let { mapa["Authorization"] = "Bearer $it" }
        return mapa
    }

    private fun manejarError(e: VolleyError, repetir: () -> Unit, error: (String) -> Unit, reintentar: Boolean) {
        if (e.networkResponse?.statusCode == 401 && reintentar) {
            renovar({ repetir() }, { cerrarSesion() })
        } else if (e.networkResponse?.statusCode == 401) {
            cerrarSesion()
        } else {
            error(mensaje(e))
        }
    }

    private fun renovar(ok: () -> Unit, fallo: () -> Unit) {
        val refresh = sesion.renovacion ?: return fallo()
        val solicitud = JsonObjectRequest(Request.Method.POST, URL + "token/refresh/", JSONObject().put("refresh", refresh),
            { json ->
                sesion.acceso = json.getString("access")
                sesion.renovacion = json.optString("refresh", refresh)
                ok()
            },
            { fallo() })
        cola(context).add(solicitud)
    }

    private fun cerrarSesion() = abrirLogin("Tu sesión venció. Ingresa nuevamente.")

    /** Anula la sesión en el servidor y vuelve al ingreso. */
    fun salir(aviso: String? = null) {
        sesion.renovacion?.let {
            cola(context).add(JsonObjectRequest(Request.Method.POST, URL + "token/cerrar/", JSONObject().put("refresh", it), {}, {}))
        }
        abrirLogin(aviso)
    }

    private fun abrirLogin(aviso: String?) {
        sesion.cerrar()
        val intent = Intent(context, Login::class.java)
            .putExtra(Login.AVISO, aviso)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
    }
}
