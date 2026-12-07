"""
Microservicio de incidencias de Saba Terreno.

Expone el ciclo de vida completo de una incidencia de terreno (crear, consultar,
actualizar, intervenir, cerrar, eliminar) sobre su propia base de datos.

    uvicorn app.main:aplicacion --reload --port 8001

Documentación interactiva: http://localhost:8001/docs
"""
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from . import esquemas
from .anuncio import AnuncioRed
from .base_datos import FabricaSesion, crear_tablas
from .configuracion import NOMBRE_SERVICIO, PUERTO, ORIGENES_PERMITIDOS, URL_BASE_DATOS, VERSION
from .rutas import router
from .semilla import sembrar_si_hace_falta


@asynccontextmanager
async def ciclo_de_vida(_: FastAPI):
    """Al arrancar: crea el esquema y carga la semilla. Al apagar: nada que soltar."""
    crear_tablas()
    with FabricaSesion() as sesion:
        sembrar_si_hace_falta(sesion)

    # Se anuncia en la red local para que la app móvil lo encuentre sin que
    # nadie tenga que escribir una IP. Si falla, el servicio sigue igual.
    anuncio = AnuncioRed("incidencias", PUERTO)
    await anuncio.publicar()
    try:
        yield
    finally:
        await anuncio.retirar()


aplicacion = FastAPI(
    title="Saba Terreno — Servicio de Incidencias",
    description=(
        "Microservicio propio que gestiona las incidencias reportadas desde la "
        "aplicación móvil: creación con correlativo anual, historial de eventos, "
        "intervención, cierre y semáforo operacional por parking."
    ),
    version=VERSION,
    lifespan=ciclo_de_vida,
)

aplicacion.add_middleware(
    CORSMiddleware,
    allow_origins=ORIGENES_PERMITIDOS,
    allow_credentials=False,
    allow_methods=["*"],
    allow_headers=["*"],
)

aplicacion.include_router(router)


@aplicacion.get("/salud", response_model=esquemas.Salud, tags=["operación"], summary="Sonda de salud")
def salud() -> esquemas.Salud:
    """La app la consulta al arrancar para saber si trabaja en línea o sin red."""
    motor = URL_BASE_DATOS.split(":", 1)[0]
    return esquemas.Salud(
        servicio=NOMBRE_SERVICIO,
        version=VERSION,
        estado="arriba",
        base_datos=motor,
    )
