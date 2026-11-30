package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.duoc.sabaterreno.domain.rules.Sla
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.theme.AmarilloDegradado
import cl.duoc.sabaterreno.ui.theme.VerdeOperativo

private const val META_RESOLUCION_MS = 2 * 3_600_000L

/** Indicadores de cumplimiento de la red para supervisión. */
@Composable
fun ReportesScreen(vm: ReportesViewModel) {
    val estado by vm.estado.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Text("Reportes", style = MaterialTheme.typography.headlineMedium)
                Text(
                    if (estado.sincronizando) "Actualizando con los servicios…" else "Datos de toda la red",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Tarjeta("Cumplimiento de rondas · últimos 7 días") {
                if (estado.rondas.isEmpty()) Text("Sin parkings.", style = MaterialTheme.typography.bodyMedium)
                estado.rondas.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(r.nombre, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { r.porcentaje / 100f },
                            color = if (r.porcentaje >= 90) VerdeOperativo else AmarilloDegradado,
                            modifier = Modifier.weight(1.5f)
                        )
                        Text("${r.porcentaje}%", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item {
            Tarjeta("Mantenciones al día esta semana") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${estado.mantencionesAlDia}%", style = MaterialTheme.typography.headlineMedium)
                    LinearProgressIndicator(progress = { estado.mantencionesAlDia / 100f }, modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            Tarjeta("Tiempo medio de resolución") {
                val medio = estado.tiempoMedioResolucionMs
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        medio?.let { Sla.duracion(it) } ?: "Sin cierres aún",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (medio != null) {
                        Pastilla("Meta 2 h", if (medio <= META_RESOLUCION_MS) VerdeOperativo else AmarilloDegradado)
                    }
                }
                Text(
                    "${estado.incidenciasCerradas} incidencias cerradas",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Tarjeta("Fallas más frecuentes") {
                if (estado.fallasFrecuentes.isEmpty()) {
                    Text("Aún no hay incidencias registradas.", style = MaterialTheme.typography.bodyMedium)
                }
                val maximo = estado.fallasFrecuentes.maxOfOrNull { it.veces } ?: 1
                estado.fallasFrecuentes.forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(f.falla, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(progress = { f.veces / maximo.toFloat() }, modifier = Modifier.weight(1f))
                        Text("${f.veces}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item { Box(Modifier.height(12.dp)) }
    }
}

@Composable
private fun Tarjeta(titulo: String, contenido: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EtiquetaSeccion(titulo)
            contenido()
        }
    }
}
