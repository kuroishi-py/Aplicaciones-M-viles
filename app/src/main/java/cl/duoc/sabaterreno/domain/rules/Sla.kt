package cl.duoc.sabaterreno.domain.rules

import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket

/**
 * Tiempo máximo para atender una incidencia, según su gravedad.
 *
 * Una barrera que no sube (fuera de servicio) pone en riesgo el control de
 * acceso y se atiende en 2 horas; una falla parcial tiene 4. Son funciones
 * puras sobre un instante dado, de modo que se prueban con fechas fijas.
 */
object Sla {

    private const val HORA_MS = 3_600_000L
    private const val MINUTO_MS = 60_000L

    /** Horas de plazo, o null si el estado no genera plazo (operativo). */
    fun limiteHoras(severidad: Severidad): Int? = when (severidad) {
        Severidad.FUERA_DE_SERVICIO -> 2
        Severidad.DEGRADADO -> 4
        Severidad.OPERATIVO -> null
    }

    fun limiteMs(ticket: Ticket): Long? = limiteHoras(ticket.severidad)?.let { it * HORA_MS }

    /**
     * Fracción del plazo ya gastada: 0 = recién abierta, 1 = justo vencida,
     * más de 1 = vencida. En una incidencia cerrada se mide hasta el cierre.
     */
    fun consumido(ticket: Ticket, ahora: Long): Float {
        val limite = limiteMs(ticket) ?: return 0f
        val fin = ticket.cerrado ?: ahora
        return ((fin - ticket.creado).coerceAtLeast(0L).toDouble() / limite).toFloat()
    }

    fun vencido(ticket: Ticket, ahora: Long): Boolean =
        ticket.abierto && consumido(ticket, ahora) >= 1f

    /** Queda poco plazo: se pasó del 75% pero aún no vence. */
    fun porVencer(ticket: Ticket, ahora: Long): Boolean {
        val c = consumido(ticket, ahora)
        return ticket.abierto && c >= 0.75f && c < 1f
    }

    /** True si se cerró dentro de plazo. Null si aún está abierta o no tiene plazo. */
    fun cumplido(ticket: Ticket): Boolean? {
        val limite = limiteMs(ticket) ?: return null
        val cierre = ticket.cerrado ?: return null
        return cierre - ticket.creado <= limite
    }

    /** «Vence en 1 h 05 min» o «Vencido hace 20 min». */
    fun textoRestante(ticket: Ticket, ahora: Long): String {
        val limite = limiteMs(ticket) ?: return "Sin plazo"
        val restante = limite - (ahora - ticket.creado)
        return if (restante >= 0) "Vence en ${duracion(restante)}"
        else "Vencido hace ${duracion(-restante)}"
    }

    /** «1 h 05 min», «25 min». */
    fun duracion(ms: Long): String {
        val minutosTotales = (ms.coerceAtLeast(0L) / MINUTO_MS).toInt()
        val horas = minutosTotales / 60
        val minutos = minutosTotales % 60
        return if (horas == 0) "$minutos min" else "$horas h ${minutos.toString().padStart(2, '0')} min"
    }
}
