package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.validation.Campo
import cl.duoc.sabaterreno.domain.validation.PautaValidator
import cl.duoc.sabaterreno.domain.validation.ResultadoValidacion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MantencionUiState(
    val respuestas: Map<String, RespuestaPauta> = emptyMap(),
    val observacion: String = "",
    val firmada: Boolean = false,
    val validacion: ResultadoValidacion = ResultadoValidacion.OK,
    val mostrarErrores: Boolean = false,
    val guardada: Boolean = false,
    val avisoFirma: String? = null
) {
    val completados: Int get() = respuestas.size
    val hayObservados: Boolean get() = respuestas.values.any { it == RespuestaPauta.OBSERVADO }
    fun errorDe(campo: Campo): String? = if (mostrarErrores) validacion.mensajeDe(campo) else null
}

class MantencionViewModel(private val repo: SabaRepository) : ViewModel() {

    private val _estado = MutableStateFlow(MantencionUiState())
    val estado: StateFlow<MantencionUiState> = _estado.asStateFlow()

    private fun MantencionUiState.revalidado() = copy(
        validacion = PautaValidator.validar(
            totalItems = Catalogo.itemsPauta.size,
            respuestas = respuestas,
            observacion = observacion,
            firmada = firmada
        )
    )

    fun responder(itemId: String, respuesta: RespuestaPauta) = _estado.update {
        it.copy(respuestas = it.respuestas + (itemId to respuesta)).revalidado()
    }

    fun cambiarObservacion(texto: String) = _estado.update {
        it.copy(observacion = texto).revalidado()
    }

    /** Sólo la confirmación biométrica marca la pauta como firmada. */
    fun firmaConfirmada() = _estado.update {
        it.copy(firmada = true, avisoFirma = null).revalidado()
    }

    fun firmaRechazada(motivo: String) = _estado.update {
        it.copy(firmada = false, avisoFirma = motivo).revalidado()
    }

    fun guardar(parkingId: String, autor: String) {
        val actual = _estado.value.revalidado()
        _estado.value = actual.copy(mostrarErrores = true)
        if (!actual.validacion.valido) return

        val semana = semanaActual()
        viewModelScope.launch {
            repo.guardarMantencion(
                parkingId = parkingId,
                semana = semana.first,
                etiquetaSemana = semana.second,
                autor = autor,
                respuestas = actual.respuestas,
                observacion = actual.observacion.trim(),
                fotoUri = null,
                firmadaConBiometria = true
            )
            _estado.update { it.copy(guardada = true) }
        }
    }

    /** Clave e etiqueta de la semana en curso, de lunes a domingo. */
    private fun semanaActual(): Pair<String, String> {
        val cal = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY }
        val formato = SimpleDateFormat("d MMM", Locale("es", "CL"))
        val diaSemana = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        cal.add(Calendar.DAY_OF_MONTH, -diaSemana)
        val lunes = cal.time
        cal.add(Calendar.DAY_OF_MONTH, 6)
        val domingo = cal.time
        val clave = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(lunes)
        return clave to "${formato.format(lunes)} al ${formato.format(domingo)}"
    }

    companion object {
        fun factory(repo: SabaRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(clase: Class<T>): T = MantencionViewModel(repo) as T
        }
    }
}

private fun formatoFecha(d: Date) = SimpleDateFormat("d MMM", Locale("es", "CL")).format(d)
