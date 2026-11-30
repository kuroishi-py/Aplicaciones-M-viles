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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.rules.Semaforo
import cl.duoc.sabaterreno.domain.rules.Sla
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.componentes.PuntoEstado
import cl.duoc.sabaterreno.ui.componentes.colorDe
import cl.duoc.sabaterreno.ui.theme.AmarilloDegradado
import cl.duoc.sabaterreno.ui.theme.RojoFueraServicio
import cl.duoc.sabaterreno.ui.theme.VerdeOperativo

/** Panel de supervisión: cómo está toda la red de un vistazo. */
@Composable
fun SupervisionScreen(
    tickets: List<Ticket>,
    parkings: List<Parking>,
    equipos: List<Equipo>,
    ahora: Long,
    alVerAlertas: () -> Unit,
    alAbrirTicket: (Ticket) -> Unit
) {
    val abiertas = tickets.filter { it.abierto }
    val criticas = abiertas.filter { it.severidad == Severidad.FUERA_DE_SERVICIO }
    val operativo = Semaforo.porcentajeOperativo(tickets, parkings.map { it.id }, equipos)
    // La alerta que más urge: crítica y con el plazo más gastado.
    val masUrgente = criticas.maxByOrNull { Sla.consumido(it, ahora) }
    val nombres = parkings.associate { it.id to it.nombre }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(Modifier.padding(top = 12.dp)) {
                Text("Red de parkings", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${parkings.size} estacionamientos supervisados",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Indicador("$operativo%", "Operativo", VerdeOperativo, Modifier.weight(1f))
                Indicador("${abiertas.size}", "Fallas abiertas", AmarilloDegradado, Modifier.weight(1f))
                Indicador("${criticas.size}", "Críticas", RojoFueraServicio, Modifier.weight(1f))
            }
        }

        masUrgente?.let { t ->
            item {
                Card(
                    Modifier.fillMaxWidth().clickable { alAbrirTicket(t) },
                    colors = CardDefaults.cardColors(containerColor = RojoFueraServicio.copy(alpha = 0.14f))
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${Catalogo.equipo(t.equipoId)?.nombre ?: t.equipoId} · ${nombres[t.parkingId] ?: t.parkingId}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "${t.falla} · ${Sla.textoRestante(t, ahora)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("Ver ›", style = MaterialTheme.typography.labelLarge, color = RojoFueraServicio)
                    }
                }
            }
        }

        item { EtiquetaSeccion("Estado por parking") }

        items(parkings, key = { it.id }) { p ->
            val estado = Semaforo.estadoParking(tickets, p.id, equipos)
            val fallas = abiertas.count { it.parkingId == p.id }
            Card(Modifier.fillMaxWidth().clickable(onClick = alVerAlertas)) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PuntoEstado(estado)
                    Column(Modifier.weight(1f)) {
                        Text(p.nombre, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${p.comuna} · " + when (fallas) {
                                0 -> "sin fallas abiertas"
                                1 -> "1 falla abierta"
                                else -> "$fallas fallas abiertas"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (estado != Severidad.OPERATIVO) Pastilla(estado.etiqueta, colorDe(estado))
                }
            }
        }
        item { Box(Modifier.height(12.dp)) }
    }
}

@Composable
private fun Indicador(valor: String, etiqueta: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(valor, style = MaterialTheme.typography.headlineMedium, color = color)
            Text(etiqueta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
