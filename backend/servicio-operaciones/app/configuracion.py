"""
Configuración del microservicio de operaciones.

Igual que el de incidencias, lee la URL de la base del entorno: SQLite en
desarrollo, PostgreSQL o MySQL en un servidor, sin cambiar el código.
"""
import os
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent

NOMBRE_SERVICIO = "servicio-operaciones"
VERSION = "1.0.0"
PUERTO = int(os.getenv("PUERTO", "8002"))

URL_BASE_DATOS = os.getenv(
    "SABA_DB_OPERACIONES",
    f"sqlite:///{RAIZ / 'operaciones.db'}",
)

ORIGENES_PERMITIDOS = os.getenv("SABA_CORS", "*").split(",")
