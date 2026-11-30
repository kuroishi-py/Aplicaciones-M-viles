package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlertasUiState(
    val trabajando: Boolean = false,
    val aviso: String? = null,
    val error: String? = null
)

/** Acciones de supervisión sobre las incidencias: asignar y escalar. */
class AlertasViewModel(private val repo: SabaRepository) : ViewModel() {

    private val _estado = MutableStateFlow(AlertasUiState())
    val estado: StateFlow<AlertasUiState> = _estado.asStateFlow()

    init {
        viewModelScope.launch { repo.sincronizarTickets() }
    }

    fun asignar(ticketId: String, destino: String, autor: String) =
        operar("Incidencia asignada a $destino.") { repo.asignarTicket(ticketId, destino, autor) }

    fun escalar(ticketId: String, autor: String, motivo: String) =
        operar("Incidencia escalada.") { repo.escalarTicket(ticketId, autor, motivo) }

    private fun operar(aviso: String, bloque: suspend () -> Resultado<Unit>) {
        viewModelScope.launch {
            _estado.update { it.copy(trabajando = true, error = null) }
            val r = bloque()
            _estado.update {
                when (r) {
                    is Resultado.Exito -> it.copy(trabajando = false, aviso = aviso)
                    is Resultado.Fallo -> it.copy(trabajando = false, error = r.mensajeDeError())
                }
            }
        }
    }

    fun mensajeMostrado() = _estado.update { it.copy(aviso = null, error = null) }

    companion object {
        fun factory(repo: SabaRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T = AlertasViewModel(repo) as T
        }
    }
}
