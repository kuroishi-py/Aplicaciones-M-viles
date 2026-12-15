package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.Ronda
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.domain.rules.Clima
import cl.duoc.sabaterreno.domain.rules.Ocurrencia
import cl.duoc.sabaterreno.domain.rules.Semaforo
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.componentes.PuntoEstado
import cl.duoc.sabaterreno.ui.componentes.SemaforoVertical
import cl.duoc.sabaterreno.ui.componentes.colorDe

@Composable
fun EstadoScreen(
    tickets: List<Ticket>,
    parkingId: String,
    equiposVisibles: List<Equipo>,
    puedeReportar: Boolean,
    ultimaRonda: Ronda?,
    /** Estado de la conexión con los microservicios y clima de la API externa. */
    conexion: EstadoUiState,
    alRefrescar: () -> Unit,
    alReportar: () -> Unit,
    alIniciarRonda: () -> Unit,
    alAbrirEquipo: (Equipo) -> Unit,
    /** Mantenciones y eventos de hoy; vacío si no hay o aún no cargó. */
    agendaHoy: List<Ocurrencia> = emptyList(),
    alAbrirAgenda: () -> Unit = {}
) {
    val estado = Semaforo.estadoParking(tickets, parkingId, equiposVisibles)
    val mensaje = when (estado) {
        Severidad.OPERATIVO -> "Todo funciona con normalidad."
        Severidad.DEGRADADO -> "Hay equipos con fallas parciales."
        Severidad.FUERA_DE_SERVICIO -> "Hay equipos que no funcionan."
    }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SemaforoVertical(estado)
                    // El titular cambia con un cruce suave al cambiar el estado.
                    AnimatedContent(
                        targetState = estado,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "estadoParking"
                    ) { actual ->
                        Column {
                            Text(
                                actual.etiqueta,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colorDe(actual)
                            )
                            Text(
                                mensaje,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Clima del sector, desde la API externa. Es la única tarjeta que no
        // sale de los microservicios propios y se marca como tal.
        conexion.clima?.let { clima ->
            item { TarjetaClima(clima) }
        }

        item { FranjaSincronizacion(conexion, alRefrescar) }

        if (puedeReportar) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = alIniciarRonda,
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Default.Checklist, contentDescription = null)
                        Text("  Iniciar ronda de turno", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = alReportar,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text("  Reportar una falla")
                    }
                    ultimaRonda?.let { ronda ->
                        Text(
                            "Última ronda: ${fechaCorta(ronda.instante)} · ${ronda.autor} · " +
                                cantidad(ronda.conformes, "conforme", "conformes") + ", " +
                                cantidad(ronda.observados, "observado", "observados"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Lo que hay que hacer hoy: mantenciones programadas y eventos.
        if (agendaHoy.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EtiquetaSeccion("Hoy en agenda")
                    agendaHoy.take(3).forEach { o ->
                        Card(Modifier.fillMaxWidth().clickable(onClick = alAbrirAgenda)) {
                            Row(
                                Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "${horaCorta(o.inicio)} · ${o.entrada.titulo}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        if (o.entrada.tipo == TipoAgenda.EVENTO) "Evento · ${o.entrada.impacto.ifBlank { "prepara el turno" }}"
                                        else "Mantención programada · ${o.entrada.duracionMin} min",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (o.completada) Pastilla("Hecha", colorDe(Severidad.OPERATIVO))
                            }
                        }
                    }
                }
            }
        }

        items(equiposVisibles, key = { it.id }) { equipo ->
            val sev = Semaforo.estadoEquipo(tickets, parkingId, equipo.id)
            val hayTicket = tickets.any { it.equipoId == equipo.id && it.parkingId == parkingId && it.abierto }
            Card(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = hayTicket || puedeReportar) { alAbrirEquipo(equipo) }
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PuntoEstado(sev)
                    Text(equipo.nombre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (sev == Severidad.OPERATIVO) {
                        Text(
                            sev.etiqueta,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Pastilla(sev.etiqueta, colorDe(sev))
                    }
                    if (hayTicket || puedeReportar) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Condiciones del sector del parking, con el dato que viene de la API externa.
 *
 * Importa porque las barreras, el LPR y la luminaria de los accesos están a la
 * intemperie: con lluvia la lectura de patentes falla más y la ronda cambia de
 * prioridad. Si el servicio externo no responde, esta tarjeta no se dibuja y
 * el resto de la pantalla sigue igual.
 */
@Composable
private fun TarjetaClima(clima: Clima) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (clima.afectaEquiposExteriores) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Condiciones en terreno",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(clima.resumen, style = MaterialTheme.typography.titleMedium)

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                clima.temperatura?.let {
                    DatoClima(Icons.Default.Thermostat, "${it.toInt()} °C")
                }
                clima.precipitacion?.let {
                    DatoClima(Icons.Default.WaterDrop, "$it mm")
                }
                clima.viento?.let {
                    DatoClima(Icons.Default.Air, "${it.toInt()} km/h")
                }
            }

            clima.advertencia?.let { aviso ->
                Text(
                    aviso,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                "Fuente: Open-Meteo (API externa)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DatoClima(icono: ImageVector, texto: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icono, contentDescription = null, Modifier.height(18.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Estado de la conexión con los microservicios propios.
 *
 * Se muestra siempre, no sólo cuando falla: en terreno conviene saber si lo
 * que se está mirando viene del servidor o es la última copia guardada en el
 * teléfono.
 */
@Composable
private fun FranjaSincronizacion(conexion: EstadoUiState, alRefrescar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            conexion.sincronizando -> {
                CircularProgressIndicator(Modifier.height(16.dp))
                Text(
                    "Sincronizando con los microservicios...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Sin el peso, este texto se queda con todo el ancho y
                    // estruja el botón de al lado hasta partirle la palabra
                    // letra por letra. Las otras dos ramas ya lo llevaban.
                    modifier = Modifier.weight(1f)
                )
            }

            conexion.errorSincronizacion != null -> {
                Icon(
                    Icons.Default.CloudOff,
                    contentDescription = null,
                    Modifier.height(18.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    "Sin conexión: se muestra la última copia guardada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }

            else -> {
                PuntoEstado(Severidad.OPERATIVO)
                Text(
                    buildString {
                        append("Datos del servidor")
                        conexion.semaforoDelServicio?.let {
                            append(" · semáforo del servicio: ${it.etiqueta}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        TextButton(onClick = alRefrescar, enabled = !conexion.sincronizando) {
            Icon(Icons.Default.Refresh, contentDescription = null, Modifier.height(18.dp))
            Text(" Refrescar", maxLines = 1)
        }
    }
}
