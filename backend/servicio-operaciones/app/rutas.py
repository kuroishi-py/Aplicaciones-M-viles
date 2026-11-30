"""Endpoints HTTP del microservicio de operaciones."""
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy.orm import Session

from . import catalogos, esquemas, repositorio
from .base_datos import obtener_sesion

router = APIRouter(prefix="/api/v1", tags=["operaciones"])


def _no_encontrado(que: str) -> HTTPException:
    return HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"No existe {que}.")


def semana_iso(momento: datetime | None = None) -> str:
    """Clave de la semana operacional, por ejemplo 2026-W48."""
    momento = momento or datetime.now(timezone.utc)
    anio, semana, _ = momento.isocalendar()
    return f"{anio}-W{semana:02d}"


# --------------------------------------------------------------------------- #
# Parkings y catálogos
# --------------------------------------------------------------------------- #

@router.get("/parkings", response_model=list[esquemas.ParkingSalida], summary="Red de estacionamientos")
def listar_parkings(
    solo_activos: bool = Query(default=True),
    sesion: Session = Depends(obtener_sesion),
):
    return repositorio.listar_parkings(sesion, solo_activos=solo_activos)


@router.get("/parkings/{parking_id}", response_model=esquemas.ParkingSalida, summary="Un parking")
def obtener_parking(parking_id: str, sesion: Session = Depends(obtener_sesion)):
    try:
        return repositorio.obtener_parking(sesion, parking_id)
    except repositorio.NoEncontrado:
        raise _no_encontrado(f"el parking {parking_id}")


@router.post(
    "/parkings",
    response_model=esquemas.ParkingSalida,
    status_code=status.HTTP_201_CREATED,
    summary="Incorpora un parking a la red",
)
def crear_parking(datos: esquemas.ParkingCrear, sesion: Session = Depends(obtener_sesion)):
    try:
        return repositorio.crear_parking(sesion, datos)
    except repositorio.YaExiste:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=f"El parking {datos.id} ya está en la red.",
        )


@router.get("/equipos", response_model=list[esquemas.EquipoSalida], summary="Dotación de equipos")
def listar_equipos():
    return catalogos.EQUIPOS


@router.get("/pauta", response_model=list[esquemas.ItemPautaSalida], summary="Ítems de la pauta semanal")
def listar_items_pauta():
    return catalogos.ITEMS_PAUTA


# --------------------------------------------------------------------------- #
# Rondas de turno
# --------------------------------------------------------------------------- #

@router.get("/rondas", response_model=list[esquemas.RondaSalida], summary="Rondas de un parking")
def listar_rondas(
    parking_id: str = Query(..., description="Parking cuyas rondas se piden"),
    sesion: Session = Depends(obtener_sesion),
):
    return repositorio.listar_rondas(sesion, parking_id)


@router.get(
    "/rondas/ultima",
    response_model=esquemas.RondaSalida | None,
    summary="Última ronda registrada en el parking",
)
def ultima_ronda(
    parking_id: str = Query(...),
    sesion: Session = Depends(obtener_sesion),
):
    return repositorio.ultima_ronda(sesion, parking_id)


@router.post(
    "/rondas",
    response_model=esquemas.RondaSalida,
    status_code=status.HTTP_201_CREATED,
    summary="Registra la ronda de turno",
)
def crear_ronda(datos: esquemas.RondaCrear, sesion: Session = Depends(obtener_sesion)):
    return repositorio.crear_ronda(sesion, datos)


@router.delete(
    "/rondas/{ronda_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Elimina una ronda registrada por error",
)
def eliminar_ronda(ronda_id: int, sesion: Session = Depends(obtener_sesion)):
    try:
        repositorio.eliminar_ronda(sesion, ronda_id)
    except repositorio.NoEncontrado:
        raise _no_encontrado(f"la ronda {ronda_id}")


# --------------------------------------------------------------------------- #
# Pauta de mantención
# --------------------------------------------------------------------------- #

@router.get(
    "/mantenciones",
    response_model=list[esquemas.MantencionSalida],
    summary="Historial de pautas del parking",
)
def listar_mantenciones(
    parking_id: str = Query(...),
    sesion: Session = Depends(obtener_sesion),
):
    return repositorio.listar_mantenciones(sesion, parking_id)


@router.post(
    "/mantenciones",
    response_model=esquemas.MantencionSalida,
    status_code=status.HTTP_201_CREATED,
    summary="Registra la pauta de la semana",
)
def guardar_mantencion(datos: esquemas.MantencionCrear, sesion: Session = Depends(obtener_sesion)):
    return repositorio.guardar_mantencion(sesion, datos)


@router.put(
    "/mantenciones/{mantencion_id}",
    response_model=esquemas.MantencionSalida,
    summary="Corrige una pauta ya registrada",
)
def actualizar_mantencion(
    mantencion_id: int,
    datos: esquemas.MantencionActualizar,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.actualizar_mantencion(sesion, mantencion_id, datos)
    except repositorio.NoEncontrado:
        raise _no_encontrado(f"la mantención {mantencion_id}")


@router.delete(
    "/mantenciones/{mantencion_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Elimina una pauta registrada por error",
)
def eliminar_mantencion(mantencion_id: int, sesion: Session = Depends(obtener_sesion)):
    try:
        repositorio.eliminar_mantencion(sesion, mantencion_id)
    except repositorio.NoEncontrado:
        raise _no_encontrado(f"la mantención {mantencion_id}")


@router.get(
    "/parkings/{parking_id}/cumplimiento",
    response_model=esquemas.CumplimientoSalida,
    summary="Indicador de cumplimiento de la pauta semanal",
)
def cumplimiento(parking_id: str, sesion: Session = Depends(obtener_sesion)):
    return repositorio.cumplimiento(sesion, parking_id, semana_iso())


# --------------------------------------------------------------------------- #
# Agenda: mantención programada y eventos
# --------------------------------------------------------------------------- #

@router.get(
    "/agenda",
    response_model=list[esquemas.AgendaSalida],
    summary="Mantenciones programadas y eventos",
)
def listar_agenda(
    parking_id: str | None = Query(default=None, description="Filtra por parking"),
    desde: datetime | None = Query(default=None, description="Omite lo anterior a esta fecha"),
    sesion: Session = Depends(obtener_sesion),
):
    return repositorio.listar_agenda(sesion, parking_id=parking_id, desde=desde)


@router.post(
    "/agenda",
    response_model=esquemas.AgendaSalida,
    status_code=status.HTTP_201_CREATED,
    summary="Programa una mantención o un evento",
)
def crear_agenda(datos: esquemas.AgendaCrear, sesion: Session = Depends(obtener_sesion)):
    try:
        return repositorio.crear_agenda(sesion, datos)
    except repositorio.NoEncontrado:
        raise _no_encontrado(f"el parking {datos.parking_id}")


@router.put(
    "/agenda/{agenda_id}",
    response_model=esquemas.AgendaSalida,
    summary="Marca como hecha o tilda la preparación previa",
)
def actualizar_agenda(
    agenda_id: int,
    datos: esquemas.AgendaActualizar,
    sesion: Session = Depends(obtener_sesion),
):
    try:
        return repositorio.actualizar_agenda(sesion, agenda_id, datos)
    except repositorio.NoEncontrado:
        raise _no_encontrado(f"la entrada de agenda {agenda_id}")


@router.delete(
    "/agenda/{agenda_id}",
    status_code=status.HTTP_204_NO_CONTENT,
    summary="Quita una entrada de la agenda",
)
def eliminar_agenda(agenda_id: int, sesion: Session = Depends(obtener_sesion)):
    try:
        repositorio.eliminar_agenda(sesion, agenda_id)
    except repositorio.NoEncontrado:
        raise _no_encontrado(f"la entrada de agenda {agenda_id}")
