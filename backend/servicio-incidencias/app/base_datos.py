"""
Conexión a la base de datos: motor, fábrica de sesiones y dependencia de FastAPI.

Cada microservicio tiene su propia base de datos (incidencias.db y
operaciones.db). Es la regla de oro de los microservicios: nadie entra a la
base del vecino, se habla por HTTP.
"""
from collections.abc import Iterator

from sqlalchemy import create_engine
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from .configuracion import URL_BASE_DATOS

# check_same_thread sólo aplica a SQLite: uvicorn atiende las peticiones en
# hilos distintos y SQLite, por defecto, no lo permite.
argumentos = {"check_same_thread": False} if URL_BASE_DATOS.startswith("sqlite") else {}

motor = create_engine(URL_BASE_DATOS, connect_args=argumentos, future=True)

FabricaSesion = sessionmaker(bind=motor, autoflush=False, expire_on_commit=False)


class Base(DeclarativeBase):
    """Clase base de los modelos ORM de este servicio."""


def crear_tablas() -> None:
    """Crea el esquema si no existe. Se llama al arrancar el servicio."""
    Base.metadata.create_all(bind=motor)


def obtener_sesion() -> Iterator[Session]:
    """Dependencia de FastAPI: una sesión por petición, siempre cerrada."""
    sesion = FabricaSesion()
    try:
        yield sesion
    finally:
        sesion.close()
