package cl.duoc.sabaterreno.data.repo

import cl.duoc.sabaterreno.data.local.Catalogo
import cl.duoc.sabaterreno.data.local.SabaDatabase
import cl.duoc.sabaterreno.data.local.Semilla
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.data.local.UsuarioEntity
import cl.duoc.sabaterreno.data.remote.ApiClima
import cl.duoc.sabaterreno.data.remote.ApiIncidencias
import cl.duoc.sabaterreno.data.remote.AgendaActualizarDto
import cl.duoc.sabaterreno.data.remote.AgendaCrearDto
import cl.duoc.sabaterreno.data.remote.ApiOperaciones
import cl.duoc.sabaterreno.data.remote.AsignacionDto
import cl.duoc.sabaterreno.data.remote.AutorDto
import cl.duoc.sabaterreno.data.remote.CierreDto
import cl.duoc.sabaterreno.data.remote.EscalamientoDto
import cl.duoc.sabaterreno.data.remote.IntervencionDto
import cl.duoc.sabaterreno.data.remote.aDto
import cl.duoc.sabaterreno.data.remote.MantencionCrearDto
import cl.duoc.sabaterreno.data.remote.NotaDto
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.remote.ClienteHttp
import cl.duoc.sabaterreno.data.remote.RondaCrearDto
import cl.duoc.sabaterreno.data.remote.TicketActualizarDto
import cl.duoc.sabaterreno.data.remote.TicketCrearDto
import cl.duoc.sabaterreno.data.remote.TicketDto
import cl.duoc.sabaterreno.data.remote.aDominio
import cl.duoc.sabaterreno.data.remote.aEntidad
import cl.duoc.sabaterreno.data.remote.llamar
import cl.duoc.sabaterreno.domain.model.EntradaAgenda
import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.ItemChecklist
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.domain.model.ItemPauta
import cl.duoc.sabaterreno.domain.model.Mantencion
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.model.ResultadoRonda
import cl.duoc.sabaterreno.domain.model.Ronda
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.Ticket
import cl.duoc.sabaterreno.domain.model.Usuario
import cl.duoc.sabaterreno.domain.rules.Clima
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant

/**
 * Única puerta de entrada a los datos de la aplicación.
 *
 * ## Cómo se reparten las responsabilidades
 *
 * - **Los microservicios propios son la fuente de verdad.** Toda escritura
 *   —crear, actualizar, cerrar, eliminar— se manda primero al servicio. Si el
 *   servicio no la acepta, no se escribe nada en el teléfono: así la app nunca
 *   muestra un dato que el sistema central no tiene.
 * - **Room es la caché de lectura.** Lo que responde el servicio se guarda en
 *   Room y la interfaz observa Room, no la red. De ahí que el listado siga
 *   visible cuando el operador entra a un subterráneo sin señal, y que la
 *   pantalla se refresque sola cuando llega la respuesta.
 * - **El identificador del ticket lo asigna el servicio**, no la app. El SAU
 *   usa ese correlativo por teléfono, y dos operadores sin red generarían el
 *   mismo número. Por eso crear una incidencia sí exige conexión, y se le dice
 *   con claridad a quien la reporta.
 * - **La API externa de clima no toca la base.** Alimenta la interfaz y nada
 *   más; si no responde, la tarjeta de clima simplemente no se muestra.
 *
 * Los ViewModel hablan con esta clase y nunca con Room ni con Retrofit
 * directamente, así que en las pruebas se reemplaza por un doble.
 */
class SabaRepository(
    private val db: SabaDatabase,
    private val apiIncidencias: ApiIncidencias,
    private val apiOperaciones: ApiOperaciones,
    private val apiClima: ApiClima
) {

    // ----------------------------------------------------------------------- //
    // Arranque y autenticación
    // ----------------------------------------------------------------------- //

    /**
     * Carga los datos mínimos para que la app abra incluso antes de hablar con
     * los servicios: usuarios y la red de parkings.
     *
     * La autenticación se resuelve contra Room a propósito. Un operador de
     * terreno tiene que poder entrar a la app en el subterráneo del parking,
     * donde no hay señal; un login que dependa de la red lo deja afuera justo
     * cuando más necesita reportar.
     */
    suspend fun sembrarSiHaceFalta() {
        if (db.usuarios().total() > 0) return
        db.usuarios().insertar(Semilla.usuarios)
        db.parkings().insertar(Semilla.parkings)
    }

    /** Autentica comparando el hash; nunca se guarda la clave en claro. */
    suspend fun autenticar(rutNormalizado: String, clave: String): Usuario? {
        val fila = db.usuarios().porRut(rutNormalizado) ?: return null
        return if (fila.claveHash == Semilla.hash(clave)) fila.aDominio() else null
    }

    /** Usuario por RUT, sin clave: se usa para restaurar una sesión recordada. */
    suspend fun usuarioPorRut(rut: String): Usuario? =
        db.usuarios().porRut(rut)?.aDominio()

    // ----------------------------------------------------------------------- //
    // Cuenta: alta, recuperación y perfil
    // ----------------------------------------------------------------------- //
    //
    // Las tres operan sólo contra Room, igual que el login, y por el mismo
    // motivo: el operador tiene que poder entrar y arreglar su cuenta en un
    // subterráneo sin señal. Un alta que dependa de la red lo deja afuera
    // justo cuando necesita reportar.

    /** La pregunta de seguridad que se ofrece al crear una cuenta. */
    val preguntaPorDefecto: String get() = Semilla.PREGUNTA_POR_DEFECTO

    /** True si nadie ha tomado ese RUT todavía. */
    suspend fun rutDisponible(rut: String): Boolean =
        db.usuarios().porRut(rut) == null

    /**
     * Da de alta una cuenta nueva.
     *
     * Queda siempre con el rol de **operación en terreno**, que es el de menor
     * privilegio: nadie se asigna a sí mismo permisos de supervisión. Cambiar
     * de rol es una decisión de la empresa, no del formulario.
     *
     * Devuelve false si el RUT ya estaba registrado.
     */
    suspend fun registrar(
        rutNormalizado: String,
        nombre: String,
        clave: String,
        pregunta: String,
        respuesta: String
    ): Boolean {
        if (!rutDisponible(rutNormalizado)) return false
        db.usuarios().insertarUno(
            UsuarioEntity(
                rut = rutNormalizado,
                claveHash = Semilla.hash(clave),
                nombre = nombre.trim(),
                rol = Rol.OPERADOR,
                // Sin estacionamientos: una cuenta nueva no se asigna a sí
                // misma dónde trabaja, eso lo decide supervisión. Hasta
                // entonces el selector se lo dice en vez de quedarse vacío.
                parkings = emptyList(),
                preguntaSeguridad = pregunta,
                respuestaHash = Semilla.hash(respuesta.trim().lowercase())
            )
        )
        return true
    }

    /** La pregunta de seguridad de una cuenta, para el flujo de recuperación. */
    suspend fun preguntaDe(rutNormalizado: String): String? =
        db.usuarios().porRut(rutNormalizado)?.preguntaSeguridad

    /**
     * Restablece la contraseña si la respuesta de seguridad coincide.
     *
     * Se compara el hash, nunca el texto, y se normaliza a minúsculas sin
     * espacios: nadie recuerda si escribió «Plaza Italia» o «plaza italia».
     */
    suspend fun restablecerClave(
        rutNormalizado: String,
        respuesta: String,
        nuevaClave: String
    ): Boolean {
        val fila = db.usuarios().porRut(rutNormalizado) ?: return false
        if (fila.respuestaHash != Semilla.hash(respuesta.trim().lowercase())) return false
        db.usuarios().actualizar(fila.copy(claveHash = Semilla.hash(nuevaClave)))
        return true
    }

    /** Cambia el nombre visible de la cuenta. Devuelve el usuario ya actualizado. */
    suspend fun actualizarNombre(rutNormalizado: String, nombre: String): Usuario? {
        val fila = db.usuarios().porRut(rutNormalizado) ?: return null
        val actualizado = fila.copy(nombre = nombre.trim())
        db.usuarios().actualizar(actualizado)
        return actualizado.aDominio()
    }

    /** Cambia la contraseña exigiendo la actual. False si la actual no coincide. */
    suspend fun cambiarClave(rutNormalizado: String, actual: String, nueva: String): Boolean {
        val fila = db.usuarios().porRut(rutNormalizado) ?: return false
        if (fila.claveHash != Semilla.hash(actual)) return false
        db.usuarios().actualizar(fila.copy(claveHash = Semilla.hash(nueva)))
        return true
    }

    // ----------------------------------------------------------------------- //
    // Estado de los servicios
    // ----------------------------------------------------------------------- //

    /** True si ambos microservicios responden su sonda de salud. */
    suspend fun serviciosArriba(): Boolean {
        val uno = llamar { apiIncidencias.salud() }
        val otro = llamar { apiOperaciones.salud() }
        return uno.exitoso && otro.exitoso
    }

    // ----------------------------------------------------------------------- //
    // Parkings (microservicio de operaciones)
    // ----------------------------------------------------------------------- //

    fun parkings(): Flow<List<Parking>> =
        db.parkings().todos().map { lista -> lista.map { it.aDominio() } }

    fun parkingsDe(usuario: Usuario): Flow<List<Parking>> =
        parkings().map { todos ->
            if (usuario.accedeATodos) todos else todos.filter { it.id in usuario.parkings }
        }

    /** Trae la red desde el servicio y deja la caché igual a lo que respondió. */
    suspend fun sincronizarParkings(): Resultado<Int> =
        when (val respuesta = llamar { apiOperaciones.parkings() }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.parkings().reemplazar(respuesta.valor.map { it.aEntidad() })
                Resultado.Exito(respuesta.valor.size)
            }
        }

    // ----------------------------------------------------------------------- //
    // Catálogos (microservicio de operaciones, con respaldo local)
    // ----------------------------------------------------------------------- //

    /**
     * Dotación de equipos. La define operaciones en el servicio, de modo que
     * cambiarla sea desplegar el backend y no publicar una versión nueva en la
     * tienda. Si el servicio no responde se usa la copia local, porque sin
     * lista de equipos no hay ronda ni reporte posible.
     */
    suspend fun catalogoEquipos(): List<Equipo> =
        llamar { apiOperaciones.equipos() }.valorONull()
            ?.map { it.aDominio() }
            ?.takeIf { it.isNotEmpty() }
            ?: Catalogo.equipos

    /** Ítems de la pauta semanal, con el mismo respaldo local. */
    suspend fun catalogoPauta(): List<ItemPauta> =
        llamar { apiOperaciones.itemsPauta() }.valorONull()
            ?.map { it.aDominio() }
            ?.takeIf { it.isNotEmpty() }
            ?: Catalogo.itemsPauta

    /** Copia local de la dotación: se usa donde hace falta sin suspender. */
    fun equipos(): List<Equipo> = Catalogo.equipos

    fun itemsPauta(): List<ItemPauta> = Catalogo.itemsPauta

    // ----------------------------------------------------------------------- //
    // Incidencias (microservicio de incidencias)
    // ----------------------------------------------------------------------- //

    fun tickets(): Flow<List<Ticket>> =
        db.tickets().todos().map { lista -> lista.map { it.aDominio() } }

    fun ticketsDe(parkingId: String): Flow<List<Ticket>> =
        db.tickets().porParking(parkingId).map { lista -> lista.map { it.aDominio() } }

    /** Ticket con su historial, combinando ambos flujos de la caché. */
    fun ticketConHistorial(id: String): Flow<Ticket?> =
        combine(db.tickets().porId(id), db.tickets().eventosDe(id)) { t, eventos ->
            t?.aDominio(eventos.map { it.aDominio() })
        }

    /**
     * Baja todas las incidencias desde el servicio y reemplaza la caché.
     *
     * Se trae la red completa y no sólo el parking actual porque el semáforo
     * del selector de parkings los muestra todos a la vez.
     */
    suspend fun sincronizarTickets(): Resultado<Int> =
        when (val respuesta = llamar { apiIncidencias.tickets() }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                val tickets = respuesta.valor.map { it.aEntidad() }
                val eventos = respuesta.valor.flatMap { dto -> dto.eventos.map { it.aEntidad() } }
                db.tickets().reemplazar(tickets, eventos)
                Resultado.Exito(tickets.size)
            }
        }

    /** Refresca un solo ticket: se usa al abrir su detalle. */
    suspend fun sincronizarTicket(id: String): Resultado<Unit> =
        when (val respuesta = llamar { apiIncidencias.ticket(id) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                guardarEnCache(respuesta.valor)
                Resultado.Exito(Unit)
            }
        }

    /**
     * Crea la incidencia en el servicio y guarda en la caché lo que éste
     * devolvió, con el correlativo y los eventos que él generó.
     */
    suspend fun crearTicket(
        parkingId: String,
        equipoId: String,
        falla: String,
        severidad: Severidad,
        observacion: String,
        fotoUri: String?,
        autor: String
    ): Resultado<String> {
        val cuerpo = TicketCrearDto(
            parkingId = parkingId,
            equipoId = equipoId,
            falla = falla,
            severidad = severidad.name,
            autor = autor,
            observacion = observacion,
            fotoUri = fotoUri
        )
        return when (val respuesta = llamar { apiIncidencias.crearTicket(cuerpo) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                guardarEnCache(respuesta.valor)
                Resultado.Exito(respuesta.valor.id)
            }
        }
    }

    /** Actualiza los datos de la incidencia (la U del CRUD). */
    suspend fun actualizarTicket(
        ticketId: String,
        falla: String? = null,
        severidad: Severidad? = null,
        observacion: String? = null,
        fotoUri: String? = null
    ): Resultado<Unit> {
        val cuerpo = TicketActualizarDto(
            falla = falla,
            severidad = severidad?.name,
            observacion = observacion,
            fotoUri = fotoUri
        )
        return guardarRespuesta { apiIncidencias.actualizarTicket(ticketId, cuerpo) }
    }

    suspend fun registrarIntervencion(ticketId: String, autor: String): Resultado<Unit> =
        guardarRespuesta { apiIncidencias.registrarIntervencion(ticketId, AutorDto(autor)) }

    /**
     * Intervención con lo que se encontró y lo que se hizo. La registra el
     * proveedor: queda en el historial del ticket con su diagnóstico y, si
     * hace falta volver, con la marca de nueva visita.
     */
    suspend fun registrarIntervencionDetallada(
        ticketId: String,
        autor: String,
        diagnostico: String,
        accion: String,
        requiereVisita: Boolean
    ): Resultado<Unit> {
        val cuerpo = IntervencionDto(
            autor = autor,
            diagnostico = diagnostico.trim().ifEmpty { null },
            accion = accion.trim().ifEmpty { null },
            requiereVisita = requiereVisita
        )
        return guardarRespuesta { apiIncidencias.registrarIntervencionDetallada(ticketId, cuerpo) }
    }

    /** Supervisión indica quién debe atender la incidencia. */
    suspend fun asignarTicket(ticketId: String, asignadoA: String, autor: String): Resultado<Unit> =
        guardarRespuesta { apiIncidencias.asignarTicket(ticketId, AsignacionDto(asignadoA, autor)) }

    /** Supervisión escala la incidencia; el servicio deja constancia con el motivo. */
    suspend fun escalarTicket(ticketId: String, autor: String, motivo: String = ""): Resultado<Unit> =
        guardarRespuesta { apiIncidencias.escalarTicket(ticketId, EscalamientoDto(autor, motivo.trim())) }

    suspend fun cerrarTicket(
        ticketId: String,
        resolucion: String,
        autor: String
    ): Resultado<Unit> =
        guardarRespuesta { apiIncidencias.cerrarTicket(ticketId, CierreDto(resolucion, autor)) }

    /**
     * Agrega una nota al historial. El servicio devuelve sólo el evento creado,
     * así que después se vuelve a pedir el ticket completo para que la caché
     * quede con el historial al día.
     */
    suspend fun agregarNota(ticketId: String, nota: String, autor: String): Resultado<Unit> =
        when (val respuesta = llamar { apiIncidencias.agregarNota(ticketId, NotaDto(nota, autor)) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> sincronizarTicket(ticketId)
        }

    /**
     * Elimina la incidencia (la D del CRUD). Se borra primero en el servicio y
     * sólo después en la caché: si el servicio la rechaza, el teléfono sigue
     * mostrando lo que el sistema central tiene.
     */
    suspend fun eliminarTicket(ticketId: String): Resultado<Unit> =
        when (val respuesta = llamar { apiIncidencias.eliminarTicket(ticketId) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.tickets().borrarPorId(ticketId)
                Resultado.Exito(Unit)
            }
        }

    /**
     * Semáforo calculado por el servicio.
     *
     * La app también lo sabe calcular —lo hace para trabajar sin señal— pero
     * este endpoint es el que ve cualquier otro cliente del sistema, así que
     * sirve para contrastar que ambos digan lo mismo.
     */
    suspend fun semaforoRemoto(parkingId: String): Resultado<Severidad> =
        when (val respuesta = llamar { apiIncidencias.semaforo(parkingId) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> Resultado.Exito(
                runCatching { Severidad.valueOf(respuesta.valor.severidad) }
                    .getOrDefault(Severidad.OPERATIVO)
            )
        }

    // ----------------------------------------------------------------------- //
    // Pauta de mantención (microservicio de operaciones)
    // ----------------------------------------------------------------------- //

    fun mantenciones(parkingId: String): Flow<List<Mantencion>> =
        db.mantenciones().porParking(parkingId).map { lista -> lista.map { it.aDominio() } }

    suspend fun sincronizarMantenciones(parkingId: String): Resultado<Int> =
        when (val respuesta = llamar { apiOperaciones.mantenciones(parkingId) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.mantenciones().reemplazarDe(parkingId, respuesta.valor.map { it.aEntidad() })
                Resultado.Exito(respuesta.valor.size)
            }
        }

    suspend fun guardarMantencion(
        parkingId: String,
        semana: String,
        etiquetaSemana: String,
        autor: String,
        respuestas: Map<String, RespuestaPauta>,
        observacion: String,
        fotoUri: String?,
        firmadaConBiometria: Boolean
    ): Resultado<Unit> {
        val cuerpo = MantencionCrearDto(
            parkingId = parkingId,
            semana = semana,
            etiquetaSemana = etiquetaSemana,
            autor = autor,
            respuestas = respuestas.mapValues { it.value.name },
            observacion = observacion,
            fotoUri = fotoUri,
            firmadaConBiometria = firmadaConBiometria
        )
        return when (val respuesta = llamar { apiOperaciones.guardarMantencion(cuerpo) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.mantenciones().insertar(respuesta.valor.aEntidad())
                Resultado.Exito(Unit)
            }
        }
    }

    suspend fun eliminarMantencion(mantencionId: Long): Resultado<Unit> =
        when (val respuesta = llamar { apiOperaciones.eliminarMantencion(mantencionId) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.mantenciones().borrarPorId(mantencionId)
                Resultado.Exito(Unit)
            }
        }

    // ----------------------------------------------------------------------- //
    // Rondas de turno (microservicio de operaciones)
    // ----------------------------------------------------------------------- //

    fun rondas(parkingId: String): Flow<List<Ronda>> =
        db.rondas().porParking(parkingId).map { lista -> lista.map { it.aDominio() } }

    fun ultimaRonda(parkingId: String): Flow<Ronda?> =
        db.rondas().ultima(parkingId).map { it?.aDominio() }

    suspend fun sincronizarRondas(parkingId: String): Resultado<Int> =
        when (val respuesta = llamar { apiOperaciones.rondas(parkingId) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.rondas().reemplazarDe(parkingId, respuesta.valor.map { it.aEntidad() })
                Resultado.Exito(respuesta.valor.size)
            }
        }

    suspend fun guardarRonda(
        parkingId: String,
        autor: String,
        resultados: Map<String, ResultadoRonda>
    ): Resultado<Long> {
        val cuerpo = RondaCrearDto(
            parkingId = parkingId,
            autor = autor,
            resultados = resultados.mapValues { it.value.name }
        )
        return when (val respuesta = llamar { apiOperaciones.crearRonda(cuerpo) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.rondas().insertar(respuesta.valor.aEntidad())
                Resultado.Exito(respuesta.valor.id)
            }
        }
    }

    suspend fun eliminarRonda(rondaId: Long): Resultado<Unit> =
        when (val respuesta = llamar { apiOperaciones.eliminarRonda(rondaId) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.rondas().borrarPorId(rondaId)
                Resultado.Exito(Unit)
            }
        }

    /** Todas las rondas de la red, para el reporte de supervisión. */
    fun todasLasRondas(): Flow<List<Ronda>> =
        db.rondas().todas().map { lista -> lista.map { it.aDominio() } }

    /** Todas las pautas de la red, para el reporte de supervisión. */
    fun todasLasMantenciones(): Flow<List<Mantencion>> =
        db.mantenciones().todas().map { lista -> lista.map { it.aDominio() } }

    // ----------------------------------------------------------------------- //
    // Agenda: mantención programada y eventos (microservicio de operaciones)
    // ----------------------------------------------------------------------- //

    /** Agenda de un parking, desde la caché. */
    fun agenda(parkingId: String): Flow<List<EntradaAgenda>> =
        db.agenda().porParking(parkingId).map { lista -> lista.map { it.aDominio() } }

    /** Agenda de toda la red: la usa supervisión. */
    fun agendaDeRed(): Flow<List<EntradaAgenda>> =
        db.agenda().todas().map { lista -> lista.map { it.aDominio() } }

    /** Una entrada de la agenda: la usa la pantalla de preparación de un evento. */
    fun entradaAgenda(id: Long): Flow<EntradaAgenda?> =
        db.agenda().porId(id).map { it?.aDominio() }

    /** Baja la agenda completa y deja la caché igual a lo que respondió el servicio. */
    suspend fun sincronizarAgenda(): Resultado<Int> =
        when (val respuesta = llamar { apiOperaciones.agenda() }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.agenda().reemplazarTodas(respuesta.valor.map { it.aEntidad() })
                Resultado.Exito(respuesta.valor.size)
            }
        }

    /**
     * Programa una mantención o un evento. Como todo lo que se escribe, va
     * primero al servicio y sólo entra a la caché si éste lo aceptó.
     */
    suspend fun programar(
        parkingId: String,
        tipo: TipoAgenda,
        titulo: String,
        detalle: String,
        inicio: Long,
        duracionMin: Int,
        responsable: String,
        repeticion: Repeticion,
        impacto: String,
        preparacion: List<String>,
        autor: String
    ): Resultado<Long> {
        val cuerpo = AgendaCrearDto(
            parkingId = parkingId,
            tipo = tipo.name,
            titulo = titulo.trim(),
            detalle = detalle.trim(),
            inicio = Instant.ofEpochMilli(inicio).toString(),
            duracionMin = duracionMin,
            responsable = responsable,
            repeticion = repeticion.name,
            impacto = impacto.trim(),
            checklist = preparacion.map { ItemChecklist(it.trim()).aDto() },
            creadoPor = autor
        )
        return when (val respuesta = llamar { apiOperaciones.crearAgenda(cuerpo) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.agenda().insertar(respuesta.valor.aEntidad())
                Resultado.Exito(respuesta.valor.id)
            }
        }
    }

    /** Marca una mantención o un evento como hecho (o lo deshace). */
    suspend fun completarAgenda(id: Long, completada: Boolean): Resultado<Unit> =
        when (val respuesta = llamar {
            apiOperaciones.actualizarAgenda(id, AgendaActualizarDto(completada = completada))
        }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.agenda().insertar(respuesta.valor.aEntidad())
                Resultado.Exito(Unit)
            }
        }

    /** Guarda en el servicio qué ítems de la preparación previa ya están hechos. */
    suspend fun actualizarPreparacion(id: Long, checklist: List<ItemChecklist>): Resultado<Unit> =
        when (val respuesta = llamar {
            apiOperaciones.actualizarAgenda(
                id,
                AgendaActualizarDto(checklist = checklist.map { it.aDto() })
            )
        }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.agenda().insertar(respuesta.valor.aEntidad())
                Resultado.Exito(Unit)
            }
        }

    suspend fun eliminarAgenda(id: Long): Resultado<Unit> =
        when (val respuesta = llamar { apiOperaciones.eliminarAgenda(id) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                db.agenda().borrarPorId(id)
                Resultado.Exito(Unit)
            }
        }

    // ----------------------------------------------------------------------- //
    // API externa: clima del sector
    // ----------------------------------------------------------------------- //

    /**
     * Condiciones del sector del parking, desde Open-Meteo.
     *
     * No se guarda en la base: es información de contexto que caduca en
     * minutos y que no pertenece al sistema. Un parking sin coordenadas
     * cargadas devuelve un fallo en vez de consultar el punto (0, 0).
     */
    suspend fun climaDe(parking: Parking): Resultado<Clima> {
        if (!parking.tieneCoordenadas) {
            return Resultado.Fallo(
                Resultado.Motivo.DATOS_INVALIDOS,
                "El parking aún no tiene coordenadas cargadas."
            )
        }
        return when (val respuesta = llamar { apiClima.actual(parking.latitud, parking.longitud) }) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> respuesta.valor.aDominio()
                ?.let { Resultado.Exito(it) }
                ?: Resultado.Fallo(
                    Resultado.Motivo.ERROR_DEL_SERVICIO,
                    "El servicio de clima respondió sin datos actuales."
                )
        }
    }

    // ----------------------------------------------------------------------- //
    // Ayudas internas
    // ----------------------------------------------------------------------- //

    /** Guarda en Room el ticket y el historial tal como vinieron del servicio. */
    private suspend fun guardarEnCache(dto: TicketDto) {
        db.tickets().guardarConEventos(
            dto.aEntidad(),
            dto.eventos.map { it.aEntidad() }
        )
    }

    /**
     * Ejecuta una operación que devuelve el ticket ya actualizado y refresca la
     * caché con esa respuesta. Evita repetir el mismo `when` en cada escritura.
     */
    private suspend fun guardarRespuesta(
        bloque: suspend () -> TicketDto
    ): Resultado<Unit> =
        when (val respuesta = llamar(bloque)) {
            is Resultado.Fallo -> respuesta
            is Resultado.Exito -> {
                guardarEnCache(respuesta.valor)
                Resultado.Exito(Unit)
            }
        }

    companion object {
        /** Construye el repositorio con los clientes HTTP reales de la app. */
        fun deProduccion(db: SabaDatabase): SabaRepository = SabaRepository(
            db = db,
            apiIncidencias = ClienteHttp.incidencias,
            apiOperaciones = ClienteHttp.operaciones,
            apiClima = ClienteHttp.clima
        )
    }
}
