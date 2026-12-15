package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.rules.Permisos
import cl.duoc.sabaterreno.domain.rules.Sla
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.componentes.colorDe
import kotlinx.coroutines.delay

private enum class FiltroAlerta(val etiqueta: String) {
    TODAS("Todas"), CRITICAS("Críticas"), SIN_ASIGNAR("Sin asignar"), SLA("En riesgo")
}

/**
 * Incidencias abiertas de la red con su plazo de atención, para que
 * supervisión decida a quién asignarlas o cuándo escalarlas.
 */
@Composable
fun AlertasScreen(
    vm: AlertasViewModel,
    tickets: List<Ticket>,
    nombresParking: Map<String, String>,
    puedeAsignar: Boolean,
    puedeEscalar: Boolean,
    autor: String,
    alAbrir: (Ticket) -> Unit
) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    var filtro by remember { mutableStateOf(FiltroAlerta.TODAS) }
    var asignando by remember { mutableStateOf<Ticket?>(null) }
    var escalando by remember { mutableStateOf<Ticket?>(null) }
    var motivo by remember { mutableStateOf("") }

    // El plazo corre con el reloj: se vuelve a calcular cada minuto.
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(60_000); ahora = System.currentTimeMillis() }
    }

    val abiertas = tickets.filter { it.abierto }
    val lista = abiertas
        .filter {
            when (filtro) {
                FiltroAlerta.TODAS -> true
                FiltroAlerta.CRITICAS -> it.severidad == Severidad.FUERA_DE_SERVICIO
                FiltroAlerta.SIN_ASIGNAR -> it.asignadoA == null
                FiltroAlerta.SLA -> Sla.vencido(it, ahora) || Sla.porVencer(it, ahora)
            }
        }
        .sortedWith(compareByDescending<Ticket> { it.severidad }.thenByDescending { Sla.consumido(it, ahora) })

    asignando?.let { t ->
        var destino by remember(t.id) { mutableStateOf(t.asignadoA ?: Permisos.destinosDeAsignacion.first()) }
        AlertDialog(
            onDismissRequest = { asignando = null },
            title = { Text("Asignar incidencia") },
            text = {
                Column {
                    Permisos.destinosDeAsignacion.forEach { opcion ->
                        Row(
                            Modifier.fillMaxWidth().clickable { destino = opcion },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = destino == opcion, onClick = { destino = opcion })
                            Text(opcion)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.asignar(t.id, destino, autor); asignando = null }) { Text("Asignar") }
            },
            dismissButton = { TextButton(onClick = { asignando = null }) { Text("Cancelar") } }
        )
    }

    escalando?.let { t ->
        AlertDialog(
            onDismissRequest = { escalando = null },
            title = { Text("Escalar incidencia") },
            text = {
                OutlinedTextField(
                    value = motivo,
                    onValueChange = { motivo = it },
                    label = { Text("Motivo (opcional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.escalar(t.id, autor, motivo); escalando = null; motivo = "" }) { Text("Escalar") }
            },
            dismissButton = { TextButton(onClick = { escalando = null }) { Text("Cancelar") } }
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Text("Alertas", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${abiertas.size} abiertas · ${abiertas.count { it.severidad == Severidad.FUERA_DE_SERVICIO }} críticas",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            // La fila lleva scroll horizontal porque los cuatro filtros no
            // siempre caben a lo ancho: sin él, Compose estruja el último
            // hasta partirle el texto letra por letra.
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FiltroAlerta.entries.forEach { f ->
                    FilterChip(
                        selected = filtro == f,
                        onClick = { filtro = f },
                        label = { Text(f.etiqueta, maxLines = 1) }
                    )
                }
            }
        }

        val mensaje = estado.error ?: estado.aviso
        if (mensaje != null) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (estado.error != null) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(mensaje, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = vm::mensajeMostrado) { Text("OK") }
                    }
                }
            }
        }

        if (lista.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "No hay alertas con este filtro.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        }

        items(lista, key = { it.id }) { t ->
            val color = colorDe(t.severidad)
            val consumido = Sla.consumido(t, ahora)
            Card(Modifier.fillMaxWidth().clickable { alAbrir(t) }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pastilla(t.severidad.etiqueta, color)
                        if (Sla.vencido(t, ahora)) Pastilla("SLA vencido", colorDe(Severidad.FUERA_DE_SERVICIO))
                    }
                    Text(
                        "${Catalogo.equipo(t.equipoId)?.nombre ?: t.equipoId} · ${nombresParking[t.parkingId] ?: t.parkingId}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "${t.falla} · ${t.asignadoA?.let { "asignada a $it" } ?: "sin asignar"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { consumido.coerceIn(0f, 1f) },
                        color = color,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        Sla.textoRestante(t, ahora),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (puedeAsignar || puedeEscalar) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (puedeEscalar) {
                                Button(onClick = { escalando = t }, enabled = !estado.trabajando, modifier = Modifier.weight(1f)) {
                                    Text("Escalar")
                                }
                            }
                            if (puedeAsignar) {
                                OutlinedButton(onClick = { asignando = t }, enabled = !estado.trabajando, modifier = Modifier.weight(1f)) {
                                    Text(if (t.asignadoA == null) "Asignar" else "Reasignar")
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Box(Modifier.height(12.dp)) }
    }
}
