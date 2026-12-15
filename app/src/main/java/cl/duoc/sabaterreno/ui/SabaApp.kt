package cl.duoc.sabaterreno.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavType
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import cl.duoc.sabaterreno.data.local.AjustesStore
import cl.duoc.sabaterreno.data.local.SesionStore
import cl.duoc.sabaterreno.data.remote.DescubridorServicios
import cl.duoc.sabaterreno.data.remote.PermisoRedLocal
import cl.duoc.sabaterreno.data.repo.SabaRepository
import cl.duoc.sabaterreno.domain.model.Mantencion
import cl.duoc.sabaterreno.domain.model.Parking
import cl.duoc.sabaterreno.domain.model.Ronda
import cl.duoc.sabaterreno.domain.model.Rol
import cl.duoc.sabaterreno.domain.rules.AgendaReglas
import cl.duoc.sabaterreno.domain.rules.Ocurrencia
import cl.duoc.sabaterreno.domain.rules.Permisos
import cl.duoc.sabaterreno.domain.rules.SemanaOperacional
import cl.duoc.sabaterreno.domain.rules.Servicios
import cl.duoc.sabaterreno.domain.rules.Sla
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import cl.duoc.sabaterreno.nativo.Biometria
import cl.duoc.sabaterreno.ui.pantallas.AgendaScreen
import cl.duoc.sabaterreno.ui.pantallas.AgendaViewModel
import cl.duoc.sabaterreno.ui.pantallas.AlertasScreen
import cl.duoc.sabaterreno.ui.pantallas.AlertasViewModel
import cl.duoc.sabaterreno.ui.pantallas.EventoScreen
import cl.duoc.sabaterreno.ui.pantallas.EventoViewModel
import cl.duoc.sabaterreno.ui.pantallas.ProgramarScreen
import cl.duoc.sabaterreno.ui.pantallas.ProgramarViewModel
import cl.duoc.sabaterreno.ui.pantallas.ReportesScreen
import cl.duoc.sabaterreno.ui.pantallas.ReportesViewModel
import cl.duoc.sabaterreno.ui.pantallas.ServiciosScreen
import cl.duoc.sabaterreno.ui.pantallas.SupervisionScreen
import cl.duoc.sabaterreno.ui.pantallas.EstadoScreen
import cl.duoc.sabaterreno.ui.pantallas.EstadoViewModel
import cl.duoc.sabaterreno.ui.pantallas.IncidenciasScreen
import cl.duoc.sabaterreno.ui.pantallas.LoginScreen
import cl.duoc.sabaterreno.ui.pantallas.LoginViewModel
import cl.duoc.sabaterreno.ui.pantallas.MantencionScreen
import cl.duoc.sabaterreno.ui.pantallas.MantencionViewModel
import cl.duoc.sabaterreno.ui.pantallas.NuevoTicketScreen
import cl.duoc.sabaterreno.ui.pantallas.NuevoTicketViewModel
import cl.duoc.sabaterreno.ui.pantallas.RondaScreen
import cl.duoc.sabaterreno.ui.pantallas.RondaViewModel
import cl.duoc.sabaterreno.ui.pantallas.PerfilScreen
import cl.duoc.sabaterreno.ui.pantallas.PerfilViewModel
import cl.duoc.sabaterreno.ui.pantallas.RecuperarClaveScreen
import cl.duoc.sabaterreno.ui.pantallas.RecuperarViewModel
import cl.duoc.sabaterreno.ui.pantallas.RegistroScreen
import cl.duoc.sabaterreno.ui.pantallas.RegistroViewModel
import cl.duoc.sabaterreno.ui.pantallas.ServidorScreen
import cl.duoc.sabaterreno.ui.pantallas.ServidorViewModel
import cl.duoc.sabaterreno.ui.pantallas.SelectorParking
import cl.duoc.sabaterreno.ui.pantallas.SoporteScreen
import cl.duoc.sabaterreno.ui.pantallas.TicketScreen
import cl.duoc.sabaterreno.ui.pantallas.TicketViewModel

/** Destinos con pestaña en la barra inferior. */
private enum class Seccion(val ruta: String, val etiqueta: String, val icono: ImageVector) {
    // Operación de terreno y TI
    ESTADO("estado", "Turno", Icons.Default.Traffic),
    INCIDENCIAS("incidencias", "Incidencias", Icons.Default.Warning),
    AGENDA("agenda", "Agenda", Icons.Default.CalendarMonth),
    SOPORTE("soporte", "Guías", Icons.Default.SupportAgent),

    // Supervisión (antes «Gerencia»)
    RED("red", "Red", Icons.Default.Dashboard),
    ALERTAS("alertas", "Alertas", Icons.Default.NotificationsActive),
    REPORTES("reportes", "Reportes", Icons.Default.BarChart),

    // Proveedor externo
    SERVICIOS("servicios", "Servicios", Icons.Default.Build),
    TICKETS("incidencias", "Tickets", Icons.Default.Warning)
}

/** Cada rol ve sólo las pestañas de su trabajo, en el orden en que las usa. */
private fun seccionesDe(rol: Rol): List<Seccion> = when (rol) {
    Rol.OPERADOR, Rol.IT -> listOf(Seccion.ESTADO, Seccion.INCIDENCIAS, Seccion.AGENDA, Seccion.SOPORTE)
    Rol.GERENCIA -> listOf(Seccion.RED, Seccion.ALERTAS, Seccion.AGENDA, Seccion.REPORTES)
    Rol.PROVEEDOR -> listOf(Seccion.SERVICIOS, Seccion.TICKETS, Seccion.AGENDA)
}

private const val RUTA_NUEVO = "nuevo?equipo={equipoId}"
private const val RUTA_TICKET = "ticket/{id}"
private const val RUTA_RONDA = "ronda"
private const val RUTA_MANTENCION = "mantencion"
private const val RUTA_EVENTO = "evento/{id}"
private const val RUTA_PROGRAMAR = "programar"
private const val RUTA_SERVIDOR = "servidor"
private const val RUTA_PERFIL = "perfil"

/** Pantallas de detalle: llevan flecha de volver y ocultan la barra inferior. */
private val RUTAS_DE_DETALLE = setOf(
    RUTA_NUEVO, RUTA_TICKET, RUTA_RONDA, RUTA_MANTENCION, RUTA_EVENTO, RUTA_PROGRAMAR,
    RUTA_SERVIDOR, RUTA_PERFIL
)

/**
 * Reportar una falla, opcionalmente con el equipo ya elegido.
 *
 * Se entra aquí de dos formas: desde el botón general, sin equipo, o desde
 * la tarjeta de un equipo concreto. En el segundo caso la persona ya dijo
 * cuál falló, y volver a preguntárselo en el formulario es hacerle repetir
 * lo que acaba de responder.
 */
private fun rutaNuevo(equipoId: String? = null) =
    if (equipoId == null) "nuevo" else "nuevo?equipo=$equipoId"

/** Las tres pantallas que se pueden ver sin haber iniciado sesión. */
private enum class PantallaDeEntrada { LOGIN, REGISTRO, RECUPERAR }

/**
 * Marco con título y flecha de volver para las pantallas de entrada.
 *
 * Fuera del NavHost no hay barra superior, así que registro y recuperación
 * necesitan la suya: sin una forma visible de volver, quedarían atrapadas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PantallaConVolver(
    titulo: String,
    alVolver: () -> Unit,
    contenido: @Composable () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    IconButton(onClick = alVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { relleno ->
        Box(Modifier.padding(relleno)) { contenido() }
    }
}

private fun rutaTicket(id: String) = "ticket/$id"
private fun rutaEvento(id: Long) = "evento/$id"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SabaApp(
    repo: SabaRepository,
    store: SesionStore,
    ajustes: AjustesStore,
    descubridor: DescubridorServicios
) {
    // Se crea antes que nada: al nacer resuelve a qué servidor apuntar —la
    // dirección guardada, o la que encuentre sola en la red— de modo que la
    // primera sincronización ya salga hacia el sitio correcto.
    val servidorVm: ServidorViewModel = viewModel(
        factory = ServidorViewModel.factory(ajustes, descubridor)
    )
    val sesionVm: SesionViewModel = viewModel(factory = SesionViewModel.factory(repo, store))
    val sesion by sesionVm.estado.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Desde Android 16 hace falta permiso para hablar con la red local, que
    // es donde viven los microservicios. Se pide al arrancar y no al entrar
    // a una pantalla concreta porque de él depende la aplicación entera; la
    // respuesta —sea la que sea— es lo que destraba la búsqueda del servidor.
    val pedirPermisoDeRed = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido -> servidorVm.alSaberDelPermiso(concedido) }

    LaunchedEffect(Unit) {
        if (PermisoRedLocal.concedido(context)) {
            servidorVm.alSaberDelPermiso(true)
        } else {
            pedirPermisoDeRed.launch(PermisoRedLocal.NOMBRE)
        }
    }

    // Mientras se lee la sesión recordada no se muestra nada: hacerlo
    // provocaría un parpadeo del login antes de restaurarla.
    if (sesion.restaurando) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // Sin sesión: login, con sus dos salidas. Van fuera del NavHost porque
    // ese grafo sólo existe una vez que hay usuario; aquí basta con recordar
    // cuál de las tres pantallas de entrada se está mostrando.
    val usuario = sesion.usuario
    if (usuario == null) {
        var entrada by remember { mutableStateOf(PantallaDeEntrada.LOGIN) }
        when (entrada) {
            PantallaDeEntrada.LOGIN -> {
                val loginVm: LoginViewModel = viewModel(factory = LoginViewModel.factory(repo))
                LoginScreen(
                    vm = loginVm,
                    alCrearCuenta = { entrada = PantallaDeEntrada.REGISTRO },
                    alRecuperarClave = { entrada = PantallaDeEntrada.RECUPERAR },
                    alEntrar = { sesionVm.iniciarSesion(it) }
                )
            }
            PantallaDeEntrada.REGISTRO -> {
                val registroVm: RegistroViewModel =
                    viewModel(factory = RegistroViewModel.factory(repo))
                PantallaConVolver("Crear cuenta", alVolver = { entrada = PantallaDeEntrada.LOGIN }) {
                    RegistroScreen(registroVm) { entrada = PantallaDeEntrada.LOGIN }
                }
            }
            PantallaDeEntrada.RECUPERAR -> {
                val recuperarVm: RecuperarViewModel =
                    viewModel(factory = RecuperarViewModel.factory(repo))
                PantallaConVolver("Recuperar contraseña", alVolver = { entrada = PantallaDeEntrada.LOGIN }) {
                    RecuperarClaveScreen(recuperarVm) { entrada = PantallaDeEntrada.LOGIN }
                }
            }
        }
        return
    }

    // Supervisión y proveedor miran la red completa; el resto elige dónde trabaja.
    val vistaDeRed = Permisos.vistaDeRed(usuario.rol)
    val parking: Parking? = if (vistaDeRed) null else sesion.parking
    if (!vistaDeRed && parking == null) {
        val tickets by repo.tickets().collectAsStateWithLifecycle(emptyList())
        SelectorParking(
            nombre = usuario.nombre.substringBefore(' '),
            parkings = sesion.parkingsDisponibles,
            tickets = tickets,
            equiposVisibles = sesion.equiposVisibles,
            alElegir = sesionVm::elegirParking,
            alCerrarSesion = sesionVm::cerrarSesion
        )
        return
    }

    var menuAbierto by remember { mutableStateOf(false) }
    val nav = rememberNavController()
    val entradaActual by nav.currentBackStackEntryAsState()
    val rutaActual = entradaActual?.destination

    val accesibles = sesion.parkingsDisponibles
    val nombresParking = accesibles.associate { it.id to it.nombre }
    val todosLosTickets by remember(repo) { repo.tickets() }.collectAsStateWithLifecycle(emptyList())
    val equipos = sesion.equiposVisibles
    val capacidades = sesion.capacidades ?: Permisos.de(usuario.rol)
    val tickets = if (parking != null) {
        todosLosTickets.filter { it.parkingId == parking.id }
    } else {
        todosLosTickets.filter { it.parkingId in nombresParking }
    }
    val visibles = tickets.filter { t -> Permisos.puedeVer(usuario.rol, t, sesion.equipos) }

    val ultimaRonda by remember(parking?.id) {
        if (parking != null) repo.ultimaRonda(parking.id) else flowOf<Ronda?>(null)
    }.collectAsStateWithLifecycle(null)

    // Pauta semanal: sólo aplica a quien trabaja dentro de un parking.
    val mantenciones by remember(parking?.id) {
        if (parking != null) repo.mantenciones(parking.id) else flowOf(emptyList<Mantencion>())
    }.collectAsStateWithLifecycle(emptyList())
    val pautaPendiente: Boolean? =
        if (parking != null && capacidades.registrarMantencion) {
            mantenciones.none { it.semana == SemanaOperacional.actual().clave }
        } else null

    // Agenda de hoy para la pantalla de turno.
    val agendaHoy by remember(parking?.id) {
        if (parking != null) {
            repo.agenda(parking.id).map {
                AgendaReglas.delDia(it, LocalDate.now(AgendaReglas.ZONA), AgendaReglas.ZONA)
            }
        } else flowOf(emptyList<Ocurrencia>())
    }.collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(parking?.id) {
        repo.sincronizarAgenda()
        parking?.let { repo.sincronizarMantenciones(it.id) }
    }

    // Los plazos corren con el reloj: se recalculan cada minuto.
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(60_000); ahora = System.currentTimeMillis() }
    }

    val secciones = seccionesDe(usuario.rol)
    val inicio = secciones.first()
    val irASeccion: (Seccion) -> Unit = { seccion ->
        nav.navigate(seccion.ruta) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(parking?.nombre ?: "Red de parkings", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${usuario.nombre} · ${usuario.rol.etiqueta}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    if (rutaActual?.route in RUTAS_DE_DETALLE) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { menuAbierto = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Más opciones")
                    }
                    DropdownMenu(
                        expanded = menuAbierto,
                        onDismissRequest = { menuAbierto = false }
                    ) {
                        if (parking != null && sesion.parkingsDisponibles.size > 1) {
                            DropdownMenuItem(
                                text = { Text("Cambiar estacionamiento") },
                                onClick = { menuAbierto = false; sesionVm.cambiarParking() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Mi perfil") },
                            onClick = { menuAbierto = false; nav.navigate(RUTA_PERFIL) }
                        )
                        DropdownMenuItem(
                            text = { Text("Servidor") },
                            onClick = { menuAbierto = false; nav.navigate(RUTA_SERVIDOR) }
                        )
                        DropdownMenuItem(
                            text = { Text("Cerrar sesión") },
                            onClick = { menuAbierto = false; sesionVm.cerrarSesion() }
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (rutaActual?.route !in RUTAS_DE_DETALLE) {
                NavigationBar {
                    secciones.forEach { seccion ->
                        val seleccionada = rutaActual?.hierarchy?.any { it.route == seccion.ruta } == true
                        NavigationBarItem(
                            selected = seleccionada,
                            onClick = { irASeccion(seccion) },
                            icon = {
                                val abiertas = visibles.count { it.abierto }
                                val conInsignia = seccion == Seccion.INCIDENCIAS ||
                                    seccion == Seccion.TICKETS || seccion == Seccion.ALERTAS
                                if (conInsignia && abiertas > 0) {
                                    BadgedBox(badge = { Badge { Text("$abiertas") } }) {
                                        Icon(seccion.icono, contentDescription = null)
                                    }
                                } else {
                                    Icon(seccion.icono, contentDescription = null)
                                }
                            },
                            label = { Text(seccion.etiqueta) }
                        )
                    }
                }
            }
        }
    ) { relleno ->
        Box(Modifier.fillMaxSize().padding(relleno)) {
            NavHost(
                navController = nav,
                startDestination = inicio.ruta,
                // Transición compartida entre pestañas: fluidez, no decoración.
                enterTransition = { fadeIn(tween(220)) },
                exitTransition = { fadeOut(tween(180)) }
            ) {
                // ------------------------- Operación de terreno -------------------------
                composable(Seccion.ESTADO.ruta) {
                    val p = parking ?: return@composable
                    // Sincroniza con los microservicios propios y consulta el
                    // clima del sector en la API externa.
                    val estadoVm: EstadoViewModel = viewModel(
                        factory = EstadoViewModel.factory(repo, p),
                        key = p.id
                    )
                    val conexion by estadoVm.estado.collectAsStateWithLifecycle()
                    EstadoScreen(
                        tickets = visibles,
                        parkingId = p.id,
                        equiposVisibles = equipos,
                        puedeReportar = capacidades.crearTicket,
                        ultimaRonda = ultimaRonda,
                        conexion = conexion,
                        alRefrescar = estadoVm::refrescar,
                        alReportar = { nav.navigate(rutaNuevo()) },
                        alIniciarRonda = { nav.navigate(RUTA_RONDA) },
                        alAbrirEquipo = { equipo ->
                            // Si el equipo ya tiene una incidencia abierta se
                            // muestra esa, en vez de duplicar el reporte.
                            val abierto = visibles.firstOrNull { it.equipoId == equipo.id && it.abierto }
                            if (abierto != null) nav.navigate(rutaTicket(abierto.id))
                            else nav.navigate(rutaNuevo(equipo.id))
                        },
                        agendaHoy = agendaHoy,
                        alAbrirAgenda = { irASeccion(Seccion.AGENDA) }
                    )
                }
                composable(Seccion.INCIDENCIAS.ruta) {
                    IncidenciasScreen(tickets = visibles, alAbrir = { nav.navigate(rutaTicket(it.id)) })
                }
                composable(Seccion.SOPORTE.ruta) {
                    SoporteScreen(
                        alLlamar = {
                            context.startActivity(
                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:+56200000000"))
                            )
                        }
                    )
                }

                // ------------------------------- Agenda ---------------------------------
                composable(Seccion.AGENDA.ruta) {
                    val idsAgenda: Set<String>? = when {
                        parking != null -> setOf(parking.id)
                        usuario.accedeATodos -> null
                        else -> usuario.parkings.toSet()
                    }
                    val agendaVm: AgendaViewModel = viewModel(
                        factory = AgendaViewModel.factory(repo, idsAgenda),
                        key = "agenda-${usuario.rut}-${parking?.id}"
                    )
                    val agenda by agendaVm.estado.collectAsStateWithLifecycle()
                    AgendaScreen(
                        estado = agenda,
                        nombresParking = nombresParking.takeIf { parking == null },
                        puedeCompletar = capacidades.registrarMantencion || capacidades.registrarIntervencion,
                        puedeProgramar = capacidades.programar,
                        pautaPendiente = pautaPendiente,
                        alElegirDia = agendaVm::elegirDia,
                        alAbrirEvento = { nav.navigate(rutaEvento(it)) },
                        alCompletar = agendaVm::completar,
                        alQuitar = agendaVm::quitar,
                        alProgramar = { nav.navigate(RUTA_PROGRAMAR) },
                        alAbrirPauta = { nav.navigate(RUTA_MANTENCION) },
                        alRefrescar = agendaVm::refrescar
                    )
                }
                composable(RUTA_EVENTO, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entrada ->
                    val id = entrada.arguments?.getLong("id") ?: 0L
                    val eventoVm: EventoViewModel =
                        viewModel(factory = EventoViewModel.factory(repo, id), key = "evento-$id")
                    EventoScreen(
                        vm = eventoVm,
                        puedeMarcar = capacidades.registrarMantencion,
                        alReportar = { nav.navigate(rutaNuevo()) }
                    )
                }
                composable(RUTA_PERFIL) {
                    val perfilVm: PerfilViewModel = viewModel(
                        factory = PerfilViewModel.factory(repo, usuario, sesionVm::actualizarUsuario),
                        key = "perfil-${usuario.rut}"
                    )
                    PerfilScreen(vm = perfilVm, rut = usuario.rut, rol = usuario.rol.etiqueta)
                }
                composable(RUTA_SERVIDOR) {
                    ServidorScreen(
                        vm = servidorVm,
                        alPedirPermiso = { pedirPermisoDeRed.launch(PermisoRedLocal.NOMBRE) }
                    )
                }
                composable(RUTA_PROGRAMAR) {
                    val programarVm: ProgramarViewModel = viewModel(
                        factory = ProgramarViewModel.factory(repo, accesibles, parking?.id),
                        key = "programar-${usuario.rut}-${accesibles.size}"
                    )
                    ProgramarScreen(
                        vm = programarVm,
                        parkings = accesibles,
                        autor = usuario.nombre,
                        alTerminar = { nav.popBackStack() }
                    )
                }
                composable(RUTA_MANTENCION) {
                    val p = parking ?: return@composable
                    val mantVm: MantencionViewModel = viewModel(
                        factory = MantencionViewModel.factory(
                            repo = repo,
                            parkingId = p.id,
                            puedeRegistrar = capacidades.registrarMantencion
                        ),
                        // La clave incluye al usuario, no solo al parking: sus
                        // permisos se fijan al crear el modelo, así que al
                        // cambiar de persona hay que empezar uno nuevo.
                        key = "${usuario.rut}-${p.id}"
                    )
                    val activity = context as FragmentActivity
                    MantencionScreen(
                        vm = mantVm,
                        autor = usuario.nombre,
                        alPedirFirma = {
                            Biometria.firmar(
                                activity = activity,
                                titulo = "Firmar pauta de mantención",
                                subtitulo = "Confirma tu identidad para dejar constancia",
                                alExito = mantVm::firmaConfirmada,
                                alFallar = mantVm::firmaRechazada
                            )
                        }
                    )
                }

                // ------------------------------ Supervisión -----------------------------
                composable(Seccion.RED.ruta) {
                    SupervisionScreen(
                        tickets = visibles,
                        parkings = accesibles,
                        equipos = equipos,
                        ahora = ahora,
                        alVerAlertas = { irASeccion(Seccion.ALERTAS) },
                        alAbrirTicket = { nav.navigate(rutaTicket(it.id)) }
                    )
                }
                composable(Seccion.ALERTAS.ruta) {
                    val alertasVm: AlertasViewModel = viewModel(factory = AlertasViewModel.factory(repo))
                    AlertasScreen(
                        vm = alertasVm,
                        tickets = visibles,
                        nombresParking = nombresParking,
                        puedeAsignar = capacidades.asignar,
                        puedeEscalar = capacidades.escalar,
                        autor = usuario.nombre,
                        alAbrir = { nav.navigate(rutaTicket(it.id)) }
                    )
                }
                composable(Seccion.REPORTES.ruta) {
                    val reportesVm: ReportesViewModel = viewModel(
                        factory = ReportesViewModel.factory(repo, accesibles),
                        key = "reportes-${usuario.rut}-${accesibles.size}"
                    )
                    ReportesScreen(reportesVm)
                }

                // -------------------------------- Proveedor -----------------------------
                composable(Seccion.SERVICIOS.ruta) {
                    val servicios = remember(equipos, visibles, accesibles) {
                        Servicios.resumen(equipos, visibles, accesibles.map { it.id })
                    }
                    ServiciosScreen(
                        servicios = servicios,
                        pendientes = visibles
                            .filter { it.abierto }
                            .sortedByDescending { Sla.consumido(it, ahora) },
                        nombresParking = nombresParking,
                        ahora = ahora,
                        alAbrirTicket = { nav.navigate(rutaTicket(it.id)) }
                    )
                }

                // ----------------------------- Detalles compartidos ---------------------
                composable(
                    RUTA_RONDA,
                    enterTransition = {
                        slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260))
                    },
                    exitTransition = {
                        slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(220))
                    }
                ) {
                    val p = parking ?: return@composable
                    val rondaVm: RondaViewModel =
                        viewModel(
                            factory = RondaViewModel.factory(repo, equipos),
                            // La ronda copia la lista al crearse: si la dotación cambia
                            // (por ejemplo, llega la del servidor) debe armarse de nuevo.
                            key = "ronda-${usuario.rut}-${equipos.size}"
                        )
                    RondaScreen(
                        vm = rondaVm,
                        parkingId = p.id,
                        autor = usuario.nombre,
                        alReportar = { nav.navigate(rutaNuevo()) },
                        alTerminar = { nav.popBackStack() }
                    )
                }
                composable(
                    RUTA_TICKET,
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                    enterTransition = {
                        slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260))
                    },
                    exitTransition = {
                        slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(220))
                    }
                ) { entrada ->
                    val id = entrada.arguments?.getString("id").orEmpty()
                    val ticketVm: TicketViewModel =
                        viewModel(factory = TicketViewModel.factory(repo, id), key = id)
                    TicketScreen(
                        vm = ticketVm,
                        capacidades = capacidades,
                        autor = usuario.nombre,
                        // Eliminada en el servicio: esta pantalla ya no aplica.
                        alEliminar = { nav.popBackStack() }
                    )
                }
                composable(
                    RUTA_NUEVO,
                    arguments = listOf(
                        navArgument("equipoId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    ),
                    enterTransition = {
                        slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(260))
                    },
                    exitTransition = {
                        slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(220))
                    }
                ) { entrada ->
                    val p = parking ?: return@composable
                    val equipoInicial = entrada.arguments?.getString("equipoId")
                    val nuevoVm: NuevoTicketViewModel =
                        viewModel(factory = NuevoTicketViewModel.factory(repo, equipoInicial))
                    NuevoTicketScreen(
                        vm = nuevoVm,
                        equiposVisibles = equipos,
                        parkingId = p.id,
                        autor = usuario.nombre,
                        alCrear = { nav.popBackStack() }
                    )
                }
            }
        }
    }
}
