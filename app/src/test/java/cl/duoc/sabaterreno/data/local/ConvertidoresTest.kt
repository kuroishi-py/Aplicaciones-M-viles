package cl.duoc.sabaterreno.data.local

import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.model.ResultadoRonda
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.Severidad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Conversores de Room: traducen los tipos del dominio a columnas simples de
 * SQLite y de vuelta.
 *
 * Son código pequeño pero crítico: un error aquí no se nota al guardar, se
 * nota al abrir la app otra vez y encontrar los datos corruptos. Se prueban en
 * ida y vuelta (*round trip*), que es la propiedad que de verdad importa.
 */
class ConvertidoresTest {

    private val conv = Convertidores()

    /* ------------------------------- Enums -------------------------------- */

    @Test
    fun `la severidad sobrevive la ida y vuelta`() {
        Severidad.entries.forEach { valor ->
            assertEquals(valor, conv.textoASeveridad(conv.severidadATexto(valor)))
        }
    }

    @Test
    fun `el estado del ticket sobrevive la ida y vuelta`() {
        EstadoTicket.entries.forEach { valor ->
            assertEquals(valor, conv.textoAEstado(conv.estadoATexto(valor)))
        }
    }

    @Test
    fun `el rol sobrevive la ida y vuelta`() {
        Rol.entries.forEach { valor ->
            assertEquals(valor, conv.textoARol(conv.rolATexto(valor)))
        }
    }

    @Test
    fun `los enums se guardan por nombre y no por posicion`() {
        // Guardar el ordinal rompería la base al reordenar el enum.
        assertEquals("FUERA_DE_SERVICIO", conv.severidadATexto(Severidad.FUERA_DE_SERVICIO))
        assertEquals("EN_INTERVENCION", conv.estadoATexto(EstadoTicket.EN_INTERVENCION))
        assertEquals("PROVEEDOR", conv.rolATexto(Rol.PROVEEDOR))
    }

    /* ----------------------- Lista de parkings ---------------------------- */

    @Test
    fun `una lista de parkings sobrevive la ida y vuelta`() {
        val lista = listOf("plaza-italia", "apumanque", "vina-centro")

        assertEquals(lista, conv.textoALista(conv.listaATexto(lista)))
    }

    @Test
    fun `una lista vacia significa acceso a toda la red y vuelve vacia`() {
        assertEquals("", conv.listaATexto(emptyList()))
        assertTrue(conv.textoALista("").isEmpty())
    }

    @Test
    fun `una columna en blanco no produce un elemento fantasma`() {
        assertTrue(conv.textoALista("   ").isEmpty())
    }

    @Test
    fun `una lista de un solo parking no se parte`() {
        assertEquals(listOf("plaza-italia"), conv.textoALista("plaza-italia"))
    }

    /* ------------------------ Respuestas de pauta ------------------------- */

    @Test
    fun `las respuestas de la pauta sobreviven la ida y vuelta`() {
        val respuestas = mapOf(
            "lpr" to RespuestaPauta.CONFORME,
            "caj" to RespuestaPauta.OBSERVADO,
            "pos" to RespuestaPauta.CONFORME
        )

        assertEquals(respuestas, conv.textoARespuestas(conv.respuestasATexto(respuestas)))
    }

    @Test
    fun `una pauta vacia vuelve vacia`() {
        assertEquals("", conv.respuestasATexto(emptyMap()))
        assertTrue(conv.textoARespuestas("").isEmpty())
    }

    @Test
    fun `un par mal formado se descarta en vez de tumbar la lectura`() {
        // Si la columna quedó corrupta, es mejor perder un ítem que no poder
        // abrir el historial completo de mantenciones.
        val resultado = conv.textoARespuestas("lpr=CONFORME;basura;caj=OBSERVADO")

        assertEquals(2, resultado.size)
        assertEquals(RespuestaPauta.CONFORME, resultado["lpr"])
        assertEquals(RespuestaPauta.OBSERVADO, resultado["caj"])
    }

    /* ------------------------ Resultados de ronda ------------------------- */

    @Test
    fun `los resultados de la ronda sobreviven la ida y vuelta`() {
        val resultados = mapOf(
            "barrera-in" to ResultadoRonda.CONFORME,
            "lpr" to ResultadoRonda.OBSERVADO
        )

        assertEquals(resultados, conv.textoARonda(conv.rondaATexto(resultados)))
    }

    @Test
    fun `una ronda vacia vuelve vacia`() {
        assertEquals("", conv.rondaATexto(emptyMap()))
        assertTrue(conv.textoARonda("").isEmpty())
    }

    @Test
    fun `un resultado de ronda mal formado se descarta`() {
        val resultado = conv.textoARonda("lpr=OBSERVADO;sinvalor;pos=CONFORME")

        assertEquals(2, resultado.size)
        assertEquals(ResultadoRonda.OBSERVADO, resultado["lpr"])
    }

    @Test
    fun `el orden de las claves no altera el contenido recuperado`() {
        val original = mapOf("pos" to ResultadoRonda.CONFORME, "lpr" to ResultadoRonda.OBSERVADO)

        val recuperado = conv.textoARonda(conv.rondaATexto(original))

        assertEquals(original.keys, recuperado.keys)
        assertEquals(original, recuperado)
    }
}
