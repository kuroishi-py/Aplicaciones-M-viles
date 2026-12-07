package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.remote.DireccionServidor
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.EntradaAgenda
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class AgendaUiState(
    val entradas: List<EntradaAgenda> = emptyList(),
    val diaElegido: LocalDate = LocalDate.now(AgendaReglas.ZONA),
    val sincronizando: Boolean = false,
    val error: String? = null
)

/**
 * Agenda de mantenciones y eventos. Observa la caché y pide al servicio la
 * versión al día; `parkingIds` null significa «toda la red» (supervisión).
 */
class AgendaViewModel(
    private val repo: SabaRepository,
    private val parkingIds: Set<String>?
) : ViewModel() {

    private val _estado = MutableStateFlow(AgendaUiState())
    val estado: StateFlow<AgendaUiState> = _estado.asStateFlow()

    init {
        viewModelScope.launch {
            repo.agendaDeRed().collect { lista ->
                val visibles = lista.filter { e -> parkingIds == null || e.parkingId in parkingIds }
                _estado.update { it.copy(entradas = visibles) }
            }
        }
        refrescar()

        // Si la app cambia de servidor —lo encontró en la red, o alguien
        // escribió la dirección— hay que volver a pedirlo todo: la primera
        // sincronización salió hacia el sitio equivocado.
        viewModelScope.launch {
            DireccionServidor.cambios.drop(1).collect { refrescar() }
        }
    }

    fun refrescar() {
        viewModelScope.launch {
            _estado.update { it.copy(sincronizando = true) }
            val r = repo.sincronizarAgenda()
            _estado.update { it.copy(sincronizando = false, error = (r as? Resultado.Fallo)?.mensajeDeError()) }
        }
    }

    fun elegirDia(dia: LocalDate) = _estado.update { it.copy(diaElegido = dia) }

    fun completar(id: Long, completada: Boolean) = operar { repo.completarAgenda(id, completada) }

    fun quitar(id: Long) = operar { repo.eliminarAgenda(id) }

    private fun operar(bloque: suspend () -> Resultado<Unit>) {
        viewModelScope.launch {
            val r = bloque()
            _estado.update { it.copy(error = (r as? Resultado.Fallo)?.mensajeDeError()) }
        }
    }

    fun errorMostrado() = _estado.update { it.copy(error = null) }

    companion object {
        fun factory(repo: SabaRepository, parkingIds: Set<String>?) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T =
                AgendaViewModel(repo, parkingIds) as T
        }
    }
}
