package cl.duoc.sabaterreno.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Comprueba si en una dirección hay un servidor de Saba Terreno.
 *
 * Se usa antes de guardar una dirección escrita a mano: no tiene sentido
 * dejar apuntando la app a un sitio que no responde, y el error aparecería
 * después, lejos de donde se escribió.
 *
 * Hace la llamada con su propio cliente, sin pasar por [InterceptorDeHost] ni
 * por [DireccionServidor]: así se puede probar una dirección candidata sin
 * mover todavía a dónde apunta la aplicación.
 */
object ProbadorServidor {

    /** Corto a propósito: esto ocurre con alguien mirando la pantalla. */
    private const val ESPERA_SEGUNDOS = 4L

    private val cliente: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(ESPERA_SEGUNDOS, TimeUnit.SECONDS)
            .readTimeout(ESPERA_SEGUNDOS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Qué se encontró al otro lado. */
    sealed interface Resultado {
        /** Responde y es de los nuestros. */
        data class Correcto(val servicio: String, val version: String) : Resultado

        /** Algo responde, pero no es Saba Terreno. */
        data object NoEsSaba : Resultado

        /** No respondió nadie. */
        data class SinRespuesta(val detalle: String?) : Resultado
    }

    /**
     * Pregunta por la sonda de salud del servicio de incidencias (8001).
     *
     * Basta con uno: los dos microservicios corren en el mismo computador, así
     * que si responde el de incidencias, el de operaciones está al lado.
     */
    suspend fun probar(host: String): Resultado = withContext(Dispatchers.IO) {
        val peticion = Request.Builder()
            .url("http://${host.trim()}:8001/salud")
            .get()
            .build()

        try {
            cliente.newCall(peticion).execute().use { respuesta ->
                if (!respuesta.isSuccessful) return@withContext Resultado.NoEsSaba
                val cuerpo = respuesta.body?.string().orEmpty()
                val salud = runCatching {
                    ClienteHttp.json.decodeFromString(SaludDto.serializer(), cuerpo)
                }.getOrNull() ?: return@withContext Resultado.NoEsSaba

                if (!salud.servicio.startsWith("servicio-")) {
                    Resultado.NoEsSaba
                } else {
                    Resultado.Correcto(salud.servicio, salud.version)
                }
            }
        } catch (e: Exception) {
            Resultado.SinRespuesta(e.message)
        }
    }
}
