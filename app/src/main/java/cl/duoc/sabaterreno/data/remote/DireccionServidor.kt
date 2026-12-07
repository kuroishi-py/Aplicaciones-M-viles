package cl.duoc.sabaterreno.data.remote

import cl.duoc.sabaterreno.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.Response

/** De dónde salió la dirección que la app está usando. */
enum class OrigenDireccion(val etiqueta: String) {
    /** La que quedó compilada: el emulador o el cable. */
    POR_DEFECTO("Valor por defecto"),

    /** La encontró sola en la red Wi-Fi. */
    DESCUBIERTA("Encontrada en la red"),

    /** La escribió una persona en la pantalla de ajustes. */
    MANUAL("Escrita a mano")
}

/**
 * Dónde está el servidor, ahora mismo.
 *
 * Antes la dirección se congelaba al compilar (`-PsabaHost=...`), así que
 * cambiar de red obligaba a recompilar. Ahora vive aquí y se puede mover en
 * caliente: la app la descubre en la red al abrir, o la persona la escribe
 * en la pantalla de ajustes, y las peticiones siguientes ya salen hacia ahí.
 *
 * Es un objeto con estado mutable a propósito, y por eso `@Volatile`: lo
 * escribe el hilo que descubre o guarda la dirección, y lo leen los hilos de
 * OkHttp en cada petición.
 */
object DireccionServidor {

    /** Lo que quedó compilado: 10.0.2.2 en el emulador, o lo que se pasó por Gradle. */
    val porDefecto: String = BuildConfig.HOST_POR_DEFECTO

    @Volatile
    var host: String = porDefecto
        private set

    @Volatile
    var origen: OrigenDireccion = OrigenDireccion.POR_DEFECTO
        private set

    private val _cambios = MutableStateFlow(0L)

    /**
     * Avisa cada vez que la app pasa a apuntar a otro servidor.
     *
     * Las pantallas que viven de la red se sincronizan al nacer, y eso ocurre
     * antes de que termine el descubrimiento o de que alguien conceda el
     * permiso de red local. Sin este aviso se quedarían en «Sin conexión»
     * aunque la dirección correcta ya estuviera puesta, y habría que
     * refrescar a mano: justo lo que se quería evitar.
     *
     * Lleva un contador y no la dirección porque lo que interesa es el hecho
     * de que cambió; quien lo escuche ya sabe dónde leerla.
     */
    val cambios: StateFlow<Long> = _cambios.asStateFlow()

    /** Cambia el servidor al que apunta la app, desde este momento. */
    fun apuntarA(nuevoHost: String, origen: OrigenDireccion) {
        mover(nuevoHost.trim(), origen)
    }

    /** Vuelve a la dirección compilada. */
    fun volverAlPorDefecto() {
        mover(porDefecto, OrigenDireccion.POR_DEFECTO)
    }

    private fun mover(nuevoHost: String, nuevoOrigen: OrigenDireccion) {
        val cambioDeVerdad = nuevoHost != host
        host = nuevoHost
        origen = nuevoOrigen
        // Sólo si la dirección es otra: repetir la misma no da nada nuevo que
        // sincronizar y provocaría una ronda de peticiones de más.
        if (cambioDeVerdad) _cambios.value = _cambios.value + 1
    }

    /**
     * ¿Tiene forma de dirección usable?
     *
     * No valida que exista: para eso se le pregunta a `/salud`. Sólo descarta
     * lo que OkHttp no podría construir, como espacios o una cadena vacía.
     */
    fun pareceValida(texto: String): Boolean {
        val limpio = texto.trim()
        if (limpio.isEmpty() || limpio.length > 253) return false
        if (limpio.any { it.isWhitespace() }) return false
        // Ni esquema ni puerto ni ruta: aquí va sólo el host.
        if (limpio.contains("://") || limpio.contains("/") || limpio.contains(":")) return false
        return limpio.all { it.isLetterOrDigit() || it == '.' || it == '-' }
    }
}

/**
 * Reescribe el host de cada petición con el que tenga [DireccionServidor].
 *
 * La URL base de Retrofit se fija al construirlo y no se puede cambiar
 * después, así que en vez de rehacer el cliente cada vez que cambia el
 * servidor, se deja una dirección de relleno en la URL base y se sustituye
 * aquí. El **puerto se conserva**: viene de la URL base y distingue al
 * servicio de incidencias (8001) del de operaciones (8002).
 *
 * Sólo se instala en los clientes de los microservicios propios. El de la API
 * externa de clima no lo lleva, porque su dirección es fija y pública.
 */
class InterceptorDeHost : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val destino = DireccionServidor.host
        if (destino.isBlank() || original.url.host == destino) {
            return chain.proceed(original)
        }
        val url = original.url.newBuilder().host(destino).build()
        return chain.proceed(original.newBuilder().url(url).build())
    }
}
