package cl.duoc.sabaterreno.domain.model

/**
 * Agenda del parking: mantenciones programadas y eventos que cambian la
 * demanda (un partido, un concierto). Kotlin puro, igual que el resto del
 * dominio.
 */

enum class TipoAgenda(val etiqueta: String) {
    MANTENCION("Mantención"),
    EVENTO("Evento")
}

enum class Repeticion(val etiqueta: String) {
    NUNCA("No se repite"),
    DIARIO("Cada día"),
    SEMANAL("Cada semana"),
    MENSUAL("Cada mes")
}

/** Un paso de la preparación previa de un evento. */
data class ItemChecklist(val texto: String, val hecho: Boolean = false)

data class EntradaAgenda(
    val id: Long = 0,
    val parkingId: String,
    val tipo: TipoAgenda,
    val titulo: String,
    val detalle: String = "",
    /** Primera ocurrencia, en milisegundos UTC. */
    val inicio: Long,
    val duracionMin: Int = 30,
    val responsable: String = "Operador de turno",
    val repeticion: Repeticion = Repeticion.NUNCA,
    /** Texto corto para eventos: «Alta afluencia». */
    val impacto: String = "",
    val completada: Boolean = false,
    val checklist: List<ItemChecklist> = emptyList()
) {
    val hechos: Int get() = checklist.count { it.hecho }

    /** Un evento está preparado cuando toda su preparación previa está tildada. */
    val preparado: Boolean get() = checklist.isNotEmpty() && hechos == checklist.size
}

/**
 * Cómo se guarda la preparación previa en la base local: un ítem por línea,
 * `1|texto` si está hecho y `0|texto` si no. Es texto plano a propósito, para
 * que Room no necesite una tabla aparte por una lista de pocos ítems.
 */
object CodecChecklist {
    fun codificar(items: List<ItemChecklist>): String =
        items.joinToString("\n") { "${if (it.hecho) 1 else 0}|${it.texto.replace("\n", " ")}" }

    fun decodificar(texto: String): List<ItemChecklist> =
        if (texto.isBlank()) emptyList()
        else texto.lines().mapNotNull { linea ->
            val corte = linea.indexOf('|')
            if (corte < 1) null
            else ItemChecklist(
                texto = linea.substring(corte + 1),
                hecho = linea.substring(0, corte) == "1"
            )
        }
}
