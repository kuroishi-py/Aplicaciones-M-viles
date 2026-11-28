package cl.duoc.sabaterreno.data.repo

import cl.duoc.sabaterreno.data.local.EventoEntity
import cl.duoc.sabaterreno.data.local.MantencionDao
import cl.duoc.sabaterreno.data.local.ParkingDao
import cl.duoc.sabaterreno.data.local.RondaDao
import cl.duoc.sabaterreno.data.local.SabaDatabase
import cl.duoc.sabaterreno.data.local.Semilla
import cl.duoc.sabaterreno.data.local.TicketDao
import cl.duoc.sabaterreno.data.local.TicketEntity
import cl.duoc.sabaterreno.data.local.UsuarioDao
import cl.duoc.sabaterreno.data.remote.ApiClima
import cl.duoc.sabaterreno.data.remote.ApiIncidencias
import cl.duoc.sabaterreno.data.remote.ApiOperaciones
import cl.duoc.sabaterreno.data.remote.ClimaActualDto
import cl.duoc.sabaterreno.data.remote.EventoDto
import cl.duoc.sabaterreno.data.remote.MantencionCrearDto
import cl.duoc.sabaterreno.data.remote.MantencionDto
import cl.duoc.sabaterreno.data.remote.ParkingDto
import cl.duoc.sabaterreno.data.remote.RespuestaClimaDto
import cl.duoc.sabaterreno.data.remote.Resultado
import cl.duoc.sabaterreno.data.remote.RondaCrearDto
import cl.duoc.sabaterreno.data.remote.RondaDto
import cl.duoc.sabaterreno.data.remote.SemaforoDto
import cl.duoc.sabaterreno.data.remote.TicketCrearDto
import cl.duoc.sabaterreno.data.remote.TicketDto
import cl.duoc.sabaterreno.data.remote.aEntidad
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.RespuestaPauta
import cl.duoc.sabaterreno.domain.model.ResultadoRonda
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.model.Severidad
import cl.duoc.sabaterreno.domain.rules.CondicionClima
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * Pruebas del repositorio: la pieza que decide qué va al microservicio, qué se
 * guarda en la caché y en qué orden.
 *
 * ## Qué se simula y por qué
 *
 * - Las **tres interfaces de API** se reemplazan por dobles de MockK. Son
 *   interfaces precisamente para esto: así las pruebas no levantan un servidor
 *   ni dependen de que el backend esté corriendo, y se puede forzar un 404 o
 *   una caída de red a voluntad.
 * - Los **DAO de Room** también se simulan. Room genera su implementación en
 *   tiempo de compilación y necesita un dispositivo o Robolectric para correr;
 *   simular el DAO deja la prueba en la JVM y, más importante, permite
 *   **verificar que la caché se escribe sólo cuando el servicio aceptó** la
 *   operación, que es la regla que de verdad importa.
 *
 * Lo que NO se simula es el repositorio: es el sujeto de la prueba.
 */
class SabaRepositoryTest {

    private lateinit var db: SabaDatabase
    private lateinit var usuarios: UsuarioDao
    private lateinit var parkings: ParkingDao
    private lateinit var tickets: TicketDao
    private lateinit var mantenciones: MantencionDao
    private lateinit var rondas: RondaDao

    private lateinit var apiIncidencias: ApiIncidencias
    private lateinit var apiOperaciones: ApiOperaciones
    private lateinit var apiClima: ApiClima

    private lateinit var repo: SabaRepository

    private val ticketDto = TicketDto(
        id = "SAU-2026-0412",
        parkingId = "plaza-italia",
        equipoId = "cajero2",
        falla = "Atasco de billetes / Sin vuelto",
        severidad = "DEGRADADO",
        estado = "ESCALADO",
        autor = "Camila Rojas",
        observacion = "Pantalla congelada.",
        creado = "2026-11-28T14:30:00Z",
        eventos = listOf(
            EventoDto(1, "SAU-2026-0412", "2026-11-28T14:30:00Z", "Camila Rojas", "Ticket creado.")
        )
    )

    private val parkingPlaza = Parking(
        id = "plaza-italia",
        nombre = "Parking Plaza Italia",
        comuna = "Santiago",
        latitud = -33.4372,
        longitud = -70.6344
    )

    @Before
    fun preparar() {
        usuarios = mockk(relaxed = true)
        parkings = mockk(relaxed = true)
        tickets = mockk(relaxed = true)
        mantenciones = mockk(relaxed = true)
        rondas = mockk(relaxed = true)

        db = mockk {
            every { usuarios() } returns this@SabaRepositoryTest.usuarios
            every { parkings() } returns this@SabaRepositoryTest.parkings
            every { tickets() } returns this@SabaRepositoryTest.tickets
            every { mantenciones() } returns this@SabaRepositoryTest.mantenciones
            every { rondas() } returns this@SabaRepositoryTest.rondas
        }

        apiIncidencias = mockk()
        apiOperaciones = mockk()
        apiClima = mockk()

        repo = SabaRepository(db, apiIncidencias, apiOperaciones, apiClima)
    }

    private fun errorHttp(codigo: Int) = HttpException(
        Response.error<Any>(codigo, "".toResponseBody("application/json".toMediaType()))
    )

    // ======================================================================= //
    // Autenticación (local, para poder entrar sin señal)
    // ======================================================================= //

    @Test
    fun `autenticar devuelve el usuario cuando el hash de la clave coincide`() = runTest {
        val fila = Semilla.usuarios.first { it.rol == Rol.OPERADOR }
        coEvery { usuarios.porRut("15420895K") } returns fila

        val usuario = repo.autenticar("15420895K", "terreno2026")

        assertEquals("Camila Rojas", usuario?.nombre)
        assertEquals(Rol.OPERADOR, usuario?.rol)
    }

    @Test
    fun `autenticar rechaza una clave incorrecta`() = runTest {
        coEvery { usuarios.porRut("15420895K") } returns
            Semilla.usuarios.first { it.rol == Rol.OPERADOR }

        assertNull(repo.autenticar("15420895K", "otra-clave"))
    }

    @Test
    fun `autenticar rechaza un rut que no existe`() = runTest {
        coEvery { usuarios.porRut(any()) } returns null

        assertNull(repo.autenticar("11111111-1", "terreno2026"))
    }

    @Test
    fun `la semilla no se vuelve a cargar si ya hay usuarios`() = runTest {
        coEvery { usuarios.total() } returns 4

        repo.sembrarSiHaceFalta()

        coVerify(exactly = 0) { usuarios.insertar(any()) }
    }

    @Test
    fun `la semilla carga usuarios y parkings en una base vacia`() = runTest {
        coEvery { usuarios.total() } returns 0

        repo.sembrarSiHaceFalta()

        coVerify(exactly = 1) { usuarios.insertar(Semilla.usuarios) }
        coVerify(exactly = 1) { parkings.insertar(Semilla.parkings) }
    }

    // ======================================================================= //
    // Crear incidencia: el servicio asigna el identificador
    // ======================================================================= //

    @Test
    fun `crear un ticket manda los datos al servicio y guarda su respuesta en la cache`() = runTest {
        val cuerpo = slot<TicketCrearDto>()
        coEvery { apiIncidencias.crearTicket(capture(cuerpo)) } returns ticketDto
        coEvery { tickets.guardarConEventos(any(), any()) } just Runs

        val resultado = repo.crearTicket(
            parkingId = "plaza-italia",
            equipoId = "cajero2",
            falla = "Atasco de billetes / Sin vuelto",
            severidad = Severidad.DEGRADADO,
            observacion = "Pantalla congelada.",
            fotoUri = null,
            autor = "Camila Rojas"
        )

        // El id es el que asignó el servicio, no uno inventado por la app.
        assertEquals("SAU-2026-0412", (resultado as Resultado.Exito).valor)
        assertEquals("DEGRADADO", cuerpo.captured.severidad)
        assertEquals("cajero2", cuerpo.captured.equipoId)

        val guardado = slot<TicketEntity>()
        val eventos = slot<List<EventoEntity>>()
        coVerify(exactly = 1) { tickets.guardarConEventos(capture(guardado), capture(eventos)) }
        assertEquals("SAU-2026-0412", guardado.captured.id)
        assertEquals(1, eventos.captured.size)
    }

    @Test
    fun `si el servicio no responde, el ticket no se guarda en la cache`() = runTest {
        coEvery { apiIncidencias.crearTicket(any()) } throws IOException("sin red")

        val resultado = repo.crearTicket(
            parkingId = "plaza-italia",
            equipoId = "cajero2",
            falla = "Atasco de billetes / Sin vuelto",
            severidad = Severidad.DEGRADADO,
            observacion = "",
            fotoUri = null,
            autor = "Camila Rojas"
        )

        assertEquals(Resultado.Motivo.SIN_CONEXION, (resultado as Resultado.Fallo).motivo)
        coVerify(exactly = 0) { tickets.guardarConEventos(any(), any()) }
    }

    @Test
    fun `si el servicio rechaza los datos se informa sin escribir nada`() = runTest {
        coEvery { apiIncidencias.crearTicket(any()) } throws errorHttp(422)

        val resultado = repo.crearTicket(
            parkingId = "plaza-italia",
            equipoId = "cajero2",
            falla = "Atasco",
            severidad = Severidad.DEGRADADO,
            observacion = "",
            fotoUri = null,
            autor = "Camila Rojas"
        )

        assertEquals(Resultado.Motivo.DATOS_INVALIDOS, (resultado as Resultado.Fallo).motivo)
        coVerify(exactly = 0) { tickets.guardarConEventos(any(), any()) }
    }

    // ======================================================================= //
    // Resto del ciclo de vida
    // ======================================================================= //

    @Test
    fun `registrar la intervencion refresca la cache con el ticket que devolvio el servicio`() = runTest {
        val intervenido = ticketDto.copy(estado = "EN_INTERVENCION")
        coEvery { apiIncidencias.registrarIntervencion("SAU-2026-0412", any()) } returns intervenido
        coEvery { tickets.guardarConEventos(any(), any()) } just Runs

        val resultado = repo.registrarIntervencion("SAU-2026-0412", "Diego Fuentes")

        assertTrue(resultado.exitoso)
        val guardado = slot<TicketEntity>()
        coVerify { tickets.guardarConEventos(capture(guardado), any()) }
        assertEquals(
            cl.duoc.sabaterreno.domain.model.EstadoTicket.EN_INTERVENCION,
            guardado.captured.estado
        )
    }

    @Test
    fun `intervenir un ticket ya cerrado se reporta como conflicto`() = runTest {
        coEvery { apiIncidencias.registrarIntervencion(any(), any()) } throws errorHttp(409)

        val resultado = repo.registrarIntervencion("SAU-2026-0412", "Diego Fuentes")

        assertEquals(Resultado.Motivo.CONFLICTO, (resultado as Resultado.Fallo).motivo)
    }

    @Test
    fun `cerrar el ticket manda la resolucion y el autor al servicio`() = runTest {
        coEvery { apiIncidencias.cerrarTicket(any(), any()) } returns
            ticketDto.copy(estado = "CERRADO", cerrado = "2026-11-28T18:00:00Z")
        coEvery { tickets.guardarConEventos(any(), any()) } just Runs

        val resultado = repo.cerrarTicket("SAU-2026-0412", "Se liberó el atasco", "Diego Fuentes")

        assertTrue(resultado.exitoso)
        coVerify {
            apiIncidencias.cerrarTicket(
                "SAU-2026-0412",
                match { it.resolucion == "Se liberó el atasco" && it.autor == "Diego Fuentes" }
            )
        }
    }

    @Test
    fun `agregar una nota vuelve a pedir el ticket para dejar el historial al dia`() = runTest {
        coEvery { apiIncidencias.agregarNota(any(), any()) } returns
            EventoDto(2, "SAU-2026-0412", "2026-11-28T15:00:00Z", "Camila Rojas", "Nota: avisé al jefe")
        coEvery { apiIncidencias.ticket("SAU-2026-0412") } returns ticketDto
        coEvery { tickets.guardarConEventos(any(), any()) } just Runs

        val resultado = repo.agregarNota("SAU-2026-0412", "avisé al jefe", "Camila Rojas")

        assertTrue(resultado.exitoso)
        coVerify(exactly = 1) { apiIncidencias.ticket("SAU-2026-0412") }
    }

    @Test
    fun `una nota que el servicio rechaza no dispara la resincronizacion`() = runTest {
        coEvery { apiIncidencias.agregarNota(any(), any()) } throws errorHttp(404)

        val resultado = repo.agregarNota("SAU-9999-0001", "nota", "Camila Rojas")

        assertEquals(Resultado.Motivo.NO_ENCONTRADO, (resultado as Resultado.Fallo).motivo)
        coVerify(exactly = 0) { apiIncidencias.ticket(any()) }
    }

    @Test
    fun `actualizar el ticket envia solo los campos que cambiaron`() = runTest {
        coEvery { apiIncidencias.actualizarTicket(any(), any()) } returns
            ticketDto.copy(severidad = "FUERA_DE_SERVICIO")
        coEvery { tickets.guardarConEventos(any(), any()) } just Runs

        repo.actualizarTicket("SAU-2026-0412", severidad = Severidad.FUERA_DE_SERVICIO)

        coVerify {
            apiIncidencias.actualizarTicket(
                "SAU-2026-0412",
                match { it.severidad == "FUERA_DE_SERVICIO" && it.falla == null }
            )
        }
    }

    // ======================================================================= //
    // Eliminar: primero el servicio, después la caché
    // ======================================================================= //

    @Test
    fun `eliminar borra en el servicio y recien entonces en la cache`() = runTest {
        coEvery { apiIncidencias.eliminarTicket("SAU-2026-0412") } just Runs
        coEvery { tickets.borrarPorId(any()) } just Runs

        val resultado = repo.eliminarTicket("SAU-2026-0412")

        assertTrue(resultado.exitoso)
        coVerify(exactly = 1) { tickets.borrarPorId("SAU-2026-0412") }
    }

    @Test
    fun `si el servicio no acepta el borrado la cache queda intacta`() = runTest {
        coEvery { apiIncidencias.eliminarTicket(any()) } throws errorHttp(404)

        val resultado = repo.eliminarTicket("SAU-9999-0001")

        assertFalse(resultado.exitoso)
        coVerify(exactly = 0) { tickets.borrarPorId(any()) }
    }

    // ======================================================================= //
    // Sincronización de lectura
    // ======================================================================= //

    @Test
    fun `sincronizar incidencias reemplaza la cache con tickets y eventos`() = runTest {
        coEvery { apiIncidencias.tickets(any(), any()) } returns listOf(ticketDto)
        coEvery { tickets.reemplazar(any(), any()) } just Runs

        val resultado = repo.sincronizarTickets()

        assertEquals(1, (resultado as Resultado.Exito).valor)
        val filas = slot<List<TicketEntity>>()
        val eventos = slot<List<EventoEntity>>()
        coVerify { tickets.reemplazar(capture(filas), capture(eventos)) }
        assertEquals("SAU-2026-0412", filas.captured.single().id)
        assertEquals(1, eventos.captured.size)
    }

    @Test
    fun `una sincronizacion fallida no vacia la cache`() = runTest {
        coEvery { apiIncidencias.tickets(any(), any()) } throws IOException("sin red")

        val resultado = repo.sincronizarTickets()

        assertFalse(resultado.exitoso)
        coVerify(exactly = 0) { tickets.reemplazar(any(), any()) }
    }

    @Test
    fun `sincronizar parkings deja la red igual a la del servicio`() = runTest {
        coEvery { apiOperaciones.parkings() } returns listOf(
            ParkingDto("plaza-italia", "Parking Plaza Italia", "Santiago", -33.4372, -70.6344)
        )
        coEvery { parkings.reemplazar(any()) } just Runs

        val resultado = repo.sincronizarParkings()

        assertEquals(1, (resultado as Resultado.Exito).valor)
        coVerify { parkings.reemplazar(match { it.single().latitud == -33.4372 }) }
    }

    @Test
    fun `los tickets de la cache se exponen como modelos de dominio`() = runTest {
        every { tickets.todos() } returns flowOf(listOf(ticketDto.aEntidad()))

        val lista = repo.tickets().first()

        assertEquals("SAU-2026-0412", lista.single().id)
        assertEquals(Severidad.DEGRADADO, lista.single().severidad)
    }

    // ======================================================================= //
    // Catálogos: servicio con respaldo local
    // ======================================================================= //

    @Test
    fun `el catalogo de equipos viene del servicio cuando responde`() = runTest {
        coEvery { apiOperaciones.equipos() } returns listOf(
            cl.duoc.sabaterreno.data.remote.EquipoDto("totem", "Tótem de pago", "POS")
        )

        val equipos = repo.catalogoEquipos()

        assertEquals(1, equipos.size)
        assertEquals("Tótem de pago", equipos.single().nombre)
    }

    @Test
    fun `sin servicio, el catalogo de equipos cae en la copia local`() = runTest {
        coEvery { apiOperaciones.equipos() } throws IOException("sin red")

        val equipos = repo.catalogoEquipos()

        // Sin lista de equipos no hay ronda ni reporte posible, así que la app
        // prefiere su copia local antes que quedarse sin nada.
        assertEquals(cl.duoc.sabaterreno.data.local.Catalogo.equipos, equipos)
    }

    @Test
    fun `un catalogo vacio tambien cae en la copia local`() = runTest {
        coEvery { apiOperaciones.equipos() } returns emptyList()

        assertEquals(cl.duoc.sabaterreno.data.local.Catalogo.equipos, repo.catalogoEquipos())
    }

    @Test
    fun `sin servicio, la pauta cae en la copia local`() = runTest {
        coEvery { apiOperaciones.itemsPauta() } throws IOException("sin red")

        assertEquals(cl.duoc.sabaterreno.data.local.Catalogo.itemsPauta, repo.catalogoPauta())
    }

    // ======================================================================= //
    // Semáforo calculado por el servicio
    // ======================================================================= //

    @Test
    fun `el semaforo del servicio se traduce a severidad del dominio`() = runTest {
        coEvery { apiIncidencias.semaforo("plaza-italia") } returns
            SemaforoDto("plaza-italia", "FUERA_DE_SERVICIO", 2, listOf("barrera-out"))

        val resultado = repo.semaforoRemoto("plaza-italia")

        assertEquals(Severidad.FUERA_DE_SERVICIO, (resultado as Resultado.Exito).valor)
    }

    @Test
    fun `una severidad que no conocemos se asume operativa en vez de romper`() = runTest {
        coEvery { apiIncidencias.semaforo(any()) } returns
            SemaforoDto("plaza-italia", "COLAPSADO", 1, emptyList())

        val resultado = repo.semaforoRemoto("plaza-italia")

        assertEquals(Severidad.OPERATIVO, (resultado as Resultado.Exito).valor)
    }

    // ======================================================================= //
    // Mantenciones y rondas
    // ======================================================================= //

    @Test
    fun `guardar la pauta la manda al servicio y cachea la respuesta`() = runTest {
        val cuerpo = slot<MantencionCrearDto>()
        coEvery { apiOperaciones.guardarMantencion(capture(cuerpo)) } returns MantencionDto(
            id = 9,
            parkingId = "plaza-italia",
            semana = "2026-W48",
            etiquetaSemana = "Semana 48",
            autor = "Camila Rojas",
            instante = "2026-11-28T09:00:00Z",
            respuestas = mapOf("caj" to "OBSERVADO"),
            firmadaConBiometria = true
        )
        coEvery { mantenciones.insertar(any()) } just Runs

        val resultado = repo.guardarMantencion(
            parkingId = "plaza-italia",
            semana = "2026-W48",
            etiquetaSemana = "Semana 48",
            autor = "Camila Rojas",
            respuestas = mapOf("caj" to RespuestaPauta.OBSERVADO),
            observacion = "Rollo al 20%.",
            fotoUri = null,
            firmadaConBiometria = true
        )

        assertTrue(resultado.exitoso)
        assertEquals("OBSERVADO", cuerpo.captured.respuestas["caj"])
        assertTrue(cuerpo.captured.firmadaConBiometria)
        coVerify(exactly = 1) { mantenciones.insertar(match { it.id == 9L }) }
    }

    @Test
    fun `una pauta que el servicio no recibe no queda en la cache`() = runTest {
        coEvery { apiOperaciones.guardarMantencion(any()) } throws IOException("sin red")

        val resultado = repo.guardarMantencion(
            parkingId = "plaza-italia",
            semana = "2026-W48",
            etiquetaSemana = "Semana 48",
            autor = "Camila Rojas",
            respuestas = mapOf("caj" to RespuestaPauta.CONFORME),
            observacion = "",
            fotoUri = null,
            firmadaConBiometria = true
        )

        assertFalse(resultado.exitoso)
        coVerify(exactly = 0) { mantenciones.insertar(any()) }
    }

    @Test
    fun `guardar la ronda devuelve el id que asigno el servicio`() = runTest {
        val cuerpo = slot<RondaCrearDto>()
        coEvery { apiOperaciones.crearRonda(capture(cuerpo)) } returns RondaDto(
            id = 7,
            parkingId = "plaza-italia",
            autor = "Camila Rojas",
            instante = "2026-11-28T08:00:00Z",
            resultados = mapOf("lpr" to "OBSERVADO"),
            conformes = 0,
            observados = 1
        )
        coEvery { rondas.insertar(any()) } returns 7L

        val resultado = repo.guardarRonda(
            parkingId = "plaza-italia",
            autor = "Camila Rojas",
            resultados = mapOf("lpr" to ResultadoRonda.OBSERVADO)
        )

        assertEquals(7L, (resultado as Resultado.Exito).valor)
        assertEquals("OBSERVADO", cuerpo.captured.resultados["lpr"])
    }

    @Test
    fun `una ronda que el servicio no recibe no se guarda a medias`() = runTest {
        coEvery { apiOperaciones.crearRonda(any()) } throws IOException("sin red")

        val resultado = repo.guardarRonda(
            parkingId = "plaza-italia",
            autor = "Camila Rojas",
            resultados = mapOf("lpr" to ResultadoRonda.CONFORME)
        )

        assertFalse(resultado.exitoso)
        coVerify(exactly = 0) { rondas.insertar(any()) }
    }

    @Test
    fun `sincronizar rondas reemplaza solo las del parking pedido`() = runTest {
        coEvery { apiOperaciones.rondas("plaza-italia") } returns listOf(
            RondaDto(1, "plaza-italia", "Camila Rojas", "2026-11-28T08:00:00Z", mapOf("lpr" to "CONFORME"))
        )
        coEvery { rondas.reemplazarDe(any(), any()) } just Runs

        repo.sincronizarRondas("plaza-italia")

        coVerify { rondas.reemplazarDe("plaza-italia", match { it.size == 1 }) }
    }

    @Test
    fun `sincronizar mantenciones reemplaza solo las del parking pedido`() = runTest {
        coEvery { apiOperaciones.mantenciones("apumanque") } returns emptyList()
        coEvery { mantenciones.reemplazarDe(any(), any()) } just Runs

        val resultado = repo.sincronizarMantenciones("apumanque")

        assertEquals(0, (resultado as Resultado.Exito).valor)
        coVerify { mantenciones.reemplazarDe("apumanque", emptyList()) }
    }

    // ======================================================================= //
    // API externa de clima
    // ======================================================================= //

    @Test
    fun `el clima se pide con las coordenadas que entrego el microservicio`() = runTest {
        coEvery { apiClima.actual(any(), any(), any(), any()) } returns RespuestaClimaDto(
            latitude = -33.4372,
            longitude = -70.6344,
            current = ClimaActualDto("2026-11-28T14:30", 17.0, 1.5, 63, 15.0)
        )

        val resultado = repo.climaDe(parkingPlaza)

        val clima = (resultado as Resultado.Exito).valor
        assertEquals(CondicionClima.LLUVIA, clima.condicion)
        assertTrue(clima.afectaEquiposExteriores)
        coVerify { apiClima.actual(-33.4372, -70.6344, any(), any()) }
    }

    @Test
    fun `un parking sin coordenadas no consulta la API externa`() = runTest {
        val sinCoordenadas = parkingPlaza.copy(latitud = 0.0, longitud = 0.0)

        val resultado = repo.climaDe(sinCoordenadas)

        assertEquals(Resultado.Motivo.DATOS_INVALIDOS, (resultado as Resultado.Fallo).motivo)
        coVerify(exactly = 0) { apiClima.actual(any(), any(), any(), any()) }
    }

    @Test
    fun `si la API externa no responde el clima falla sin afectar a los datos propios`() = runTest {
        coEvery { apiClima.actual(any(), any(), any(), any()) } throws IOException("sin red")

        val resultado = repo.climaDe(parkingPlaza)

        assertEquals(Resultado.Motivo.SIN_CONEXION, (resultado as Resultado.Fallo).motivo)
        // La API externa no escribe en la base: nada que verificar en los DAO.
        coVerify(exactly = 0) { tickets.reemplazar(any(), any()) }
    }

    @Test
    fun `si la API externa responde sin datos actuales se reporta como error del servicio`() = runTest {
        coEvery { apiClima.actual(any(), any(), any(), any()) } returns
            RespuestaClimaDto(latitude = -33.4, longitude = -70.6, current = null)

        val resultado = repo.climaDe(parkingPlaza)

        assertEquals(Resultado.Motivo.ERROR_DEL_SERVICIO, (resultado as Resultado.Fallo).motivo)
    }

    // ======================================================================= //
    // Sonda de salud
    // ======================================================================= //

    @Test
    fun `los servicios se reportan arriba solo si ambos responden`() = runTest {
        val salud = cl.duoc.sabaterreno.data.remote.SaludDto("x", "1.0.0", "arriba", "sqlite")
        coEvery { apiIncidencias.salud() } returns salud
        coEvery { apiOperaciones.salud() } returns salud

        assertTrue(repo.serviciosArriba())
    }

    @Test
    fun `si uno de los dos microservicios esta caido no se reporta todo arriba`() = runTest {
        coEvery { apiIncidencias.salud() } returns
            cl.duoc.sabaterreno.data.remote.SaludDto("x", "1.0.0", "arriba", "sqlite")
        coEvery { apiOperaciones.salud() } throws IOException("apagado")

        assertFalse(repo.serviciosArriba())
    }
}
