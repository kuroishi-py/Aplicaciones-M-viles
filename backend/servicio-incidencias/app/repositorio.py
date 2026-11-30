"""
Acceso a datos y reglas del servicio de incidencias.

Las rutas no hablan con SQLAlchemy directamente: piden aquí. Así la lógica se
prueba sin levantar el servidor HTTP, y si mañana cambia el motor de base de
datos, las rutas no se enteran.
"""
from datetime import datetime, timezone

from sqlalchemy import select
from sqlalchemy.orm import Session

from . import esquemas
from .modelos import Evento, Ticket

ESTADOS_ABIERTOS = ("ESCALADO", "EN_INTERVENCION")

# Orden de gravedad: el semáforo del parking es la peor severidad abierta.
GRAVEDAD = {"OPERATIVO": 0, "DEGRADADO": 1, "FUERA_DE_SERVICIO": 2}


def ahora() -> datetime:
    return datetime.now(timezone.utc)


class TicketNoEncontrado(Exception):
    """El ticket pedido no existe en la base."""


class TicketYaCerrado(Exception):
    """No se puede intervenir ni volver a cerrar un ticket cerrado."""


# --------------------------------------------------------------------------- #
# Lectura
# --------------------------------------------------------------------------- #

def listar_tickets(
    sesion: Session,
    parking_id: str | None = None,
    estado: str | None = None,
    solo_abiertos: bool = False,
) -> list[Ticket]:
    consulta = select(Ticket).order_by(Ticket.creado.desc())
    if parking_id:
        consulta = consulta.where(Ticket.parking_id == parking_id)
    if estado:
        consulta = consulta.where(Ticket.estado == estado)
    if solo_abiertos:
        consulta = consulta.where(Ticket.estado.in_(ESTADOS_ABIERTOS))
    return list(sesion.scalars(consulta))


def obtener_ticket(sesion: Session, ticket_id: str) -> Ticket:
    ticket = sesion.get(Ticket, ticket_id)
    if ticket is None:
        raise TicketNoEncontrado(ticket_id)
    return ticket


def eventos_de(sesion: Session, ticket_id: str) -> list[Evento]:
    obtener_ticket(sesion, ticket_id)  # valida que exista
    consulta = select(Evento).where(Evento.ticket_id == ticket_id).order_by(Evento.instante)
    return list(sesion.scalars(consulta))


# --------------------------------------------------------------------------- #
# Escritura
# --------------------------------------------------------------------------- #

def siguiente_id(sesion: Session, anio: int | None = None) -> str:
    """
    Correlativo anual con el mismo formato que usa la app: SAU-2026-0001.

    Se calcula sobre el máximo existente del año en curso, de modo que el
    identificador sigue siendo legible para quien atiende el SAU por teléfono.
    """
    anio = anio or ahora().year
    prefijo = f"SAU-{anio}-"
    ids = sesion.scalars(select(Ticket.id).where(Ticket.id.like(f"{prefijo}%")))

    correlativos = []
    for identificador in ids:
        sufijo = identificador[len(prefijo):]
        if sufijo.isdigit():
            correlativos.append(int(sufijo))

    return f"{prefijo}{(max(correlativos, default=0) + 1):04d}"


def registrar_evento(sesion: Session, ticket_id: str, autor: str, detalle: str) -> Evento:
    evento = Evento(ticket_id=ticket_id, instante=ahora(), autor=autor, detalle=detalle)
    sesion.add(evento)
    return evento


ETIQUETA_SEVERIDAD = {
    "OPERATIVO": "Operativo",
    "DEGRADADO": "Degradado",
    "FUERA_DE_SERVICIO": "Fuera de servicio",
}


def crear_ticket(sesion: Session, datos: esquemas.TicketCrear) -> Ticket:
    ticket = Ticket(
        id=siguiente_id(sesion),
        parking_id=datos.parking_id,
        equipo_id=datos.equipo_id,
        falla=datos.falla,
        severidad=datos.severidad.value,
        estado="ESCALADO",
        autor=datos.autor,
        observacion=datos.observacion,
        creado=ahora(),
        cerrado=None,
        foto_uri=datos.foto_uri,
    )
    sesion.add(ticket)
    sesion.flush()  # necesita el id antes de colgarle los eventos

    etiqueta = ETIQUETA_SEVERIDAD[datos.severidad.value]
    registrar_evento(sesion, ticket.id, datos.autor, f"Ticket creado desde la app ({etiqueta}).")
    registrar_evento(sesion, ticket.id, "Sistema", "Ticket recibido y escalado al SAU.")

    sesion.commit()
    sesion.refresh(ticket)
    return ticket


def actualizar_ticket(sesion: Session, ticket_id: str, datos: esquemas.TicketActualizar) -> Ticket:
    ticket = obtener_ticket(sesion, ticket_id)
    cambios: list[str] = []

    if datos.falla is not None and datos.falla != ticket.falla:
        cambios.append(f"falla: «{ticket.falla}» → «{datos.falla}»")
        ticket.falla = datos.falla
    if datos.severidad is not None and datos.severidad.value != ticket.severidad:
        anterior = ETIQUETA_SEVERIDAD[ticket.severidad]
        nueva = ETIQUETA_SEVERIDAD[datos.severidad.value]
        cambios.append(f"severidad: {anterior} → {nueva}")
        ticket.severidad = datos.severidad.value
    if datos.observacion is not None and datos.observacion != ticket.observacion:
        cambios.append("se actualizó la observación")
        ticket.observacion = datos.observacion
    if datos.foto_uri is not None and datos.foto_uri != ticket.foto_uri:
        cambios.append("se adjuntó nueva evidencia")
        ticket.foto_uri = datos.foto_uri

    if cambios:
        registrar_evento(sesion, ticket.id, "Sistema", "Actualización: " + "; ".join(cambios) + ".")

    sesion.commit()
    sesion.refresh(ticket)
    return ticket


def registrar_intervencion(
    sesion: Session,
    ticket_id: str,
    autor: str,
    diagnostico: str | None = None,
    accion: str | None = None,
    requiere_visita: bool = False,
) -> Ticket:
    ticket = obtener_ticket(sesion, ticket_id)
    if ticket.estado == "CERRADO":
        raise TicketYaCerrado(ticket_id)
    ticket.estado = "EN_INTERVENCION"

    detalle = "Intervención registrada en el sitio."
    if diagnostico and diagnostico.strip():
        detalle += f" Diagnóstico: {diagnostico.strip()}."
    if accion and accion.strip():
        detalle += f" Acción: {accion.strip()}."
    if requiere_visita:
        detalle += " Requiere nueva visita."
    registrar_evento(sesion, ticket.id, autor, detalle)
    sesion.commit()
    sesion.refresh(ticket)
    return ticket


def asignar_ticket(sesion: Session, ticket_id: str, asignado_a: str, autor: str) -> Ticket:
    """Supervisión indica quién debe atender la incidencia."""
    ticket = obtener_ticket(sesion, ticket_id)
    if ticket.estado == "CERRADO":
        raise TicketYaCerrado(ticket_id)
    ticket.asignado_a = asignado_a.strip()
    registrar_evento(sesion, ticket.id, autor, f"Asignada a {ticket.asignado_a}.")
    sesion.commit()
    sesion.refresh(ticket)
    return ticket


def escalar_ticket(sesion: Session, ticket_id: str, autor: str, motivo: str = "") -> Ticket:
    """Deja constancia de que supervisión escaló la incidencia por encima del SAU."""
    ticket = obtener_ticket(sesion, ticket_id)
    if ticket.estado == "CERRADO":
        raise TicketYaCerrado(ticket_id)
    detalle = "Escalada por supervisión."
    if motivo.strip():
        detalle += f" Motivo: {motivo.strip()}."
    registrar_evento(sesion, ticket.id, autor, detalle)
    sesion.commit()
    sesion.refresh(ticket)
    return ticket


def cerrar_ticket(sesion: Session, ticket_id: str, resolucion: str, autor: str) -> Ticket:
    ticket = obtener_ticket(sesion, ticket_id)
    if ticket.estado == "CERRADO":
        raise TicketYaCerrado(ticket_id)
    ticket.estado = "CERRADO"
    ticket.cerrado = ahora()
    registrar_evento(sesion, ticket.id, autor, f"Cierre: {resolucion}")
    sesion.commit()
    sesion.refresh(ticket)
    return ticket


def agregar_nota(sesion: Session, ticket_id: str, nota: str, autor: str) -> Evento:
    obtener_ticket(sesion, ticket_id)
    evento = registrar_evento(sesion, ticket_id, autor, f"Nota: {nota}")
    sesion.commit()
    sesion.refresh(evento)
    return evento


def eliminar_ticket(sesion: Session, ticket_id: str) -> None:
    """Borra el ticket y, en cascada, todo su historial de eventos."""
    ticket = obtener_ticket(sesion, ticket_id)
    sesion.delete(ticket)
    sesion.commit()


# --------------------------------------------------------------------------- #
# Métrica de negocio
# --------------------------------------------------------------------------- #

def semaforo(sesion: Session, parking_id: str) -> esquemas.SemaforoSalida:
    """
    Semáforo operacional del parking: la peor severidad entre sus tickets
    abiertos. Se calcula en el servidor para que la app, el panel web o
    cualquier otro cliente vean exactamente el mismo número.
    """
    abiertos = listar_tickets(sesion, parking_id=parking_id, solo_abiertos=True)
    if not abiertos:
        return esquemas.SemaforoSalida(
            parking_id=parking_id,
            severidad=esquemas.Severidad.OPERATIVO,
            tickets_abiertos=0,
            equipos_afectados=[],
        )
    peor = max(abiertos, key=lambda t: GRAVEDAD.get(t.severidad, 0)).severidad
    return esquemas.SemaforoSalida(
        parking_id=parking_id,
        severidad=esquemas.Severidad(peor),
        tickets_abiertos=len(abiertos),
        equipos_afectados=sorted({t.equipo_id for t in abiertos}),
    )
