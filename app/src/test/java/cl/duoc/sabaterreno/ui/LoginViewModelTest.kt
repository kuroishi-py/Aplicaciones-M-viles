package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.Usuario
import cl.duoc.sabaterreno.domain.validation.Campo
import cl.duoc.sabaterreno.ui.pantallas.LoginViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Login.
 *
 * La autenticación es local a propósito: un operador tiene que poder entrar en
 * el subterráneo del parking, donde no hay señal. Lo que se prueba aquí es la
 * orquestación —validar, formatear el RUT, distinguir credenciales malas de
 * campos incompletos— y no el algoritmo del dígito verificador, que tiene sus
 * propias pruebas en el dominio.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private val operadora = Usuario(
        rut = "15420895K",
        nombre = "Camila Rojas",
        rol = Rol.OPERADOR,
        parkings = listOf("plaza-italia")
    )

    private lateinit var repo: SabaRepository
    private lateinit var vm: LoginViewModel

    @Before
    fun preparar() {
        repo = mockk()
        vm = LoginViewModel(repo)
    }

    @Test
    fun `el formulario parte vacio y sin errores a la vista`() {
        assertEquals("", vm.estado.value.rut)
        assertNull(vm.estado.value.errorDe(Campo.RUT))
    }

    @Test
    fun `los errores no se muestran mientras la persona escribe`() {
        vm.cambiarRut("12")

        assertTrue(!vm.estado.value.validacion.valido)
        assertNull(vm.estado.value.errorDe(Campo.RUT))
    }

    @Test
    fun `al intentar entrar con campos invalidos se muestran los errores`() = runTest {
        vm.cambiarRut("12")
        vm.cambiarClave("")

        vm.ingresar()
        advanceUntilIdle()

        assertTrue(vm.estado.value.mostrarErrores)
        assertNotNull(vm.estado.value.errorDe(Campo.RUT))
        coVerify(exactly = 0) { repo.autenticar(any(), any()) }
    }

    @Test
    fun `un rut valido se formatea al salir del campo`() {
        vm.cambiarRut("15420895k")

        vm.formatearRut()

        assertEquals("15.420.895-K", vm.estado.value.rut)
    }

    @Test
    fun `un rut invalido no se formatea`() {
        vm.cambiarRut("15420895")

        vm.formatearRut()

        assertEquals("15420895", vm.estado.value.rut)
    }

    @Test
    fun `credenciales correctas entregan el usuario autenticado`() = runTest {
        coEvery { repo.autenticar("15420895K", "terreno2026") } returns operadora
        vm.cambiarRut("15.420.895-K")
        vm.cambiarClave("terreno2026")

        vm.ingresar()
        advanceUntilIdle()

        assertEquals(operadora, vm.estado.value.usuarioAutenticado)
        assertNull(vm.estado.value.errorCredenciales)
    }

    @Test
    fun `el rut se normaliza antes de consultar al repositorio`() = runTest {
        coEvery { repo.autenticar(any(), any()) } returns operadora
        vm.cambiarRut("15.420.895-k")
        vm.cambiarClave("terreno2026")

        vm.ingresar()
        advanceUntilIdle()

        coVerify { repo.autenticar("15420895K", "terreno2026") }
    }

    @Test
    fun `credenciales incorrectas dan un mensaje y no un usuario`() = runTest {
        coEvery { repo.autenticar(any(), any()) } returns null
        vm.cambiarRut("15.420.895-K")
        vm.cambiarClave("otra-clave")

        vm.ingresar()
        advanceUntilIdle()

        assertNull(vm.estado.value.usuarioAutenticado)
        assertEquals("RUT o contraseña incorrectos.", vm.estado.value.errorCredenciales)
    }

    @Test
    fun `al corregir un campo se borra el error de credenciales`() = runTest {
        coEvery { repo.autenticar(any(), any()) } returns null
        vm.cambiarRut("15.420.895-K")
        vm.cambiarClave("mala")
        vm.ingresar()
        advanceUntilIdle()

        vm.cambiarClave("terreno2026")

        assertNull(vm.estado.value.errorCredenciales)
    }

    @Test
    fun `el perfil de prueba rellena los campos sin mostrar errores`() {
        vm.usarPerfilDemo("15.420.895-K", "terreno2026")

        assertEquals("15.420.895-K", vm.estado.value.rut)
        assertTrue(vm.estado.value.validacion.valido)
        assertTrue(!vm.estado.value.mostrarErrores)
    }

    @Test
    fun `al entregar la sesion el formulario se limpia para no reentrar solo`() = runTest {
        coEvery { repo.autenticar(any(), any()) } returns operadora
        vm.cambiarRut("15.420.895-K")
        vm.cambiarClave("terreno2026")
        vm.ingresar()
        advanceUntilIdle()

        vm.sesionEntregada()

        assertNull(vm.estado.value.usuarioAutenticado)
        assertEquals("", vm.estado.value.rut)
        assertEquals("", vm.estado.value.clave)
    }

    @Test
    fun `mientras autentica el estado queda cargando`() = runTest {
        coEvery { repo.autenticar(any(), any()) } coAnswers {
            delay(1_000)
            operadora
        }
        vm.cambiarRut("15.420.895-K")
        vm.cambiarClave("terreno2026")

        vm.ingresar()
        advanceTimeBy(500)

        assertTrue(vm.estado.value.cargando)

        advanceUntilIdle()
        assertTrue(!vm.estado.value.cargando)
        assertNotNull(vm.estado.value.usuarioAutenticado)
    }
}
