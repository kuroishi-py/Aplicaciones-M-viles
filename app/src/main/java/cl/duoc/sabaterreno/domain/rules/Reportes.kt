package cl.duoc.sabaterreno.domain.rules

import cl.duoc.sabaterreno.domain.model.Mantencion
import cl.duoc.sabaterreno.domain.model.Ronda
import cl.duoc.sabaterreno.domain.model.Ticket
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class FallaFrecuente(val falla: String, val veces: Int)

/**
 * Indicadores para supervisión. Todo se calcula a partir de lo que la app ya
 * tiene en su caché (incidencias, rondas, pautas), sin pedirle nada nuevo al
 * servidor, así que el panel también funciona sin señal.
 */
object Reportes {

    /** Tiempo medio entre que se abre y se cierra una incidencia. Null si no hay cerradas. */
    fun tiempoMedioResolucionMs(tickets: List<Ticket>): Long? {
        val duraciones = tickets.mapNotNull { t ->
            t.cerrado?.let { (it - t.creado).coerceAtLeast(0L) }
        }
        return if (duraciones.isEmpty()) null else duraciones.sum() / duraciones.size
    }

    /** Las fallas que más se repiten; en empate gana la que cae antes por nombre. */
    fun fallasFrecuentes(tickets: List<Ticket>, limite: Int = 3): List<FallaFrecuente> =
        tickets
            .groupingBy { it.falla }
            .eachCount()
            .map { FallaFrecuente(it.key, it.value) }
            .sortedWith(compareByDescending<FallaFrecuente> { it.veces }.thenBy { it.falla })
            .take(limite)

    /**
     * Porcentaje de los últimos [dias] días (contando hoy) en que el parking
     * hizo al menos una ronda de turno.
     */
    fun cumplimientoRondas(
        rondas: List<Ronda>,
        hoy: LocalDate,
        zona: ZoneId,
        dias: Int = 7
    ): Int {
        if (dias <= 0) return 0
        val desde = hoy.minusDays((dias - 1).toLong())
        val diasConRonda = rondas
            .map { Instant.ofEpochMilli(it.instante).atZone(zona).toLocalDate() }
            .filter { it in desde..hoy }
            .toSet()
        return diasConRonda.size * 100 / dias
    }

    /** Porcentaje de parkings con la pauta semanal registrada en [claveSemana]. */
    fun porcentajeMantencionesAlDia(
        parkingIds: List<String>,
        mantenciones: List<Mantencion>,
        claveSemana: String
    ): Int {
        if (parkingIds.isEmpty()) return 100
        val alDia = parkingIds.count { id ->
            mantenciones.any { it.parkingId == id && it.semana == claveSemana }
        }
        return alDia * 100 / parkingIds.size
    }
}
