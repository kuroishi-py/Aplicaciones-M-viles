package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.rules.Clima
import cl.duoc.sabaterreno.domain.rules.CondicionClima
import cl.duoc.sabaterreno.ui.pantallas.EstadoViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Pantalla de estado: sincronización con los microservicios propios y clima
 * desde la API externa.
 *
 * La regla que se prueba es el **aislamiento entre las dos fuentes**: que
 * Open-Meteo esté caído no debe impedir ver las incidencias, y que los
 * microservicios estén apagados no debe esconder el clima. Son dos corrutinas
 * separadas justamente por eso.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EstadoViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private val parking = Parking(
        id = "plaza-italia",
        nombre = "Parking Plaza Italia",
        comuna = "Santiago",
        latitud = -33.4372,
        longitud = -70.6344
    )

    private val climaLluvioso = Clima(
        temperatura = 14.0,
        precipitacion = 2.0,
        viento = 20.0,
        condicion = CondicionClima.LLUVIA,
        instante = "2026-11-28T14:30"
    )

    private lateinit var repo: SabaRepository

    @Before
    fun preparar() {
        repo = mockk()
        // Camino feliz por defecto; cada prueba cambia lo que le interesa.
        coEvery { repo.sincronizarTickets() } returns Resultado.Exito(4)
        coEvery { repo.sincronizarParkings() } returns Resultado.Exito(6)
        coEvery { repo.sincronizarRondas(any()) } returns Resultado.Exito(1)
        coEvery { repo.semaforoRemoto(any()) } returns Resultado.Exito(Severidad.DEGRADADO)
        coEvery { repo.climaDe(any()) } returns Resultado.Exito(climaLluvioso)
    }

    private fun crearVm() = EstadoViewModel(repo, parking)

    @Test
    fun `al abrir la pantalla se sincroniza con los microservicios`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        val estado = vm.estado.value
        assertEquals(4, estado.ticketsSincronizados)
        assertEquals(Severidad.DEGRADADO, estado.semaforoDelServicio)
        assertFalse(estado.sincronizando)
        assertTrue(estado.enLinea)
        coVerify { repo.sincronizarTickets() }
        coVerify { repo.sincronizarRondas("plaza-italia") }
    }

    @Test
    fun `al abrir la pantalla se consulta el clima en la API externa`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        assertNotNull(vm.estado.value.clima)
        assertEquals(CondicionClima.LLUVIA, vm.estado.value.clima?.condicion)
        coVerify { repo.climaDe(parking) }
    }

    @Test
    fun `mientras sincroniza lo informa a la pantalla`() = runTest {
        coEvery { repo.sincronizarTickets() } coAnswers {
            delay(1_000)
            Resultado.Exito(4)
        }

        val vm = crearVm()
        advanceTimeBy(500)

        assertTrue(vm.estado.value.sincronizando)

        advanceUntilIdle()
        assertFalse(vm.estado.value.sincronizando)
    }

    @Test
    fun `si el microservicio de incidencias esta caido se reporta y no se piden mas datos`() = runTest {
        coEvery { repo.sincronizarTickets() } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)

        val vm = crearVm()
        advanceUntilIdle()

        val estado = vm.estado.value
        assertEquals(Resultado.Motivo.SIN_CONEXION.mensaje, estado.errorSincronizacion)
        assertFalse(estado.enLinea)
        assertFalse(estado.sincronizando)
        // Si el servicio no responde, pedirle el semáforo es tiempo perdido.
        coVerify(exactly = 0) { repo.semaforoRemoto(any()) }
    }

    @Test
    fun `el clima se consulta aunque los microservicios esten apagados`() = runTest {
        coEvery { repo.sincronizarTickets() } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)

        val vm = crearVm()
        advanceUntilIdle()

        assertNotNull(vm.estado.value.clima)
        assertNotNull(vm.estado.value.errorSincronizacion)
    }

    @Test
    fun `las incidencias se sincronizan aunque la API externa falle`() = runTest {
        coEvery { repo.climaDe(any()) } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)

        val vm = crearVm()
        advanceUntilIdle()

        assertEquals(4, vm.estado.value.ticketsSincronizados)
        assertNull(vm.estado.value.clima)
        assertNotNull(vm.estado.value.errorClima)
    }

    @Test
    fun `si el semaforo del servicio no llega la pantalla sigue funcionando`() = runTest {
        coEvery { repo.semaforoRemoto(any()) } returns
            Resultado.Fallo(Resultado.Motivo.ERROR_DEL_SERVICIO)

        val vm = crearVm()
        advanceUntilIdle()

        // La app calcula su propio semáforo con la caché; el del servicio es
        // información adicional, no un requisito para dibujar la pantalla.
        assertNull(vm.estado.value.semaforoDelServicio)
        assertTrue(vm.estado.value.enLinea)
    }

    @Test
    fun `refrescar vuelve a pedir todo`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        vm.refrescar()
        advanceUntilIdle()

        coVerify(exactly = 2) { repo.sincronizarTickets() }
        coVerify(exactly = 2) { repo.climaDe(parking) }
    }

    @Test
    fun `un refresco exitoso limpia el error anterior`() = runTest {
        coEvery { repo.sincronizarTickets() } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = crearVm()
        advanceUntilIdle()
        assertNotNull(vm.estado.value.errorSincronizacion)

        coEvery { repo.sincronizarTickets() } returns Resultado.Exito(4)
        vm.refrescar()
        advanceUntilIdle()

        assertNull(vm.estado.value.errorSincronizacion)
        assertTrue(vm.estado.value.enLinea)
    }

    @Test
    fun `el error de sincronizacion se puede descartar`() = runTest {
        coEvery { repo.sincronizarTickets() } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        val vm = crearVm()
        advanceUntilIdle()

        vm.errorMostrado()

        assertNull(vm.estado.value.errorSincronizacion)
    }

    @Test
    fun `un parking sin coordenadas no deja clima pero sincroniza igual`() = runTest {
        val sinCoordenadas = parking.copy(latitud = 0.0, longitud = 0.0)
        coEvery { repo.climaDe(sinCoordenadas) } returns
            Resultado.Fallo(Resultado.Motivo.DATOS_INVALIDOS, "sin coordenadas")

        val vm = EstadoViewModel(repo, sinCoordenadas)
        advanceUntilIdle()

        assertNull(vm.estado.value.clima)
        assertEquals(4, vm.estado.value.ticketsSincronizados)
    }
}
