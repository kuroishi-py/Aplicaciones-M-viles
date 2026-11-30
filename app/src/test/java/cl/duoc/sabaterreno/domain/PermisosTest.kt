package cl.duoc.sabaterreno.domain

import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import cl.duoc.sabaterreno.domain.rules.Permisos
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Permisos por rol.
 *
 * Son reglas del negocio, no de la interfaz: la pantalla sólo pregunta. La
 * regla más delicada es que un **proveedor externo no ve los cajeros**, porque
 * manejan dinero, y eso tiene que valer tanto para la lista de equipos como
 * para los tickets que ya existen.
 */
class PermisosTest {

    private val equipos = Catalogo.equipos

    private fun ticketDe(equipoId: String) = Ticket(
        id = "SAU-2026-0001",
        parkingId = "plaza-italia",
        equipoId = equipoId,
        falla = "Falla de prueba",
        severidad = Severidad.DEGRADADO,
        estado = EstadoTicket.ESCALADO,
        autor = "Camila Rojas",
        observacion = "",
        creado = 0L
    )

    /* ---------------------------- Capacidades ----------------------------- */

    @Test
    fun `la operacion de terreno reporta y registra la pauta, pero no cierra`() {
        val cap = Permisos.de(Rol.OPERADOR)

        assertTrue(cap.crearTicket)
        assertTrue(cap.agregarNota)
        assertTrue(cap.registrarMantencion)
        // Cerrar una incidencia es decisión de IT, no de quien la reportó.
        assertFalse(cap.gestionarCierre)
        assertFalse(cap.registrarIntervencion)
    }

    @Test
    fun `tecnologia e IT puede todo el ciclo de vida de la incidencia`() {
        val cap = Permisos.de(Rol.IT)

        assertTrue(cap.crearTicket)
        assertTrue(cap.gestionarCierre)
        assertTrue(cap.registrarIntervencion)
        assertTrue(cap.agregarNota)
    }

    @Test
    fun `supervision dirige pero no toca el trabajo de terreno`() {
        val cap = Permisos.de(Rol.GERENCIA)

        // No reporta, no interviene, no cierra ni firma la pauta...
        assertFalse(cap.crearTicket)
        assertFalse(cap.gestionarCierre)
        assertFalse(cap.registrarIntervencion)
        assertFalse(cap.agregarNota)
        assertFalse(cap.registrarMantencion)
        // ...pero programa, asigna, escala y ve los reportes de la red.
        assertTrue(cap.programar)
        assertTrue(cap.asignar)
        assertTrue(cap.escalar)
        assertTrue(cap.verReportes)
    }

    @Test
    fun `solo supervision puede escalar y ver reportes`() {
        listOf(Rol.OPERADOR, Rol.IT, Rol.PROVEEDOR).forEach { rol ->
            assertFalse(Permisos.de(rol).escalar)
            assertFalse(Permisos.de(rol).verReportes)
        }
    }

    @Test
    fun `el operador y el proveedor no programan ni asignan`() {
        listOf(Rol.OPERADOR, Rol.PROVEEDOR).forEach { rol ->
            assertFalse(Permisos.de(rol).programar)
            assertFalse(Permisos.de(rol).asignar)
        }
    }

    @Test
    fun `el proveedor externo interviene y anota, pero no abre ni cierra`() {
        val cap = Permisos.de(Rol.PROVEEDOR)

        assertTrue(cap.registrarIntervencion)
        assertTrue(cap.agregarNota)
        assertFalse(cap.crearTicket)
        assertFalse(cap.gestionarCierre)
        assertFalse(cap.registrarMantencion)
    }

    @Test
    fun `cada rol tiene capacidades definidas, ninguno queda sin resolver`() {
        Rol.entries.forEach { rol ->
            // Si se agrega un rol nuevo y se olvida su caso, esto falla al
            // compilar; la prueba documenta que el `when` es exhaustivo.
            Permisos.de(rol)
        }
    }

    @Test
    fun `supervision y proveedor miran la red completa, el resto elige un parking`() {
        assertTrue(Permisos.vistaDeRed(Rol.GERENCIA))
        assertTrue(Permisos.vistaDeRed(Rol.PROVEEDOR))
        assertFalse(Permisos.vistaDeRed(Rol.OPERADOR))
        assertFalse(Permisos.vistaDeRed(Rol.IT))
    }

    /* ------------------------- Equipos visibles ---------------------------- */

    @Test
    fun `el proveedor externo no ve los cajeros porque manejan dinero`() {
        val visibles = Permisos.equiposVisibles(Rol.PROVEEDOR, equipos)

        assertTrue(visibles.none { it.tipo == TipoEquipo.CAJERO })
        assertTrue(visibles.any { it.tipo == TipoEquipo.BARRERA })
    }

    @Test
    fun `los demas roles ven toda la dotacion`() {
        listOf(Rol.OPERADOR, Rol.IT, Rol.GERENCIA).forEach { rol ->
            assertEqualsLista(equipos.size, Permisos.equiposVisibles(rol, equipos).size)
        }
    }

    @Test
    fun `una dotacion vacia no inventa equipos`() {
        assertTrue(Permisos.equiposVisibles(Rol.PROVEEDOR, emptyList()).isEmpty())
    }

    /* --------------------------- Ver un ticket ---------------------------- */

    @Test
    fun `el proveedor externo no puede ver un ticket de cajero`() {
        assertFalse(Permisos.puedeVer(Rol.PROVEEDOR, ticketDe("cajero1"), equipos))
        assertFalse(Permisos.puedeVer(Rol.PROVEEDOR, ticketDe("cajero2"), equipos))
    }

    @Test
    fun `el proveedor externo si puede ver un ticket de barrera`() {
        assertTrue(Permisos.puedeVer(Rol.PROVEEDOR, ticketDe("barrera-out"), equipos))
    }

    @Test
    fun `los demas roles ven cualquier ticket`() {
        listOf(Rol.OPERADOR, Rol.IT, Rol.GERENCIA).forEach { rol ->
            assertTrue(Permisos.puedeVer(rol, ticketDe("cajero1"), equipos))
        }
    }

    @Test
    fun `un ticket de un equipo que ya no esta en la dotacion sigue siendo visible`() {
        // Si se retira un equipo de la red, sus incidencias históricas no
        // deben desaparecer de la vista de nadie.
        assertTrue(Permisos.puedeVer(Rol.PROVEEDOR, ticketDe("equipo-retirado"), equipos))
    }

    private fun assertEqualsLista(esperado: Int, obtenido: Int) {
        org.junit.Assert.assertEquals(esperado.toLong(), obtenido.toLong())
    }
}
