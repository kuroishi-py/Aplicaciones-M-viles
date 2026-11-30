package cl.duoc.sabaterreno.domain

import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.Mantencion
import cl.duoc.sabaterreno.domain.model.Ronda
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import cl.duoc.sabaterreno.domain.rules.Permisos
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.rules.Reportes
import cl.duoc.sabaterreno.domain.rules.Servicios
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReportesTest {

    private val zona = ZoneId.of("America/Santiago")
    private val hoy = LocalDate.of(2026, 11, 28)
    private val hora = 3_600_000L

    private fun ticket(
        falla: String = "Brazo no sube",
        equipo: String = "barrera-out",
        parking: String = "plaza-italia",
        severidad: Severidad = Severidad.DEGRADADO,
        creado: Long = 0L,
        cerrado: Long? = null
    ) = Ticket(
        id = "SAU-2026-0001", parkingId = parking, equipoId = equipo, falla = falla,
        severidad = severidad,
        estado = if (cerrado == null) EstadoTicket.ESCALADO else EstadoTicket.CERRADO,
        autor = "x", observacion = "", creado = creado, cerrado = cerrado
    )

    private fun ronda(dia: LocalDate) = Ronda(
        parkingId = "plaza-italia", autor = "x",
        instante = dia.atTime(9, 0).atZone(zona).toInstant().toEpochMilli(),
        resultados = emptyMap()
    )

    private fun pauta(parking: String, semana: String) = Mantencion(
        parkingId = parking, semana = semana, etiquetaSemana = "", autor = "x",
        instante = 0L, respuestas = emptyMap(), observacion = ""
    )

    /* ------------------------ Tiempo de resolución ------------------------ */

    @Test
    fun `el tiempo medio solo mira las incidencias cerradas`() {
        val tickets = listOf(
            ticket(cerrado = 1 * hora),
            ticket(cerrado = 3 * hora),
            ticket() // abierta: no cuenta
        )

        assertEquals(2 * hora, Reportes.tiempoMedioResolucionMs(tickets))
    }

    @Test
    fun `sin cierres no hay tiempo medio`() {
        assertNull(Reportes.tiempoMedioResolucionMs(listOf(ticket())))
        assertNull(Reportes.tiempoMedioResolucionMs(emptyList()))
    }

    /* ------------------------- Fallas frecuentes -------------------------- */

    @Test
    fun `las fallas se ordenan de la mas repetida a la menos`() {
        val tickets = listOf(
            ticket("Atasco"), ticket("Atasco"), ticket("Atasco"),
            ticket("LPR intermitente"), ticket("LPR intermitente"),
            ticket("Brazo no sube")
        )

        val top = Reportes.fallasFrecuentes(tickets, limite = 2)

        assertEquals(listOf("Atasco" to 3, "LPR intermitente" to 2), top.map { it.falla to it.veces })
    }

    @Test
    fun `en un empate manda el orden alfabetico, no el azar`() {
        val top = Reportes.fallasFrecuentes(listOf(ticket("B"), ticket("A")))

        assertEquals(listOf("A", "B"), top.map { it.falla })
    }

    /* ------------------------ Cumplimiento de rondas ----------------------- */

    @Test
    fun `el cumplimiento cuenta dias con ronda, no cantidad de rondas`() {
        val rondas = listOf(ronda(hoy), ronda(hoy), ronda(hoy.minusDays(1)), ronda(hoy.minusDays(2)))

        // 3 de los últimos 7 días tuvieron ronda.
        assertEquals(42, Reportes.cumplimientoRondas(rondas, hoy, zona))
    }

    @Test
    fun `una ronda fuera de la ventana no suma`() {
        assertEquals(0, Reportes.cumplimientoRondas(listOf(ronda(hoy.minusDays(10))), hoy, zona))
    }

    @Test
    fun `una ronda diaria durante la semana es cien por ciento`() {
        val rondas = (0L..6L).map { ronda(hoy.minusDays(it)) }

        assertEquals(100, Reportes.cumplimientoRondas(rondas, hoy, zona))
    }

    /* --------------------------- Mantenciones ----------------------------- */

    @Test
    fun `se cuentan los parkings con la pauta de esta semana`() {
        val mantenciones = listOf(pauta("a", "2026-11-23"), pauta("b", "2026-11-16"))

        assertEquals(
            33,
            Reportes.porcentajeMantencionesAlDia(listOf("a", "b", "c"), mantenciones, "2026-11-23")
        )
    }

    @Test
    fun `sin parkings no hay nada pendiente`() {
        assertEquals(100, Reportes.porcentajeMantencionesAlDia(emptyList(), emptyList(), "x"))
    }

    /* ------------------------ Servicios del proveedor ---------------------- */

    private val visibles = Permisos.equiposVisibles(Rol.PROVEEDOR, Catalogo.equipos)

    @Test
    fun `el proveedor nunca ve un servicio de cajeros`() {
        val resumen = Servicios.resumen(visibles, emptyList(), listOf("plaza-italia"))

        assertEquals(false, resumen.any { it.tipo == TipoEquipo.CAJERO })
    }

    @Test
    fun `los equipos de un servicio se multiplican por los parkings del proveedor`() {
        val barreras = Servicios.resumen(visibles, emptyList(), listOf("a", "b", "c"))
            .first { it.tipo == TipoEquipo.BARRERA }

        // Entrada y salida en cada uno de los 3 parkings.
        assertEquals(6, barreras.equipos)
    }

    @Test
    fun `el estado del servicio es la peor falla abierta`() {
        val tickets = listOf(
            ticket(equipo = "barrera-in", severidad = Severidad.DEGRADADO),
            ticket(equipo = "barrera-out", severidad = Severidad.FUERA_DE_SERVICIO)
        )

        val barreras = Servicios.resumen(visibles, tickets, listOf("plaza-italia"))
            .first { it.tipo == TipoEquipo.BARRERA }

        assertEquals(Severidad.FUERA_DE_SERVICIO, barreras.estado)
        assertEquals(2, barreras.abiertas)
    }

    @Test
    fun `una falla en un parking ajeno no mancha el servicio`() {
        val tickets = listOf(ticket(equipo = "lpr", parking = "otro", severidad = Severidad.FUERA_DE_SERVICIO))

        val lpr = Servicios.resumen(visibles, tickets, listOf("plaza-italia"))
            .first { it.tipo == TipoEquipo.LPR }

        assertEquals(Severidad.OPERATIVO, lpr.estado)
    }

    @Test
    fun `el sla cumplido mide los cierres dentro de plazo`() {
        val tickets = listOf(
            ticket(equipo = "lpr", severidad = Severidad.DEGRADADO, cerrado = 1 * hora),  // cumple (4 h)
            ticket(equipo = "lpr", severidad = Severidad.DEGRADADO, cerrado = 6 * hora)   // no cumple
        )

        val lpr = Servicios.resumen(visibles, tickets, listOf("plaza-italia"))
            .first { it.tipo == TipoEquipo.LPR }

        assertEquals(50, lpr.slaCumplidoPct)
    }

    @Test
    fun `sin cierres el sla no se inventa`() {
        val pos = Servicios.resumen(visibles, emptyList(), listOf("plaza-italia"))
            .first { it.tipo == TipoEquipo.POS }

        assertNull(pos.slaCumplidoPct)
    }
}
