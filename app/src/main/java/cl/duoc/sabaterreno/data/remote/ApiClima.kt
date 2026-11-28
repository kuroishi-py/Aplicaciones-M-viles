package cl.duoc.sabaterreno.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * API **externa**: Open-Meteo (https://open-meteo.com).
 *
 * ¿Por qué el clima en una app de estacionamientos? Porque las barreras, las
 * cámaras LPR y la señalética de los accesos están a la intemperie: con lluvia
 * la lectura de patentes falla más y la ronda de turno al aire libre cambia de
 * prioridad. El dato se muestra como contexto para el operador de turno.
 *
 * Es pública y sin clave de acceso, así que no hay credenciales que proteger en
 * la app. **No escribe nada**: sólo alimenta la interfaz. Los datos propios
 * siguen viniendo de los microservicios y de Room; si Open-Meteo no responde,
 * la pantalla simplemente no muestra la tarjeta de clima.
 */
interface ApiClima {

    @GET("v1/forecast")
    suspend fun actual(
        @Query("latitude") latitud: Double,
        @Query("longitude") longitud: Double,
        @Query("current") campos: String = CAMPOS,
        @Query("timezone") zona: String = "auto"
    ): RespuestaClimaDto

    companion object {
        const val CAMPOS = "temperature_2m,precipitation,weather_code,wind_speed_10m"
    }
}

@Serializable
data class RespuestaClimaDto(
    val latitude: Double,
    val longitude: Double,
    val timezone: String? = null,
    val current: ClimaActualDto? = null,
    @SerialName("current_units") val unidades: UnidadesClimaDto? = null
)

@Serializable
data class ClimaActualDto(
    val time: String,
    @SerialName("temperature_2m") val temperatura: Double? = null,
    @SerialName("precipitation") val precipitacion: Double? = null,
    @SerialName("weather_code") val codigoClima: Int? = null,
    @SerialName("wind_speed_10m") val viento: Double? = null
)

@Serializable
data class UnidadesClimaDto(
    @SerialName("temperature_2m") val temperatura: String? = null,
    @SerialName("wind_speed_10m") val viento: String? = null
)
