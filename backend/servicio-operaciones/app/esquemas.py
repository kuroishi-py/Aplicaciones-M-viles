"""Esquemas de entrada y salida del microservicio de operaciones."""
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


class ResultadoRonda(str, Enum):
    CONFORME = "CONFORME"
    OBSERVADO = "OBSERVADO"


class RespuestaPauta(str, Enum):
    CONFORME = "CONFORME"
    OBSERVADO = "OBSERVADO"


class TipoEquipo(str, Enum):
    BARRERA = "BARRERA"
    LPR = "LPR"
    POS = "POS"
    CAJERO = "CAJERO"


# --------------------------------------------------------------------------- #
# Parkings
# --------------------------------------------------------------------------- #

class ParkingSalida(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    nombre: str
    comuna: str
    latitud: float
    longitud: float
    activo: bool


class ParkingCrear(BaseModel):
    id: str = Field(min_length=2, max_length=40, pattern=r"^[a-z0-9-]+$")
    nombre: str = Field(min_length=3, max_length=120)
    comuna: str = Field(min_length=2, max_length=80)
    latitud: float = Field(ge=-90, le=90)
    longitud: float = Field(ge=-180, le=180)
    activo: bool = True


# --------------------------------------------------------------------------- #
# Catálogos
# --------------------------------------------------------------------------- #

class EquipoSalida(BaseModel):
    id: str
    nombre: str
    tipo: TipoEquipo


class ItemPautaSalida(BaseModel):
    id: str
    etiqueta: str
    titulo: str


# --------------------------------------------------------------------------- #
# Rondas
# --------------------------------------------------------------------------- #

class RondaSalida(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    parking_id: str
    autor: str
    instante: datetime
    resultados: dict[str, ResultadoRonda]
    conformes: int = 0
    observados: int = 0

    @field_serializer("instante")
    def _instantes_en_utc(self, valor: datetime | None) -> str | None:
        return _utc(valor)


class RondaCrear(BaseModel):
    parking_id: str = Field(min_length=1, max_length=40)
    autor: str = Field(min_length=1, max_length=80)
    resultados: dict[str, ResultadoRonda]

    @field_validator("resultados")
    @classmethod
    def no_vacia(cls, valor: dict) -> dict:
        if not valor:
            raise ValueError("una ronda sin equipos revisados no se registra")
        return valor


# --------------------------------------------------------------------------- #
# Mantenciones
# --------------------------------------------------------------------------- #

class MantencionSalida(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    parking_id: str
    semana: str
    etiqueta_semana: str
    autor: str
    instante: datetime
    respuestas: dict[str, RespuestaPauta]
    observacion: str
    foto_uri: str | None = None
    firmada_con_biometria: bool
    observados: int = 0

    @field_serializer("instante")
    def _instantes_en_utc(self, valor: datetime | None) -> str | None:
        return _utc(valor)


class MantencionCrear(BaseModel):
    parking_id: str = Field(min_length=1, max_length=40)
    semana: str = Field(min_length=4, max_length=10)
    etiqueta_semana: str = Field(min_length=3, max_length=80)
    autor: str = Field(min_length=1, max_length=80)
    respuestas: dict[str, RespuestaPauta]
    observacion: str = Field(default="", max_length=2000)
    foto_uri: str | None = None
    firmada_con_biometria: bool = False

    @field_validator("respuestas")
    @classmethod
    def no_vacia(cls, valor: dict) -> dict:
        if not valor:
            raise ValueError("la pauta debe traer al menos un ítem respondido")
        return valor

    @field_validator("observacion")
    @classmethod
    def limpiar(cls, valor: str) -> str:
        return valor.strip()


class MantencionActualizar(BaseModel):
    """Permite corregir la observación o la evidencia de una pauta ya registrada."""

    observacion: str | None = Field(default=None, max_length=2000)
    foto_uri: str | None = None
    respuestas: dict[str, RespuestaPauta] | None = None


class CumplimientoSalida(BaseModel):
    """Indicador de cumplimiento de la pauta semanal en un parking."""

    parking_id: str
    semanas_registradas: int
    ultima_semana: str | None
    items_observados: int
    al_dia: bool


# --------------------------------------------------------------------------- #
# Agenda: mantención programada y eventos
# --------------------------------------------------------------------------- #

class TipoAgenda(str, Enum):
    MANTENCION = "MANTENCION"
    EVENTO = "EVENTO"


class Repeticion(str, Enum):
    NUNCA = "NUNCA"
    DIARIO = "DIARIO"
    SEMANAL = "SEMANAL"
    MENSUAL = "MENSUAL"


class ItemChecklist(BaseModel):
    texto: str = Field(min_length=1, max_length=120)
    hecho: bool = False


class AgendaSalida(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: int
    parking_id: str
    tipo: TipoAgenda
    titulo: str
    detalle: str
    inicio: datetime
    duracion_min: int
    responsable: str
    repeticion: Repeticion
    impacto: str
    completada: bool
    checklist: list[ItemChecklist]
    creado_por: str

    @field_serializer("inicio")
    def _instantes_en_utc(self, valor: datetime | None) -> str | None:
        return _utc(valor)


class AgendaCrear(BaseModel):
    parking_id: str = Field(min_length=1, max_length=40)
    tipo: TipoAgenda
    titulo: str = Field(min_length=3, max_length=120)
    detalle: str = Field(default="", max_length=2000)
    inicio: datetime
    duracion_min: int = Field(default=30, ge=5, le=24 * 60)
    responsable: str = Field(default="Operador de turno", min_length=1, max_length=80)
    repeticion: Repeticion = Repeticion.NUNCA
    impacto: str = Field(default="", max_length=80)
    checklist: list[ItemChecklist] = Field(default_factory=list, max_length=20)
    creado_por: str = Field(default="", max_length=80)

    @field_validator("titulo", "detalle")
    @classmethod
    def limpiar(cls, valor: str) -> str:
        return valor.strip()


class AgendaActualizar(BaseModel):
    """Todo opcional: se actualiza sólo lo que viene (marcar hecha, tildar ítems)."""

    completada: bool | None = None
    checklist: list[ItemChecklist] | None = Field(default=None, max_length=20)
    titulo: str | None = Field(default=None, min_length=3, max_length=120)
    inicio: datetime | None = None


class Salud(BaseModel):
    servicio: str
    version: str
    estado: str
    base_datos: str
