package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import cl.duoc.sabaterreno.domain.validation.AgendaValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

data class ProgramarUiState(
    val tipo: TipoAgenda = TipoAgenda.MANTENCION,
    val parkingId: String? = null,
    val titulo: String = "",
    val detalle: String = "",
    val fecha: LocalDate = LocalDate.now(AgendaReglas.ZONA),
    val hora: LocalTime = LocalTime.of(10, 30),
    val duracionMin: Int = 30,
    val responsable: String = RESPONSABLES.first(),
    val repeticion: Repeticion = Repeticion.NUNCA,
    val impacto: String = "",
    /** Un ítem por línea; sólo aplica a los eventos. */
    val preparacion: String = "",
    val mostrarErrores: Boolean = false,
    val guardando: Boolean = false,
    val programado: Boolean = false,
    val error: String? = null
) {
    val errorTitulo: String? get() = if (mostrarErrores) AgendaValidator.errorTitulo(titulo) else null
    val errorParking: String? get() = if (mostrarErrores) AgendaValidator.errorParking(parkingId) else null

    companion object {
        val RESPONSABLES = listOf("Operador de turno", "Proveedor", "Tecnología e IT")
        val DURACIONES = listOf(15, 30, 60, 120, 240)
    }
}

/** Formulario con el que supervisión (o IT) programa una mantención o un evento. */
class ProgramarViewModel(
    private val repo: SabaRepository,
    parkings: List<Parking>,
    parkingInicial: String? = null
) : ViewModel() {

    private val _estado = MutableStateFlow(
        ProgramarUiState(parkingId = parkingInicial ?: parkings.singleOrNull()?.id)
    )
    val estado: StateFlow<ProgramarUiState> = _estado.asStateFlow()

    fun cambiar(bloque: ProgramarUiState.() -> ProgramarUiState) = _estado.update { it.bloque() }

    /** Hora en pasos de 30 minutos, sin pasar de la medianoche. */
    fun moverHora(minutos: Int) = _estado.update {
        val total = (it.hora.hour * 60 + it.hora.minute + minutos).coerceIn(0, 23 * 60 + 30)
        it.copy(hora = LocalTime.of(total / 60, total % 60))
    }

    fun programar(autor: String) {
        val actual = _estado.value
        // Se muestran los errores y se valida con el validador directo: `actual`
        // es la copia previa, donde `mostrarErrores` todavía es falso.
        _estado.value = actual.copy(mostrarErrores = true)
        if (AgendaValidator.errorTitulo(actual.titulo) != null ||
            AgendaValidator.errorParking(actual.parkingId) != null
        ) return
        val parkingId = actual.parkingId ?: return

        val inicio = actual.fecha.atTime(actual.hora).atZone(AgendaReglas.ZONA).toInstant().toEpochMilli()
        val preparacion = if (actual.tipo == TipoAgenda.EVENTO) {
            actual.preparacion.lines().map { it.trim() }.filter { it.isNotEmpty() }
        } else emptyList()

        viewModelScope.launch {
            _estado.update { it.copy(guardando = true, error = null) }
            val r = repo.programar(
                parkingId = parkingId,
                tipo = actual.tipo,
                titulo = actual.titulo,
                detalle = actual.detalle,
                inicio = inicio,
                duracionMin = actual.duracionMin,
                responsable = actual.responsable,
                repeticion = actual.repeticion,
                impacto = if (actual.tipo == TipoAgenda.EVENTO) actual.impacto else "",
                preparacion = preparacion,
                autor = autor
            )
            _estado.update {
                when (r) {
                    is Resultado.Exito -> it.copy(guardando = false, programado = true)
                    is Resultado.Fallo -> it.copy(guardando = false, error = r.mensajeDeError())
                }
            }
        }
    }

    companion object {
        fun factory(repo: SabaRepository, parkings: List<Parking>, parkingInicial: String? = null) =
            object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T =
                ProgramarViewModel(repo, parkings, parkingInicial) as T
        }
    }
}
