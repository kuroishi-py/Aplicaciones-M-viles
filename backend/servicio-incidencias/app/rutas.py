"""
Endpoints HTTP del microservicio de incidencias.

Las rutas sólo traducen: reciben el cuerpo ya validado por Pydantic, llaman al
repositorio y convierten las excepciones del dominio en códigos HTTP.
"""
from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy.orm import Session

from . import esquemas, repositorio
from .base_datos import obtener_sesion

router = APIRouter(prefix="/api/v1", tags=["incidencias"])


def _no_encontrado(ticket_id: str) -> HTTPException:
    return HTTPException(
        status_code=status.HTTP_404_NOT_FOUND,
        detail=f"No existe el ticket {ticket_id}.",
    )


@router.get("/tickets", response_model=list[esquemas.TicketSalida], summary="Lista incidencias")
def listar_tickets(
    parking_id: str | None = Query(default=None, description="Filtra por parking"),
    estado: esquemas.EstadoTicket | None = Query(default=None, description="Filtra por estado"),
    solo_abiertos: bool = Query(default=False, description="Excluye las cerradas"),
    sesion: Session = Depends(obtener_sesion),
):
    return repositorio.listar_tickets(
        sesion,
        parking_id=parking_id,
        estado=estado.value if estado else None,
        solo_abiertos=solo_abiertos,
    )


@router.get("/tickets/{ticket_id}", response_model=esquemas.TicketSalida, summary="Detalle con historial")
def obtener_ticket(ticket_id: str, sesion: Session = Depends(obtener_sesion)):
    try:
        return repositorio.obtener_ticket(sesion, ticket_id)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)


@router.get(
    "/tickets/{ticket_id}/eventos",
    response_model=list[esquemas.EventoSalida],
    summary="Historial de eventos del ticket",
)
def eventos_del_ticket(ticket_id: str, sesion: Session = Depends(obtener_sesion)):
    try:
        return repositorio.eventos_de(sesion, ticket_id)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)


@router.post(
    "/tickets",
    response_model=esquemas.TicketSalida,
    status_code=status.HTTP_201_CREATED,
    summary="Crea una incidencia (C del CRUD)",
)
def crear_ticket(datos: esquemas.TicketCrear, sesion: Session = Depends(obtener_sesion)):
    return repositorio.crear_ticket(sesion, datos)


@router.put(
    "/tickets/{ticket_id}",
    response_model=esquemas.TicketSalida,
    summary="Actualiza falla, severidad, observación o evidencia (U del CRUD)",
)
def actualizar_ticket(
    ticket_id: str,
    datos: esquemas.TicketActualizar,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.actualizar_ticket(sesion, ticket_id, datos)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)


@router.patch(
    "/tickets/{ticket_id}/intervencion",
    response_model=esquemas.TicketSalida,
    summary="Marca la incidencia como en intervención",
)
def registrar_intervencion(
    ticket_id: str,
    datos: esquemas.IntervencionEntrada,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.registrar_intervencion(
            sesion,
            ticket_id,
            datos.autor,
            diagnostico=datos.diagnostico,
            accion=datos.accion,
            requiere_visita=datos.requiere_visita,
        )
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)
    except repositorio.TicketYaCerrado:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="La incidencia ya está cerrada: no admite intervención.",
        )


@router.patch(
    "/tickets/{ticket_id}/asignacion",
    response_model=esquemas.TicketSalida,
    summary="Asigna la incidencia a un proveedor o equipo",
)
def asignar_ticket(
    ticket_id: str,
    datos: esquemas.AsignacionEntrada,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.asignar_ticket(sesion, ticket_id, datos.asignado_a, datos.autor)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)
    except repositorio.TicketYaCerrado:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="La incidencia ya está cerrada: no admite asignación.",
        )


@router.patch(
    "/tickets/{ticket_id}/escalamiento",
    response_model=esquemas.TicketSalida,
    summary="Supervisión escala la incidencia",
)
def escalar_ticket(
    ticket_id: str,
    datos: esquemas.EscalamientoEntrada,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.escalar_ticket(sesion, ticket_id, datos.autor, datos.motivo)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)
    except repositorio.TicketYaCerrado:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="La incidencia ya está cerrada: no admite escalamiento.",
        )


@router.patch(
    "/tickets/{ticket_id}/cierre",
    response_model=esquemas.TicketSalida,
    summary="Cierra la incidencia con su resolución",
)
def cerrar_ticket(
    ticket_id: str,
    datos: esquemas.CierreEntrada,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.cerrar_ticket(sesion, ticket_id, datos.resolucion.strip(), datos.autor)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)
    except repositorio.TicketYaCerrado:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="La incidencia ya estaba cerrada.",
        )


@router.post(
    "/tickets/{ticket_id}/eventos",
    response_model=esquemas.EventoSalida,
    status_code=status.HTTP_201_CREATED,
    summary="Agrega una nota al historial",
)
def agregar_nota(
    ticket_id: str,
    datos: esquemas.NotaEntrada,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.agregar_nota(sesion, ticket_id, datos.nota.strip(), datos.autor)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)


@router.delete(
    "/tickets/{ticket_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Elimina la incidencia y su historial (D del CRUD)",
)
def eliminar_ticket(ticket_id: str, sesion: Session = Depends(obtener_sesion)):
    try:
        repositorio.eliminar_ticket(sesion, ticket_id)
    except repositorio.TicketNoEncontrado:
        raise _no_encontrado(ticket_id)


@router.get(
    "/parkings/{parking_id}/semaforo",
    response_model=esquemas.SemaforoSalida,
    summary="Semáforo operacional calculado en el servidor",
)
def semaforo_del_parking(parking_id: str, sesion: Session = Depends(obtener_sesion)):
    return repositorio.semaforo(sesion, parking_id)
