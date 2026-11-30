package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formatos de fecha y hora compartidos por las pantallas de agenda y supervisión. */

private val LOCALE_ES: Locale = Locale.forLanguageTag("es-CL")

private fun mayuscula(texto: String) = texto.replaceFirstChar { it.uppercase() }

fun horaCorta(milis: Long): String =
    DateTimeFormatter.ofPattern("HH:mm").withZone(AgendaReglas.ZONA).format(Instant.ofEpochMilli(milis))

/** «Lunes 16 de noviembre». */
fun diaLargo(dia: LocalDate): String =
    mayuscula(dia.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", LOCALE_ES)))

/** «Mié 18». */
fun diaCorto(dia: LocalDate): String =
    mayuscula(dia.format(DateTimeFormatter.ofPattern("EEE d", LOCALE_ES)).replace(".", ""))

/** Rótulo gris en mayúsculas que encabeza una sección. */
@Composable
fun EtiquetaSeccion(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto.uppercase(LOCALE_ES),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 4.dp)
    )
}
