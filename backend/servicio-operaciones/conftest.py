"""
Configuración de las pruebas del servicio de operaciones.

Las pruebas corren contra una base SQLite en un archivo temporal que se crea y
se borra con la sesión de pytest, nunca contra operaciones.db. Se usa archivo y
no `sqlite://` en memoria porque el cliente de pruebas de FastAPI atiende en
otro hilo, y una base en memoria no se comparte entre conexiones.
"""
import os
import sys
import tempfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent
sys.path.insert(0, str(RAIZ))

_ARCHIVO = Path(tempfile.mkdtemp(prefix="saba-operaciones-test-")) / "prueba.db"
os.environ["SABA_DB_OPERACIONES"] = f"sqlite:///{_ARCHIVO}"

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

from app.base_datos import Base, FabricaSesion, motor  # noqa: E402
from app.main import aplicacion  # noqa: E402


@pytest.fixture(autouse=True)
def esquema_limpio():
    """Cada prueba parte con las tablas vacías."""
    Base.metadata.drop_all(bind=motor)
    Base.metadata.create_all(bind=motor)
    yield
    Base.metadata.drop_all(bind=motor)


@pytest.fixture()
def sesion():
    with FabricaSesion() as s:
        yield s


@pytest.fixture()
def cliente():
    # `lifespan` de la aplicación siembra datos de ejemplo; en las pruebas se
    # arranca sin ese ciclo para que cada caso controle qué hay en la base.
    yield TestClient(aplicacion)
