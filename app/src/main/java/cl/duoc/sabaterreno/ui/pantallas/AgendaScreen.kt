package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import cl.duoc.sabaterreno.domain.rules.Ocurrencia
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.theme.AmarilloDegradado
import cl.duoc.sabaterreno.ui.theme.VerdeOperativo
import java.time.LocalDate

/**
 * Agenda de la semana: mantenciones programadas, eventos que cambian la
 * demanda y la pauta semanal. Es la misma pantalla para todos los roles; lo
 * que cambia es qué botones aparecen.
 */
@Composable
fun AgendaScreen(
    estado: AgendaUiState,
    /** Nombre de cada parking cuando se mira más de uno; null si es uno solo. */
    nombresParking: Map<String, String>?,
    puedeCompletar: Boolean,
    puedeProgramar: Boolean,
    /** True = pauta pendiente, false = ya firmada, null = no aplica al rol. */
    pautaPendiente: Boolean?,
    alElegirDia: (LocalDate) -> Unit,
    alAbrirEvento: (Long) -> Unit,
    alCompletar: (Long, Boolean) -> Unit,
    alQuitar: (Long) -> Unit,
    alProgramar: () -> Unit,
    alAbrirPauta: () -> Unit,
    alRefrescar: () -> Unit
) {
    val zona = AgendaReglas.ZONA
    val hoy = remember { LocalDate.now(zona) }
    val lunes = remember(hoy) { AgendaReglas.lunesDe(hoy) }
    val cantidades = remember(estado.entradas) { AgendaReglas.cantidadPorDia(estado.entradas, lunes, zona) }
    val delDia = remember(estado.entradas, estado.diaElegido) {
        AgendaReglas.delDia(estado.entradas, estado.diaElegido, zona)
    }
    val proximos = remember(estado.entradas, hoy) {
        AgendaReglas.proximos(estado.entradas, hoy, 7, zona).take(5)
    }
    var porQuitar by remember { mutableStateOf<Long?>(null) }

    porQuitar?.let { id ->
        AlertDialog(
            onDismissRequest = { porQuitar = null },
            title = { Text("¿Quitar de la agenda?") },
            text = { Text("Se borra para todos. Si se repite, deja de repetirse.") },
            confirmButton = { TextButton(onClick = { alQuitar(id); porQuitar = null }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { porQuitar = null }) { Text("Cancelar") } }
        )
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Agenda", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Semana del ${lunes.dayOfMonth} al ${lunes.plusDays(6).dayOfMonth}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = alRefrescar, enabled = !estado.sincronizando) {
                    Text(if (estado.sincronizando) "Actualizando…" else "Actualizar")
                }
            }
        }

        estado.error?.let { mensaje ->
            item {
                Text(mensaje, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0L..6L).forEach { i ->
                    val dia = lunes.plusDays(i)
                    val elegido = dia == estado.diaElegido
                    val colorTexto = if (elegido) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (elegido) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surface
                            )
                            .clickable { alElegirDia(dia) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("LMMJVSD"[i.toInt()].toString(), style = MaterialTheme.typography.labelMedium, color = colorTexto)
                        Text(dia.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = colorTexto)
                        Box(
                            Modifier
                                .padding(top = 2.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if ((cantidades[dia] ?: 0) > 0) {
                                        if (elegido) colorTexto else AmarilloDegradado
                                    } else androidx.compose.ui.graphics.Color.Transparent
                                )
                        )
                    }
                }
            }
        }

        item {
            EtiquetaSeccion(if (estado.diaElegido == hoy) "Hoy · ${diaLargo(hoy)}" else diaLargo(estado.diaElegido))
        }

        if (delDia.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "No hay nada programado este día.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }
        delDia.forEach { ocurrencia ->
            item(key = "${ocurrencia.entrada.id}-${ocurrencia.dia}") {
                TarjetaAgenda(
                    ocurrencia = ocurrencia,
                    parking = nombresParking?.get(ocurrencia.entrada.parkingId),
                    puedeCompletar = puedeCompletar,
                    puedeProgramar = puedeProgramar,
                    alAbrirEvento = alAbrirEvento,
                    alCompletar = alCompletar,
                    alQuitar = { porQuitar = it }
                )
            }
        }

        pautaPendiente?.let { pendiente ->
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Pauta semanal", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (pendiente) "Pendiente de firma esta semana" else "Firmada esta semana",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (pendiente) Button(onClick = alAbrirPauta) { Text("Firmar") }
                        else OutlinedButton(onClick = alAbrirPauta) { Text("Ver") }
                    }
                }
            }
        }

        if (proximos.isNotEmpty()) {
            item { EtiquetaSeccion("Próximos días") }
            proximos.forEach { o ->
                item(key = "prox-${o.entrada.id}-${o.dia}") {
                    Card(Modifier.fillMaxWidth().clickable(enabled = o.entrada.tipo == TipoAgenda.EVENTO) {
                        alAbrirEvento(o.entrada.id)
                    }) {
                        Column(Modifier.padding(14.dp)) {
                            Text("${diaCorto(o.dia)} · ${o.entrada.titulo}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${horaCorta(o.inicio)} · ${o.entrada.tipo.etiqueta} · ${o.entrada.responsable}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (puedeProgramar) {
            item {
                Button(onClick = alProgramar, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("  Programar mantención o evento")
                }
            }
        }
        item { Box(Modifier.height(12.dp)) }
    }
}

@Composable
private fun TarjetaAgenda(
    ocurrencia: Ocurrencia,
    parking: String?,
    puedeCompletar: Boolean,
    puedeProgramar: Boolean,
    alAbrirEvento: (Long) -> Unit,
    alCompletar: (Long, Boolean) -> Unit,
    alQuitar: (Long) -> Unit
) {
    val e = ocurrencia.entrada
    val color = when {
        ocurrencia.completada -> VerdeOperativo
        e.tipo == TipoAgenda.EVENTO -> AmarilloDegradado
        else -> MaterialTheme.colorScheme.primary
    }
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(color))
            Column(Modifier.padding(14.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${horaCorta(ocurrencia.inicio)} · ${e.titulo}", style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(e.tipo.etiqueta, e.responsable, parking).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (e.detalle.isNotBlank()) {
                    Text(e.detalle, style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (ocurrencia.completada) Pastilla("Hecha", VerdeOperativo)
                    else if (e.impacto.isNotBlank()) Pastilla(e.impacto, AmarilloDegradado)
                    if (e.repeticion != Repeticion.NUNCA) {
                        Text(e.repeticion.etiqueta, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (e.tipo == TipoAgenda.EVENTO) {
                        TextButton(onClick = { alAbrirEvento(e.id) }) {
                            Text(
                                if (e.checklist.isEmpty()) "Ver evento ›"
                                else "Preparación ${e.hechos}/${e.checklist.size} ›"
                            )
                        }
                    } else if (puedeCompletar && e.repeticion == Repeticion.NUNCA) {
                        TextButton(onClick = { alCompletar(e.id, !e.completada) }) {
                            Text(if (e.completada) "Deshacer" else "Marcar hecha")
                        }
                    }
                    if (puedeProgramar) {
                        TextButton(onClick = { alQuitar(e.id) }) { Text("Quitar") }
                    }
                }
            }
        }
    }
}
