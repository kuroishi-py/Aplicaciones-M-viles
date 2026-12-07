package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.remote.DireccionServidor
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.rules.Clima
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado de la pantalla de inicio: sincronización con los microservicios
 * propios y clima del sector desde la API externa.
 */
data class EstadoUiState(
    val sincronizando: Boolean = false,
    /** Cuántas incidencias trajo la última sincronización. */
    val ticketsSincronizados: Int? = null,
    val errorSincronizacion: String? = null,
    /**
     * Semáforo tal como lo calcula el microservicio. La app también lo calcula
     * para poder trabajar sin señal; tener los dos permite mostrar el del
     * servicio cuando hay red y notar de inmediato si no coinciden.
     */
    val semaforoDelServicio: Severidad? = null,
    /** Clima del sector, desde la API externa. Null si aún no llegó o falló. */
    val clima: Clima? = null,
    val errorClima: String? = null
) {
    /** True cuando la última sincronización llegó a destino. */
    val enLinea: Boolean get() = errorSincronizacion == null && ticketsSincronizados != null
}

/**
 * Trae del servidor lo que la pantalla de estado necesita.
 *
 * Los datos propios (incidencias, semáforo) vienen de los microservicios; el
 * clima viene de una API externa y pública. Se piden en corrutinas separadas a
 * propósito: que Open-Meteo esté caído no debe impedir ver las incidencias, y
 * que los microservicios estén apagados no debe esconder el clima.
 */
class EstadoViewModel(
    private val repo: SabaRepository,
    private val parking: Parking
) : ViewModel() {

    private val _estado = MutableStateFlow(EstadoUiState())
    val estado: StateFlow<EstadoUiState> = _estado.asStateFlow()

    init {
        refrescar()

        // Si la app cambia de servidor —lo encontró en la red, o alguien
        // escribió la dirección— hay que volver a pedirlo todo: la primera
        // sincronización salió hacia el sitio equivocado.
        viewModelScope.launch {
            DireccionServidor.cambios.drop(1).collect { refrescar() }
        }
    }

    /** Vuelve a pedir todo. La llama el botón de refrescar de la pantalla. */
    fun refrescar() {
        sincronizarConServicios()
        consultarClima()
    }

    private fun sincronizarConServicios() {
        viewModelScope.launch {
            _estado.update { it.copy(sincronizando = true, errorSincronizacion = null) }

            // Las dos lecturas vienen del mismo par de microservicios: si el de
            // incidencias no responde, no vale la pena pedirle el semáforo.
            when (val tickets = repo.sincronizarTickets()) {
                is Resultado.Fallo -> {
                    _estado.update {
                        it.copy(
                            sincronizando = false,
                            errorSincronizacion = tickets.mensajeDeError()
                        )
                    }
                    return@launch
                }
                is Resultado.Exito -> _estado.update {
                    it.copy(ticketsSincronizados = tickets.valor)
                }
            }

            repo.sincronizarParkings()
            repo.sincronizarRondas(parking.id)

            val semaforo = repo.semaforoRemoto(parking.id).valorONull()
            _estado.update { it.copy(sincronizando = false, semaforoDelServicio = semaforo) }
        }
    }

    private fun consultarClima() {
        viewModelScope.launch {
            when (val resultado = repo.climaDe(parking)) {
                is Resultado.Exito -> _estado.update {
                    it.copy(clima = resultado.valor, errorClima = null)
                }
                // Un fallo aquí no se le grita al operador: el clima es
                // contexto, no un dato del que dependa su trabajo.
                is Resultado.Fallo -> _estado.update {
                    it.copy(clima = null, errorClima = resultado.mensajeDeError())
                }
            }
        }
    }

    fun errorMostrado() = _estado.update { it.copy(errorSincronizacion = null) }

    companion object {
        fun factory(repo: SabaRepository, parking: Parking) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T =
                EstadoViewModel(repo, parking) as T
        }
    }
}
