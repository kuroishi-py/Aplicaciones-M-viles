package cl.duoc.sabaterreno.apoyo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Regla de JUnit que reemplaza el dispatcher principal de Android.
 *
 * Los ViewModel lanzan sus corrutinas en `viewModelScope`, que corre en
 * `Dispatchers.Main`. En una prueba unitaria ese dispatcher no existe —no hay
 * Looper de Android— así que hay que sustituirlo por uno de prueba. Con
 * [StandardTestDispatcher] las corrutinas no avanzan solas: avanzan cuando la
 * prueba lo pide con `advanceUntilIdle()`, lo que permite comprobar el estado
 * intermedio («enviando», «guardando») y no sólo el final.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReglaDispatcherPrincipal(
    val dispatcher: TestDispatcher = StandardTestDispatcher()
) : TestWatcher() {

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
