"""
Conexión a la base de datos del servicio de operaciones.

Es una base distinta de la del servicio de incidencias: cada microservicio es
dueño de sus datos y la comunicación entre ellos es por HTTP, nunca por tablas
compartidas.
"""
from collections.abc import Iterator

from sqlalchemy import create_engine
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from .configuracion import URL_BASE_DATOS

argumentos = {"check_same_thread": False} if URL_BASE_DATOS.startswith("sqlite") else {}

motor = create_engine(URL_BASE_DATOS, connect_args=argumentos, future=True)

FabricaSesion = sessionmaker(bind=motor, autoflush=False, expire_on_commit=False)


class Base(DeclarativeBase):
    """Clase base de los modelos ORM de este servicio."""


def crear_tablas() -> None:
    Base.metadata.create_all(bind=motor)


def obtener_sesion() -> Iterator[Session]:
    """Dependencia de FastAPI: una sesión por petición, siempre cerrada."""
    sesion = FabricaSesion()
    try:
        yield sesion
    finally:
        sesion.close()
