package cl.duoc.sabaterreno.ui.pantallas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.duoc.sabaterreno.data.remote.OrigenDireccion
import cl.duoc.sabaterreno.ui.componentes.Pastilla
import cl.duoc.sabaterreno.ui.theme.AmarilloDegradado
import cl.duoc.sabaterreno.ui.theme.VerdeOperativo

/**
 * Dónde está el servidor.
 *
 * Normalmente nadie necesita abrir esta pantalla: la app encuentra los
 * microservicios sola en la red. Está para cuando la red bloquea ese
 * descubrimiento, que es lo habitual en redes de universidad, y para poder
 * ver de dónde salió la dirección que se está usando.
 */
@Composable
fun ServidorScreen(vm: ServidorViewModel, alPedirPermiso: () -> Unit = {}) {
    val estado by vm.estado.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Servidor",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 12.dp)
        )

        // ---- Permiso de red local ----
        // Va antes que nada porque sin él lo demás no puede funcionar: la app
        // llegaría a internet pero no al computador de al lado.
        if (estado.faltaPermisoRed) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Falta el permiso de red local",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        "Desde Android 16, una aplicación necesita permiso aparte " +
                            "para hablar con equipos de su propia red. Sin él la app " +
                            "llega a internet, pero no a los microservicios.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Button(onClick = alPedirPermiso) { Text("Conceder el permiso") }
                }
            }
        }

        // ---- Dirección en uso ----
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Conectado a",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(estado.host, style = MaterialTheme.typography.headlineSmall)
                Pastilla(
                    estado.origen.etiqueta,
                    when (estado.origen) {
                        OrigenDireccion.DESCUBIERTA -> VerdeOperativo
                        OrigenDireccion.MANUAL -> VerdeOperativo
                        OrigenDireccion.POR_DEFECTO -> AmarilloDegradado
                    }
                )
                Text(
                    estado.explicacionOrigen,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- Buscar sola ----
        Button(
            onClick = vm::buscarEnLaRed,
            enabled = !estado.buscando && !estado.probando,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            if (estado.buscando) {
                CircularProgressIndicator(
                    Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Text("  Buscando en la red...")
            } else {
                Icon(Icons.Default.Search, contentDescription = null)
                Text("  Buscar el servidor en la red")
            }
        }

        // ---- Escribir a mano ----
        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Escribir la dirección a mano", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Úsalo si la red bloquea el descubrimiento automático. " +
                        "Es la IP del computador donde corren los microservicios.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = estado.borrador,
                    onValueChange = vm::cambiarBorrador,
                    label = { Text("Dirección del servidor") },
                    placeholder = { Text("192.168.1.25") },
                    singleLine = true,
                    enabled = !estado.probando,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Sin http:// y sin puerto.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = vm::probarYGuardar,
                        enabled = estado.puedeProbar
                    ) {
                        if (estado.probando) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text("  Probando...")
                        } else {
                            Text("Probar y guardar")
                        }
                    }
                    if (estado.origen == OrigenDireccion.MANUAL) {
                        OutlinedButton(onClick = vm::volverAlAutomatico) {
                            Text("Volver al automático")
                        }
                    }
                }
            }
        }

        // ---- Avisos ----
        AnimatedVisibility(estado.mensaje != null) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        estado.mensaje.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::avisoMostrado) { Text("Ok") }
                }
            }
        }

        AnimatedVisibility(estado.error != null) {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(
                    Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        estado.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    TextButton(onClick = vm::avisoMostrado) { Text("Entendido") }
                }
            }
        }

        // ---- Ayuda ----
        Text(
            "Los microservicios se anuncian solos en la red al arrancar. " +
                "Si el teléfono y el computador están en la misma Wi-Fi, la app " +
                "los encuentra sin que escribas nada.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 24.dp)
        )
    }
}
