package cl.duoc.sabaterreno.ui.pantallas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.duoc.sabaterreno.data.local.AjustesStore
import cl.duoc.sabaterreno.data.remote.DescubridorServicios
import cl.duoc.sabaterreno.data.remote.DireccionServidor
import cl.duoc.sabaterreno.data.remote.OrigenDireccion
import cl.duoc.sabaterreno.data.remote.ProbadorServidor
import cl.duoc.sabaterreno.data.remote.ResolucionDireccion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServidorUiState(
    val host: String = DireccionServidor.porDefecto,
    val origen: OrigenDireccion = OrigenDireccion.POR_DEFECTO,
    val buscando: Boolean = false,
    val probando: Boolean = false,
    /** Lo que la persona está escribiendo en el campo. */
    val borrador: String = "",
    val mensaje: String? = null,
    val error: String? = null,
    /**
     * Android 16 y posteriores exigen permiso para hablar con la red local.
     * Sin él no hay nada que buscar: los microservicios están justamente ahí.
     */
    val faltaPermisoRed: Boolean = false
) {
    val puedeProbar: Boolean
        get() = !probando && !buscando && DireccionServidor.pareceValida(borrador)

    val explicacionOrigen: String
        get() = when (origen) {
            OrigenDireccion.MANUAL -> "Escrita a mano en esta pantalla."
            OrigenDireccion.DESCUBIERTA -> "Encontrada sola en la red Wi-Fi."
            OrigenDireccion.POR_DEFECTO ->
                "Valor por defecto: sirve en el emulador, o con el teléfono " +
                    "por cable usando adb reverse."
        }
}

/**
 * Dónde está el servidor y cómo cambiarlo.
 *
 * Al abrir la aplicación resuelve la dirección sola: usa la que alguien haya
 * escrito a mano y, si no hay ninguna, la busca en la red. Esta pantalla
 * existe para los casos en que el descubrimiento no sirve —muchas redes de
 * universidad bloquean el tráfico multicast que usa mDNS— y para poder ver de
 * dónde salió la dirección que se está usando.
 */
class ServidorViewModel(
    private val ajustes: AjustesStore,
    private val descubridor: DescubridorServicios
) : ViewModel() {

    private val _estado = MutableStateFlow(ServidorUiState())
    val estado: StateFlow<ServidorUiState> = _estado.asStateFlow()

    /** Para no volver a resolver si la pantalla se recompone. */
    private var yaResolvio = false

    /**
     * La pantalla avisa aquí si Android concedió el permiso de red local.
     *
     * La resolución no ocurre en `init` a propósito: hasta saber si hay
     * permiso no tiene sentido salir a buscar, porque sin él ninguna petición
     * a la red local llega a su destino y sólo se perderían segundos para no
     * encontrar nada.
     */
    fun alSaberDelPermiso(concedido: Boolean) {
        _estado.update { it.copy(faltaPermisoRed = !concedido) }
        if (yaResolvio) return
        yaResolvio = true
        resolverAlArrancar(puedeBuscar = concedido)
    }

    /**
     * Deja la app apuntando al servidor correcto, sin bloquear el arranque.
     *
     * Primero aplica la dirección guardada, que se lee al instante. Sólo si no
     * hay ninguna sale a buscar por la red, que tarda unos segundos; mientras
     * tanto la app funciona con la dirección por defecto.
     */
    private fun resolverAlArrancar(puedeBuscar: Boolean) {
        viewModelScope.launch {
            val manual = ajustes.hostManual.first()
            if (manual != null) {
                aplicar(ResolucionDireccion.aplicar(manual, null))
                return@launch
            }

            if (!puedeBuscar) return@launch

            _estado.update { it.copy(buscando = true) }
            val encontrada = descubridor.buscar()
            aplicar(ResolucionDireccion.aplicar(null, encontrada))
            _estado.update {
                it.copy(
                    buscando = false,
                    mensaje = if (encontrada != null) {
                        "Servidor encontrado en la red: $encontrada"
                    } else {
                        null
                    }
                )
            }
        }
    }

    /** Busca de nuevo en la red, a petición de la persona. */
    fun buscarEnLaRed() {
        if (_estado.value.buscando) return
        if (_estado.value.faltaPermisoRed) {
            _estado.update {
                it.copy(
                    error = "Android no deja que la aplicación hable con la red " +
                        "local hasta que le des permiso. Concédelo y vuelve a buscar."
                )
            }
            return
        }
        viewModelScope.launch {
            _estado.update { it.copy(buscando = true, mensaje = null, error = null) }
            val encontrada = descubridor.buscar()
            if (encontrada == null) {
                _estado.update {
                    it.copy(
                        buscando = false,
                        error = "No se encontró ningún servidor en esta red. " +
                            "Puede que la red bloquee el descubrimiento automático: " +
                            "escribe la dirección a mano."
                    )
                }
                return@launch
            }
            // Lo encontrado no pisa una dirección escrita a mano.
            ajustes.olvidarHost()
            aplicar(ResolucionDireccion.aplicar(null, encontrada))
            _estado.update {
                it.copy(buscando = false, mensaje = "Servidor encontrado: $encontrada")
            }
        }
    }

    fun cambiarBorrador(texto: String) = _estado.update {
        it.copy(borrador = texto, error = null, mensaje = null)
    }

    /**
     * Comprueba la dirección escrita y, sólo si responde, la guarda.
     *
     * No se guarda a ciegas a propósito: si la dirección está mal, el error
     * aparecería mucho después y lejos de aquí.
     */
    fun probarYGuardar() {
        val candidata = _estado.value.borrador.trim()
        if (!DireccionServidor.pareceValida(candidata)) {
            _estado.update {
                it.copy(error = "Escribe sólo la dirección, sin http:// ni puerto. Por ejemplo 192.168.1.25")
            }
            return
        }

        viewModelScope.launch {
            _estado.update { it.copy(probando = true, error = null, mensaje = null) }
            when (val resultado = ProbadorServidor.probar(candidata)) {
                is ProbadorServidor.Resultado.Correcto -> {
                    ajustes.guardarHost(candidata)
                    DireccionServidor.apuntarA(candidata, OrigenDireccion.MANUAL)
                    _estado.update {
                        it.copy(
                            probando = false,
                            host = candidata,
                            origen = OrigenDireccion.MANUAL,
                            borrador = "",
                            mensaje = "Conectado a ${resultado.servicio} ${resultado.version}."
                        )
                    }
                }

                ProbadorServidor.Resultado.NoEsSaba -> _estado.update {
                    it.copy(
                        probando = false,
                        error = "Algo responde en esa dirección, pero no es Saba Terreno."
                    )
                }

                is ProbadorServidor.Resultado.SinRespuesta -> _estado.update {
                    it.copy(
                        probando = false,
                        error = "No responde nadie en $candidata:8001. " +
                            "Revisa que los microservicios estén levantados y que " +
                            "el teléfono esté en la misma red."
                    )
                }
            }
        }
    }

    /** Olvida la dirección escrita y vuelve al descubrimiento automático. */
    fun volverAlAutomatico() {
        viewModelScope.launch {
            ajustes.olvidarHost()
            DireccionServidor.volverAlPorDefecto()
            _estado.update {
                it.copy(
                    host = DireccionServidor.host,
                    origen = DireccionServidor.origen,
                    borrador = "",
                    mensaje = "Se olvidó la dirección guardada."
                )
            }
            buscarEnLaRed()
        }
    }

    fun avisoMostrado() = _estado.update { it.copy(mensaje = null, error = null) }

    private fun aplicar(elegida: cl.duoc.sabaterreno.data.remote.DireccionElegida) {
        _estado.update { it.copy(host = elegida.host, origen = elegida.origen) }
    }

    companion object {
        fun factory(ajustes: AjustesStore, descubridor: DescubridorServicios) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(clase: Class<T>): T =
                    ServidorViewModel(ajustes, descubridor) as T
            }
    }
}
