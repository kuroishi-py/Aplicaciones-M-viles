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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import cl.duoc.sabaterreno.domain.rules.ResumenServicio
import cl.duoc.sabaterreno.domain.rules.Sla
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.componentes.PuntoEstado
import cl.duoc.sabaterreno.ui.componentes.colorDe

private fun nombreServicio(tipo: TipoEquipo) = when (tipo) {
    TipoEquipo.BARRERA -> "Barreras"
    TipoEquipo.LPR -> "Lectura de patentes"
    TipoEquipo.POS -> "Terminales de pago"
    TipoEquipo.CAJERO -> "Cajeros"
}

/** Vista del proveedor: cómo están los servicios que atiende y qué le toca resolver. */
@Composable
fun ServiciosScreen(
    servicios: List<ResumenServicio>,
    pendientes: List<Ticket>,
    nombresParking: Map<String, String>,
    ahora: Long,
    alAbrirTicket: (Ticket) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Text("Mis servicios", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Estado de los equipos de tu contrato",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Text(
                    "Solo ves los equipos de tu contrato: los cajeros no están incluidos.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        item { EtiquetaSeccion("Estado de mis servicios") }
        servicios.forEach { s ->
            item(key = s.tipo.name) {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PuntoEstado(s.estado)
                        Column(Modifier.weight(1f)) {
                            Text("${nombreServicio(s.tipo)} · ${s.equipos} equipos", style = MaterialTheme.typography.titleMedium)
                            Text(
                                s.slaCumplidoPct?.let { "SLA cumplido $it%" } ?: "Sin cierres aún",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Pastilla(s.estado.etiqueta, colorDe(s.estado))
                    }
                }
            }
        }

        item { EtiquetaSeccion("Atención pendiente") }
        if (pendientes.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Text(
                        "No tienes incidencias pendientes.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }
        pendientes.forEach { t ->
            item(key = t.id) {
                Card(Modifier.fillMaxWidth().clickable { alAbrirTicket(t) }) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "${Catalogo.equipo(t.equipoId)?.nombre ?: t.equipoId} · ${nombresParking[t.parkingId] ?: t.parkingId}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(t.falla, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LinearProgressIndicator(
                            progress = { Sla.consumido(t, ahora).coerceIn(0f, 1f) },
                            color = colorDe(t.severidad),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(Sla.textoRestante(t, ahora), style = MaterialTheme.typography.labelMedium)
                        Button(onClick = { alAbrirTicket(t) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Abrir y registrar intervención")
                        }
                    }
                }
            }
        }
        item { Box(Modifier.height(12.dp)) }
    }
}
