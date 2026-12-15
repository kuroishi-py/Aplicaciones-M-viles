package cl.duoc.sabaterreno.data.local

import cl.duoc.sabaterreno.domain.model.Rol
import java.security.MessageDigest

/**
 * Datos iniciales del caso práctico. Son ficticios.
 *
 * Las contraseñas se guardan como hash SHA-256 con sal fija: para un prototipo
 * académico basta y evita dejar credenciales en texto plano en el dispositivo.
 * En producción correspondería un esquema con sal por usuario (bcrypt/argon2)
 * y validación contra el servidor, no local.
 */
object Semilla {

    private const val SAL = "saba-terreno-2026"

    /** La que se le ofrece a quien crea una cuenta y la que arrastran los perfiles de ejemplo. */
    const val PREGUNTA_POR_DEFECTO = "¿En qué estacionamiento hiciste tu primer turno?"

    /** Hash de la respuesta «saba», la de los perfiles de ejemplo. */
    const val RESPUESTA_DEMO_HASH =
        "8916201d9c88244f9f151280758239ab30f3aac3377690dbf84253447273d24b"

    fun hash(clave: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest((SAL + clave).toByteArray())
            .joinToString("") { "%02x".format(it) }

    /**
     * Red de parkings con sus coordenadas. Es la copia local de arranque: en
     * cuanto el microservicio de operaciones responde, esta lista se reemplaza
     * por la suya, que es la fuente de verdad.
     */
    val parkings = listOf(
        ParkingEntity("plaza-italia", "Parking Plaza Italia", "Santiago", -33.4372, -70.6344),
        ParkingEntity("bellavista", "Parking Bellavista", "Providencia", -33.4330, -70.6350),
        ParkingEntity("apumanque", "Parking Apumanque", "Las Condes", -33.4083, -70.5744),
        ParkingEntity("vina-centro", "Parking Viña Centro", "Viña del Mar", -33.0245, -71.5518),
        ParkingEntity("concepcion", "Parking Concepción Centro", "Concepción", -36.8270, -73.0498),
        ParkingEntity("antofagasta", "Parking Antofagasta Centro", "Antofagasta", -23.6509, -70.3975)
    )

    /** RUT válidos según módulo 11, para que pasen la validación real de la app. */
    val usuarios = listOf(
        UsuarioEntity(
            rut = "15420895K",
            claveHash = hash("terreno2026"),
            nombre = "Camila Rojas",
            rol = Rol.OPERADOR,
            parkings = listOf("plaza-italia", "bellavista", "apumanque"),
            preguntaSeguridad = PREGUNTA_POR_DEFECTO,
            respuestaHash = RESPUESTA_DEMO_HASH
        ),
        UsuarioEntity(
            rut = "102345770",
            claveHash = hash("tisaba2026"),
            nombre = "Diego Fuentes",
            rol = Rol.IT,
            parkings = emptyList(),
            preguntaSeguridad = PREGUNTA_POR_DEFECTO,
            respuestaHash = RESPUESTA_DEMO_HASH
        ),
        UsuarioEntity(
            rut = "987654325",
            claveHash = hash("gestion2026"),
            nombre = "Marcela Ibáñez",
            rol = Rol.GERENCIA,
            parkings = emptyList(),
            preguntaSeguridad = PREGUNTA_POR_DEFECTO,
            respuestaHash = RESPUESTA_DEMO_HASH
        ),
        UsuarioEntity(
            rut = "134567899",
            claveHash = hash("soporte2026"),
            nombre = "Andrés Soto",
            rol = Rol.PROVEEDOR,
            parkings = listOf("plaza-italia", "apumanque", "vina-centro"),
            preguntaSeguridad = PREGUNTA_POR_DEFECTO,
            respuestaHash = RESPUESTA_DEMO_HASH
        )
    )

    /*
     * Los tickets, las rondas y las pautas de mantención ya no se siembran en
     * el teléfono: son datos del sistema y los sirven los microservicios. La
     * app los recibe en la primera sincronización y los guarda en su caché.
     *
     * Aquí sólo queda lo que la app necesita para abrir sin red: los usuarios
     * —el login es local, para poder entrar en un subterráneo— y la red de
     * parkings, que de todos modos se reemplaza en cuanto el servicio de
     * operaciones responde.
     */
}
