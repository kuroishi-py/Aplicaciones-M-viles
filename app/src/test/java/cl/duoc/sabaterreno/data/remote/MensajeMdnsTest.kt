package cl.duoc.sabaterreno.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El formato de los mensajes mDNS con que la app encuentra el servidor.
 *
 * La respuesta que se usa aquí no está inventada: es una captura real de los
 * microservicios anunciándose, tomada con una consulta igual a la que hace la
 * aplicación. Así la prueba se rompe si el formato deja de entenderse, no sólo
 * si alguien cambia de idea sobre cómo debería ser.
 */
class MensajeMdnsTest {

    /**
     * Respuesta real de `servicio-operaciones` a una consulta con
     * identificador `0x2A17`: trae el PTR, el SRV con el puerto 8002, el
     * registro A con `192.168.100.214` y el TXT con la versión.
     */
    private val respuestaReal = (
        "2a17840000010001000000040c5f7361626174657272656e6f045f746370056c6f6" +
            "3616c00000c0001c00c000c000100001194000e0b6f7065726163696f6e6573c0" +
            "0cc03500210001000000780019000000001f4210736162612d6f7065726163696" +
            "f6e6573c01ec05500010001000000780004c0a864d6c055002f00010000007800" +
            "05c055000140c0350010000100001194002314736572766963696f3d6f7065726" +
            "163696f6e65730d76657273696f6e3d312e302e30"
        )

    private val identificadorReal = 0x2A17

    private fun bytes(hex: String) = ByteArray(hex.length / 2) {
        hex.substring(it * 2, it * 2 + 2).toInt(16).toByte()
    }

    /* ------------------------- La consulta ------------------------- */

    @Test
    fun `la consulta lleva el identificador que se le da`() {
        val consulta = MensajeMdns.consulta(0xBEEF)

        assertEquals(0xBE.toByte(), consulta[0])
        assertEquals(0xEF.toByte(), consulta[1])
    }

    @Test
    fun `la consulta pide una sola cosa y no afirma nada`() {
        val consulta = MensajeMdns.consulta(1)

        fun u16(i: Int) = ((consulta[i].toInt() and 0xFF) shl 8) or (consulta[i + 1].toInt() and 0xFF)

        assertEquals("banderas", 0, u16(2))
        assertEquals("preguntas", 1, u16(4))
        assertEquals("respuestas", 0, u16(6))
        assertEquals("autoridad", 0, u16(8))
        assertEquals("adicionales", 0, u16(10))
    }

    @Test
    fun `la consulta pregunta por el tipo de servicio de Saba Terreno`() {
        val consulta = MensajeMdns.consulta(1)

        // El nombre va en etiquetas con su largo delante, no con puntos.
        val esperado = byteArrayOf(12) + "_sabaterreno".toByteArray() +
            byteArrayOf(4) + "_tcp".toByteArray() +
            byteArrayOf(5) + "local".toByteArray() +
            byteArrayOf(0)

        assertTrue(
            "el nombre no está codificado como etiquetas DNS",
            consulta.toList().windowed(esperado.size).any { it == esperado.toList() }
        )
    }

    @Test
    fun `la consulta termina pidiendo un PTR de clase IN`() {
        val consulta = MensajeMdns.consulta(1)
        val ultimos = consulta.takeLast(4).map { it.toInt() and 0xFF }

        assertEquals(listOf(0, 12, 0, 1), ultimos) // tipo PTR, clase IN
    }

    /* ------------------------- La respuesta ------------------------ */

    @Test
    fun `de una respuesta real se saca la direccion del servidor`() {
        val datos = bytes(respuestaReal)

        val direcciones = MensajeMdns.direccionesDe(datos, datos.size, identificadorReal)

        assertEquals(listOf("192.168.100.214"), direcciones)
    }

    @Test
    fun `no se lee mas alla de lo que de verdad llego`() {
        // Un DatagramPacket entrega un arreglo más grande que el paquete.
        val datos = bytes(respuestaReal) + ByteArray(2000)

        val direcciones = MensajeMdns.direccionesDe(datos, bytes(respuestaReal).size, identificadorReal)

        assertEquals(listOf("192.168.100.214"), direcciones)
    }

    /* --------------- Lo que no se debe dar por bueno --------------- */

    @Test
    fun `se ignora la respuesta a la pregunta de otro`() {
        val datos = bytes(respuestaReal)

        assertEquals(emptyList<String>(), MensajeMdns.direccionesDe(datos, datos.size, 0x1234))
    }

    @Test
    fun `se ignora un paquete que no es una respuesta`() {
        val datos = bytes(respuestaReal)
        datos[2] = 0x00 // se baja el bit QR

        assertEquals(emptyList<String>(), MensajeMdns.direccionesDe(datos, datos.size, identificadorReal))
    }

    @Test
    fun `se ignora un paquete cortado a la mitad`() {
        val completo = bytes(respuestaReal)
        val cortado = completo.copyOf(completo.size / 2)

        assertEquals(
            emptyList<String>(),
            MensajeMdns.direccionesDe(cortado, cortado.size, identificadorReal)
        )
    }

    @Test
    fun `se ignora un paquete vacio o demasiado corto`() {
        assertEquals(emptyList<String>(), MensajeMdns.direccionesDe(ByteArray(0), 0, 1))
        assertEquals(emptyList<String>(), MensajeMdns.direccionesDe(ByteArray(5), 5, 1))
    }

    @Test
    fun `se ignora basura que llegue al puerto`() {
        // UDP no garantiza quién escribe: leer esto no puede tumbar la app.
        val basura = ByteArray(300) { (it * 37).toByte() }

        assertEquals(emptyList<String>(), MensajeMdns.direccionesDe(basura, basura.size, 1))
    }

    @Test
    fun `se descarta un servidor anunciado en loopback`() {
        // Avahi anuncia el servicio también en `lo`; esa dirección no le
        // sirve de nada al teléfono.
        val datos = bytes(respuestaReal.replace("c0a864d6", "7f000001"))

        assertEquals(emptyList<String>(), MensajeMdns.direccionesDe(datos, datos.size, identificadorReal))
    }

    @Test
    fun `se descarta un servidor anunciado en cero`() {
        val datos = bytes(respuestaReal.replace("c0a864d6", "00000000"))

        assertEquals(emptyList<String>(), MensajeMdns.direccionesDe(datos, datos.size, identificadorReal))
    }

    /* ------------------------ Ida y vuelta ------------------------- */

    @Test
    fun `la respuesta real contesta a una consulta como la nuestra`() {
        // La captura se tomó con una consulta de esta misma forma: si cambia
        // la pregunta, la prueba de arriba deja de significar lo que dice.
        val consulta = MensajeMdns.consulta(identificadorReal)
        val datos = bytes(respuestaReal)

        assertEquals("el identificador debe viajar de ida y vuelta", consulta[0], datos[0])
        assertEquals(consulta[1], datos[1])
    }
}
