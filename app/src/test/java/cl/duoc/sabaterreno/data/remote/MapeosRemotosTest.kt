package cl.duoc.sabaterreno.data.remote

import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.model.ResultadoRonda
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import cl.duoc.sabaterreno.domain.rules.CondicionClima
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El mapeo DTO → dominio es la frontera con un sistema que no controlamos.
 *
 * Lo que se prueba aquí no es el camino feliz, sino que la app **no se caiga**
 * cuando el servicio manda algo inesperado: una fecha mal formada, un enum que
 * no conocemos, un bloque de datos ausente. Un solo registro raro no debe
 * dejar al operador sin su listado de incidencias.
 */
class MapeosRemotosTest {

    private val ticketDto = TicketDto(
        id = "SAU-2026-0412",
        parkingId = "plaza-italia",
        equipoId = "cajero2",
        falla = "Atasco de billetes / Sin vuelto",
        severidad = "DEGRADADO",
        estado = "EN_INTERVENCION",
        autor = "Camila Rojas",
        observacion = "Pantalla congelada.",
        creado = "2026-11-28T14:30:00Z",
        cerrado = null,
        fotoUri = null,
        eventos = listOf(
            EventoDto(1, "SAU-2026-0412", "2026-11-28T14:30:00Z", "Camila Rojas", "Ticket creado.")
        )
    )

    /* ------------------------------ Fechas -------------------------------- */

    @Test
    fun `una fecha ISO con zona se convierte a milisegundos`() {
        // 2026-11-28T14:30:00Z expresado en epoch millis
        assertEquals(1_795_876_200_000L, textoAMilis("2026-11-28T14:30:00Z"))
    }

    @Test
    fun `una fecha sin zona se interpreta como UTC`() {
        assertEquals(
            textoAMilis("2026-11-28T14:30:00Z"),
            textoAMilis("2026-11-28T14:30:00")
        )
    }

    @Test
    fun `una fecha ilegible usa el respaldo en vez de lanzar`() {
        assertEquals(99L, textoAMilis("ayer por la tarde", respaldo = 99L))
    }

    @Test
    fun `una fecha nula o vacia usa el respaldo`() {
        assertEquals(0L, textoAMilis(null))
        assertEquals(7L, textoAMilis("", respaldo = 7L))
        assertEquals(7L, textoAMilis("   ", respaldo = 7L))
    }

    /* ------------------------------ Tickets ------------------------------- */

    @Test
    fun `el ticket del servicio se convierte a la entidad de la cache`() {
        val entidad = ticketDto.aEntidad()

        assertEquals("SAU-2026-0412", entidad.id)
        assertEquals(Severidad.DEGRADADO, entidad.severidad)
        assertEquals(EstadoTicket.EN_INTERVENCION, entidad.estado)
        assertEquals(1_795_876_200_000L, entidad.creado)
        assertNull(entidad.cerrado)
    }

    @Test
    fun `un ticket cerrado conserva su fecha de cierre`() {
        val entidad = ticketDto.copy(
            estado = "CERRADO",
            cerrado = "2026-11-28T18:00:00Z"
        ).aEntidad()

        assertEquals(EstadoTicket.CERRADO, entidad.estado)
        assertTrue(entidad.cerrado!! > entidad.creado)
    }

    @Test
    fun `una severidad desconocida cae en DEGRADADO en vez de romper la sincronizacion`() {
        val entidad = ticketDto.copy(severidad = "CRITICIDAD_MAXIMA").aEntidad()

        assertEquals(Severidad.DEGRADADO, entidad.severidad)
    }

    @Test
    fun `un estado desconocido cae en ESCALADO`() {
        val entidad = ticketDto.copy(estado = "EN_ESPERA_DE_REPUESTO").aEntidad()

        assertEquals(EstadoTicket.ESCALADO, entidad.estado)
    }

    @Test
    fun `los enums se leen sin importar las mayusculas`() {
        val entidad = ticketDto.copy(severidad = "fuera_de_servicio").aEntidad()

        assertEquals(Severidad.FUERA_DE_SERVICIO, entidad.severidad)
    }

    @Test
    fun `el evento conserva su autor y su detalle`() {
        val entidad = ticketDto.eventos.first().aEntidad()

        assertEquals("SAU-2026-0412", entidad.ticketId)
        assertEquals("Camila Rojas", entidad.autor)
        assertEquals("Ticket creado.", entidad.detalle)
    }

    /* ----------------------------- Parkings ------------------------------- */

    @Test
    fun `el parking trae sus coordenadas para consultar el clima`() {
        val entidad = ParkingDto(
            id = "plaza-italia",
            nombre = "Parking Plaza Italia",
            comuna = "Santiago",
            latitud = -33.4372,
            longitud = -70.6344
        ).aEntidad()

        assertEquals(-33.4372, entidad.latitud, 0.0001)
        assertEquals(-70.6344, entidad.longitud, 0.0001)
    }

    /* ----------------------------- Catálogos ------------------------------ */

    @Test
    fun `el equipo del servicio se convierte a modelo de dominio`() {
        val equipo = EquipoDto("cajero1", "Cajero N° 1", "CAJERO").aDominio()

        assertEquals(TipoEquipo.CAJERO, equipo.tipo)
        assertEquals("Cajero N° 1", equipo.nombre)
    }

    @Test
    fun `un tipo de equipo desconocido no tumba el catalogo`() {
        val equipo = EquipoDto("totem", "Tótem informativo", "TOTEM").aDominio()

        assertEquals(TipoEquipo.BARRERA, equipo.tipo)
    }

    @Test
    fun `el item de pauta se convierte completo`() {
        val item = ItemPautaDto("lpr", "LPR", "Limpieza lentes LPR").aDominio()

        assertEquals("lpr", item.id)
        assertEquals("Limpieza lentes LPR", item.titulo)
    }

    /* ------------------------------ Rondas -------------------------------- */

    @Test
    fun `la ronda convierte su mapa de resultados`() {
        val entidad = RondaDto(
            id = 4,
            parkingId = "plaza-italia",
            autor = "Camila Rojas",
            instante = "2026-11-28T08:00:00Z",
            resultados = mapOf("lpr" to "OBSERVADO", "pos" to "CONFORME")
        ).aEntidad()

        assertEquals(ResultadoRonda.OBSERVADO, entidad.resultados["lpr"])
        assertEquals(ResultadoRonda.CONFORME, entidad.resultados["pos"])
    }

    @Test
    fun `un resultado de ronda desconocido se asume conforme y no rompe el mapa`() {
        val entidad = RondaDto(
            id = 4,
            parkingId = "plaza-italia",
            autor = "Camila Rojas",
            instante = "2026-11-28T08:00:00Z",
            resultados = mapOf("lpr" to "PENDIENTE")
        ).aEntidad()

        assertEquals(ResultadoRonda.CONFORME, entidad.resultados["lpr"])
    }

    /* --------------------------- Mantenciones ----------------------------- */

    @Test
    fun `la mantencion conserva la semana, la firma y las respuestas`() {
        val entidad = MantencionDto(
            id = 9,
            parkingId = "apumanque",
            semana = "2026-W48",
            etiquetaSemana = "Semana 48: 24/11 al 30/11",
            autor = "Camila Rojas",
            instante = "2026-11-28T09:15:00Z",
            respuestas = mapOf("caj" to "OBSERVADO", "lpr" to "CONFORME"),
            observacion = "Rollo al 20%.",
            firmadaConBiometria = true
        ).aEntidad()

        assertEquals("2026-W48", entidad.semana)
        assertTrue(entidad.firmadaConBiometria)
        assertEquals(RespuestaPauta.OBSERVADO, entidad.respuestas["caj"])
    }

    /* ------------------------------- Clima -------------------------------- */

    @Test
    fun `la respuesta de la API externa se convierte a modelo de dominio`() {
        val clima = RespuestaClimaDto(
            latitude = -33.44,
            longitude = -70.63,
            current = ClimaActualDto(
                time = "2026-11-28T14:30",
                temperatura = 17.4,
                precipitacion = 1.2,
                codigoClima = 61,
                viento = 12.0
            )
        ).aDominio()

        assertEquals(CondicionClima.LLUVIA, clima!!.condicion)
        assertEquals(17.4, clima.temperatura!!, 0.01)
    }

    @Test
    fun `si la API externa responde sin datos actuales el mapeo devuelve null`() {
        val clima = RespuestaClimaDto(latitude = -33.44, longitude = -70.63, current = null)
            .aDominio()

        assertNull(clima)
    }
}
