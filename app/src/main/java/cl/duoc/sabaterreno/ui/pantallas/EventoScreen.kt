package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.theme.AmarilloDegradado
import cl.duoc.sabaterreno.ui.theme.VerdeOperativo
import java.time.Instant

/** Preparación previa de un evento de alta demanda. */
@Composable
fun EventoScreen(
    vm: EventoViewModel,
    /** Quien puede tildar la preparación (terreno), no quien sólo supervisa. */
    puedeMarcar: Boolean,
    alReportar: () -> Unit
) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    val e = estado.entrada

    if (estado.cargando) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (e == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("El evento ya no existe.", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }

    val dia = Instant.ofEpochMilli(e.inicio).atZone(AgendaReglas.ZONA).toLocalDate()
    val fin = e.inicio + e.duracionMin * 60_000L

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF101B2D))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(e.titulo, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        "${diaLargo(dia)} · ${horaCorta(e.inicio)} a ${horaCorta(fin)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFC5CCD8)
                    )
                    if (e.impacto.isNotBlank()) Pastilla(e.impacto, AmarilloDegradado)
                    if (e.detalle.isNotBlank()) {
                        Text(e.detalle, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC5CCD8))
                    }
                }
            }
        }

        if (e.checklist.isNotEmpty()) {
            item { EtiquetaSeccion("Preparación preventiva · ${e.hechos} de ${e.checklist.size}") }
            item {
                LinearProgressIndicator(
                    progress = { e.hechos.toFloat() / e.checklist.size },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (e.preparado) VerdeOperativo else MaterialTheme.colorScheme.primary
                )
            }
            e.checklist.forEachIndexed { indice, paso ->
                item(key = "paso-$indice") {
                    val habilitado = puedeMarcar && !e.completada && !estado.trabajando
                    Card(Modifier.fillMaxWidth().clickable(enabled = habilitado) { vm.alternar(indice) }) {
                        Row(
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = paso.hecho,
                                onCheckedChange = { vm.alternar(indice) },
                                enabled = habilitado
                            )
                            Text(paso.texto, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        } else {
            item {
                Text(
                    "Este evento no tiene preparación previa definida.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        estado.error?.let { mensaje ->
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(mensaje, color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = vm::errorMostrado) { Text("Entendido") }
                    }
                }
            }
        }

        if (e.completada) {
            item { Pastilla("Evento preparado", VerdeOperativo) }
        } else if (puedeMarcar) {
            item {
                Button(
                    onClick = vm::marcarPreparado,
                    enabled = e.preparado && !estado.trabajando,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) { Text("Marcar evento preparado") }
            }
        }
        if (puedeMarcar) {
            item {
                OutlinedButton(onClick = alReportar, modifier = Modifier.fillMaxWidth()) {
                    Text("Reportar un problema")
                }
            }
        }
        item { Box(Modifier.height(12.dp)) }
    }
}
