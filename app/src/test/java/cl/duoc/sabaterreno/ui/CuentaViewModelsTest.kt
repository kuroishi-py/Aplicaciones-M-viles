package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.Usuario
import cl.duoc.sabaterreno.ui.pantallas.PerfilViewModel
import cl.duoc.sabaterreno.ui.pantallas.RecuperarViewModel
import cl.duoc.sabaterreno.ui.pantallas.RegistroViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Alta de cuenta, recuperación de contraseña y perfil.
 *
 * Lo que se prueba es la coreografía: que no se llame al repositorio con un
 * formulario inválido, que un fallo del repositorio se cuente como tal, y que
 * un cambio de perfil llegue a la sesión abierta.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CuentaViewModelsTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private val repo: SabaRepository = mockk(relaxed = true)

    private val rut = "15.420.895-K"
    private val rutNormalizado = "15420895K"

    private val camila = Usuario(
        rut = rutNormalizado,
        nombre = "Camila Rojas",
        rol = Rol.OPERADOR,
        parkings = listOf("plaza-italia")
    )

    /* ------------------------- Alta de cuenta ------------------------- */

    private fun registro(): RegistroViewModel {
        every { repo.preguntaPorDefecto } returns "¿Pregunta?"
        return RegistroViewModel(repo)
    }

    private fun RegistroViewModel.llenarBien() {
        cambiarRut(rut)
        cambiarNombre("Camila Rojas")
        cambiarClave("terreno2026")
        cambiarConfirmacion("terreno2026")
        cambiarRespuesta("plaza italia")
    }

    @Test
    fun `un formulario incompleto no llega al repositorio`() = runTest {
        val vm = registro()
        vm.cambiarRut(rut) // falta todo lo demás

        vm.crearCuenta()
        advanceUntilIdle()

        coVerify(exactly = 0) { repo.registrar(any(), any(), any(), any(), any()) }
        assertTrue("debe empezar a mostrar los errores", vm.estado.value.mostrarErrores)
    }

    @Test
    fun `el alta manda el RUT normalizado, sin puntos ni guion`() = runTest {
        // La tabla usa el RUT como llave: si entra con puntos, la cuenta
        // quedaría duplicada respecto de la que creó la semilla.
        coEvery { repo.registrar(any(), any(), any(), any(), any()) } returns true
        val vm = registro()
        vm.llenarBien()

        vm.crearCuenta()
        advanceUntilIdle()

        coVerify { repo.registrar(rutNormalizado, "Camila Rojas", "terreno2026", any(), "plaza italia") }
        assertTrue(vm.estado.value.creada)
    }

    @Test
    fun `un RUT ya registrado se explica en vez de fallar en silencio`() = runTest {
        coEvery { repo.registrar(any(), any(), any(), any(), any()) } returns false
        val vm = registro()
        vm.llenarBien()

        vm.crearCuenta()
        advanceUntilIdle()

        assertFalse(vm.estado.value.creada)
        assertNotNull(vm.estado.value.error)
        assertFalse(vm.estado.value.guardando)
    }

    /* ---------------------- Recuperación de clave ---------------------- */

    @Test
    fun `sin cuenta con ese RUT no se pasa al segundo paso`() = runTest {
        coEvery { repo.preguntaDe(any()) } returns null
        val vm = RecuperarViewModel(repo)
        vm.cambiarRut(rut)

        vm.buscarCuenta()
        advanceUntilIdle()

        assertNull("no debe mostrar pregunta", vm.estado.value.pregunta)
        assertNotNull(vm.estado.value.error)
    }

    @Test
    fun `encontrada la cuenta se muestra su pregunta`() = runTest {
        coEvery { repo.preguntaDe(rutNormalizado) } returns "¿Tu primer turno?"
        val vm = RecuperarViewModel(repo)
        vm.cambiarRut(rut)

        vm.buscarCuenta()
        advanceUntilIdle()

        assertEquals("¿Tu primer turno?", vm.estado.value.pregunta)
        assertNull(vm.estado.value.error)
    }

    @Test
    fun `una respuesta equivocada no cambia la contrasena`() = runTest {
        coEvery { repo.preguntaDe(any()) } returns "¿Tu primer turno?"
        coEvery { repo.restablecerClave(any(), any(), any()) } returns false
        val vm = RecuperarViewModel(repo)
        vm.cambiarRut(rut)
        vm.buscarCuenta()
        advanceUntilIdle()
        vm.cambiarRespuesta("otra cosa")
        vm.cambiarNueva("nueva2026")
        vm.cambiarConfirmacion("nueva2026")

        vm.restablecer()
        advanceUntilIdle()

        assertFalse(vm.estado.value.restablecida)
        assertNotNull(vm.estado.value.error)
    }

    @Test
    fun `con la respuesta correcta la contrasena queda cambiada`() = runTest {
        coEvery { repo.preguntaDe(any()) } returns "¿Tu primer turno?"
        coEvery { repo.restablecerClave(any(), any(), any()) } returns true
        val vm = RecuperarViewModel(repo)
        vm.cambiarRut(rut)
        vm.buscarCuenta()
        advanceUntilIdle()
        vm.cambiarRespuesta("plaza italia")
        vm.cambiarNueva("nueva2026")
        vm.cambiarConfirmacion("nueva2026")

        vm.restablecer()
        advanceUntilIdle()

        assertTrue(vm.estado.value.restablecida)
        coVerify { repo.restablecerClave(rutNormalizado, "plaza italia", "nueva2026") }
    }

    /* ---------------------------- Perfil ------------------------------ */

    @Test
    fun `cambiar el nombre avisa a la sesion abierta`() = runTest {
        // Si no, la barra superior seguiría mostrando el nombre viejo.
        val renombrada = camila.copy(nombre = "Camila Rojas Díaz")
        coEvery { repo.actualizarNombre(any(), any()) } returns renombrada
        var avisado: Usuario? = null
        val vm = PerfilViewModel(repo, camila) { avisado = it }

        vm.cambiarNombre("Camila Rojas Díaz")
        vm.guardarNombre()
        advanceUntilIdle()

        assertEquals(renombrada, avisado)
        assertNotNull(vm.estado.value.aviso)
    }

    @Test
    fun `la contrasena actual equivocada no deja cambiarla`() = runTest {
        coEvery { repo.cambiarClave(any(), any(), any()) } returns false
        val vm = PerfilViewModel(repo, camila) {}
        vm.cambiarClaveActual("loquesea")
        vm.cambiarNueva("nueva2026")
        vm.cambiarConfirmacion("nueva2026")

        vm.guardarClave()
        advanceUntilIdle()

        assertNotNull(vm.estado.value.error)
        // Los campos no se limpian: la persona corrige y reintenta.
        assertEquals("nueva2026", vm.estado.value.nueva)
    }

    @Test
    fun `un cambio de contrasena correcto limpia el formulario`() = runTest {
        coEvery { repo.cambiarClave(any(), any(), any()) } returns true
        val vm = PerfilViewModel(repo, camila) {}
        vm.cambiarClaveActual("terreno2026")
        vm.cambiarNueva("nueva2026")
        vm.cambiarConfirmacion("nueva2026")

        vm.guardarClave()
        advanceUntilIdle()

        assertEquals("", vm.estado.value.nueva)
        assertEquals("", vm.estado.value.claveActual)
        assertNotNull(vm.estado.value.aviso)
    }

    @Test
    fun `no se intenta cambiar la contrasena con el formulario a medias`() = runTest {
        val vm = PerfilViewModel(repo, camila) {}
        vm.cambiarNueva("nueva2026") // sin la actual ni la confirmación

        vm.guardarClave()
        advanceUntilIdle()

        coVerify(exactly = 0) { repo.cambiarClave(any(), any(), any()) }
    }
}
