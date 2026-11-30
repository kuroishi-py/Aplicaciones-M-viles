package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import java.time.LocalDate

/**
 * Formulario para programar una mantención o un evento. La fecha se elige
 * entre los próximos 14 días y la hora con pasos de 30 minutos: con el
 * teléfono en la mano es más rápido que abrir un calendario.
 */
@Composable
fun ProgramarScreen(
    vm: ProgramarViewModel,
    parkings: List<Parking>,
    autor: String,
    alTerminar: () -> Unit
) {
    val estado by vm.estado.collectAsStateWithLifecycle()
    var menuParking by remember { mutableStateOf(false) }
    val hoy = remember { LocalDate.now(AgendaReglas.ZONA) }

    LaunchedEffect(estado.programado) { if (estado.programado) alTerminar() }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TipoAgenda.entries.forEach { tipo ->
                    FilterChip(
                        selected = estado.tipo == tipo,
                        onClick = { vm.cambiar { copy(tipo = tipo) } },
                        label = { Text(tipo.etiqueta) }
                    )
                }
            }
        }

        item {
            Box {
                OutlinedButton(onClick = { menuParking = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(parkings.firstOrNull { it.id == estado.parkingId }?.nombre ?: "Elegir estacionamiento")
                }
                DropdownMenu(expanded = menuParking, onDismissRequest = { menuParking = false }) {
                    parkings.forEach { p ->
                        DropdownMenuItem(
                            text = { Text(p.nombre) },
                            onClick = { menuParking = false; vm.cambiar { copy(parkingId = p.id) } }
                        )
                    }
                }
            }
            estado.errorParking?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        item {
            OutlinedTextField(
                value = estado.titulo,
                onValueChange = { vm.cambiar { copy(titulo = it) } },
                label = { Text(if (estado.tipo == TipoAgenda.EVENTO) "Nombre del evento" else "Tarea de mantención") },
                singleLine = true,
                isError = estado.errorTitulo != null,
                supportingText = estado.errorTitulo?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            OutlinedTextField(
                value = estado.detalle,
                onValueChange = { vm.cambiar { copy(detalle = it) } },
                label = { Text("Detalle (opcional)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            EtiquetaSeccion("Fecha")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (0L..13L).forEach { i ->
                    val dia = hoy.plusDays(i)
                    FilterChip(
                        selected = estado.fecha == dia,
                        onClick = { vm.cambiar { copy(fecha = dia) } },
                        label = { Text(if (i == 0L) "Hoy" else diaCorto(dia)) }
                    )
                }
            }
        }

        item {
            EtiquetaSeccion("Hora")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = { vm.moverHora(-30) }) { Icon(Icons.Default.Remove, contentDescription = "30 minutos antes") }
                Text(
                    "%02d:%02d".format(estado.hora.hour, estado.hora.minute),
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = { vm.moverHora(30) }) { Icon(Icons.Default.Add, contentDescription = "30 minutos después") }
            }
        }

        item {
            EtiquetaSeccion("Duración")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgramarUiState.DURACIONES.forEach { min ->
                    FilterChip(
                        selected = estado.duracionMin == min,
                        onClick = { vm.cambiar { copy(duracionMin = min) } },
                        label = { Text(if (min < 60) "$min min" else "${min / 60} h") }
                    )
                }
            }
        }

        item {
            EtiquetaSeccion("Repetir")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Repeticion.entries.forEach { r ->
                    FilterChip(
                        selected = estado.repeticion == r,
                        onClick = { vm.cambiar { copy(repeticion = r) } },
                        label = { Text(r.etiqueta) }
                    )
                }
            }
        }

        item {
            EtiquetaSeccion("Responsable")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProgramarUiState.RESPONSABLES.forEach { r ->
                    FilterChip(
                        selected = estado.responsable == r,
                        onClick = { vm.cambiar { copy(responsable = r) } },
                        label = { Text(r) }
                    )
                }
            }
        }

        if (estado.tipo == TipoAgenda.EVENTO) {
            item {
                OutlinedTextField(
                    value = estado.impacto,
                    onValueChange = { vm.cambiar { copy(impacto = it) } },
                    label = { Text("Impacto esperado (ej. Alta afluencia)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedTextField(
                    value = estado.preparacion,
                    onValueChange = { vm.cambiar { copy(preparacion = it) } },
                    label = { Text("Preparación previa (un paso por línea)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        estado.error?.let { mensaje ->
            item { Text(mensaje, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        }

        item {
            Button(
                onClick = { vm.programar(autor) },
                enabled = !estado.guardando,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) { Text(if (estado.guardando) "Programando…" else "Programar") }
        }
        item { Box(Modifier.height(16.dp)) }
    }
}
