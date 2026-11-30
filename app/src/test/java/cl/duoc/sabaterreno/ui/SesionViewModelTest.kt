package cl.duoc.sabaterreno.ui

import cl.duoc.sabaterreno.apoyo.ReglaDispatcherPrincipal
import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.data.local.SesionGuardada
import cl.duoc.sabaterreno.data.local.SesionStore
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import cl.duoc.sabaterreno.domain.model.Usuario
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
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
 * Sesión: quién entró, en qué parking trabaja y qué equipos puede ver.
 *
 * Aquí se prueba además que la dotación de equipos venga del microservicio
 * —con respaldo local si no responde— y que la sesión recordada se rearme
 * leyendo al usuario de nuevo, para que un cambio de rol se note de inmediato.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SesionViewModelTest {

    @get:Rule
    val dispatcherPrincipal = ReglaDispatcherPrincipal()

    private val parkings = listOf(
        Parking("plaza-italia", "Parking Plaza Italia", "Santiago", -33.4372, -70.6344),
        Parking("apumanque", "Parking Apumanque", "Las Condes", -33.4083, -70.5744)
    )

    private val operadora = Usuario(
        rut = "15420895K",
        nombre = "Camila Rojas",
        rol = Rol.OPERADOR,
        parkings = listOf("plaza-italia", "apumanque")
    )

    private val proveedor = Usuario(
        rut = "134567899",
        nombre = "Andrés Soto",
        rol = Rol.PROVEEDOR,
        parkings = listOf("plaza-italia")
    )

    private lateinit var repo: SabaRepository
    private lateinit var store: SesionStore

    @Before
    fun preparar() {
        repo = mockk(relaxed = true)
        store = mockk(relaxed = true)

        coEvery { repo.sembrarSiHaceFalta() } just Runs
        coEvery { repo.catalogoEquipos() } returns Catalogo.equipos
        coEvery { repo.sincronizarParkings() } returns Resultado.Exito(2)
        coEvery { repo.sincronizarTickets() } returns Resultado.Exito(4)
        every { repo.parkingsDe(any()) } returns flowOf(parkings)
        every { store.sesion } returns flowOf(null)
    }

    private fun crearVm() = SesionViewModel(repo, store)

    @Test
    fun `sin sesion recordada se deja de restaurar y no hay usuario`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        assertFalse(vm.estado.value.restaurando)
        assertNull(vm.estado.value.usuario)
    }

    @Test
    fun `la dotacion de equipos se pide al microservicio al arrancar`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        assertEquals(Catalogo.equipos, vm.estado.value.equipos)
        coVerify(exactly = 1) { repo.catalogoEquipos() }
    }

    @Test
    fun `al arrancar se bajan los datos del sistema desde los microservicios`() = runTest {
        crearVm()
        advanceUntilIdle()

        coVerify(exactly = 1) { repo.sincronizarParkings() }
        coVerify(exactly = 1) { repo.sincronizarTickets() }
    }

    @Test
    fun `iniciar sesion recuerda el rut y carga sus parkings`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        vm.iniciarSesion(operadora)
        advanceUntilIdle()

        assertEquals(operadora, vm.estado.value.usuario)
        assertEquals(2, vm.estado.value.parkingsDisponibles.size)
        coVerify { store.recordarUsuario("15420895K") }
    }

    @Test
    fun `una sesion recordada se rearma leyendo al usuario de nuevo`() = runTest {
        every { store.sesion } returns flowOf(SesionGuardada("15420895K", "apumanque"))
        coEvery { repo.usuarioPorRut("15420895K") } returns operadora

        val vm = crearVm()
        advanceUntilIdle()

        assertEquals(operadora, vm.estado.value.usuario)
        assertEquals("apumanque", vm.estado.value.parking?.id)
        assertFalse(vm.estado.value.restaurando)
    }

    @Test
    fun `si el parking recordado dejo de estar asignado se vuelve a preguntar`() = runTest {
        every { store.sesion } returns flowOf(SesionGuardada("15420895K", "vina-centro"))
        coEvery { repo.usuarioPorRut("15420895K") } returns operadora

        val vm = crearVm()
        advanceUntilIdle()

        assertEquals(operadora, vm.estado.value.usuario)
        assertNull(vm.estado.value.parking)
    }

    @Test
    fun `si el usuario recordado ya no existe se muestra el login`() = runTest {
        every { store.sesion } returns flowOf(SesionGuardada("15420895K", "apumanque"))
        coEvery { repo.usuarioPorRut(any()) } returns null

        val vm = crearVm()
        advanceUntilIdle()

        assertNull(vm.estado.value.usuario)
        assertFalse(vm.estado.value.restaurando)
    }

    @Test
    fun `elegir el parking lo recuerda`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.iniciarSesion(operadora)
        advanceUntilIdle()

        vm.elegirParking(parkings.first())
        advanceUntilIdle()

        assertEquals("plaza-italia", vm.estado.value.parking?.id)
        coVerify { store.recordarParking("plaza-italia") }
    }

    @Test
    fun `cambiar de parking lo olvida y vuelve al selector`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.iniciarSesion(operadora)
        vm.elegirParking(parkings.first())
        advanceUntilIdle()

        vm.cambiarParking()
        advanceUntilIdle()

        assertNull(vm.estado.value.parking)
        coVerify { store.olvidarParking() }
    }

    @Test
    fun `cerrar sesion limpia todo el estado y lo olvidado`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.iniciarSesion(operadora)
        vm.elegirParking(parkings.first())
        advanceUntilIdle()

        vm.cerrarSesion()
        advanceUntilIdle()

        assertNull(vm.estado.value.usuario)
        assertNull(vm.estado.value.parking)
        assertFalse(vm.estado.value.restaurando)
        coVerify { store.olvidar() }
    }

    @Test
    fun `cerrar sesion conserva la dotacion de equipos para el siguiente usuario`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()
        vm.iniciarSesion(operadora)
        advanceUntilIdle()

        vm.cerrarSesion()
        advanceUntilIdle()
        vm.iniciarSesion(operadora)
        advanceUntilIdle()

        assertEquals(Catalogo.equipos, vm.estado.value.equipos)
        assertEquals(Catalogo.equipos.size, vm.estado.value.equiposVisibles.size)
    }

    @Test
    fun `antes de que responda el servicio ya hay equipos locales`() = runTest {
        // El catálogo del servidor tarda: se simula con una respuesta que nunca llega.
        coEvery { repo.catalogoEquipos() } coAnswers { kotlinx.coroutines.awaitCancellation() }

        val vm = crearVm()
        vm.iniciarSesion(operadora)

        assertEquals(Catalogo.equipos.size, vm.estado.value.equiposVisibles.size)
    }

    @Test
    fun `un proveedor externo no ve los cajeros porque manejan dinero`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        vm.iniciarSesion(proveedor)
        advanceUntilIdle()

        val tipos = vm.estado.value.equiposVisibles.map { it.tipo }
        assertFalse(tipos.contains(TipoEquipo.CAJERO))
        assertTrue(tipos.contains(TipoEquipo.BARRERA))
    }

    @Test
    fun `una operadora de terreno ve todos los equipos`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        vm.iniciarSesion(operadora)
        advanceUntilIdle()

        assertEquals(Catalogo.equipos.size, vm.estado.value.equiposVisibles.size)
    }

    @Test
    fun `sin usuario no hay equipos visibles ni capacidades`() = runTest {
        val vm = crearVm()
        advanceUntilIdle()

        assertTrue(vm.estado.value.equiposVisibles.isEmpty())
        assertNull(vm.estado.value.capacidades)
    }
}
