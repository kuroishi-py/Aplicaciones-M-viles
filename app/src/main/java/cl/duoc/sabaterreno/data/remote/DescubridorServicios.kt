package cl.duoc.sabaterreno.data.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import kotlin.coroutines.resume

/**
 * Busca los microservicios en la red local, sin que nadie escriba una IP.
 *
 * Los servicios se anuncian por **mDNS** con el tipo `_sabaterreno._tcp`
 * —el mismo mecanismo con que aparecen solas las impresoras—, y aquí se
 * escucha ese anuncio para quedarse con la dirección del computador que los
 * está sirviendo.
 *
 * Dos cosas que conviene saber al defenderlo:
 *
 *  * **Sólo hace falta el host.** Los dos servicios corren en el mismo
 *    computador y sus puertos son fijos (8001 y 8002), así que basta con
 *    encontrar uno para saber dónde están los dos.
 *  * **Puede fallar y no pasa nada.** Muchas redes de universidad y de
 *    empresa bloquean el tráfico multicast entre clientes, y entonces mDNS
 *    no funciona por mucho que todo esté bien configurado. Por eso la app
 *    siempre deja escribir la dirección a mano.
 */
class DescubridorServicios(private val context: Context) {

    companion object {
        const val TIPO_SERVICIO = "_sabaterreno._tcp."

        /** Cinco segundos: más que eso y quien abre la app cree que se colgó. */
        const val ESPERA_POR_DEFECTO_MS = 5_000L
    }

    /**
     * Devuelve la dirección del computador que sirve los microservicios, o
     * null si no se encontró ninguno antes de que se acabe el tiempo.
     *
     * Nunca lanza: un fallo de red se trata como «no encontrado».
     */
    suspend fun buscar(esperaMs: Long = ESPERA_POR_DEFECTO_MS): String? = try {
        withTimeoutOrNull(esperaMs) { escuchar() }
    } catch (_: TimeoutCancellationException) {
        null
    } catch (_: Exception) {
        null
    }

    private suspend fun escuchar(): String? = suspendCancellableCoroutine { continuacion ->
        val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        if (nsd == null) {
            continuacion.resume(null)
            return@suspendCancellableCoroutine
        }

        // En varios teléfonos el multicast se filtra para ahorrar batería, y
        // sin este permiso temporal el anuncio nunca llega.
        val candado = runCatching {
            val wifi = context.applicationContext
                .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifi?.createMulticastLock("saba-descubrimiento")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        }.getOrNull()

        var entregado = false
        fun entregar(host: String?) {
            if (entregado) return
            entregado = true
            if (continuacion.isActive) continuacion.resume(host)
        }

        val escuchaDescubrimiento = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(tipo: String) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                // Encontrarlo sólo da el nombre; hay que resolverlo para
                // obtener la dirección y el puerto.
                resolver(nsd, info, ::entregar)
            }

            override fun onServiceLost(info: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(tipo: String) = Unit

            override fun onStartDiscoveryFailed(tipo: String, codigo: Int) = entregar(null)
            override fun onStopDiscoveryFailed(tipo: String, codigo: Int) = Unit
        }

        runCatching {
            nsd.discoverServices(TIPO_SERVICIO, NsdManager.PROTOCOL_DNS_SD, escuchaDescubrimiento)
        }.onFailure { entregar(null) }

        continuacion.invokeOnCancellation {
            runCatching { nsd.stopServiceDiscovery(escuchaDescubrimiento) }
            runCatching { candado?.release() }
        }
    }

    @Suppress("DEPRECATION") // resolveService es la vía compatible desde API 26
    private fun resolver(
        nsd: NsdManager,
        info: NsdServiceInfo,
        entregar: (String?) -> Unit
    ) {
        val escucha = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, codigo: Int) = Unit

            override fun onServiceResolved(resuelto: NsdServiceInfo) {
                direccionDe(resuelto)?.let(entregar)
            }
        }
        runCatching { nsd.resolveService(info, escucha) }
    }

    /**
     * La IPv4 del servicio resuelto.
     *
     * Se descarta IPv6 a propósito: los microservicios escuchan en 0.0.0.0 y
     * una dirección IPv6 de enlace local traería un sufijo de zona que OkHttp
     * no acepta dentro de una URL.
     */
    @Suppress("DEPRECATION") // `host` sigue siendo lo disponible en API 26
    private fun direccionDe(info: NsdServiceInfo): String? {
        val direccion = info.host ?: return null
        if (direccion !is Inet4Address) return null
        return direccion.hostAddress?.takeIf { it.isNotBlank() }
    }
}
