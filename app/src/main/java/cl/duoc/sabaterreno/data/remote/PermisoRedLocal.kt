package cl.duoc.sabaterreno.data.remote

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * El permiso que Android pide para hablar con la red local.
 *
 * Hasta Android 15, `INTERNET` servía para todo. Android 16 separó las dos
 * cosas —la *protección de red local*—: salir a internet sigue siendo libre,
 * pero hablar con un equipo de la misma red que el teléfono exige
 * `ACCESS_LOCAL_NETWORK`, que es un permiso peligroso y por lo tanto se pide
 * en caliente, como el de la cámara.
 *
 * Para esta aplicación el cambio no es menor: los microservicios viven en la
 * red local, así que sin este permiso no hay nada que descubrir ni con quién
 * sincronizar. Sin él, la tarjeta del clima se llena —esa API está en
 * internet— y el resto de la pantalla se queda en «Sin conexión», que es
 * justo el síntoma que confunde.
 *
 * El nombre se escribe a mano en vez de usar la constante de `Manifest` para
 * que el código siga compilando contra SDK anteriores al 36, donde esa
 * constante todavía no existe.
 */
object PermisoRedLocal {

    const val NOMBRE = "android.permission.ACCESS_LOCAL_NETWORK"

    /** Android 16. Antes de esta versión el permiso no existe y sobra pedirlo. */
    const val PRIMERA_VERSION_QUE_LO_EXIGE = 36

    /** Si la versión de Android que corre debajo exige el permiso. */
    fun loExige(version: Int = Build.VERSION.SDK_INT) = version >= PRIMERA_VERSION_QUE_LO_EXIGE

    /**
     * Si la app puede hablar con la red local ahora mismo.
     *
     * En un Android anterior al 16 es siempre cierto: ahí no hay nada que
     * conceder.
     */
    fun concedido(context: Context): Boolean =
        !loExige() ||
            context.checkSelfPermission(NOMBRE) == PackageManager.PERMISSION_GRANTED
}
