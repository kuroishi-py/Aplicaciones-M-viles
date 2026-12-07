"""
Microservicio de operaciones de Saba Terreno.

Es dueño de la red de parkings (con sus coordenadas), de las rondas de turno y
de la pauta de mantención semanal.

    uvicorn app.main:aplicacion --reload --port 8002

Documentación interactiva: http://localhost:8002/docs
"""
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from . import esquemas
from .anuncio import AnuncioRed
from .base_datos import FabricaSesion, crear_tablas
from .configuracion import NOMBRE_SERVICIO, ORIGENES_PERMITIDOS, PUERTO, URL_BASE_DATOS, VERSION
from .rutas import router
from .semilla import sembrar_agenda_si_hace_falta, sembrar_si_hace_falta


@asynccontextmanager
async def ciclo_de_vida(_: FastAPI):
    crear_tablas()
    with FabricaSesion() as sesion:
        sembrar_si_hace_falta(sesion)
        sembrar_agenda_si_hace_falta(sesion)

    # Se anuncia en la red local para que la app móvil lo encuentre sin que
    # nadie tenga que escribir una IP. Si falla, el servicio sigue igual.
    anuncio = AnuncioRed("operaciones", PUERTO)
    await anuncio.publicar()
    try:
        yield
    finally:
        await anuncio.retirar()


aplicacion = FastAPI(
    title="Saba Terreno — Servicio de Operaciones",
    description=(
        "Microservicio propio que administra la red de estacionamientos, las "
        "rondas de turno y la pauta de mantención semanal firmada en terreno. "
        "Entrega además las coordenadas de cada parking, que la app usa para "
        "consultar el clima del sector en la API externa."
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
    motor = URL_BASE_DATOS.split(":", 1)[0]
    return esquemas.Salud(
        servicio=NOMBRE_SERVICIO,
        version=VERSION,
        estado="arriba",
        base_datos=motor,
    )
