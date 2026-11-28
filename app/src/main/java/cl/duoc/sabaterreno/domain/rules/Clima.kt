package cl.duoc.sabaterreno.domain.rules

/**
 * Interpretación del clima para la operación en terreno.
 *
 * La API externa entrega un código numérico WMO; aquí se traduce a lenguaje de
 * operaciones y, sobre todo, se decide si las condiciones afectan a los equipos
 * que están a la intemperie. Esa decisión es una regla del negocio, así que
 * vive en el dominio —en Kotlin puro— y se prueba sin red ni Android.
 */

/** Condiciones del sector de un parking, ya interpretadas. */
data class Clima(
    val temperatura: Double?,
    val precipitacion: Double?,
    val viento: Double?,
    val condicion: CondicionClima,
    /** Hora local informada por el servicio, tal como viene. */
    val instante: String
) {
    /**
     * Las barreras, el LPR y la señalética están afuera: con lluvia o viento
     * fuerte conviene priorizarlos en la ronda de turno.
     */
    val afectaEquiposExteriores: Boolean
        get() = condicion.severa ||
            (precipitacion ?: 0.0) > 0.2 ||
            (viento ?: 0.0) >= 40.0

    /** Frase corta para la tarjeta de la pantalla de estado. */
    val resumen: String
        get() = buildString {
            append(condicion.etiqueta)
            temperatura?.let { append(" · ${it.redondeada()} °C") }
            viento?.let { if (it >= 20.0) append(" · viento ${it.redondeada()} km/h") }
        }

    /** Recomendación operativa, o null si no hay nada que advertir. */
    val advertencia: String?
        get() = when {
            condicion.severa ->
                "Condiciones adversas: revisa primero barreras, LPR y luminaria de accesos."
            (precipitacion ?: 0.0) > 0.2 ->
                "Está lloviendo: la lectura LPR puede fallar y los lentes se ensucian más rápido."
            (viento ?: 0.0) >= 40.0 ->
                "Viento fuerte: revisa el brazo de las barreras y la señalética suelta."
            else -> null
        }
}

private fun Double.redondeada(): Int = Math.round(this).toInt()

/**
 * Condición del tiempo según el código WMO que devuelve Open-Meteo.
 *
 * `severa` marca las condiciones en que la operación cambia de prioridad, no
 * las que simplemente son incómodas.
 */
enum class CondicionClima(val etiqueta: String, val severa: Boolean) {
    DESPEJADO("Despejado", false),
    NUBLADO("Nublado", false),
    NIEBLA("Niebla", true),
    LLOVIZNA("Llovizna", false),
    LLUVIA("Lluvia", true),
    NIEVE("Nieve", true),
    CHUBASCOS("Chubascos", true),
    TORMENTA("Tormenta eléctrica", true),
    DESCONOCIDO("Sin información", false);

    companion object {
        /**
         * Traduce el código WMO. Los rangos salen de la tabla publicada por
         * Open-Meteo; un código que no esté en la tabla no se inventa, se
         * reporta como DESCONOCIDO.
         */
        fun deCodigoWmo(codigo: Int?): CondicionClima = when (codigo) {
            null -> DESCONOCIDO
            0, 1 -> DESPEJADO
            2, 3 -> NUBLADO
            45, 48 -> NIEBLA
            51, 53, 55, 56, 57 -> LLOVIZNA
            61, 63, 65, 66, 67 -> LLUVIA
            71, 73, 75, 77, 85, 86 -> NIEVE
            80, 81, 82 -> CHUBASCOS
            95, 96, 99 -> TORMENTA
            else -> DESCONOCIDO
        }
    }
}
