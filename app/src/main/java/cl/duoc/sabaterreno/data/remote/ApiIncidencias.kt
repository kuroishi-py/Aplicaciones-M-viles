package cl.duoc.sabaterreno.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Contrato del microservicio propio de incidencias (FastAPI, puerto 8001).
 *
 * Es una interfaz y no una clase: Retrofit genera la implementación a partir de
 * las anotaciones, y en las pruebas se reemplaza por un doble sin levantar
 * ningún servidor.
 */
interface ApiIncidencias {

    @GET("salud")
    suspend fun salud(): SaludDto

    @GET("api/v1/tickets")
    suspend fun tickets(
        @Query("parking_id") parkingId: String? = null,
        @Query("solo_abiertos") soloAbiertos: Boolean? = null
    ): List<TicketDto>

    @GET("api/v1/tickets/{id}")
    suspend fun ticket(@Path("id") id: String): TicketDto

    @POST("api/v1/tickets")
    suspend fun crearTicket(@Body cuerpo: TicketCrearDto): TicketDto

    @PUT("api/v1/tickets/{id}")
    suspend fun actualizarTicket(
        @Path("id") id: String,
        @Body cuerpo: TicketActualizarDto
    ): TicketDto

    @PATCH("api/v1/tickets/{id}/intervencion")
    suspend fun registrarIntervencion(
        @Path("id") id: String,
        @Body cuerpo: AutorDto
    ): TicketDto

    /** Intervención con diagnóstico y acción (la que registra el proveedor). */
    @PATCH("api/v1/tickets/{id}/intervencion")
    suspend fun registrarIntervencionDetallada(
        @Path("id") id: String,
        @Body cuerpo: IntervencionDto
    ): TicketDto

    @PATCH("api/v1/tickets/{id}/asignacion")
    suspend fun asignarTicket(
        @Path("id") id: String,
        @Body cuerpo: AsignacionDto
    ): TicketDto

    @PATCH("api/v1/tickets/{id}/escalamiento")
    suspend fun escalarTicket(
        @Path("id") id: String,
        @Body cuerpo: EscalamientoDto
    ): TicketDto

    @PATCH("api/v1/tickets/{id}/cierre")
    suspend fun cerrarTicket(
        @Path("id") id: String,
        @Body cuerpo: CierreDto
    ): TicketDto

    @POST("api/v1/tickets/{id}/eventos")
    suspend fun agregarNota(
        @Path("id") id: String,
        @Body cuerpo: NotaDto
    ): EventoDto

    @DELETE("api/v1/tickets/{id}")
    suspend fun eliminarTicket(@Path("id") id: String)

    @GET("api/v1/parkings/{id}/semaforo")
    suspend fun semaforo(@Path("id") parkingId: String): SemaforoDto
}

/* --------------------------------------------------------------------------
 * DTO: lo que viaja por la red.
 *
 * Están separados de los modelos de dominio a propósito. El servicio nombra
 * sus campos en snake_case y puede agregar o quitar campos; el dominio de la
 * app no tiene por qué cambiar con él. @SerialName hace esa traducción.
 * -------------------------------------------------------------------------- */

@Serializable
data class SaludDto(
    val servicio: String,
    val version: String,
    val estado: String,
    @SerialName("base_datos") val baseDatos: String
)

@Serializable
data class EventoDto(
    val id: Long,
    @SerialName("ticket_id") val ticketId: String,
    val instante: String,
    val autor: String,
    val detalle: String
)

@Serializable
data class TicketDto(
    val id: String,
    @SerialName("parking_id") val parkingId: String,
    @SerialName("equipo_id") val equipoId: String,
    val falla: String,
    val severidad: String,
    val estado: String,
    val autor: String,
    val observacion: String,
    val creado: String,
    val cerrado: String? = null,
    @SerialName("foto_uri") val fotoUri: String? = null,
    val eventos: List<EventoDto> = emptyList(),
    @SerialName("asignado_a") val asignadoA: String? = null
)

@Serializable
data class TicketCrearDto(
    @SerialName("parking_id") val parkingId: String,
    @SerialName("equipo_id") val equipoId: String,
    val falla: String,
    val severidad: String,
    val autor: String,
    val observacion: String = "",
    @SerialName("foto_uri") val fotoUri: String? = null
)

@Serializable
data class TicketActualizarDto(
    val falla: String? = null,
    val severidad: String? = null,
    val observacion: String? = null,
    @SerialName("foto_uri") val fotoUri: String? = null
)

@Serializable
data class AutorDto(val autor: String)

@Serializable
data class IntervencionDto(
    val autor: String,
    val diagnostico: String? = null,
    val accion: String? = null,
    @SerialName("requiere_visita") val requiereVisita: Boolean = false
)

@Serializable
data class AsignacionDto(
    @SerialName("asignado_a") val asignadoA: String,
    val autor: String
)

@Serializable
data class EscalamientoDto(val autor: String, val motivo: String = "")

@Serializable
data class CierreDto(val resolucion: String, val autor: String)

@Serializable
data class NotaDto(val nota: String, val autor: String)

@Serializable
data class SemaforoDto(
    @SerialName("parking_id") val parkingId: String,
    val severidad: String,
    @SerialName("tickets_abiertos") val ticketsAbiertos: Int,
    @SerialName("equipos_afectados") val equiposAfectados: List<String> = emptyList()
)
