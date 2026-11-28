"""
Configuración del microservicio de incidencias.

La URL de la base de datos se toma del entorno para que el mismo código corra
contra SQLite en el computador de desarrollo y contra PostgreSQL o MySQL en un
servidor, sin tocar una línea.
"""
import os
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent

NOMBRE_SERVICIO = "servicio-incidencias"
VERSION = "1.0.0"
PUERTO = int(os.getenv("PUERTO", "8001"))

# sqlite:///...  |  postgresql+psycopg://usuario:clave@host:5432/incidencias
URL_BASE_DATOS = os.getenv(
    "SABA_DB_INCIDENCIAS",
    f"sqlite:///{RAIZ / 'incidencias.db'}",
)

# Orígenes permitidos para CORS. La app Android no usa CORS, pero sí el
# navegador cuando se prueba desde la documentación de Swagger.
ORIGENES_PERMITIDOS = os.getenv("SABA_CORS", "*").split(",")
