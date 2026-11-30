package cl.duoc.sabaterreno.domain.rules

import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.model.TipoEquipo

/** Capacidades que habilita cada rol. */
data class Capacidades(
    val crearTicket: Boolean,
    val gestionarCierre: Boolean,
    val registrarIntervencion: Boolean,
    val agregarNota: Boolean,
    val registrarMantencion: Boolean,
    /** Programar mantenciones y eventos en la agenda. */
    val programar: Boolean = false,
    /** Escalar una incidencia por encima del SAU. */
    val escalar: Boolean = false,
    /** Indicar quién debe atender una incidencia. */
    val asignar: Boolean = false,
    /** Ver los reportes de cumplimiento de toda la red. */
    val verReportes: Boolean = false
)

object Permisos {

    fun de(rol: Rol): Capacidades = when (rol) {
        Rol.OPERADOR -> Capacidades(true, false, false, true, true)
        Rol.IT -> Capacidades(true, true, true, true, true, programar = true, asignar = true)
        // Supervisión: no toca el trabajo de terreno (no reporta ni cierra),
        // pero dirige: programa, asigna, escala y ve los reportes de la red.
        Rol.GERENCIA -> Capacidades(
            false, false, false, false, false,
            programar = true, escalar = true, asignar = true, verReportes = true
        )
        Rol.PROVEEDOR -> Capacidades(false, false, true, true, false)
    }

    /**
     * Quiénes trabajan mirando la red completa y no un parking a la vez:
     * supervisión y el proveedor (que atiende varios recintos). Para ellos
     * no tiene sentido «elegir dónde trabajar».
     */
    fun vistaDeRed(rol: Rol): Boolean = rol == Rol.GERENCIA || rol == Rol.PROVEEDOR

    /** A quién puede asignar una incidencia supervisión. */
    val destinosDeAsignacion: List<String> = listOf("Proveedor externo", "Tecnología e IT")

    /** El proveedor externo no tiene visibilidad sobre los cajeros (manejan dinero). */
    fun equiposVisibles(rol: Rol, equipos: List<Equipo>): List<Equipo> =
        if (rol == Rol.PROVEEDOR) equipos.filter { it.tipo != TipoEquipo.CAJERO } else equipos

    fun puedeVer(rol: Rol, ticket: Ticket, equipos: List<Equipo>): Boolean {
        val tipo = equipos.firstOrNull { it.id == ticket.equipoId }?.tipo ?: return true
        return !(rol == Rol.PROVEEDOR && tipo == TipoEquipo.CAJERO)
    }
}
