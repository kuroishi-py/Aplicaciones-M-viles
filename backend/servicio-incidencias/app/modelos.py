"""
Entidades de persistencia (SQLAlchemy ORM) del microservicio de incidencias.

Son dos tablas con relación uno a muchos: un ticket tiene muchos eventos, y al
borrar el ticket se borran sus eventos en cascada.
"""
from datetime import datetime, timezone

from sqlalchemy import DateTime, ForeignKey, Index, Integer, String, Text
from sqlalchemy.orm import Mapped, mapped_column, relationship

from .base_datos import Base


def ahora() -> datetime:
    """Instante actual en UTC. Se guarda siempre en UTC y se formatea al salir."""
    return datetime.now(timezone.utc)


class Ticket(Base):
    """Una incidencia reportada en terreno sobre un equipo de un parking."""

    __tablename__ = "tickets"

    id: Mapped[str] = mapped_column(String(20), primary_key=True)
    parking_id: Mapped[str] = mapped_column(String(40), nullable=False)
    equipo_id: Mapped[str] = mapped_column(String(40), nullable=False)
    falla: Mapped[str] = mapped_column(String(120), nullable=False)
    # OPERATIVO | DEGRADADO | FUERA_DE_SERVICIO
    severidad: Mapped[str] = mapped_column(String(20), nullable=False)
    # ESCALADO | EN_INTERVENCION | CERRADO
    estado: Mapped[str] = mapped_column(String(20), nullable=False, default="ESCALADO")
    autor: Mapped[str] = mapped_column(String(80), nullable=False)
    observacion: Mapped[str] = mapped_column(Text, nullable=False, default="")
    creado: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=ahora, nullable=False)
    cerrado: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    foto_uri: Mapped[str | None] = mapped_column(String(255), nullable=True)
    # Quién debe atenderla (proveedor o equipo de IT). Lo asigna supervisión.
    asignado_a: Mapped[str | None] = mapped_column(String(80), nullable=True)

    eventos: Mapped[list["Evento"]] = relationship(
        back_populates="ticket",
        cascade="all, delete-orphan",
        order_by="Evento.instante",
        lazy="selectin",
    )

    __table_args__ = (
        Index("ix_tickets_parking", "parking_id"),
        Index("ix_tickets_estado", "estado"),
    )


class Evento(Base):
    """Cada paso del ciclo de vida del ticket: creación, nota, intervención, cierre."""

    __tablename__ = "eventos"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    ticket_id: Mapped[str] = mapped_column(
        String(20), ForeignKey("tickets.id", ondelete="CASCADE"), nullable=False
    )
    instante: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=ahora, nullable=False)
    autor: Mapped[str] = mapped_column(String(80), nullable=False)
    detalle: Mapped[str] = mapped_column(Text, nullable=False)

    ticket: Mapped[Ticket] = relationship(back_populates="eventos")

    __table_args__ = (Index("ix_eventos_ticket", "ticket_id"),)
