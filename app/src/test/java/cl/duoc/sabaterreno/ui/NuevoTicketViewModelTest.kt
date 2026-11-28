package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.validation.Campo
import cl.duoc.sabaterreno.ui.pantallas.NuevoTicketViewModel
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
 * Formulario de reporte de incidencia.
 *
 * Qué se prueba: que el ViewModel **orqueste** bien —valide antes de enviar,
 * exponga el estado de envío, y distinga entre que el microservicio aceptó el
 * reporte o lo rechazó—. Las reglas de validación en sí se prueban aparte, en
 * el dominio.
 *
 * Qué se simula: el repositorio completo. Es la frontera del ViewModel; con un
 * doble se puede forzar que el servicio responda bien, que esté caído o que
 * rechace los datos, sin levantar el backend.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NuevoTicketViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private lateinit var repo: SabaRepository
    private lateinit var vm: NuevoTicketViewModel

    @Before
    fun preparar() {
        repo = mockk()
        vm = NuevoTicketViewModel(repo)
    }

    /** Rellena el formulario con datos que pasan la validación. */
    private fun completarFormularioValido() {
        vm.elegirEquipo("cajero2")
        vm.elegirFalla("Atasco de billetes / Sin vuelto")
        vm.elegirSeveridad(Severidad.DEGRADADO)
        vm.cambiarObservacion("El cajero se traga los billetes de cinco mil desde las 10:15.")
    }

    @Test
    fun `el formulario parte vacio y sin mostrar errores`() {
        val estado = vm.estado.value

        assertNull(estado.equipoId)
        assertFalse(estado.mostrarErrores)
        assertNull(estado.errorEnvio)
    }

    @Test
    fun `cambiar de equipo descarta la falla elegida antes`() {
        vm.elegirEquipo("cajero2")
        vm.elegirFalla("Atasco de billetes / Sin vuelto")

        vm.elegirEquipo("lpr")

        assertEquals("lpr", vm.estado.value.equipoId)
        assertNull(vm.estado.value.falla)
    }

    @Test
    fun `las fallas disponibles corresponden al tipo del equipo elegido`() {
        vm.elegirEquipo("lpr")

        val fallas = vm.estado.value.fallasDisponibles

        assertTrue(fallas.any { it.contains("patentes") })
    }

    @Test
    fun `una severidad fuera de servicio exige evidencia fotografica`() {
        vm.elegirSeveridad(Severidad.FUERA_DE_SERVICIO)

        assertTrue(vm.estado.value.exigeEvidencia)
    }

    @Test
    fun `enviar un formulario incompleto no llama al microservicio`() = runTest {
        vm.enviar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        assertTrue(vm.estado.value.mostrarErrores)
        assertNotNull(vm.estado.value.errorDe(Campo.EQUIPO))
        coVerify(exactly = 0) {
            repo.crearTicket(any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `un reporte valido se manda al microservicio y guarda el id que devolvio`() = runTest {
        coEvery {
            repo.crearTicket(any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Exito("SAU-2026-0415")
        completarFormularioValido()

        vm.enviar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        assertEquals("SAU-2026-0415", vm.estado.value.ticketCreado)
        assertFalse(vm.estado.value.enviando)
        assertNull(vm.estado.value.errorEnvio)
    }

    @Test
    fun `el reporte viaja con el parking, el autor y la observacion sin espacios sobrantes`() = runTest {
        coEvery {
            repo.crearTicket(any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Exito("SAU-2026-0415")
        vm.elegirEquipo("cajero2")
        vm.elegirFalla("Atasco de billetes / Sin vuelto")
        vm.elegirSeveridad(Severidad.DEGRADADO)
        vm.cambiarObservacion("   El cajero se traga los billetes desde las 10:15.   ")

        vm.enviar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        coVerify {
            repo.crearTicket(
                parkingId = "plaza-italia",
                equipoId = "cajero2",
                falla = "Atasco de billetes / Sin vuelto",
                severidad = Severidad.DEGRADADO,
                observacion = "El cajero se traga los billetes desde las 10:15.",
                fotoUri = null,
                autor = "Camila Rojas"
            )
        }
    }

    @Test
    fun `mientras se envia el estado queda marcado como enviando`() = runTest {
        // Se simula una llamada que tarda, para poder observar el estado
        // intermedio que ve la pantalla mientras el servicio responde.
        coEvery {
            repo.crearTicket(any(), any(), any(), any(), any(), any(), any())
        } coAnswers {
            delay(1_000)
            Resultado.Exito("SAU-2026-0415")
        }
        completarFormularioValido()

        vm.enviar("plaza-italia", "Camila Rojas")
        advanceTimeBy(500)

        assertTrue(vm.estado.value.enviando)
        assertNull(vm.estado.value.ticketCreado)

        advanceUntilIdle()
        assertFalse(vm.estado.value.enviando)
        assertEquals("SAU-2026-0415", vm.estado.value.ticketCreado)
    }

    @Test
    fun `si el microservicio esta caido se informa y no se da el ticket por creado`() = runTest {
        coEvery {
            repo.crearTicket(any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        completarFormularioValido()

        vm.enviar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        assertNull(vm.estado.value.ticketCreado)
        assertFalse(vm.estado.value.enviando)
        assertEquals(Resultado.Motivo.SIN_CONEXION.mensaje, vm.estado.value.errorEnvio)
    }

    @Test
    fun `si el microservicio rechaza los datos se muestra su motivo`() = runTest {
        coEvery {
            repo.crearTicket(any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Fallo(Resultado.Motivo.DATOS_INVALIDOS, "HTTP 422: datos inválidos")
        completarFormularioValido()

        vm.enviar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        assertEquals("HTTP 422: datos inválidos", vm.estado.value.errorEnvio)
    }

    @Test
    fun `descartar el error permite reintentar el envio`() = runTest {
        coEvery {
            repo.crearTicket(any(), any(), any(), any(), any(), any(), any())
        } returns Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)
        completarFormularioValido()
        vm.enviar("plaza-italia", "Camila Rojas")
        advanceUntilIdle()

        vm.errorMostrado()

        assertNull(vm.estado.value.errorEnvio)
        // El formulario sigue completo: no hay que escribirlo de nuevo.
        assertEquals("cajero2", vm.estado.value.equipoId)
    }

    @Test
    fun `la foto tomada queda disponible y borra el aviso de camara`() {
        vm.avisoCamara("Sin permiso de cámara.")

        vm.fotoTomada("/data/evidencias/foto.jpg")

        assertEquals("/data/evidencias/foto.jpg", vm.estado.value.fotoRuta)
        assertNull(vm.estado.value.avisoCamara)
    }

    @Test
    fun `quitar la foto vuelve a invalidar un reporte fuera de servicio`() {
        vm.elegirEquipo("barrera-out")
        vm.elegirFalla("Brazo no sube")
        vm.elegirSeveridad(Severidad.FUERA_DE_SERVICIO)
        vm.cambiarObservacion("La barrera de salida quedó abierta y se cobra manual.")
        vm.fotoTomada("/data/evidencias/foto.jpg")
        assertTrue(vm.estado.value.validacion.valido)

        vm.quitarFoto()

        assertFalse(vm.estado.value.validacion.valido)
    }
}
