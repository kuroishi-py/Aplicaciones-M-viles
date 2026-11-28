package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.ResultadoRonda
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import cl.duoc.sabaterreno.ui.pantallas.RondaViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Ronda de turno.
 *
 * La regla de negocio que se prueba: el recorrido se guarda **completo o no se
 * guarda**. Una ronda a medias no deja constancia de nada, y si el
 * microservicio no la recibe, no se da por registrada.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RondaViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private val equipos = listOf(
        Equipo("barrera-in", "Barreras Entrada", TipoEquipo.BARRERA),
        Equipo("lpr", "Lectura LPR", TipoEquipo.LPR)
    )

    private lateinit var repo: SabaRepository
    private lateinit var vm: RondaViewModel

    @Before
    fun preparar() {
        repo = mockk()
        vm = RondaViewModel(repo, equipos)
    }

    private fun recorrerCompleta() {
        vm.responder("barrera-in", ResultadoRonda.CONFORME)
        vm.responder("lpr", ResultadoRonda.OBSERVADO)
    }

    @Test
    fun `la ronda recien abierta no esta terminada`() {
        assertFalse(vm.estado.value.terminada)
        assertEquals(0, vm.estado.value.indice)
    }

    @Test
    fun `responder avanza el indice y registra el resultado`() {
        vm.responder("barrera-in", ResultadoRonda.CONFORME)

        assertEquals(1, vm.estado.value.indice)
        assertEquals(ResultadoRonda.CONFORME, vm.estado.value.resultados["barrera-in"])
    }

    @Test
    fun `deshacer devuelve el equipo anterior a la fila`() {
        vm.responder("barrera-in", ResultadoRonda.CONFORME)

        vm.deshacer()

        assertEquals(0, vm.estado.value.indice)
        assertNull(vm.estado.value.resultados["barrera-in"])
        assertFalse(vm.estado.value.puedeDeshacer)
    }

    @Test
    fun `deshacer sin nada respondido no rompe el estado`() {
        vm.deshacer()

        assertEquals(0, vm.estado.value.indice)
    }

    @Test
    fun `al responder todos los equipos la ronda queda terminada con sus conteos`() {
        recorrerCompleta()

        val estado = vm.estado.value
        assertTrue(estado.terminada)
        assertEquals(1, estado.conformes)
        assertEquals(listOf("lpr"), estado.observados.map { it.id })
    }

    @Test
    fun `una ronda terminada no acepta mas respuestas`() {
        recorrerCompleta()

        vm.responder("pos", ResultadoRonda.CONFORME)

        assertEquals(2, vm.estado.value.resultados.size)
    }

    @Test
    fun `reiniciar deja la ronda en cero conservando los equipos`() {
        recorrerCompleta()

        vm.reiniciar()

        assertEquals(0, vm.estado.value.indice)
        assertTrue(vm.estado.value.resultados.isEmpty())
        assertEquals(equipos, vm.estado.value.equipos)
    }

    @Test
    fun `una ronda incompleta no se manda al microservicio`() = runTest {
        vm.responder("barrera-in", ResultadoRonda.CONFORME)

        vm.guardar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        coVerify(exactly = 0) { repo.guardarRonda(any(), any(), any()) }
    }

    @Test
    fun `una ronda completa se manda con todos sus resultados`() = runTest {
        coEvery { repo.guardarRonda(any(), any(), any()) } returns Resultado.Exito(7L)
        recorrerCompleta()

        vm.guardar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        coVerify {
            repo.guardarRonda(
                "plaza-italia",
                "Camila Rojas",
                mapOf("barrera-in" to ResultadoRonda.CONFORME, "lpr" to ResultadoRonda.OBSERVADO)
            )
        }
        assertTrue(vm.estado.value.guardada)
        assertNull(vm.estado.value.errorGuardado)
    }

    @Test
    fun `si el microservicio no recibe la ronda no se da por guardada`() = runTest {
        coEvery { repo.guardarRonda(any(), any(), any()) } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        recorrerCompleta()

        vm.guardar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        assertFalse(vm.estado.value.guardada)
        assertEquals(Resultado.Motivo.SIN_CONEXION.mensaje, vm.estado.value.errorGuardado)
    }

    @Test
    fun `no se guarda dos veces la misma ronda`() = runTest {
        coEvery { repo.guardarRonda(any(), any(), any()) } returns Resultado.Exito(7L)
        recorrerCompleta()
        vm.guardar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        vm.guardar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.guardarRonda(any(), any(), any()) }
    }

    @Test
    fun `mientras se guarda el estado queda marcado como guardando`() = runTest {
        coEvery { repo.guardarRonda(any(), any(), any()) } coAnswers {
            delay(1_000)
            Resultado.Exito(7L)
        }
        recorrerCompleta()

        vm.guardar("plaza-italia", "Camila Rojas")
        advanceTimeBy(500)

        assertTrue(vm.estado.value.guardando)
        assertFalse(vm.estado.value.guardada)

        advanceUntilIdle()
        assertTrue(vm.estado.value.guardada)
    }

    @Test
    fun `el progreso avanza proporcionalmente a los equipos revisados`() {
        assertEquals(0f, vm.estado.value.progreso, 0.001f)

        vm.responder("barrera-in", ResultadoRonda.CONFORME)

        assertEquals(0.5f, vm.estado.value.progreso, 0.001f)
    }

    @Test
    fun `una ronda sin equipos visibles no se considera terminada`() {
        val vacia = RondaViewModel(repo, emptyList())

        assertFalse(vacia.estado.value.terminada)
        assertEquals(0f, vacia.estado.value.progreso, 0.001f)
    }

    @Test
    fun `el error de guardado se puede descartar`() = runTest {
        coEvery { repo.guardarRonda(any(), any(), any()) } returns
            Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        recorrerCompleta()
        vm.guardar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        vm.errorMostrado()

        assertNull(vm.estado.value.errorGuardado)
    }
}
