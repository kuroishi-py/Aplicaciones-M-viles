package cl.duoc.sabaterreno.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Usuario
import cl.duoc.sabaterreno.domain.rules.Capacidades
import cl.duoc.sabaterreno.domain.rules.Permisos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado de la sesión: quién entró y en qué parking está trabajando. */
data class SesionUiState(
    val usuario: Usuario? = null,
    val parking: Parking? = null,
    val parkingsDisponibles: List<Parking> = emptyList()
) {
    val autenticado: Boolean get() = usuario != null && parking != null
    val capacidades: Capacidades? get() = usuario?.let { Permisos.de(it.rol) }
    fun equiposVisibles(todos: List<Equipo>): List<Equipo> =
        usuario?.let { Permisos.equiposVisibles(it.rol, todos) } ?: emptyList()
}

class SesionViewModel(private val repo: SabaRepository) : ViewModel() {

    private val _estado = MutableStateFlow(SesionUiState())
    val estado: StateFlow<SesionUiState> = _estado.asStateFlow()

    init {
        viewModelScope.launch { repo.sembrarSiHaceFalta() }
    }

    fun iniciarSesion(usuario: Usuario) {
        _estado.update { it.copy(usuario = usuario) }
        viewModelScope.launch {
            repo.parkingsDe(usuario).collect { lista ->
                _estado.update { it.copy(parkingsDisponibles = lista) }
            }
        }
    }

    fun elegirParking(parking: Parking) = _estado.update { it.copy(parking = parking) }

    fun cambiarParking() = _estado.update { it.copy(parking = null) }

    fun cerrarSesion() = _estado.update { SesionUiState() }

    companion object {
        fun factory(repo: SabaRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T = SesionViewModel(repo) as T
        }
    }
}
