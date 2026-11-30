package cl.duoc.sabaterreno.domain.rules

import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.model.TipoEquipo

/** Estado de un servicio que atiende el proveedor (por ejemplo, las barreras). */
data class ResumenServicio(
    val tipo: TipoEquipo,
    /** Equipos de ese tipo en los parkings del proveedor. */
    val equipos: Int,
    val estado: Severidad,
    val abiertas: Int,
    /** % de incidencias cerradas dentro de plazo. Null si aún no hay cierres. */
    val slaCumplidoPct: Int?
)

object Servicios {

    /**
     * Resumen por tipo de equipo para un proveedor.
     *
     * [equiposVisibles] ya viene filtrado por rol (sin cajeros), así que un
     * proveedor nunca ve un servicio que no le toca. [parkingIds] son los
     * parkings donde trabaja.
     */
    fun resumen(
        equiposVisibles: List<Equipo>,
        tickets: List<Ticket>,
        parkingIds: List<String>
    ): List<ResumenServicio> =
        equiposVisibles.groupBy { it.tipo }.map { (tipo, equiposDelTipo) ->
            val idsEquipo = equiposDelTipo.map { it.id }.toSet()
            val delServicio = tickets.filter { it.equipoId in idsEquipo && it.parkingId in parkingIds }
            val abiertos = delServicio.filter { it.abierto }
            val cerrados = delServicio.filter { !it.abierto }
            val conPlazo = cerrados.mapNotNull { Sla.cumplido(it) }

            ResumenServicio(
                tipo = tipo,
                equipos = equiposDelTipo.size * parkingIds.size,
                estado = abiertos.fold(Severidad.OPERATIVO) { acc, t -> Semaforo.peor(acc, t.severidad) },
                abiertas = abiertos.size,
                slaCumplidoPct = if (conPlazo.isEmpty()) null
                else conPlazo.count { it } * 100 / conPlazo.size
            )
        }
}
