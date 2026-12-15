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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.duoc.sabaterreno.domain.validation.Campo
import cl.duoc.sabaterreno.ui.componentes.CampoValidado

/*
 * Pantallas de cuenta. Las tres comparten el mismo esqueleto: una columna con
 * scroll, campos validados que muestran su error con ícono y un aviso al pie.
 */

private val tecladoClave = KeyboardOptions(
    keyboardType = KeyboardType.Password,
    imeAction = ImeAction.Next
)

/** Aviso de error al pie del formulario, con el color de error del tema. */
@Composable
private fun AvisoError(mensaje: String?) {
    AnimatedVisibility(mensaje != null) {
        Card(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer
            )
        ) {
            Text(
                mensaje.orEmpty(),
                Modifier.padding(14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun BotonCargando(
    texto: String,
    cargando: Boolean,
    habilitado: Boolean = true,
    alPulsar: () -> Unit
) {
    Button(
        onClick = alPulsar,
        enabled = habilitado && !cargando,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        if (cargando) {
            CircularProgressIndicator(
                Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Text("  Guardando...")
        } else {
            Text(texto)
        }
    }
}

@Composable
private fun ColumnaDeFormulario(contenido: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        contenido()
    }
}

// --------------------------------------------------------------------------- //

/**
 * Alta de cuenta.
 *
 * La cuenta nace siempre como operación en terreno: el rol no se elige aquí
 * porque nadie debería poder darse permisos de supervisión llenando un
 * formulario.
 */
@Composable
fun RegistroScreen(vm: RegistroViewModel, alCrear: () -> Unit) {
    val estado by vm.estado.collectAsStateWithLifecycle()

    LaunchedEffect(estado.creada) {
        if (estado.creada) alCrear()
    }

    ColumnaDeFormulario {
        Text(
            "Crear cuenta",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 12.dp)
        )
        Text(
            "La cuenta queda con perfil de operación en terreno. " +
                "Supervisión puede cambiarlo después.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        CampoValidado(
            valor = estado.rut,
            alCambiar = vm::cambiarRut,
            etiqueta = "RUT",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorDe(Campo.RUT),
            apoyo = "Con dígito verificador, por ejemplo 15.420.895-K"
        )
        CampoValidado(
            valor = estado.nombre,
            alCambiar = vm::cambiarNombre,
            etiqueta = "Nombre y apellido",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorDe(Campo.NOMBRE)
        )
        CampoValidado(
            valor = estado.clave,
            alCambiar = vm::cambiarClave,
            etiqueta = "Contraseña",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorDe(Campo.CLAVE),
            visualTransformation = PasswordVisualTransformation(),
            opcionesTeclado = tecladoClave
        )
        CampoValidado(
            valor = estado.confirmacion,
            alCambiar = vm::cambiarConfirmacion,
            etiqueta = "Repite la contraseña",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorDe(Campo.CONFIRMACION),
            visualTransformation = PasswordVisualTransformation(),
            opcionesTeclado = tecladoClave
        )

        Text(
            "Pregunta de seguridad",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            estado.pregunta,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CampoValidado(
            valor = estado.respuesta,
            alCambiar = vm::cambiarRespuesta,
            etiqueta = "Tu respuesta",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorDe(Campo.RESPUESTA),
            apoyo = "Con esto recuperas la contraseña si la olvidas."
        )

        AvisoError(estado.error)
        BotonCargando("Crear cuenta", estado.guardando, alPulsar = vm::crearCuenta)
        Text("", Modifier.padding(bottom = 24.dp))
    }
}

// --------------------------------------------------------------------------- //

/**
 * Recuperación de contraseña, en dos pasos: primero el RUT, y sólo entonces
 * la pregunta de seguridad de esa cuenta.
 *
 * No hay correo ni SMS a propósito: la app tiene que servir en un subterráneo
 * sin señal, así que la verificación es local.
 */
@Composable
fun RecuperarClaveScreen(vm: RecuperarViewModel, alRestablecer: () -> Unit) {
    val estado by vm.estado.collectAsStateWithLifecycle()

    LaunchedEffect(estado.restablecida) {
        if (estado.restablecida) alRestablecer()
    }

    ColumnaDeFormulario {
        Text(
            "Recuperar contraseña",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 12.dp)
        )

        CampoValidado(
            valor = estado.rut,
            alCambiar = vm::cambiarRut,
            etiqueta = "RUT",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorDe(Campo.RUT),
            apoyo = if (estado.pregunta == null) "Buscaremos tu pregunta de seguridad." else null
        )

        if (estado.pregunta == null) {
            AvisoError(estado.error)
            BotonCargando("Continuar", estado.buscando, alPulsar = vm::buscarCuenta)
        } else {
            Text(
                estado.pregunta.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
            CampoValidado(
                valor = estado.respuesta,
                alCambiar = vm::cambiarRespuesta,
                etiqueta = "Tu respuesta",
                modifier = Modifier.fillMaxWidth(),
                error = estado.errorDe(Campo.RESPUESTA)
            )
            CampoValidado(
                valor = estado.nueva,
                alCambiar = vm::cambiarNueva,
                etiqueta = "Contraseña nueva",
                modifier = Modifier.fillMaxWidth(),
                error = estado.errorDe(Campo.CLAVE),
                visualTransformation = PasswordVisualTransformation(),
                opcionesTeclado = tecladoClave
            )
            CampoValidado(
                valor = estado.confirmacion,
                alCambiar = vm::cambiarConfirmacion,
                etiqueta = "Repite la contraseña nueva",
                modifier = Modifier.fillMaxWidth(),
                error = estado.errorDe(Campo.CONFIRMACION),
                visualTransformation = PasswordVisualTransformation(),
                opcionesTeclado = tecladoClave
            )
            AvisoError(estado.error)
            BotonCargando("Guardar contraseña", estado.guardando, alPulsar = vm::restablecer)
        }
        Text("", Modifier.padding(bottom = 24.dp))
    }
}

// --------------------------------------------------------------------------- //

/**
 * Perfil: el nombre visible y el cambio de contraseña.
 *
 * El RUT no se edita: identifica la cuenta y es la llave de la tabla.
 */
@Composable
fun PerfilScreen(vm: PerfilViewModel, rut: String, rol: String) {
    val estado by vm.estado.collectAsStateWithLifecycle()

    ColumnaDeFormulario {
        Text(
            "Mi perfil",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 12.dp)
        )

        Card(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "RUT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(rut, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Perfil: $rol",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            "Nombre visible",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp)
        )
        CampoValidado(
            valor = estado.nombre,
            alCambiar = vm::cambiarNombre,
            etiqueta = "Nombre y apellido",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorNombre(),
            apoyo = "Es el nombre que queda firmando tus reportes."
        )
        BotonCargando("Guardar nombre", estado.guardandoNombre, alPulsar = vm::guardarNombre)

        Text(
            "Cambiar contraseña",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 16.dp)
        )
        CampoValidado(
            valor = estado.claveActual,
            alCambiar = vm::cambiarClaveActual,
            etiqueta = "Contraseña actual",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorClave(Campo.CLAVE_ACTUAL),
            visualTransformation = PasswordVisualTransformation(),
            opcionesTeclado = tecladoClave
        )
        CampoValidado(
            valor = estado.nueva,
            alCambiar = vm::cambiarNueva,
            etiqueta = "Contraseña nueva",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorClave(Campo.CLAVE),
            visualTransformation = PasswordVisualTransformation(),
            opcionesTeclado = tecladoClave
        )
        CampoValidado(
            valor = estado.confirmacion,
            alCambiar = vm::cambiarConfirmacion,
            etiqueta = "Repite la contraseña nueva",
            modifier = Modifier.fillMaxWidth(),
            error = estado.errorClave(Campo.CONFIRMACION),
            visualTransformation = PasswordVisualTransformation(),
            opcionesTeclado = tecladoClave
        )
        BotonCargando("Cambiar contraseña", estado.guardandoClave, alPulsar = vm::guardarClave)

        AvisoError(estado.error)
        AnimatedVisibility(estado.aviso != null) {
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
                        estado.aviso.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::avisoMostrado) { Text("Ok") }
                }
            }
        }
        Text("", Modifier.padding(bottom = 24.dp))
    }
}
