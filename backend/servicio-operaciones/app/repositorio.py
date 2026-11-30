"""
Acceso a datos y reglas del servicio de operaciones.
"""
from datetime import datetime, timezone

from sqlalchemy import select
from sqlalchemy.orm import Session

from . import esquemas
from .modelos import Agenda, Mantencion, Parking, Ronda


def ahora() -> datetime:
    return datetime.now(timezone.utc)


class NoEncontrado(Exception):
    """El recurso pedido no existe."""


class YaExiste(Exception):
    """Choca con una restricción de unicidad del negocio."""


# --------------------------------------------------------------------------- #
# Parkings
# --------------------------------------------------------------------------- #

def listar_parkings(sesion: Session, solo_activos: bool = True) -> list[Parking]:
    consulta = select(Parking).order_by(Parking.nombre)
    if solo_activos:
        consulta = consulta.where(Parking.activo.is_(True))
    return list(sesion.scalars(consulta))


def obtener_parking(sesion: Session, parking_id: str) -> Parking:
    parking = sesion.get(Parking, parking_id)
    if parking is None:
        raise NoEncontrado(parking_id)
    return parking


def crear_parking(sesion: Session, datos: esquemas.ParkingCrear) -> Parking:
    if sesion.get(Parking, datos.id) is not None:
        raise YaExiste(datos.id)
    parking = Parking(**datos.model_dump())
    sesion.add(parking)
    sesion.commit()
    sesion.refresh(parking)
    return parking


# --------------------------------------------------------------------------- #
# Rondas
# --------------------------------------------------------------------------- #

def _con_conteos(ronda: Ronda) -> esquemas.RondaSalida:
    valores = list(ronda.resultados.values())
    return esquemas.RondaSalida(
        id=ronda.id,
        parking_id=ronda.parking_id,
        autor=ronda.autor,
        instante=ronda.instante,
        resultados=ronda.resultados,
        conformes=sum(1 for v in valores if v == "CONFORME"),
        observados=sum(1 for v in valores if v == "OBSERVADO"),
    )


def listar_rondas(sesion: Session, parking_id: str) -> list[esquemas.RondaSalida]:
    consulta = (
        select(Ronda).where(Ronda.parking_id == parking_id).order_by(Ronda.instante.desc())
    )
    return [_con_conteos(r) for r in sesion.scalars(consulta)]


def ultima_ronda(sesion: Session, parking_id: str) -> esquemas.RondaSalida | None:
    consulta = (
        select(Ronda)
        .where(Ronda.parking_id == parking_id)
        .order_by(Ronda.instante.desc())
        .limit(1)
    )
    ronda = sesion.scalars(consulta).first()
    return _con_conteos(ronda) if ronda else None


def crear_ronda(sesion: Session, datos: esquemas.RondaCrear) -> esquemas.RondaSalida:
    ronda = Ronda(
        parking_id=datos.parking_id,
        autor=datos.autor,
        instante=ahora(),
        resultados={k: v.value for k, v in datos.resultados.items()},
    )
    sesion.add(ronda)
    sesion.commit()
    sesion.refresh(ronda)
    return _con_conteos(ronda)


def eliminar_ronda(sesion: Session, ronda_id: int) -> None:
    ronda = sesion.get(Ronda, ronda_id)
    if ronda is None:
        raise NoEncontrado(str(ronda_id))
    sesion.delete(ronda)
    sesion.commit()


# --------------------------------------------------------------------------- #
# Mantenciones
# --------------------------------------------------------------------------- #

def _mantencion_salida(m: Mantencion) -> esquemas.MantencionSalida:
    return esquemas.MantencionSalida(
        id=m.id,
        parking_id=m.parking_id,
        semana=m.semana,
        etiqueta_semana=m.etiqueta_semana,
        autor=m.autor,
        instante=m.instante,
        respuestas=m.respuestas,
        observacion=m.observacion,
        foto_uri=m.foto_uri,
        firmada_con_biometria=m.firmada_con_biometria,
        observados=sum(1 for v in m.respuestas.values() if v == "OBSERVADO"),
    )


def listar_mantenciones(sesion: Session, parking_id: str) -> list[esquemas.MantencionSalida]:
    consulta = (
        select(Mantencion)
        .where(Mantencion.parking_id == parking_id)
        .order_by(Mantencion.instante.desc())
    )
    return [_mantencion_salida(m) for m in sesion.scalars(consulta)]


def obtener_mantencion(sesion: Session, mantencion_id: int) -> Mantencion:
    mantencion = sesion.get(Mantencion, mantencion_id)
    if mantencion is None:
        raise NoEncontrado(str(mantencion_id))
    return mantencion


def guardar_mantencion(sesion: Session, datos: esquemas.MantencionCrear) -> esquemas.MantencionSalida:
    """
    Registra la pauta de la semana. Si ya existe la de ese parking y semana se
    sobrescribe: la pauta es un estado semanal, no un historial de intentos.
    """
    consulta = select(Mantencion).where(
        Mantencion.parking_id == datos.parking_id,
        Mantencion.semana == datos.semana,
    )
    existente = sesion.scalars(consulta).first()
    respuestas = {k: v.value for k, v in datos.respuestas.items()}

    if existente is not None:
        existente.etiqueta_semana = datos.etiqueta_semana
        existente.autor = datos.autor
        existente.instante = ahora()
        existente.respuestas = respuestas
        existente.observacion = datos.observacion
        existente.foto_uri = datos.foto_uri
        existente.firmada_con_biometria = datos.firmada_con_biometria
        sesion.commit()
        sesion.refresh(existente)
        return _mantencion_salida(existente)

    mantencion = Mantencion(
        parking_id=datos.parking_id,
        semana=datos.semana,
        etiqueta_semana=datos.etiqueta_semana,
        autor=datos.autor,
        instante=ahora(),
        respuestas=respuestas,
        observacion=datos.observacion,
        foto_uri=datos.foto_uri,
        firmada_con_biometria=datos.firmada_con_biometria,
    )
    sesion.add(mantencion)
    sesion.commit()
    sesion.refresh(mantencion)
    return _mantencion_salida(mantencion)


def actualizar_mantencion(
    sesion: Session, mantencion_id: int, datos: esquemas.MantencionActualizar
) -> esquemas.MantencionSalida:
    mantencion = obtener_mantencion(sesion, mantencion_id)
    if datos.observacion is not None:
        mantencion.observacion = datos.observacion.strip()
    if datos.foto_uri is not None:
        mantencion.foto_uri = datos.foto_uri
    if datos.respuestas is not None:
        mantencion.respuestas = {k: v.value for k, v in datos.respuestas.items()}
    sesion.commit()
    sesion.refresh(mantencion)
    return _mantencion_salida(mantencion)


def eliminar_mantencion(sesion: Session, mantencion_id: int) -> None:
    mantencion = obtener_mantencion(sesion, mantencion_id)
    sesion.delete(mantencion)
    sesion.commit()


def cumplimiento(sesion: Session, parking_id: str, semana_actual: str) -> esquemas.CumplimientoSalida:
    """Indicador para gerencia: ¿este parking lleva su pauta al día?"""
    registros = listar_mantenciones(sesion, parking_id)
    ultima = registros[0] if registros else None
    return esquemas.CumplimientoSalida(
        parking_id=parking_id,
        semanas_registradas=len(registros),
        ultima_semana=ultima.semana if ultima else None,
        items_observados=ultima.observados if ultima else 0,
        al_dia=bool(ultima and ultima.semana == semana_actual),
    )


# --------------------------------------------------------------------------- #
# Agenda: mantención programada y eventos
# --------------------------------------------------------------------------- #

def listar_agenda(
    sesion: Session,
    parking_id: str | None = None,
    desde: datetime | None = None,
) -> list[Agenda]:
    """
    Entradas de la agenda ordenadas por fecha. Las que se repiten se devuelven
    una sola vez (con su primera fecha): quien las dibuja decide en qué días
    cae cada ocurrencia, así el servicio no tiene que fabricar filas futuras.
    """
    consulta = select(Agenda).order_by(Agenda.inicio)
    if parking_id:
        consulta = consulta.where(Agenda.parking_id == parking_id)
    entradas = list(sesion.scalars(consulta))
    if desde is None:
        return entradas
    if desde.tzinfo is None:
        desde = desde.replace(tzinfo=timezone.utc)

    def vigente(e: Agenda) -> bool:
        inicio = e.inicio if e.inicio.tzinfo else e.inicio.replace(tzinfo=timezone.utc)
        return inicio >= desde or e.repeticion != "NUNCA"

    return [e for e in entradas if vigente(e)]


def obtener_agenda(sesion: Session, agenda_id: int) -> Agenda:
    entrada = sesion.get(Agenda, agenda_id)
    if entrada is None:
        raise NoEncontrado(agenda_id)
    return entrada


def crear_agenda(sesion: Session, datos: esquemas.AgendaCrear) -> Agenda:
    if sesion.get(Parking, datos.parking_id) is None:
        raise NoEncontrado(datos.parking_id)
    entrada = Agenda(
        parking_id=datos.parking_id,
        tipo=datos.tipo.value,
        titulo=datos.titulo,
        detalle=datos.detalle,
        inicio=datos.inicio,
        duracion_min=datos.duracion_min,
        responsable=datos.responsable,
        repeticion=datos.repeticion.value,
        impacto=datos.impacto,
        completada=False,
        checklist=[item.model_dump() for item in datos.checklist],
        creado_por=datos.creado_por,
    )
    sesion.add(entrada)
    sesion.commit()
    sesion.refresh(entrada)
    return entrada


def actualizar_agenda(sesion: Session, agenda_id: int, datos: esquemas.AgendaActualizar) -> Agenda:
    entrada = obtener_agenda(sesion, agenda_id)
    if datos.titulo is not None:
        entrada.titulo = datos.titulo.strip()
    if datos.inicio is not None:
        entrada.inicio = datos.inicio
    if datos.checklist is not None:
        entrada.checklist = [item.model_dump() for item in datos.checklist]
    if datos.completada is not None:
        entrada.completada = datos.completada
    sesion.commit()
    sesion.refresh(entrada)
    return entrada


def eliminar_agenda(sesion: Session, agenda_id: int) -> None:
    entrada = obtener_agenda(sesion, agenda_id)
    sesion.delete(entrada)
    sesion.commit()
