package cl.duoc.sabaterreno.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Contrato del microservicio propio de operaciones (FastAPI, puerto 8002).
 *
 * Es dueño de la red de parkings, de las rondas de turno y de la pauta de
 * mantención semanal. Entrega además las coordenadas de cada parking, que la
 * app usa para preguntarle el clima a la API externa.
 */
interface ApiOperaciones {

    @GET("salud")
    suspend fun salud(): SaludDto

    @GET("api/v1/parkings")
    suspend fun parkings(): List<ParkingDto>

    @GET("api/v1/equipos")
    suspend fun equipos(): List<EquipoDto>

    @GET("api/v1/pauta")
    suspend fun itemsPauta(): List<ItemPautaDto>

    @GET("api/v1/rondas")
    suspend fun rondas(@Query("parking_id") parkingId: String): List<RondaDto>

    @POST("api/v1/rondas")
    suspend fun crearRonda(@Body cuerpo: RondaCrearDto): RondaDto

    @DELETE("api/v1/rondas/{id}")
    suspend fun eliminarRonda(@Path("id") id: Long)

    @GET("api/v1/mantenciones")
    suspend fun mantenciones(@Query("parking_id") parkingId: String): List<MantencionDto>

    @POST("api/v1/mantenciones")
    suspend fun guardarMantencion(@Body cuerpo: MantencionCrearDto): MantencionDto

    @PUT("api/v1/mantenciones/{id}")
    suspend fun actualizarMantencion(
        @Path("id") id: Long,
        @Body cuerpo: MantencionActualizarDto
    ): MantencionDto

    @DELETE("api/v1/mantenciones/{id}")
    suspend fun eliminarMantencion(@Path("id") id: Long)

    /** Mantenciones programadas y eventos. Sin filtro trae los de toda la red. */
    @GET("api/v1/agenda")
    suspend fun agenda(@Query("parking_id") parkingId: String? = null): List<AgendaDto>

    @POST("api/v1/agenda")
    suspend fun crearAgenda(@Body cuerpo: AgendaCrearDto): AgendaDto

    @PUT("api/v1/agenda/{id}")
    suspend fun actualizarAgenda(
        @Path("id") id: Long,
        @Body cuerpo: AgendaActualizarDto
    ): AgendaDto

    @DELETE("api/v1/agenda/{id}")
    suspend fun eliminarAgenda(@Path("id") id: Long)

    @GET("api/v1/parkings/{id}/cumplimiento")
    suspend fun cumplimiento(@Path("id") parkingId: String): CumplimientoDto
}

/* -------------------------------------------------------------------------- */

@Serializable
data class ParkingDto(
    val id: String,
    val nombre: String,
    val comuna: String,
    val latitud: Double,
    val longitud: Double,
    val activo: Boolean = true
)

@Serializable
data class EquipoDto(
    val id: String,
    val nombre: String,
    val tipo: String
)

@Serializable
data class ItemPautaDto(
    val id: String,
    val etiqueta: String,
    val titulo: String
)

@Serializable
data class RondaDto(
    val id: Long,
    @SerialName("parking_id") val parkingId: String,
    val autor: String,
    val instante: String,
    val resultados: Map<String, String> = emptyMap(),
    val conformes: Int = 0,
    val observados: Int = 0
)

@Serializable
data class RondaCrearDto(
    @SerialName("parking_id") val parkingId: String,
    val autor: String,
    val resultados: Map<String, String>
)

@Serializable
data class MantencionDto(
    val id: Long,
    @SerialName("parking_id") val parkingId: String,
    val semana: String,
    @SerialName("etiqueta_semana") val etiquetaSemana: String,
    val autor: String,
    val instante: String,
    val respuestas: Map<String, String> = emptyMap(),
    val observacion: String = "",
    @SerialName("foto_uri") val fotoUri: String? = null,
    @SerialName("firmada_con_biometria") val firmadaConBiometria: Boolean = false,
    val observados: Int = 0
)

@Serializable
data class MantencionCrearDto(
    @SerialName("parking_id") val parkingId: String,
    val semana: String,
    @SerialName("etiqueta_semana") val etiquetaSemana: String,
    val autor: String,
    val respuestas: Map<String, String>,
    val observacion: String = "",
    @SerialName("foto_uri") val fotoUri: String? = null,
    @SerialName("firmada_con_biometria") val firmadaConBiometria: Boolean = false
)

@Serializable
data class MantencionActualizarDto(
    val observacion: String? = null,
    @SerialName("foto_uri") val fotoUri: String? = null,
    val respuestas: Map<String, String>? = null
)

@Serializable
data class CumplimientoDto(
    @SerialName("parking_id") val parkingId: String,
    @SerialName("semanas_registradas") val semanasRegistradas: Int,
    @SerialName("ultima_semana") val ultimaSemana: String? = null,
    @SerialName("items_observados") val itemsObservados: Int,
    @SerialName("al_dia") val alDia: Boolean
)

/* ------------------------------- Agenda ----------------------------------- */

@Serializable
data class ItemChecklistDto(val texto: String, val hecho: Boolean = false)

@Serializable
data class AgendaDto(
    val id: Long,
    @SerialName("parking_id") val parkingId: String,
    val tipo: String,
    val titulo: String,
    val detalle: String = "",
    val inicio: String,
    @SerialName("duracion_min") val duracionMin: Int = 30,
    val responsable: String = "",
    val repeticion: String = "NUNCA",
    val impacto: String = "",
    val completada: Boolean = false,
    val checklist: List<ItemChecklistDto> = emptyList(),
    @SerialName("creado_por") val creadoPor: String = ""
)

@Serializable
data class AgendaCrearDto(
    @SerialName("parking_id") val parkingId: String,
    val tipo: String,
    val titulo: String,
    val detalle: String = "",
    val inicio: String,
    @SerialName("duracion_min") val duracionMin: Int = 30,
    val responsable: String = "Operador de turno",
    val repeticion: String = "NUNCA",
    val impacto: String = "",
    val checklist: List<ItemChecklistDto> = emptyList(),
    @SerialName("creado_por") val creadoPor: String = ""
)

@Serializable
data class AgendaActualizarDto(
    val completada: Boolean? = null,
    val checklist: List<ItemChecklistDto>? = null
)
