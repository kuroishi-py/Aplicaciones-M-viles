package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import cl.duoc.sabaterreno.domain.rules.FallaFrecuente
import cl.duoc.sabaterreno.domain.rules.Reportes
import cl.duoc.sabaterreno.domain.rules.SemanaOperacional
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class CumplimientoParking(val nombre: String, val porcentaje: Int)

data class ReportesUiState(
    val sincronizando: Boolean = true,
    val tiempoMedioResolucionMs: Long? = null,
    val fallasFrecuentes: List<FallaFrecuente> = emptyList(),
    val rondas: List<CumplimientoParking> = emptyList(),
    val mantencionesAlDia: Int = 0,
    val incidenciasCerradas: Int = 0
)

/**
 * Indicadores de supervisión. Todo se calcula con lo que hay en la caché
 * (incidencias, rondas y pautas de la red); al abrir la pantalla se pide al
 * servicio lo más reciente de cada parking.
 */
class ReportesViewModel(
    private val repo: SabaRepository,
    private val parkings: List<Parking>
) : ViewModel() {

    private val _estado = MutableStateFlow(ReportesUiState())
    val estado: StateFlow<ReportesUiState> = _estado.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repo.tickets(), repo.todasLasRondas(), repo.todasLasMantenciones()) { tickets, rondas, pautas ->
                val hoy = LocalDate.now(AgendaReglas.ZONA)
                ReportesUiState(
                    sincronizando = _estado.value.sincronizando,
                    tiempoMedioResolucionMs = Reportes.tiempoMedioResolucionMs(tickets),
                    fallasFrecuentes = Reportes.fallasFrecuentes(tickets),
                    rondas = parkings.map { p ->
                        CumplimientoParking(
                            p.nombre.removePrefix("Parking "),
                            Reportes.cumplimientoRondas(rondas.filter { it.parkingId == p.id }, hoy, AgendaReglas.ZONA)
                        )
                    },
                    mantencionesAlDia = Reportes.porcentajeMantencionesAlDia(
                        parkings.map { it.id }, pautas, SemanaOperacional.actual().clave
                    ),
                    incidenciasCerradas = tickets.count { !it.abierto }
                )
            }.collect { nuevo -> _estado.value = nuevo }
        }
        viewModelScope.launch {
            repo.sincronizarTickets()
            parkings.forEach { p ->
                repo.sincronizarRondas(p.id)
                repo.sincronizarMantenciones(p.id)
            }
            _estado.update { it.copy(sincronizando = false) }
        }
    }

    companion object {
        fun factory(repo: SabaRepository, parkings: List<Parking>) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T = ReportesViewModel(repo, parkings) as T
        }
    }
}
