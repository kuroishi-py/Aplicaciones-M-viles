package cl.duoc.sabaterreno.data.remote

import java.io.ByteArrayOutputStream

/**
 * El trozo de mDNS que necesita la aplicación: preguntar «¿quién sirve
 * `_sabaterreno._tcp`?» y leer la dirección que venga en la respuesta.
 *
 * ### Por qué está escrito a mano y no se usa `NsdManager`
 *
 * `NsdManager` es la vía normal en Android, y fue la primera versión de esto.
 * Desde Android 16 el sistema dejó de buscar en silencio: al llamar a
 * `discoverServices()` abre un diálogo —`NsdPickerActivity`— para que la
 * persona elija a mano el dispositivo, y la aplicación sólo recibe lo que se
 * haya elegido ahí. Se comprobó en un Galaxy con Android 17: el diálogo
 * aparece, nadie lo toca y la búsqueda vuelve vacía.
 *
 * Eso es razonable como medida de privacidad —una app no debería poder
 * inventariar la red sin que nadie se entere—, pero choca de frente con lo
 * que aquí se busca: que la aplicación se conecte sola, sin que el operador
 * en terreno tenga que entender un diálogo del sistema.
 *
 * mDNS es un protocolo abierto y corto, así que se habla directamente: una
 * consulta DNS normal enviada por UDP al grupo multicast `224.0.0.251:5353`.
 * Como sale desde un puerto cualquiera y no desde el 5353, los responders la
 * tratan como *legacy unicast query* y contestan directo a ese puerto, con el
 * PTR, el SRV y el registro A en el mismo paquete. No hace falta entrar al
 * grupo multicast ni mantener un socket a la escucha.
 *
 * Aquí sólo vive el formato del mensaje —construirlo y leerlo—, sin sockets
 * ni Android, para poder probarlo con pruebas unitarias normales.
 */
object MensajeMdns {

    /** El mismo tipo con el que se anuncian los microservicios (`anuncio.py`). */
    const val TIPO_SERVICIO = "_sabaterreno._tcp.local"

    const val GRUPO_MULTICAST = "224.0.0.251"
    const val PUERTO = 5353

    private const val TIPO_A = 1
    private const val TIPO_PTR = 12
    private const val CLASE_IN = 1

    /** Bit QR de la cabecera: 1 significa «esto es una respuesta». */
    private const val BIT_RESPUESTA = 0x8000

    /** Los dos bits altos a 1 marcan un puntero de compresión de nombres. */
    private const val MARCA_PUNTERO = 0xC0

    /**
     * Una consulta PTR por [nombre].
     *
     * El [identificador] se elige al azar en cada búsqueda y el responder lo
     * devuelve tal cual; sirve para descartar paquetes que no respondan a
     * nuestra pregunta.
     */
    fun consulta(identificador: Int, nombre: String = TIPO_SERVICIO): ByteArray {
        val salida = ByteArrayOutputStream()

        fun escribir16(valor: Int) {
            salida.write((valor ushr 8) and 0xFF)
            salida.write(valor and 0xFF)
        }

        escribir16(identificador and 0xFFFF)
        escribir16(0)   // consulta normal, sin banderas
        escribir16(1)   // una pregunta
        escribir16(0)   // sin respuestas
        escribir16(0)   // sin autoridad
        escribir16(0)   // sin adicionales

        for (etiqueta in nombre.split('.')) {
            if (etiqueta.isEmpty()) continue
            val bytes = etiqueta.toByteArray(Charsets.UTF_8)
            require(bytes.size <= 63) { "Etiqueta demasiado larga: $etiqueta" }
            salida.write(bytes.size)
            salida.write(bytes)
        }
        salida.write(0) // fin del nombre

        escribir16(TIPO_PTR)
        escribir16(CLASE_IN)

        return salida.toByteArray()
    }

    /**
     * Las direcciones IPv4 que vengan en una respuesta a nuestra consulta.
     *
     * Devuelve la lista vacía —nunca lanza— si el paquete no responde a
     * [identificador], no es una respuesta, o viene cortado o mal formado: un
     * paquete UDP llega de donde sea y no se puede dar por bueno.
     *
     * [largo] es el tamaño real de lo recibido, que no tiene por qué llenar el
     * arreglo donde se recibió.
     */
    fun direccionesDe(datos: ByteArray, largo: Int, identificador: Int): List<String> =
        try {
            leer(datos, largo.coerceAtMost(datos.size), identificador)
        } catch (_: Exception) {
            emptyList()
        }

    private fun leer(datos: ByteArray, largo: Int, identificador: Int): List<String> {
        if (largo < 12) return emptyList()

        fun u8(i: Int) = datos[i].toInt() and 0xFF
        fun u16(i: Int) = (u8(i) shl 8) or u8(i + 1)

        if (u16(0) != (identificador and 0xFFFF)) return emptyList()
        if (u16(2) and BIT_RESPUESTA == 0) return emptyList()

        val preguntas = u16(4)
        val registros = u16(6) + u16(8) + u16(10)

        var i = 12

        /**
         * Deja [i] justo detrás del nombre. Un nombre termina en un cero o en
         * un puntero de dos bytes a otra parte del mensaje; como aquí sólo
         * interesa saltarlo, no hace falta seguir el puntero.
         */
        fun saltarNombre() {
            while (true) {
                if (i >= largo) throw IndexOutOfBoundsException("nombre cortado")
                val medida = u8(i)
                when {
                    medida == 0 -> { i += 1; return }
                    medida and MARCA_PUNTERO == MARCA_PUNTERO -> { i += 2; return }
                    else -> i += 1 + medida
                }
            }
        }

        repeat(preguntas) {
            saltarNombre()
            i += 4 // tipo y clase
        }

        val direcciones = mutableListOf<String>()
        repeat(registros) {
            saltarNombre()
            if (i + 10 > largo) return direcciones.distinct()
            val tipo = u16(i)
            val largoDatos = u16(i + 8)
            i += 10
            if (i + largoDatos > largo) return direcciones.distinct()
            if (tipo == TIPO_A && largoDatos == 4) {
                val direccion = "${u8(i)}.${u8(i + 1)}.${u8(i + 2)}.${u8(i + 3)}"
                if (esUtilizable(direccion)) direcciones += direccion
            }
            i += largoDatos
        }
        return direcciones.distinct()
    }

    /**
     * Un servidor anunciado como `0.0.0.0` o en loopback no sirve: el teléfono
     * no llegaría. Avahi anuncia el servicio en `lo` además de en la Wi-Fi.
     */
    private fun esUtilizable(direccion: String) =
        direccion != "0.0.0.0" && !direccion.startsWith("127.")
}
