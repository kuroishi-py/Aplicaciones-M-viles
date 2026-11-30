package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.EntradaAgenda
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EventoUiState(
    val entrada: EntradaAgenda? = null,
    val cargando: Boolean = true,
    val trabajando: Boolean = false,
    val error: String? = null
)

/** Preparación previa de un evento: el operador tilda lo que ya dejó listo. */
class EventoViewModel(
    private val repo: SabaRepository,
    private val agendaId: Long
) : ViewModel() {

    private val _estado = MutableStateFlow(EventoUiState())
    val estado: StateFlow<EventoUiState> = _estado.asStateFlow()

    init {
        viewModelScope.launch {
            repo.entradaAgenda(agendaId).collect { e ->
                _estado.update { it.copy(entrada = e, cargando = false) }
            }
        }
    }

    /** Tilda o destilda el ítem [indice]; se guarda primero en el servicio. */
    fun alternar(indice: Int) {
        val entrada = _estado.value.entrada ?: return
        if (indice !in entrada.checklist.indices || entrada.completada) return
        val nueva = entrada.checklist.mapIndexed { i, item ->
            if (i == indice) item.copy(hecho = !item.hecho) else item
        }
        operar { repo.actualizarPreparacion(agendaId, nueva) }
    }

    /** Sólo se puede marcar preparado cuando toda la lista está tildada. */
    fun marcarPreparado() {
        val entrada = _estado.value.entrada ?: return
        if (!entrada.preparado) return
        operar { repo.completarAgenda(agendaId, true) }
    }

    private fun operar(bloque: suspend () -> Resultado<Unit>) {
        viewModelScope.launch {
            _estado.update { it.copy(trabajando = true, error = null) }
            val r = bloque()
            _estado.update { it.copy(trabajando = false, error = (r as? Resultado.Fallo)?.mensajeDeError()) }
        }
    }

    fun errorMostrado() = _estado.update { it.copy(error = null) }

    companion object {
        fun factory(repo: SabaRepository, id: Long) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T = EventoViewModel(repo, id) as T
        }
    }
}
