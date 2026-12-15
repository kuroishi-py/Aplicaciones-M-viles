package cl.duoc.sabaterreno.data.repo

import cl.duoc.sabaterreno.data.local.SabaDatabase
import cl.duoc.sabaterreno.data.local.Semilla
import cl.duoc.sabaterreno.data.local.UsuarioDao
import cl.duoc.sabaterreno.data.local.UsuarioEntity
import cl.duoc.sabaterreno.data.remote.ApiClima
import cl.duoc.sabaterreno.data.remote.ApiIncidencias
import cl.duoc.sabaterreno.data.remote.ApiOperaciones
import cl.duoc.sabaterreno.domain.model.Rol
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Alta de cuenta, recuperación de contraseña y cambios de perfil, en el
 * repositorio.
 *
 * Es la capa donde se decide qué se guarda, y aquí lo que importa es que
 * **ni la contraseña ni la respuesta de seguridad toquen la base en claro**.
 * Eso no se ve desde el ViewModel, que sólo recibe un true o un false.
 *
 * El DAO se reemplaza por un doble: Room genera su implementación al
 * compilar, así que probarla aquí mediría código generado, no el nuestro.
 */
class CuentaRepositorioTest {

    private lateinit var usuarios: UsuarioDao
    private lateinit var db: SabaDatabase
    private lateinit var repo: SabaRepository

    private val rut = "15420895K"
    private val clave = "terreno2026"
    private val respuesta = "Plaza Italia"

    private fun cuenta(
        claveHash: String = Semilla.hash(clave),
        respuestaHash: String = Semilla.hash("plaza italia")
    ) = UsuarioEntity(
        rut = rut,
        claveHash = claveHash,
        nombre = "Camila Rojas",
        rol = Rol.OPERADOR,
        parkings = listOf("plaza-italia"),
        preguntaSeguridad = "¿Pregunta?",
        respuestaHash = respuestaHash
    )

    @Before
    fun preparar() {
        usuarios = mockk(relaxed = true)
        db = mockk { every { usuarios() } returns this@CuentaRepositorioTest.usuarios }
        repo = SabaRepository(db, mockk<ApiIncidencias>(), mockk<ApiOperaciones>(), mockk<ApiClima>())
    }

    /* --------------------------- Alta de cuenta --------------------------- */

    @Test
    fun `el alta no guarda ni la clave ni la respuesta en claro`() = runTest {
        coEvery { usuarios.porRut(rut) } returns null
        val guardado = slot<UsuarioEntity>()
        coEvery { usuarios.insertarUno(capture(guardado)) } returns Unit

        repo.registrar(rut, "Camila Rojas", clave, "¿Pregunta?", respuesta)

        assertNotEquals("la clave viajó en claro", clave, guardado.captured.claveHash)
        assertNotEquals("la respuesta viajó en claro", respuesta, guardado.captured.respuestaHash)
        assertEquals(Semilla.hash(clave), guardado.captured.claveHash)
    }

    @Test
    fun `la cuenta nueva nace como operador y sin estacionamientos`() = runTest {
        coEvery { usuarios.porRut(rut) } returns null
        val guardado = slot<UsuarioEntity>()
        coEvery { usuarios.insertarUno(capture(guardado)) } returns Unit

        repo.registrar(rut, "  Camila Rojas  ", clave, "¿Pregunta?", respuesta)

        assertEquals(Rol.OPERADOR, guardado.captured.rol)
        assertTrue("no se asigna a sí misma dónde trabaja", guardado.captured.parkings.isEmpty())
        assertEquals("el nombre se recorta", "Camila Rojas", guardado.captured.nombre)
    }

    @Test
    fun `un RUT ya tomado no sobrescribe la cuenta existente`() = runTest {
        coEvery { usuarios.porRut(rut) } returns cuenta()

        val creada = repo.registrar(rut, "Otra Persona", "otraclave", "¿Pregunta?", respuesta)

        assertFalse(creada)
        coVerify(exactly = 0) { usuarios.insertarUno(any()) }
    }

    /* ----------------------- Recuperar la contraseña ---------------------- */

    @Test
    fun `la respuesta vale sin importar mayusculas ni espacios`() = runTest {
        // Nadie recuerda si escribió «Plaza Italia» o « plaza italia ».
        coEvery { usuarios.porRut(rut) } returns cuenta()
        val guardado = slot<UsuarioEntity>()
        coEvery { usuarios.actualizar(capture(guardado)) } returns Unit

        val ok = repo.restablecerClave(rut, "  PLAZA ITALIA  ", "nueva2026")

        assertTrue(ok)
        assertEquals(Semilla.hash("nueva2026"), guardado.captured.claveHash)
    }

    @Test
    fun `una respuesta distinta no cambia nada`() = runTest {
        coEvery { usuarios.porRut(rut) } returns cuenta()

        val ok = repo.restablecerClave(rut, "otra cosa", "nueva2026")

        assertFalse(ok)
        coVerify(exactly = 0) { usuarios.actualizar(any()) }
    }

    @Test
    fun `no se puede recuperar la clave de una cuenta que no existe`() = runTest {
        coEvery { usuarios.porRut(rut) } returns null

        assertFalse(repo.restablecerClave(rut, respuesta, "nueva2026"))
        assertNull(repo.preguntaDe(rut))
    }

    /* ------------------------------ Perfil -------------------------------- */

    @Test
    fun `cambiar la clave exige la actual`() = runTest {
        // Un teléfono prestado o desbloqueado no debería alcanzar.
        coEvery { usuarios.porRut(rut) } returns cuenta()

        val ok = repo.cambiarClave(rut, "la-que-no-es", "nueva2026")

        assertFalse(ok)
        coVerify(exactly = 0) { usuarios.actualizar(any()) }
    }

    @Test
    fun `con la clave actual correcta se guarda la nueva, hasheada`() = runTest {
        coEvery { usuarios.porRut(rut) } returns cuenta()
        val guardado = slot<UsuarioEntity>()
        coEvery { usuarios.actualizar(capture(guardado)) } returns Unit

        val ok = repo.cambiarClave(rut, clave, "nueva2026")

        assertTrue(ok)
        assertEquals(Semilla.hash("nueva2026"), guardado.captured.claveHash)
        assertNotEquals("nueva2026", guardado.captured.claveHash)
    }

    @Test
    fun `el nombre nuevo se recorta y se devuelve ya actualizado`() = runTest {
        coEvery { usuarios.porRut(rut) } returns cuenta()
        coEvery { usuarios.actualizar(any()) } returns Unit

        val actualizado = repo.actualizarNombre(rut, "  Camila Rojas Díaz  ")

        assertEquals("Camila Rojas Díaz", actualizado?.nombre)
    }

    @Test
    fun `el perfil de una cuenta inexistente no se toca`() = runTest {
        coEvery { usuarios.porRut(rut) } returns null

        assertNull(repo.actualizarNombre(rut, "Quien Sea"))
        coVerify(exactly = 0) { usuarios.actualizar(any()) }
    }
}
