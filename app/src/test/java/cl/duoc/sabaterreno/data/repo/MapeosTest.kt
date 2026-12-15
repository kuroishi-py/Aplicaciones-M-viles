package cl.duoc.sabaterreno.data.repo

import cl.duoc.sabaterreno.data.local.EventoEntity
import cl.duoc.sabaterreno.data.local.MantencionEntity
import cl.duoc.sabaterreno.data.local.ParkingEntity
import cl.duoc.sabaterreno.data.local.RondaEntity
import cl.duoc.sabaterreno.data.local.TicketEntity
import cl.duoc.sabaterreno.data.local.UsuarioEntity
import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.EventoTicket
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.model.ResultadoRonda
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.Severidad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mapeo entre las entidades de Room y los modelos del dominio.
 *
 * Están separados a propósito —la base puede cambiar sin arrastrar al
 * dominio—, y este archivo comprueba que la traducción no pierda ni invente
 * nada por el camino.
 */
class MapeosTest {

    private val ticketEntity = TicketEntity(
        id = "SAU-2026-0412",
        parkingId = "plaza-italia",
        equipoId = "cajero2",
        falla = "Atasco de billetes / Sin vuelto",
        severidad = Severidad.DEGRADADO,
        estado = EstadoTicket.EN_INTERVENCION,
        autor = "Camila Rojas",
        observacion = "Pantalla congelada.",
        creado = 1_795_876_200_000L,
        cerrado = null,
        fotoUri = "/data/evidencias/foto.jpg"
    )

    /* ----------------------------- Parkings ------------------------------- */

    @Test
    fun `el parking lleva sus coordenadas al dominio`() {
        val parking = ParkingEntity(
            "plaza-italia", "Parking Plaza Italia", "Santiago", -33.4372, -70.6344
        ).aDominio()

        assertEquals("Santiago", parking.comuna)
        assertEquals(-33.4372, parking.latitud, 0.0001)
        assertTrue(parking.tieneCoordenadas)
    }

    @Test
    fun `un parking sin coordenadas cargadas se reconoce como tal`() {
        val parking = ParkingEntity("nuevo", "Parking Nuevo", "Maipú").aDominio()

        assertFalse(parking.tieneCoordenadas)
    }

    /* ----------------------------- Usuarios ------------------------------- */

    @Test
    fun `el usuario llega al dominio sin su hash de clave`() {
        val usuario = UsuarioEntity(
            rut = "15420895K",
            claveHash = "no-debe-salir-de-la-base",
            nombre = "Camila Rojas",
            rol = Rol.OPERADOR,
            parkings = listOf("plaza-italia"),
            preguntaSeguridad = "¿Pregunta?",
            respuestaHash = "hash-de-la-respuesta"
        ).aDominio()

        assertEquals("Camila Rojas", usuario.nombre)
        assertEquals(Rol.OPERADOR, usuario.rol)
        // El modelo de dominio no tiene dónde guardar el hash: no se filtra.
        assertFalse(usuario.accedeATodos)
    }

    @Test
    fun `un usuario sin parkings asignados accede a toda la red`() {
        val usuario = UsuarioEntity(
            rut = "102345770",
            claveHash = "x",
            nombre = "Diego Fuentes",
            rol = Rol.IT,
            parkings = emptyList(),
            preguntaSeguridad = "¿Pregunta?",
            respuestaHash = "hash-de-la-respuesta"
        ).aDominio()

        assertTrue(usuario.accedeATodos)
    }

    /* ------------------------------ Tickets ------------------------------- */

    @Test
    fun `el ticket conserva todos sus campos al pasar al dominio`() {
        val ticket = ticketEntity.aDominio()

        assertEquals("SAU-2026-0412", ticket.id)
        assertEquals(Severidad.DEGRADADO, ticket.severidad)
        assertEquals(EstadoTicket.EN_INTERVENCION, ticket.estado)
        assertEquals("/data/evidencias/foto.jpg", ticket.fotoUri)
        assertTrue(ticket.abierto)
    }

    @Test
    fun `un ticket cerrado no se considera abierto`() {
        val ticket = ticketEntity.copy(
            estado = EstadoTicket.CERRADO,
            cerrado = 1_795_890_000_000L
        ).aDominio()

        assertFalse(ticket.abierto)
    }

    @Test
    fun `el ticket se mapea sin historial si no se le pasa`() {
        assertTrue(ticketEntity.aDominio().eventos.isEmpty())
    }

    @Test
    fun `el historial se adjunta cuando se entrega`() {
        val eventos = listOf(
            EventoTicket(1, "SAU-2026-0412", 1L, "Camila Rojas", "Ticket creado."),
            EventoTicket(2, "SAU-2026-0412", 2L, "Diego Fuentes", "Técnico en camino.")
        )

        val ticket = ticketEntity.aDominio(eventos)

        assertEquals(2, ticket.eventos.size)
        assertEquals("Diego Fuentes", ticket.eventos.last().autor)
    }

    @Test
    fun `el ticket sobrevive la ida y vuelta dominio - entidad`() {
        val ida = ticketEntity.aDominio()

        val vuelta = ida.aEntidad()

        assertEquals(ticketEntity, vuelta)
    }

    @Test
    fun `el evento conserva autor, instante y detalle`() {
        val evento = EventoEntity(
            id = 5,
            ticketId = "SAU-2026-0412",
            instante = 1_795_876_200_000L,
            autor = "Diego Fuentes",
            detalle = "Cierre: se reemplazó el cable."
        ).aDominio()

        assertEquals(5L, evento.id)
        assertEquals("Diego Fuentes", evento.autor)
        assertEquals("Cierre: se reemplazó el cable.", evento.detalle)
    }

    /* ---------------------------- Mantenciones ---------------------------- */

    @Test
    fun `la mantencion cuenta sus items observados`() {
        val mantencion = MantencionEntity(
            id = 9,
            parkingId = "apumanque",
            semana = "2026-W48",
            etiquetaSemana = "Semana 48: 24/11 al 30/11",
            autor = "Camila Rojas",
            instante = 1_795_876_200_000L,
            respuestas = mapOf(
                "lpr" to RespuestaPauta.CONFORME,
                "caj" to RespuestaPauta.OBSERVADO,
                "pos" to RespuestaPauta.OBSERVADO
            ),
            observacion = "Rollo al 20%.",
            fotoUri = null,
            firmadaConBiometria = true
        ).aDominio()

        assertEquals(2, mantencion.observados)
        assertTrue(mantencion.firmadaConBiometria)
        assertEquals("2026-W48", mantencion.semana)
    }

    @Test
    fun `una pauta sin observados cuenta cero`() {
        val mantencion = MantencionEntity(
            parkingId = "apumanque",
            semana = "2026-W48",
            etiquetaSemana = "Semana 48",
            autor = "Camila Rojas",
            instante = 0L,
            respuestas = mapOf("lpr" to RespuestaPauta.CONFORME),
            observacion = "",
            fotoUri = null,
            firmadaConBiometria = true
        ).aDominio()

        assertEquals(0, mantencion.observados)
    }

    /* ------------------------------- Rondas ------------------------------- */

    @Test
    fun `la ronda cuenta conformes y observados, y lista los equipos observados`() {
        val ronda = RondaEntity(
            id = 3,
            parkingId = "plaza-italia",
            autor = "Camila Rojas",
            instante = 1_795_876_200_000L,
            resultados = mapOf(
                "barrera-in" to ResultadoRonda.CONFORME,
                "barrera-out" to ResultadoRonda.CONFORME,
                "lpr" to ResultadoRonda.OBSERVADO
            )
        ).aDominio()

        assertEquals(2, ronda.conformes)
        assertEquals(1, ronda.observados)
        assertEquals(listOf("lpr"), ronda.equiposObservados)
    }

    @Test
    fun `una ronda sin resultados no rompe los conteos`() {
        val ronda = RondaEntity(
            parkingId = "plaza-italia",
            autor = "Camila Rojas",
            instante = 0L,
            resultados = emptyMap()
        ).aDominio()

        assertEquals(0, ronda.conformes)
        assertTrue(ronda.equiposObservados.isEmpty())
    }
}
