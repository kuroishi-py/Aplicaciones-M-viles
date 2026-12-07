package cl.duoc.sabaterreno.data.remote

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

/**
 * Busca los microservicios en la red local, sin que nadie escriba una IP.
 *
 * Lo intenta de dos formas, de la más limpia a la más bruta:
 *
 *  1. **Preguntando por mDNS.** Los servicios se anuncian con el tipo
 *     `_sabaterreno._tcp` —el mismo mecanismo con que aparecen solas las
 *     impresoras— y aquí se les pregunta directamente. El formato del
 *     mensaje vive en [MensajeMdns], que explica por qué se habla el
 *     protocolo a mano en vez de usar `NsdManager`.
 *  2. **Barriendo la subred.** Si el multicast no llega —muchas redes lo
 *     filtran— se prueba el puerto 8001 en las 254 direcciones de la red del
 *     teléfono y se confirma con la sonda de salud. Es ruidoso, pero son dos
 *     segundos y rescata la demostración en una red hostil.
 *
 * Dos cosas que conviene saber al defenderlo:
 *
 *  * **Sólo hace falta el host.** Los dos servicios corren en el mismo
 *    computador y sus puertos son fijos (8001 y 8002), así que basta con
 *    encontrar uno para saber dónde están los dos.
 *  * **Puede fallar y no pasa nada.** Si la red aísla a los clientes entre
 *    sí no hay descubrimiento posible, por mucho que todo esté bien
 *    configurado. Por eso la app siempre deja escribir la dirección a mano.
 */
class DescubridorServicios(private val context: Context) {

    companion object {
        /** Lo que se espera por las respuestas mDNS antes de pasar al barrido. */
        const val ESPERA_POR_DEFECTO_MS = 3_000L

        /** El puerto del servicio de incidencias, que es el que se sondea. */
        const val PUERTO_SONDEADO = 8001

        /** Cuántas direcciones se prueban a la vez durante el barrido. */
        private const val SONDEOS_EN_PARALELO = 48

        /** Lo que se espera por cada dirección del barrido. */
        private const val ESPERA_SONDEO_MS = 600

        /** Cada cuánto se repite la consulta mDNS, por si se perdió el paquete. */
        private const val REINTENTO_MDNS_MS = 700L
    }

    /**
     * Devuelve la dirección del computador que sirve los microservicios, o
     * null si no se encontró ninguno.
     *
     * Nunca lanza: un fallo de red se trata como «no encontrado».
     */
    suspend fun buscar(esperaMs: Long = ESPERA_POR_DEFECTO_MS): String? =
        preguntarPorMdns(esperaMs) ?: barrerLaSubred()

    /* ------------------------- 1. Preguntar ------------------------- */

    private suspend fun preguntarPorMdns(esperaMs: Long): String? = withContext(Dispatchers.IO) {
        // En varios teléfonos el multicast se filtra para ahorrar batería, y
        // sin este permiso temporal la respuesta nunca sube hasta la app.
        val candado = tomarCandado()
        try {
            val identificador = Random.nextInt(1, 0xFFFF)
            val consulta = MensajeMdns.consulta(identificador)
            val destino = InetAddress.getByName(MensajeMdns.GRUPO_MULTICAST)

            DatagramSocket().use { socket ->
                // Corto a propósito: deja volver al bucle para reenviar la
                // consulta y para notar que nos cancelaron.
                socket.soTimeout = 250

                val limite = System.currentTimeMillis() + esperaMs
                var proximoEnvio = 0L
                val buzon = ByteArray(4096)

                while (System.currentTimeMillis() < limite && coroutineContext.isActive) {
                    if (System.currentTimeMillis() >= proximoEnvio) {
                        runCatching {
                            socket.send(
                                DatagramPacket(consulta, consulta.size, destino, MensajeMdns.PUERTO)
                            )
                        }
                        proximoEnvio = System.currentTimeMillis() + REINTENTO_MDNS_MS
                    }

                    val sobre = DatagramPacket(buzon, buzon.size)
                    try {
                        socket.receive(sobre)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }

                    MensajeMdns.direccionesDe(sobre.data, sobre.length, identificador)
                        .firstOrNull()
                        ?.let { return@withContext it }
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { candado?.release() }
        }
    }

    private fun tomarCandado(): WifiManager.MulticastLock? = runCatching {
        val wifi = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager
        wifi?.createMulticastLock("saba-descubrimiento")?.apply {
            setReferenceCounted(true)
            acquire()
        }
    }.getOrNull()

    /* -------------------------- 2. Barrer --------------------------- */

    /**
     * Prueba el puerto 8001 en toda la red del teléfono y confirma con la
     * sonda de salud.
     *
     * El sondeo es una conexión TCP a secas porque es barato: descarta en
     * milisegundos las 253 direcciones donde no hay nadie. Sólo lo que
     * responde pasa por [ProbadorServidor], que es quien comprueba de verdad
     * que al otro lado hay un servicio de Saba Terreno y no cualquier cosa
     * escuchando en ese puerto.
     */
    private suspend fun barrerLaSubred(): String? {
        val prefijo = prefijoDeLaRed() ?: return null

        val candidatas = coroutineScope {
            val limitador = Semaphore(SONDEOS_EN_PARALELO)
            (1..254).map { ultimo ->
                async(Dispatchers.IO) {
                    val host = "$prefijo.$ultimo"
                    limitador.withPermit { if (tienePuertoAbierto(host)) host else null }
                }
            }.awaitAll().filterNotNull()
        }

        return candidatas.firstOrNull {
            ProbadorServidor.probar(it) is ProbadorServidor.Resultado.Correcto
        }
    }

    private fun tienePuertoAbierto(host: String): Boolean = runCatching {
        Socket().use { conexion ->
            conexion.connect(InetSocketAddress(host, PUERTO_SONDEADO), ESPERA_SONDEO_MS)
            true
        }
    }.getOrDefault(false)

    /**
     * Los tres primeros octetos de la dirección del teléfono, por ejemplo
     * `192.168.100`.
     *
     * Se da por hecha una máscara /24, que es lo que usan las redes
     * domésticas y los teléfonos compartiendo datos. En una red más grande el
     * barrido no la cubriría entera; para eso está escribir la dirección a
     * mano.
     */
    private fun prefijoDeLaRed(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()
            .toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
            ?.hostAddress
            ?.substringBeforeLast('.')
    }.getOrNull()
}
