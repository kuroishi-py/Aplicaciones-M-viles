package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.validation.Campo
import cl.duoc.sabaterreno.domain.validation.CierreValidator
import cl.duoc.sabaterreno.domain.validation.ResultadoValidacion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TicketUiState(
    val ticket: Ticket? = null,
    val cargando: Boolean = true,
    /** La caja de cierre sólo aparece cuando la persona la pide. */
    val cerrando: Boolean = false,
    val resolucion: String = "",
    val validacionCierre: ResultadoValidacion = ResultadoValidacion.OK,
    val mostrarErrores: Boolean = false,
    val escribiendoNota: Boolean = false,
    val nota: String = "",
    val aviso: String? = null,
    /** Mensaje cuando el microservicio rechazó la operación o no respondió. */
    val error: String? = null,
    /** La caja de confirmación de borrado sólo aparece cuando se pide. */
    val confirmandoBorrado: Boolean = false,
    val eliminado: Boolean = false,
    val trabajando: Boolean = false,
    /** Formulario de intervención con diagnóstico (lo usa el proveedor y TI). */
    val registrandoIntervencion: Boolean = false,
    val diagnostico: String = "",
    val accion: String = "",
    val requiereVisita: Boolean = false
) {
    fun errorDe(campo: Campo): String? =
        if (mostrarErrores) validacionCierre.mensajeDe(campo) else null
}

/**
 * Detalle de una incidencia. El ticket se observa desde Room, así que
 * cualquier cambio (una nota, el cierre) se refleja solo en la pantalla sin
 * tener que recargar nada a mano.
 */
class TicketViewModel(
    private val repo: SabaRepository,
    private val ticketId: String
) : ViewModel() {

    private val _estado = MutableStateFlow(TicketUiState())
    val estado: StateFlow<TicketUiState> = _estado.asStateFlow()

    init {
        // Se observa la caché, que es lo que la pantalla dibuja...
        viewModelScope.launch {
            repo.ticketConHistorial(ticketId).collect { t ->
                _estado.update { it.copy(ticket = t, cargando = false) }
            }
        }
        // ...y en paralelo se pide al servicio la versión al día, por si otra
        // persona movió la incidencia desde el SAU mientras no había señal.
        viewModelScope.launch { repo.sincronizarTicket(ticketId) }
    }

    /**
     * Ejecuta una operación contra el microservicio y traduce su resultado a
     * un aviso o a un error. El estado del ticket no se toca a mano: llega por
     * el Flow de la caché, que el repositorio acaba de refrescar.
     */
    private fun operar(avisoExito: String, bloque: suspend () -> Resultado<Unit>) {
        viewModelScope.launch {
            _estado.update { it.copy(trabajando = true, error = null) }
            val resultado = bloque()
            _estado.update {
                when (resultado) {
                    is Resultado.Exito -> it.copy(trabajando = false, aviso = avisoExito)
                    is Resultado.Fallo -> it.copy(
                        trabajando = false,
                        error = resultado.mensajeDeError()
                    )
                }
            }
        }
    }

    fun registrarIntervencion(autor: String) =
        operar("Intervención registrada.") { repo.registrarIntervencion(ticketId, autor) }

    fun abrirIntervencion() = _estado.update { it.copy(registrandoIntervencion = true) }

    fun cancelarIntervencion() = _estado.update {
        it.copy(registrandoIntervencion = false, diagnostico = "", accion = "", requiereVisita = false)
    }

    fun cambiarDiagnostico(texto: String) = _estado.update { it.copy(diagnostico = texto) }

    fun cambiarAccion(texto: String) = _estado.update { it.copy(accion = texto) }

    fun cambiarRequiereVisita(valor: Boolean) = _estado.update { it.copy(requiereVisita = valor) }

    /** Registra la intervención con lo que se encontró y lo que se hizo. */
    fun confirmarIntervencion(autor: String) {
        val actual = _estado.value
        viewModelScope.launch {
            _estado.update { it.copy(trabajando = true, error = null) }
            val resultado = repo.registrarIntervencionDetallada(
                ticketId, autor, actual.diagnostico, actual.accion, actual.requiereVisita
            )
            _estado.update {
                when (resultado) {
                    is Resultado.Exito -> it.copy(
                        trabajando = false,
                        registrandoIntervencion = false,
                        diagnostico = "",
                        accion = "",
                        requiereVisita = false,
                        aviso = "Intervención registrada."
                    )
                    is Resultado.Fallo -> it.copy(trabajando = false, error = resultado.mensajeDeError())
                }
            }
        }
    }

    fun abrirCierre() = _estado.update { it.copy(cerrando = true, resolucion = "", mostrarErrores = false) }

    fun cancelarCierre() = _estado.update {
        it.copy(cerrando = false, resolucion = "", mostrarErrores = false)
    }

    fun cambiarResolucion(texto: String) = _estado.update {
        it.copy(resolucion = texto, validacionCierre = CierreValidator.validar(texto))
    }

    fun confirmarCierre(autor: String) {
        val actual = _estado.value
        val validacion = CierreValidator.validar(actual.resolucion)
        _estado.value = actual.copy(validacionCierre = validacion, mostrarErrores = true)
        if (!validacion.valido) return

        viewModelScope.launch {
            _estado.update { it.copy(trabajando = true, error = null) }
            val resultado = repo.cerrarTicket(ticketId, actual.resolucion.trim(), autor)
            _estado.update {
                when (resultado) {
                    is Resultado.Exito -> it.copy(
                        trabajando = false,
                        cerrando = false,
                        resolucion = "",
                        mostrarErrores = false,
                        aviso = "Incidencia cerrada."
                    )
                    is Resultado.Fallo -> it.copy(
                        trabajando = false,
                        error = resultado.mensajeDeError()
                    )
                }
            }
        }
    }

    fun mostrarCampoNota() = _estado.update { it.copy(escribiendoNota = true, nota = "") }

    fun cambiarNota(texto: String) = _estado.update { it.copy(nota = texto) }

    fun guardarNota(autor: String) {
        val texto = _estado.value.nota.trim()
        if (texto.isEmpty()) return
        viewModelScope.launch {
            _estado.update { it.copy(trabajando = true, error = null) }
            val resultado = repo.agregarNota(ticketId, texto, autor)
            _estado.update {
                when (resultado) {
                    is Resultado.Exito -> it.copy(
                        trabajando = false,
                        escribiendoNota = false,
                        nota = "",
                        aviso = "Nota agregada."
                    )
                    is Resultado.Fallo -> it.copy(
                        trabajando = false,
                        error = resultado.mensajeDeError()
                    )
                }
            }
        }
    }

    /* ------------------------- Eliminar la incidencia ----------------------- */

    fun pedirBorrado() = _estado.update { it.copy(confirmandoBorrado = true) }

    fun cancelarBorrado() = _estado.update { it.copy(confirmandoBorrado = false) }

    /**
     * Elimina la incidencia en el microservicio y, sólo si éste la aceptó, la
     * saca de la caché. Es la D del CRUD y queda detrás de una confirmación
     * porque se lleva el historial completo del ticket.
     */
    fun confirmarBorrado() {
        viewModelScope.launch {
            _estado.update { it.copy(trabajando = true, error = null, confirmandoBorrado = false) }
            val resultado = repo.eliminarTicket(ticketId)
            _estado.update {
                when (resultado) {
                    is Resultado.Exito -> it.copy(trabajando = false, eliminado = true)
                    is Resultado.Fallo -> it.copy(
                        trabajando = false,
                        error = resultado.mensajeDeError()
                    )
                }
            }
        }
    }

    fun avisoMostrado() = _estado.update { it.copy(aviso = null) }

    fun errorMostrado() = _estado.update { it.copy(error = null) }

    companion object {
        fun factory(repo: SabaRepository, ticketId: String) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T =
                TicketViewModel(repo, ticketId) as T
        }
    }
}
