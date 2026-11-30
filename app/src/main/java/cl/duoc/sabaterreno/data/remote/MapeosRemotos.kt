package cl.duoc.sabaterreno.data.remote

import cl.duoc.sabaterreno.data.local.AgendaEntity
import cl.duoc.sabaterreno.data.local.EventoEntity
import cl.duoc.sabaterreno.data.local.MantencionEntity
import cl.duoc.sabaterreno.data.local.ParkingEntity
import cl.duoc.sabaterreno.data.local.RondaEntity
import cl.duoc.sabaterreno.data.local.TicketEntity
import cl.duoc.sabaterreno.domain.model.CodecChecklist
import cl.duoc.sabaterreno.domain.model.Equipo
import cl.duoc.sabaterreno.domain.model.ItemChecklist
import cl.duoc.sabaterreno.domain.model.Repeticion
import cl.duoc.sabaterreno.domain.model.TipoAgenda
import cl.duoc.sabaterreno.domain.model.EstadoTicket
import cl.duoc.sabaterreno.domain.model.ItemPauta
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.model.ResultadoRonda
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import cl.duoc.sabaterreno.domain.rules.Clima
import cl.duoc.sabaterreno.domain.rules.CondicionClima
import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * Traducción entre los DTO de la red y lo que usa la app (entidades de Room y
 * modelos de dominio).
 *
 * Toda la fragilidad de hablar con un sistema externo —nombres en snake_case,
 * fechas en texto, enums que podrían no coincidir— queda encerrada en este
 * archivo. Si el contrato del servicio cambia, se corrige aquí y nada más.
 */

/**
 * Convierte un instante ISO-8601 a milisegundos, que es como Room guarda las
 * fechas en esta app.
 *
 * Acepta también una fecha sin zona horaria: algunos motores de base de datos
 * la devuelven así, y en ese caso se asume UTC, que es lo único que el servicio
 * escribe. Si viene algo que no se puede interpretar se usa [respaldo] en vez
 * de lanzar una excepción: una fecha ilegible no justifica dejar al operador
 * sin su listado de tickets.
 */
fun textoAMilis(texto: String?, respaldo: Long = 0L): Long {
    if (texto.isNullOrBlank()) return respaldo
    return try {
        Instant.parse(texto).toEpochMilli()
    } catch (_: DateTimeParseException) {
        try {
            Instant.parse("${texto.trimEnd('Z')}Z").toEpochMilli()
        } catch (_: DateTimeParseException) {
            respaldo
        }
    }
}

/**
 * Lee un enum por nombre sin confiar en que el servicio mande algo válido.
 * `valueOf` lanzaría y tumbaría la sincronización completa por un solo registro.
 */
private inline fun <reified T : Enum<T>> aEnum(valor: String?, respaldo: T): T =
    enumValues<T>().firstOrNull { it.name.equals(valor, ignoreCase = true) } ?: respaldo

/* ---------------------------------- Tickets -------------------------------- */

fun TicketDto.aEntidad(): TicketEntity = TicketEntity(
    id = id,
    parkingId = parkingId,
    equipoId = equipoId,
    falla = falla,
    severidad = aEnum(severidad, Severidad.DEGRADADO),
    estado = aEnum(estado, EstadoTicket.ESCALADO),
    autor = autor,
    observacion = observacion,
    creado = textoAMilis(creado),
    cerrado = cerrado?.let { textoAMilis(it) },
    fotoUri = fotoUri,
    asignadoA = asignadoA
)

fun EventoDto.aEntidad(): EventoEntity = EventoEntity(
    id = id,
    ticketId = ticketId,
    instante = textoAMilis(instante),
    autor = autor,
    detalle = detalle
)

/* ---------------------------------- Agenda --------------------------------- */

fun AgendaDto.aEntidad(): AgendaEntity = AgendaEntity(
    id = id,
    parkingId = parkingId,
    tipo = aEnum(tipo, TipoAgenda.MANTENCION).name,
    titulo = titulo,
    detalle = detalle,
    inicio = textoAMilis(inicio),
    duracionMin = duracionMin,
    responsable = responsable,
    repeticion = aEnum(repeticion, Repeticion.NUNCA).name,
    impacto = impacto,
    completada = completada,
    checklist = CodecChecklist.codificar(checklist.map { ItemChecklist(it.texto, it.hecho) })
)

fun ItemChecklist.aDto(): ItemChecklistDto = ItemChecklistDto(texto = texto, hecho = hecho)

/* --------------------------------- Parkings -------------------------------- */

fun ParkingDto.aEntidad(): ParkingEntity = ParkingEntity(
    id = id,
    nombre = nombre,
    comuna = comuna,
    latitud = latitud,
    longitud = longitud
)

/* --------------------------------- Catálogos ------------------------------- */

fun EquipoDto.aDominio(): Equipo = Equipo(
    id = id,
    nombre = nombre,
    tipo = aEnum(tipo, TipoEquipo.BARRERA)
)

fun ItemPautaDto.aDominio(): ItemPauta = ItemPauta(id = id, etiqueta = etiqueta, titulo = titulo)

/* ---------------------------------- Rondas --------------------------------- */

fun RondaDto.aEntidad(): RondaEntity = RondaEntity(
    id = id,
    parkingId = parkingId,
    autor = autor,
    instante = textoAMilis(instante),
    resultados = resultados.mapValues { aEnum(it.value, ResultadoRonda.CONFORME) }
)

/* ------------------------------- Mantenciones ------------------------------ */

fun MantencionDto.aEntidad(): MantencionEntity = MantencionEntity(
    id = id,
    parkingId = parkingId,
    semana = semana,
    etiquetaSemana = etiquetaSemana,
    autor = autor,
    instante = textoAMilis(instante),
    respuestas = respuestas.mapValues { aEnum(it.value, RespuestaPauta.CONFORME) },
    observacion = observacion,
    fotoUri = fotoUri,
    firmadaConBiometria = firmadaConBiometria
)

/* ----------------------------------- Clima --------------------------------- */

/** Devuelve null si el servicio externo respondió sin el bloque de datos actuales. */
fun RespuestaClimaDto.aDominio(): Clima? {
    val actual = current ?: return null
    return Clima(
        temperatura = actual.temperatura,
        precipitacion = actual.precipitacion,
        viento = actual.viento,
        condicion = CondicionClima.deCodigoWmo(actual.codigoClima),
        instante = actual.time
    )
}
