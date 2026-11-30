"""
Esquemas de entrada y salida (Pydantic).

Están separados de los modelos ORM a propósito: lo que viaja por HTTP no es lo
mismo que lo que se guarda. Así el contrato de la API no cambia cuando cambia
una columna, y Pydantic valida los datos antes de que lleguen a la base.
"""
from datetime import datetime, timezone
from enum import Enum

from pydantic import BaseModel, ConfigDict, Field, field_serializer, field_validator


def _utc(valor: datetime | None) -> str | None:
    """
    Serializa los instantes siempre en UTC con sufijo Z.

    SQLite no guarda la zona horaria, así que un valor leído de la base vuelve
    sin ella. Se asume UTC —es lo único que el servicio escribe— y se emite el
    formato completo para que el cliente no tenga que adivinar.
    """
    if valor is None:
        return None
    if valor.tzinfo is None:
        valor = valor.replace(tzinfo=timezone.utc)
    return valor.astimezone(timezone.utc).isoformat().replace("+00:00", "Z")


class Severidad(str, Enum):
    OPERATIVO = "OPERATIVO"
    DEGRADADO = "DEGRADADO"
    FUERA_DE_SERVICIO = "FUERA_DE_SERVICIO"


class EstadoTicket(str, Enum):
    ESCALADO = "ESCALADO"
    EN_INTERVENCION = "EN_INTERVENCION"
    CERRADO = "CERRADO"


class EventoSalida(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    ticket_id: str
    instante: datetime
    autor: str
    detalle: str

    @field_serializer("instante")
    def _instantes_en_utc(self, valor: datetime | None) -> str | None:
        return _utc(valor)


class TicketSalida(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    parking_id: str
    equipo_id: str
    falla: str
    severidad: Severidad
    estado: EstadoTicket
    autor: str
    observacion: str
    creado: datetime
    cerrado: datetime | None = None
    foto_uri: str | None = None
    asignado_a: str | None = None
    eventos: list[EventoSalida] = Field(default_factory=list)

    @field_serializer("creado", "cerrado")
    def _instantes_en_utc(self, valor: datetime | None) -> str | None:
        return _utc(valor)


class TicketCrear(BaseModel):
    """Cuerpo del POST. El id lo asigna el servicio, no el cliente."""

    parking_id: str = Field(min_length=1, max_length=40)
    equipo_id: str = Field(min_length=1, max_length=40)
    falla: str = Field(min_length=1, max_length=120)
    severidad: Severidad
    autor: str = Field(min_length=1, max_length=80)
    observacion: str = Field(default="", max_length=2000)
    foto_uri: str | None = None

    @field_validator("observacion")
    @classmethod
    def sin_espacios_sobrantes(cls, valor: str) -> str:
        return valor.strip()

    @field_validator("severidad")
    @classmethod
    def un_ticket_nace_con_falla(cls, valor: Severidad) -> Severidad:
        # Un ticket se abre porque algo falla: OPERATIVO no es un motivo de reporte.
        if valor is Severidad.OPERATIVO:
            raise ValueError("un ticket no puede nacer OPERATIVO; use DEGRADADO o FUERA_DE_SERVICIO")
        return valor


class TicketActualizar(BaseModel):
    """Cuerpo del PUT. Todo opcional: se actualiza sólo lo que viene."""

    falla: str | None = Field(default=None, min_length=1, max_length=120)
    severidad: Severidad | None = None
    observacion: str | None = Field(default=None, max_length=2000)
    foto_uri: str | None = None


class CierreEntrada(BaseModel):
    resolucion: str = Field(min_length=10, max_length=2000)
    autor: str = Field(min_length=1, max_length=80)


class IntervencionEntrada(BaseModel):
    """Todo salvo el autor es opcional: el operador sólo marca «en intervención»."""

    autor: str = Field(min_length=1, max_length=80)
    diagnostico: str | None = Field(default=None, max_length=1000)
    accion: str | None = Field(default=None, max_length=1000)
    requiere_visita: bool = False


class AsignacionEntrada(BaseModel):
    asignado_a: str = Field(min_length=2, max_length=80)
    autor: str = Field(min_length=1, max_length=80)


class EscalamientoEntrada(BaseModel):
    autor: str = Field(min_length=1, max_length=80)
    motivo: str = Field(default="", max_length=500)


class NotaEntrada(BaseModel):
    nota: str = Field(min_length=1, max_length=2000)
    autor: str = Field(min_length=1, max_length=80)


class SemaforoSalida(BaseModel):
    """Estado operacional calculado en el servidor a partir de los tickets abiertos."""

    parking_id: str
    severidad: Severidad
    tickets_abiertos: int
    equipos_afectados: list[str]


class Salud(BaseModel):
    servicio: str
    version: str
    estado: str
    base_datos: str
