package cl.duoc.sabaterreno.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ajustesDataStore by preferencesDataStore(name = "ajustes")

/**
 * Ajustes del equipo, separados de la sesión de la persona.
 *
 * Hoy guarda una sola cosa: la dirección del servidor que alguien escribió a
 * mano. Va aparte de [SesionStore] a propósito, porque no pertenece a quien
 * inició sesión sino al teléfono: si cambia de operador, el servidor sigue
 * siendo el mismo, y al cerrar sesión no hay que olvidarlo.
 */
class AjustesStore(private val context: Context) {

    private object Claves {
        val HOST_SERVIDOR = stringPreferencesKey("host_servidor")
    }

    /** Null cuando nadie ha escrito una dirección: ahí manda el descubrimiento. */
    val hostManual: Flow<String?> = context.ajustesDataStore.data.map { prefs ->
        prefs[Claves.HOST_SERVIDOR]?.takeIf { it.isNotBlank() }
    }

    suspend fun guardarHost(host: String) {
        context.ajustesDataStore.edit { prefs ->
            prefs[Claves.HOST_SERVIDOR] = host.trim()
        }
    }

    /** Vuelve al descubrimiento automático. */
    suspend fun olvidarHost() {
        context.ajustesDataStore.edit { prefs -> prefs.remove(Claves.HOST_SERVIDOR) }
    }
}
