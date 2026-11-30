"""
Datos iniciales del servicio de operaciones: la red de parkings con sus
coordenadas reales y la pauta de la semana anterior, para que el historial no
nazca vacío en una demostración.
"""
from datetime import timedelta

from sqlalchemy import select
from sqlalchemy.orm import Session

from .modelos import Agenda, Mantencion, Parking, ahora

PARKINGS = [
    # id, nombre, comuna, latitud, longitud
    ("plaza-italia", "Parking Plaza Italia", "Santiago", -33.4372, -70.6344),
    ("bellavista", "Parking Bellavista", "Providencia", -33.4330, -70.6350),
    ("apumanque", "Parking Apumanque", "Las Condes", -33.4083, -70.5744),
    ("vina-centro", "Parking Viña Centro", "Viña del Mar", -33.0245, -71.5518),
    ("concepcion", "Parking Concepción Centro", "Concepción", -36.8270, -73.0498),
    ("antofagasta", "Parking Antofagasta Centro", "Antofagasta", -23.6509, -70.3975),
]


def semana_iso_de(momento) -> tuple[str, str]:
    """Clave y etiqueta legible de la semana operacional de ese instante."""
    anio, semana, _ = momento.isocalendar()
    lunes = momento - timedelta(days=momento.isoweekday() - 1)
    domingo = lunes + timedelta(days=6)
    etiqueta = f"Semana {semana}: {lunes.strftime('%d/%m')} al {domingo.strftime('%d/%m')}"
    return f"{anio}-W{semana:02d}", etiqueta


def sembrar_si_hace_falta(sesion: Session) -> bool:
    if sesion.scalar(select(Parking.id).limit(1)) is not None:
        return False

    for identificador, nombre, comuna, lat, lon in PARKINGS:
        sesion.add(
            Parking(
                id=identificador,
                nombre=nombre,
                comuna=comuna,
                latitud=lat,
                longitud=lon,
                activo=True,
            )
        )

    hace_una_semana = ahora() - timedelta(days=7)
    clave, etiqueta = semana_iso_de(hace_una_semana)
    sesion.add(
        Mantencion(
            parking_id="apumanque",
            semana=clave,
            etiqueta_semana=etiqueta,
            autor="Camila Rojas",
            instante=hace_una_semana,
            respuestas={
                "lpr": "CONFORME",
                "goma": "CONFORME",
                "pos": "CONFORME",
                "caj": "OBSERVADO",
                "sen": "CONFORME",
            },
            observacion="Rollo de boletas del cajero N° 2 al 20%.",
            foto_uri=None,
            firmada_con_biometria=True,
        )
    )

    sesion.commit()
    return True


def sembrar_agenda_si_hace_falta(sesion: Session) -> bool:
    """
    Agenda de ejemplo para la demostración, relativa a «ahora» para que
    siempre haya algo hoy y en los próximos días. Se siembra aparte de los
    parkings: una base ya existente recibe la agenda sin perder nada.
    """
    if sesion.scalar(select(Agenda.id).limit(1)) is not None:
        return False
    if sesion.scalar(select(Parking.id).where(Parking.id == "plaza-italia")) is None:
        return False

    base = ahora().replace(minute=0, second=0, microsecond=0)
    sesion.add_all([
        Agenda(
            parking_id="plaza-italia", tipo="MANTENCION", titulo="Limpieza de lentes LPR",
            detalle="Limpiar lentes y verificar alineación de la cámara de entrada.",
            inicio=base + timedelta(hours=2), duracion_min=20, responsable="Operador de turno",
            repeticion="SEMANAL", impacto="", completada=False, checklist=[], creado_por="Supervisión",
        ),
        Agenda(
            parking_id="plaza-italia", tipo="EVENTO", titulo="Partido Estadio Nacional",
            detalle="Se espera un 40% más de vehículos entre las 15:00 y las 19:00.",
            inicio=base + timedelta(hours=5), duracion_min=240, responsable="Operador de turno",
            repeticion="NUNCA", impacto="Alta afluencia", completada=False,
            checklist=[
                {"texto": "Revisar barreras de salida", "hecho": False},
                {"texto": "Reponer rollo de boletas", "hecho": False},
                {"texto": "Probar cobro manual con POS portátil", "hecho": False},
                {"texto": "Confirmar personal de refuerzo", "hecho": False},
            ],
            creado_por="Supervisión",
        ),
        Agenda(
            parking_id="plaza-italia", tipo="MANTENCION", titulo="Revisión preventiva de barreras",
            detalle="Visita del proveedor: goma, motor y sensores de las barreras.",
            inicio=base + timedelta(days=2, hours=1), duracion_min=90, responsable="Proveedor",
            repeticion="NUNCA", impacto="", completada=False, checklist=[], creado_por="Supervisión",
        ),
        Agenda(
            parking_id="plaza-italia", tipo="EVENTO", titulo="Concierto en el Arena",
            detalle="Refuerzo de turno y cobro ágil en la salida.",
            inicio=base + timedelta(days=4, hours=6), duracion_min=300, responsable="Operador de turno",
            repeticion="NUNCA", impacto="Alta afluencia", completada=False,
            checklist=[
                {"texto": "Revisar barreras de salida", "hecho": False},
                {"texto": "Reponer rollo de boletas", "hecho": False},
            ],
            creado_por="Supervisión",
        ),
    ])
    sesion.commit()
    return True
