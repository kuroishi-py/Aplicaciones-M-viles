package cl.duoc.sabaterreno.domain.rules

import cl.duoc.sabaterreno.domain.model.EntradaAgenda
import cl.duoc.sabaterreno.domain.model.Repeticion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Una entrada de la agenda en un día concreto. */
data class Ocurrencia(
    val entrada: EntradaAgenda,
    val dia: LocalDate,
    /** Hora de inicio ese día, en milisegundos UTC. */
    val inicio: Long
) {
    /**
     * Una entrada que se repite no lleva registro por ocurrencia, así que sólo
     * la primera vez se puede dar por completada.
     */
    val completada: Boolean
        get() = entrada.completada && (entrada.repeticion == Repeticion.NUNCA)
}

/**
 * Reglas de la agenda. Funciones puras: el servicio entrega cada entrada una
 * sola vez, con su primera fecha, y aquí se decide en qué días cae cada
 * repetición. Así el backend no fabrica filas futuras y la lógica se prueba
 * sin red ni base de datos.
 */
object AgendaReglas {

    /** Los horarios de la operación son los de Santiago, no los del teléfono. */
    val ZONA: ZoneId = ZoneId.of("America/Santiago")

    fun diaDeInicio(entrada: EntradaAgenda, zona: ZoneId): LocalDate =
        Instant.ofEpochMilli(entrada.inicio).atZone(zona).toLocalDate()

    fun ocurreEn(entrada: EntradaAgenda, dia: LocalDate, zona: ZoneId): Boolean {
        val primero = diaDeInicio(entrada, zona)
        if (dia < primero) return false
        return when (entrada.repeticion) {
            Repeticion.NUNCA -> dia == primero
            Repeticion.DIARIO -> true
            Repeticion.SEMANAL -> dia.dayOfWeek == primero.dayOfWeek
            Repeticion.MENSUAL -> dia.dayOfMonth == primero.dayOfMonth
        }
    }

    /** Lo que cae en [dia], ordenado por hora. */
    fun delDia(entradas: List<EntradaAgenda>, dia: LocalDate, zona: ZoneId): List<Ocurrencia> =
        entradas
            .filter { ocurreEn(it, dia, zona) }
            .map { e ->
                val hora = Instant.ofEpochMilli(e.inicio).atZone(zona).toLocalTime()
                val inicio = dia.atTime(hora).atZone(zona).toInstant().toEpochMilli()
                Ocurrencia(e, dia, inicio)
            }
            .sortedBy { it.inicio }

    /** Cuántas cosas hay en cada día de la semana que empieza en [lunes]. */
    fun cantidadPorDia(
        entradas: List<EntradaAgenda>,
        lunes: LocalDate,
        zona: ZoneId
    ): Map<LocalDate, Int> =
        (0L..6L).associate { desplazamiento ->
            val dia = lunes.plusDays(desplazamiento)
            dia to delDia(entradas, dia, zona).size
        }

    /** Lo que viene después de [hoy], hasta [dias] días, con su fecha. */
    fun proximos(
        entradas: List<EntradaAgenda>,
        hoy: LocalDate,
        dias: Int,
        zona: ZoneId
    ): List<Ocurrencia> =
        (1..dias).flatMap { delDia(entradas, hoy.plusDays(it.toLong()), zona) }

    /** El lunes de la semana de [fecha]. */
    fun lunesDe(fecha: LocalDate): LocalDate =
        fecha.minusDays((fecha.dayOfWeek.value - 1).toLong())
}
