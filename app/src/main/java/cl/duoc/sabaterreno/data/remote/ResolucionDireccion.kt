package cl.duoc.sabaterreno.data.remote

/** La dirección que se eligió y de dónde salió. */
data class DireccionElegida(val host: String, val origen: OrigenDireccion)

/**
 * Decide a qué servidor apuntar.
 *
 * Es una función pura, sin red ni Android, para poder probar la regla de
 * precedencia sola. El orden tiene un porqué:
 *
 *  1. **Lo que alguien escribió a mano manda sobre todo.** Si una persona se
 *     tomó el trabajo de poner una dirección, es porque el descubrimiento no
 *     le sirvió; que el automático se la pise sería desesperante.
 *  2. **Después, lo que se encontró en la red.** Es el caso normal en Wi-Fi.
 *  3. **Al final, lo que quedó compilado.** Cubre el emulador (10.0.2.2) y el
 *     teléfono por cable con `adb reverse` (localhost), que es como se
 *     trabaja en el computador de desarrollo.
 */
object ResolucionDireccion {

    fun elegir(
        manual: String?,
        descubierta: String?,
        porDefecto: String
    ): DireccionElegida {
        val escrita = manual?.trim()?.takeIf { it.isNotEmpty() }
        if (escrita != null) {
            return DireccionElegida(escrita, OrigenDireccion.MANUAL)
        }

        val encontrada = descubierta?.trim()?.takeIf { it.isNotEmpty() }
        if (encontrada != null) {
            return DireccionElegida(encontrada, OrigenDireccion.DESCUBIERTA)
        }

        return DireccionElegida(porDefecto, OrigenDireccion.POR_DEFECTO)
    }

    /** Elige y deja [DireccionServidor] apuntando ahí. */
    fun aplicar(
        manual: String?,
        descubierta: String?,
        porDefecto: String = DireccionServidor.porDefecto
    ): DireccionElegida {
        val elegida = elegir(manual, descubierta, porDefecto)
        DireccionServidor.apuntarA(elegida.host, elegida.origen)
        return elegida
    }
}
