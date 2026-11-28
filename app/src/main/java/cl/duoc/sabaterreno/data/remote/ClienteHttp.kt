package cl.duoc.sabaterreno.data.remote

import cl.duoc.sabaterreno.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Construcción de los clientes HTTP.
 *
 * Hay un Retrofit por servicio porque cada uno tiene su propia URL base, pero
 * todos comparten el mismo OkHttpClient: así se reutiliza el pool de
 * conexiones y los tiempos de espera son uniformes.
 *
 * Las URL no están escritas aquí: vienen de BuildConfig, que las toma de
 * `app/build.gradle.kts`. Cambiar de entorno es pasar `-PsabaHost=...` al
 * compilar, no editar código.
 */
object ClienteHttp {

    /**
     * `ignoreUnknownKeys` es deliberado: si mañana el microservicio agrega un
     * campo, la app no se rompe. `explicitNulls = false` evita enviar nulos
     * innecesarios en los PUT parciales.
     */
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
    }

    private val registro = HttpLoggingInterceptor().apply {
        // Sólo en depuración: en release no se registran cuerpos de peticiones.
        level = if (BuildConfig.DEBUG) {
            HttpLoggingInterceptor.Level.BODY
        } else {
            HttpLoggingInterceptor.Level.NONE
        }
    }

    private val cliente: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(registro)
            // Tiempos cortos: en terreno es mejor avisar «sin conexión» rápido
            // que dejar al operador mirando un spinner.
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun retrofit(urlBase: String): Retrofit = Retrofit.Builder()
        .baseUrl(urlBase)
        .client(cliente)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    /** Microservicio propio de incidencias. */
    val incidencias: ApiIncidencias by lazy {
        retrofit(BuildConfig.URL_INCIDENCIAS).create(ApiIncidencias::class.java)
    }

    /** Microservicio propio de operaciones. */
    val operaciones: ApiOperaciones by lazy {
        retrofit(BuildConfig.URL_OPERACIONES).create(ApiOperaciones::class.java)
    }

    /** API externa de clima (Open-Meteo). */
    val clima: ApiClima by lazy {
        retrofit(BuildConfig.URL_CLIMA).create(ApiClima::class.java)
    }
}
