package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Usuario
import cl.duoc.sabaterreno.domain.validation.Campo
import cl.duoc.sabaterreno.domain.validation.PerfilValidator
import cl.duoc.sabaterreno.domain.validation.RecuperacionValidator
import cl.duoc.sabaterreno.domain.validation.RegistroValidator
import cl.duoc.sabaterreno.domain.validation.ResultadoValidacion
import cl.duoc.sabaterreno.domain.validation.Rut
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/*
 * Las tres pantallas de cuenta: alta, recuperación de contraseña y perfil.
 *
 * Comparten la misma forma que el resto de los ViewModel del proyecto: el
 * estado es un `data class` inmutable, la validación vive en el dominio y los
 * errores sólo se muestran después del primer intento, no mientras la persona
 * escribe.
 */

/** Los errores aparecen recién cuando ya se intentó enviar el formulario. */
private fun ResultadoValidacion.mensajeSi(mostrar: Boolean, campo: Campo): String? =
    if (mostrar) mensajeDe(campo) else null

// --------------------------------------------------------------------------- //
// Alta de cuenta
// --------------------------------------------------------------------------- //

data class RegistroUiState(
    val rut: String = "",
    val nombre: String = "",
    val clave: String = "",
    val confirmacion: String = "",
    val respuesta: String = "",
    val pregunta: String = "",
    val validacion: ResultadoValidacion = ResultadoValidacion.OK,
    val mostrarErrores: Boolean = false,
    val error: String? = null,
    val guardando: Boolean = false,
    /** La cuenta quedó creada: la pantalla vuelve al login. */
    val creada: Boolean = false
) {
    fun errorDe(campo: Campo): String? = validacion.mensajeSi(mostrarErrores, campo)
}

class RegistroViewModel(private val repo: SabaRepository) : ViewModel() {

    private val _estado = MutableStateFlow(RegistroUiState(pregunta = repo.preguntaPorDefecto))
    val estado: StateFlow<RegistroUiState> = _estado.asStateFlow()

    fun cambiarRut(v: String) = actualizar { it.copy(rut = v) }
    fun cambiarNombre(v: String) = actualizar { it.copy(nombre = v) }
    fun cambiarClave(v: String) = actualizar { it.copy(clave = v) }
    fun cambiarConfirmacion(v: String) = actualizar { it.copy(confirmacion = v) }
    fun cambiarRespuesta(v: String) = actualizar { it.copy(respuesta = v) }

    private fun actualizar(cambio: (RegistroUiState) -> RegistroUiState) = _estado.update { antes ->
        val despues = cambio(antes).copy(error = null)
        despues.copy(
            validacion = RegistroValidator.validar(
                despues.rut, despues.nombre, despues.clave, despues.confirmacion, despues.respuesta
            )
        )
    }

    fun crearCuenta() {
        val ahora = _estado.value
        if (!ahora.validacion.valido) {
            _estado.update { it.copy(mostrarErrores = true) }
            return
        }
        viewModelScope.launch {
            _estado.update { it.copy(guardando = true, error = null) }
            val rut = Rut.normalizar(ahora.rut)
            val creada = repo.registrar(rut, ahora.nombre, ahora.clave, ahora.pregunta, ahora.respuesta)
            _estado.update {
                if (creada) {
                    it.copy(guardando = false, creada = true)
                } else {
                    it.copy(
                        guardando = false,
                        error = "Ese RUT ya tiene una cuenta. Inicia sesión o recupera tu contraseña."
                    )
                }
            }
        }
    }

    companion object {
        fun factory(repo: SabaRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T = RegistroViewModel(repo) as T
        }
    }
}

// --------------------------------------------------------------------------- //
// Recuperación de contraseña
// --------------------------------------------------------------------------- //

data class RecuperarUiState(
    val rut: String = "",
    /** Null mientras no se ha encontrado la cuenta: la pantalla va en dos pasos. */
    val pregunta: String? = null,
    val respuesta: String = "",
    val nueva: String = "",
    val confirmacion: String = "",
    val validacion: ResultadoValidacion = ResultadoValidacion.OK,
    val mostrarErrores: Boolean = false,
    val error: String? = null,
    val buscando: Boolean = false,
    val guardando: Boolean = false,
    val restablecida: Boolean = false
) {
    fun errorDe(campo: Campo): String? = validacion.mensajeSi(mostrarErrores, campo)
}

class RecuperarViewModel(private val repo: SabaRepository) : ViewModel() {

    private val _estado = MutableStateFlow(RecuperarUiState())
    val estado: StateFlow<RecuperarUiState> = _estado.asStateFlow()

    fun cambiarRut(v: String) = _estado.update {
        it.copy(rut = v, error = null, validacion = RecuperacionValidator.validarRut(v))
    }

    fun cambiarRespuesta(v: String) = revalidarCambio { it.copy(respuesta = v) }
    fun cambiarNueva(v: String) = revalidarCambio { it.copy(nueva = v) }
    fun cambiarConfirmacion(v: String) = revalidarCambio { it.copy(confirmacion = v) }

    private fun revalidarCambio(cambio: (RecuperarUiState) -> RecuperarUiState) =
        _estado.update { antes ->
            val despues = cambio(antes).copy(error = null)
            despues.copy(
                validacion = RecuperacionValidator.validarCambio(
                    despues.respuesta, despues.nueva, despues.confirmacion
                )
            )
        }

    /** Paso 1: busca la cuenta y muestra su pregunta de seguridad. */
    fun buscarCuenta() {
        val ahora = _estado.value
        val validacion = RecuperacionValidator.validarRut(ahora.rut)
        if (!validacion.valido) {
            _estado.update { it.copy(validacion = validacion, mostrarErrores = true) }
            return
        }
        viewModelScope.launch {
            _estado.update { it.copy(buscando = true, error = null) }
            val pregunta = repo.preguntaDe(Rut.normalizar(ahora.rut))
            _estado.update {
                if (pregunta != null) {
                    // Se limpia la validación: la del paso 1 no aplica al paso 2.
                    it.copy(
                        buscando = false,
                        pregunta = pregunta,
                        mostrarErrores = false,
                        validacion = ResultadoValidacion.OK
                    )
                } else {
                    it.copy(buscando = false, error = "No hay ninguna cuenta con ese RUT.")
                }
            }
        }
    }

    /** Paso 2: comprueba la respuesta y deja la contraseña nueva. */
    fun restablecer() {
        val ahora = _estado.value
        if (!ahora.validacion.valido) {
            _estado.update { it.copy(mostrarErrores = true) }
            return
        }
        viewModelScope.launch {
            _estado.update { it.copy(guardando = true, error = null) }
            val ok = repo.restablecerClave(Rut.normalizar(ahora.rut), ahora.respuesta, ahora.nueva)
            _estado.update {
                if (ok) {
                    it.copy(guardando = false, restablecida = true)
                } else {
                    it.copy(guardando = false, error = "La respuesta no coincide con la registrada.")
                }
            }
        }
    }

    companion object {
        fun factory(repo: SabaRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T = RecuperarViewModel(repo) as T
        }
    }
}

// --------------------------------------------------------------------------- //
// Perfil
// --------------------------------------------------------------------------- //

data class PerfilUiState(
    val nombre: String = "",
    val claveActual: String = "",
    val nueva: String = "",
    val confirmacion: String = "",
    val validacionNombre: ResultadoValidacion = ResultadoValidacion.OK,
    val validacionClave: ResultadoValidacion = ResultadoValidacion.OK,
    val mostrarErroresNombre: Boolean = false,
    val mostrarErroresClave: Boolean = false,
    val guardandoNombre: Boolean = false,
    val guardandoClave: Boolean = false,
    val aviso: String? = null,
    val error: String? = null
) {
    fun errorNombre(): String? = validacionNombre.mensajeSi(mostrarErroresNombre, Campo.NOMBRE)
    fun errorClave(campo: Campo): String? = validacionClave.mensajeSi(mostrarErroresClave, campo)
}

/**
 * @param usuario la sesión abierta. El RUT no se puede cambiar: identifica la
 *   cuenta y es la llave de la tabla.
 */
class PerfilViewModel(
    private val repo: SabaRepository,
    private val usuario: Usuario,
    private val alCambiarNombre: (Usuario) -> Unit
) : ViewModel() {

    private val _estado = MutableStateFlow(PerfilUiState(nombre = usuario.nombre))
    val estado: StateFlow<PerfilUiState> = _estado.asStateFlow()

    fun cambiarNombre(v: String) = _estado.update {
        it.copy(
            nombre = v,
            aviso = null,
            error = null,
            validacionNombre = PerfilValidator.validarNombre(v)
        )
    }

    fun cambiarClaveActual(v: String) = revalidarClave { it.copy(claveActual = v) }
    fun cambiarNueva(v: String) = revalidarClave { it.copy(nueva = v) }
    fun cambiarConfirmacion(v: String) = revalidarClave { it.copy(confirmacion = v) }

    private fun revalidarClave(cambio: (PerfilUiState) -> PerfilUiState) =
        _estado.update { antes ->
            val despues = cambio(antes).copy(aviso = null, error = null)
            despues.copy(
                validacionClave = PerfilValidator.validarCambioDeClave(
                    despues.claveActual, despues.nueva, despues.confirmacion
                )
            )
        }

    fun guardarNombre() {
        val ahora = _estado.value
        if (!ahora.validacionNombre.valido) {
            _estado.update { it.copy(mostrarErroresNombre = true) }
            return
        }
        viewModelScope.launch {
            _estado.update { it.copy(guardandoNombre = true) }
            val actualizado = repo.actualizarNombre(usuario.rut, ahora.nombre)
            if (actualizado != null) alCambiarNombre(actualizado)
            _estado.update {
                it.copy(
                    guardandoNombre = false,
                    aviso = if (actualizado != null) "Nombre actualizado." else null,
                    error = if (actualizado == null) "No se pudo guardar el nombre." else null
                )
            }
        }
    }

    fun guardarClave() {
        val ahora = _estado.value
        if (!ahora.validacionClave.valido) {
            _estado.update { it.copy(mostrarErroresClave = true) }
            return
        }
        viewModelScope.launch {
            _estado.update { it.copy(guardandoClave = true) }
            val ok = repo.cambiarClave(usuario.rut, ahora.claveActual, ahora.nueva)
            _estado.update {
                if (ok) {
                    it.copy(
                        guardandoClave = false,
                        claveActual = "",
                        nueva = "",
                        confirmacion = "",
                        mostrarErroresClave = false,
                        validacionClave = ResultadoValidacion.OK,
                        aviso = "Contraseña actualizada."
                    )
                } else {
                    it.copy(guardandoClave = false, error = "La contraseña actual no es correcta.")
                }
            }
        }
    }

    fun avisoMostrado() = _estado.update { it.copy(aviso = null, error = null) }

    companion object {
        fun factory(
            repo: SabaRepository,
            usuario: Usuario,
            alCambiarNombre: (Usuario) -> Unit
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T =
                PerfilViewModel(repo, usuario, alCambiarNombre) as T
        }
    }
}
