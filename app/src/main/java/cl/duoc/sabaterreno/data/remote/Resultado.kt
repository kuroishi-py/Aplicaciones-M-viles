package cl.duoc.sabaterreno.data.remote

import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

/**
 * Resultado de una llamada a la red.
 *
 * Se devuelve un resultado en vez de lanzar la excepción porque una app de
 * terreno trabaja en subterráneos: quedarse sin señal es un caso esperado del
 * negocio, no un error de programación. Así el ViewModel está obligado a
 * decidir qué mostrar y la app nunca se cae por una antena.
 */
sealed interface Resultado<out T> {

    data class Exito<out T>(val valor: T) : Resultado<T>

    data class Fallo(val motivo: Motivo, val detalle: String? = null) : Resultado<Nothing>

    /** Motivo del fallo, ya traducido a algo que la interfaz puede explicar. */
    enum class Motivo(val mensaje: String) {
        SIN_CONEXION("Sin conexión con el servicio. Revisa la red o si los microservicios están arriba."),
        NO_ENCONTRADO("El servicio no encontró ese registro."),
        CONFLICTO("La operación choca con el estado actual del registro."),
        DATOS_INVALIDOS("El servicio rechazó los datos enviados."),
        ERROR_DEL_SERVICIO("El servicio respondió con un error."),
        DESCONOCIDO("No se pudo completar la operación.")
    }

    val exitoso: Boolean get() = this is Exito

    /** Valor si salió bien, o null si falló. Útil para refrescos silenciosos. */
    fun valorONull(): T? = (this as? Exito)?.valor

    fun mensajeDeError(): String? = (this as? Fallo)?.let { it.detalle ?: it.motivo.mensaje }
}

/**
 * Ejecuta una llamada a la red y traduce las excepciones a [Resultado].
 *
 * [CancellationException] se vuelve a lanzar a propósito: cuando el usuario
 * sale de la pantalla la corrutina se cancela, y eso no es un fallo que haya
 * que mostrarle.
 */
suspend fun <T> llamar(bloque: suspend () -> T): Resultado<T> =
    try {
        Resultado.Exito(bloque())
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        // Sin red, DNS caído, servicio apagado, timeout.
        Resultado.Fallo(Resultado.Motivo.SIN_CONEXION, e.message?.let { "Sin conexión: $it" })
    } catch (e: HttpException) {
        val motivo = when (e.code()) {
            404 -> Resultado.Motivo.NO_ENCONTRADO
            409 -> Resultado.Motivo.CONFLICTO
            400, 422 -> Resultado.Motivo.DATOS_INVALIDOS
            in 500..599 -> Resultado.Motivo.ERROR_DEL_SERVICIO
            else -> Resultado.Motivo.DESCONOCIDO
        }
        Resultado.Fallo(motivo, "HTTP ${e.code()}: ${motivo.mensaje}")
    } catch (e: Exception) {
        Resultado.Fallo(Resultado.Motivo.DESCONOCIDO, e.message)
    }
