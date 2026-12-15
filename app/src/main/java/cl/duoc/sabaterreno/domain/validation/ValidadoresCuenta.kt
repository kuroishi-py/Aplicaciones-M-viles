package cl.duoc.sabaterreno.domain.validation

/**
 * Reglas de los formularios de cuenta: alta, recuperación de contraseña y
 * perfil.
 *
 * Viven aquí, fuera de Compose, por el mismo motivo que el resto de los
 * validadores: la pantalla sólo pinta lo que estos objetos deciden, y así las
 * reglas se prueban en la JVM sin levantar un teléfono.
 */

/** Largo mínimo de una contraseña, compartido por los tres formularios. */
const val LARGO_MINIMO_CLAVE = 6

/** Largo mínimo del nombre visible. */
private const val LARGO_MINIMO_NOMBRE = 3

private fun errorRut(rut: String) = when {
    rut.isBlank() -> ErrorCampo(Campo.RUT, "Ingresa tu RUT.")
    !Rut.esValido(rut) -> ErrorCampo(Campo.RUT, "El RUT no es válido. Revisa el dígito verificador.")
    else -> null
}

private fun errorNombre(nombre: String) = when {
    nombre.isBlank() -> ErrorCampo(Campo.NOMBRE, "Ingresa tu nombre.")
    nombre.trim().length < LARGO_MINIMO_NOMBRE ->
        ErrorCampo(Campo.NOMBRE, "El nombre tiene al menos $LARGO_MINIMO_NOMBRE letras.")
    else -> null
}

private fun errorClave(clave: String, campo: Campo = Campo.CLAVE) = when {
    clave.isBlank() -> ErrorCampo(campo, "Ingresa una contraseña.")
    clave.length < LARGO_MINIMO_CLAVE ->
        ErrorCampo(campo, "La contraseña tiene al menos $LARGO_MINIMO_CLAVE caracteres.")
    else -> null
}

/**
 * Las dos contraseñas tienen que coincidir.
 *
 * Sólo se reclama cuando la segunda ya tiene algo escrito: marcar en rojo un
 * campo que la persona todavía no empieza a llenar es ruido, no ayuda.
 */
private fun errorConfirmacion(clave: String, confirmacion: String) = when {
    confirmacion.isBlank() -> ErrorCampo(Campo.CONFIRMACION, "Repite la contraseña.")
    confirmacion != clave -> ErrorCampo(Campo.CONFIRMACION, "Las contraseñas no coinciden.")
    else -> null
}

private fun errorRespuesta(respuesta: String) =
    if (respuesta.isBlank()) ErrorCampo(Campo.RESPUESTA, "Responde la pregunta de seguridad.")
    else null

/** Alta de una cuenta nueva. */
object RegistroValidator {

    fun validar(
        rut: String,
        nombre: String,
        clave: String,
        confirmacion: String,
        respuesta: String
    ) = ResultadoValidacion.de(
        errorRut(rut),
        errorNombre(nombre),
        errorClave(clave),
        errorConfirmacion(clave, confirmacion),
        errorRespuesta(respuesta)
    )
}

/**
 * Recuperación de contraseña.
 *
 * Se valida en dos pasos porque la pantalla tiene dos: primero se busca la
 * cuenta por su RUT, y sólo entonces se muestra su pregunta de seguridad.
 */
object RecuperacionValidator {

    /** Paso 1: sólo el RUT, para poder buscar la pregunta. */
    fun validarRut(rut: String) = ResultadoValidacion.de(errorRut(rut))

    /** Paso 2: la respuesta y la contraseña nueva. */
    fun validarCambio(respuesta: String, nueva: String, confirmacion: String) =
        ResultadoValidacion.de(
            errorRespuesta(respuesta),
            errorClave(nueva),
            errorConfirmacion(nueva, confirmacion)
        )
}

/** Modificación del perfil: el nombre visible. */
object PerfilValidator {

    fun validarNombre(nombre: String) = ResultadoValidacion.de(errorNombre(nombre))

    /**
     * Cambio de contraseña desde el perfil.
     *
     * Exige la actual aunque la sesión ya esté abierta: un teléfono prestado o
     * desbloqueado no debería alcanzar para cambiarle la clave a alguien.
     */
    fun validarCambioDeClave(actual: String, nueva: String, confirmacion: String) =
        ResultadoValidacion.de(
            if (actual.isBlank()) ErrorCampo(Campo.CLAVE_ACTUAL, "Ingresa tu contraseña actual.") else null,
            errorClave(nueva),
            errorConfirmacion(nueva, confirmacion),
            if (nueva.isNotBlank() && nueva == actual) {
                ErrorCampo(Campo.CLAVE, "La contraseña nueva tiene que ser distinta de la actual.")
            } else {
                null
            }
        )
}
