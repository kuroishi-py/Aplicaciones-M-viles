package cl.duoc.sabaterreno.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * La traducción de excepciones de red a [Resultado] es la pieza que evita que
 * la app se caiga por una antena. Se prueba sin servidor: basta con lanzar la
 * excepción que lanzaría Retrofit.
 */
class ResultadoTest {

    private fun errorHttp(codigo: Int): HttpException = HttpException(
        Response.error<Any>(codigo, "".toResponseBody("application/json".toMediaType()))
    )

    @Test
    fun `una llamada que responde bien devuelve exito con su valor`() = runTest {
        val resultado = llamar { "SAU-2026-0001" }

        assertTrue(resultado.exitoso)
        assertEquals("SAU-2026-0001", resultado.valorONull())
        assertNull(resultado.mensajeDeError())
    }

    @Test
    fun `quedarse sin red se reporta como sin conexion`() = runTest {
        val resultado = llamar<String> { throw IOException("Unable to resolve host") }

        assertFalse(resultado.exitoso)
        assertEquals(Resultado.Motivo.SIN_CONEXION, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `un timeout tambien es falta de conexion, no un error desconocido`() = runTest {
        val resultado = llamar<String> { throw SocketTimeoutException("timeout") }

        assertEquals(Resultado.Motivo.SIN_CONEXION, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `un 404 se traduce a no encontrado`() = runTest {
        val resultado = llamar<String> { throw errorHttp(404) }

        assertEquals(Resultado.Motivo.NO_ENCONTRADO, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `un 409 se traduce a conflicto`() = runTest {
        val resultado = llamar<String> { throw errorHttp(409) }

        assertEquals(Resultado.Motivo.CONFLICTO, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `un 422 se traduce a datos invalidos`() = runTest {
        val resultado = llamar<String> { throw errorHttp(422) }

        assertEquals(Resultado.Motivo.DATOS_INVALIDOS, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `un 500 se traduce a error del servicio`() = runTest {
        val resultado = llamar<String> { throw errorHttp(500) }

        assertEquals(Resultado.Motivo.ERROR_DEL_SERVICIO, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `un codigo que no esperamos no rompe la app`() = runTest {
        val resultado = llamar<String> { throw errorHttp(418) }

        assertEquals(Resultado.Motivo.DESCONOCIDO, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `cualquier otra excepcion se reporta como desconocida con su mensaje`() = runTest {
        val resultado = llamar<String> { throw IllegalStateException("json roto") }

        val fallo = resultado as Resultado.Fallo
        assertEquals(Resultado.Motivo.DESCONOCIDO, fallo.motivo)
        assertEquals("json roto", fallo.detalle)
    }

    @Test
    fun `el fallo entrega un mensaje legible cuando no trae detalle`() {
        val fallo = Resultado.Fallo(Resultado.Motivo.SIN_CONEXION)

        assertEquals(Resultado.Motivo.SIN_CONEXION.mensaje, fallo.mensajeDeError())
    }
}
