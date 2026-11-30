"""
Entidades de persistencia del microservicio de operaciones.

Tres tablas:
  * parkings      — la red de estacionamientos, con sus coordenadas
  * rondas        — el recorrido equipo por equipo al iniciar el turno
  * mantenciones  — la pauta semanal firmada

Las respuestas de la pauta y los resultados de la ronda se guardan como JSON
porque son un mapa equipo → resultado de largo variable, y JSON es un tipo
nativo tanto en SQLite como en PostgreSQL.
"""
from datetime import datetime, timezone

from sqlalchemy import Boolean, DateTime, Float, Index, Integer, JSON, String, Text, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from .base_datos import Base


def ahora() -> datetime:
    return datetime.now(timezone.utc)


class Parking(Base):
    """Un estacionamiento de la red."""

    __tablename__ = "parkings"

    id: Mapped[str] = mapped_column(String(40), primary_key=True)
    nombre: Mapped[str] = mapped_column(String(120), nullable=False)
    comuna: Mapped[str] = mapped_column(String(80), nullable=False)
    # Las coordenadas las usa la app para consultar el clima del sector en la
    # API externa: una barrera o un LPR a la intemperie se comportan distinto
    # con lluvia.
    latitud: Mapped[float] = mapped_column(Float, nullable=False)
    longitud: Mapped[float] = mapped_column(Float, nullable=False)
    activo: Mapped[bool] = mapped_column(Boolean, nullable=False, default=True)


class Ronda(Base):
    """Recorrido de turno: cada equipo queda conforme u observado."""

    __tablename__ = "rondas"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    parking_id: Mapped[str] = mapped_column(String(40), nullable=False)
    autor: Mapped[str] = mapped_column(String(80), nullable=False)
    instante: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=ahora, nullable=False)
    # {"barrera-in": "CONFORME", "lpr": "OBSERVADO", ...}
    resultados: Mapped[dict] = mapped_column(JSON, nullable=False, default=dict)

    __table_args__ = (Index("ix_rondas_parking", "parking_id"),)


class Mantencion(Base):
    """Pauta de mantención semanal, firmada con biometría en el teléfono."""

    __tablename__ = "mantenciones"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    parking_id: Mapped[str] = mapped_column(String(40), nullable=False)
    # Clave ISO de la semana operacional, por ejemplo 2026-W48.
    semana: Mapped[str] = mapped_column(String(10), nullable=False)
    etiqueta_semana: Mapped[str] = mapped_column(String(80), nullable=False)
    autor: Mapped[str] = mapped_column(String(80), nullable=False)
    instante: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=ahora, nullable=False)
    # {"lpr": "CONFORME", "caj": "OBSERVADO", ...}
    respuestas: Mapped[dict] = mapped_column(JSON, nullable=False, default=dict)
    observacion: Mapped[str] = mapped_column(Text, nullable=False, default="")
    foto_uri: Mapped[str | None] = mapped_column(String(255), nullable=True)
    firmada_con_biometria: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)

    __table_args__ = (
        # La pauta es semanal: un parking la registra una vez por semana.
        UniqueConstraint("parking_id", "semana", name="uq_mantencion_parking_semana"),
    )


class Agenda(Base):
    """
    Entrada de la agenda del parking: una mantención programada o un evento
    que cambia la demanda (partido, concierto). Las entradas de tipo EVENTO
    traen una lista de preparación previa (checklist) que el operador marca.
    """

    __tablename__ = "agenda"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    parking_id: Mapped[str] = mapped_column(String(40), nullable=False)
    # MANTENCION | EVENTO
    tipo: Mapped[str] = mapped_column(String(20), nullable=False)
    titulo: Mapped[str] = mapped_column(String(120), nullable=False)
    detalle: Mapped[str] = mapped_column(Text, nullable=False, default="")
    inicio: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    duracion_min: Mapped[int] = mapped_column(Integer, nullable=False, default=30)
    # Quién debe hacerla: "Operador de turno", "Proveedor", "IT"...
    responsable: Mapped[str] = mapped_column(String(80), nullable=False, default="Operador de turno")
    # NUNCA | DIARIO | SEMANAL | MENSUAL
    repeticion: Mapped[str] = mapped_column(String(10), nullable=False, default="NUNCA")
    # Texto corto para eventos: "Alta afluencia", "Cierre parcial"...
    impacto: Mapped[str] = mapped_column(String(80), nullable=False, default="")
    completada: Mapped[bool] = mapped_column(Boolean, nullable=False, default=False)
    # [{"texto": "Revisar barreras", "hecho": false}, ...]
    checklist: Mapped[list] = mapped_column(JSON, nullable=False, default=list)
    creado_por: Mapped[str] = mapped_column(String(80), nullable=False, default="")

    __table_args__ = (Index("ix_agenda_parking_inicio", "parking_id", "inicio"),)
