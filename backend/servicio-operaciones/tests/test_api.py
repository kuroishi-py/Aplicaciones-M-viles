"""Pruebas de los endpoints HTTP del servicio de operaciones."""
from app.rutas import semana_iso

PARKING = {
    "id": "plaza-italia",
    "nombre": "Parking Plaza Italia",
    "comuna": "Santiago",
    "latitud": -33.4372,
    "longitud": -70.6344,
}

RONDA = {
    "parking_id": "plaza-italia",
    "autor": "Camila Rojas",
    "resultados": {"barrera-in": "CONFORME", "lpr": "OBSERVADO"},
}

PAUTA = {
    "parking_id": "plaza-italia",
    "semana": "2026-W48",
    "etiqueta_semana": "Semana 48: 24/11 al 30/11",
    "autor": "Camila Rojas",
    "respuestas": {"lpr": "CONFORME", "caj": "OBSERVADO"},
    "observacion": "Rollo de boletas al 20%.",
    "firmada_con_biometria": True,
}


def test_la_sonda_de_salud_responde(cliente):
    respuesta = cliente.get("/salud")

    assert respuesta.status_code == 200
    assert respuesta.json()["servicio"] == "servicio-operaciones"


def test_los_catalogos_se_sirven_desde_el_servicio(cliente):
    equipos = cliente.get("/api/v1/equipos").json()
    items = cliente.get("/api/v1/pauta").json()

    assert len(equipos) == 6
    assert {e["tipo"] for e in equipos} == {"BARRERA", "LPR", "POS", "CAJERO"}
    assert len(items) == 5


def test_alta_y_consulta_de_un_parking(cliente):
    creado = cliente.post("/api/v1/parkings", json=PARKING)
    assert creado.status_code == 201

    leido = cliente.get("/api/v1/parkings/plaza-italia")
    assert leido.status_code == 200
    assert leido.json()["comuna"] == "Santiago"


def test_un_parking_repetido_da_conflicto(cliente):
    cliente.post("/api/v1/parkings", json=PARKING)

    assert cliente.post("/api/v1/parkings", json=PARKING).status_code == 409


def test_parking_inexistente_da_404(cliente):
    assert cliente.get("/api/v1/parkings/no-existe").status_code == 404


def test_crud_de_rondas_por_http(cliente):
    creada = cliente.post("/api/v1/rondas", json=RONDA)
    assert creada.status_code == 201
    ronda_id = creada.json()["id"]
    assert creada.json()["observados"] == 1

    ultima = cliente.get("/api/v1/rondas/ultima", params={"parking_id": "plaza-italia"})
    assert ultima.json()["id"] == ronda_id

    assert cliente.delete(f"/api/v1/rondas/{ronda_id}").status_code == 204
    assert cliente.get("/api/v1/rondas", params={"parking_id": "plaza-italia"}).json() == []


def test_crud_de_mantenciones_por_http(cliente):
    creada = cliente.post("/api/v1/mantenciones", json=PAUTA)
    assert creada.status_code == 201
    mantencion_id = creada.json()["id"]

    actualizada = cliente.put(
        f"/api/v1/mantenciones/{mantencion_id}",
        json={"observacion": "Rollo reemplazado."},
    )
    assert actualizada.json()["observacion"] == "Rollo reemplazado."

    assert cliente.delete(f"/api/v1/mantenciones/{mantencion_id}").status_code == 204
    assert cliente.get("/api/v1/mantenciones", params={"parking_id": "plaza-italia"}).json() == []


def test_una_pauta_sin_respuestas_es_rechazada_por_el_esquema(cliente):
    respuesta = cliente.post("/api/v1/mantenciones", json={**PAUTA, "respuestas": {}})

    assert respuesta.status_code == 422


def test_el_indicador_de_cumplimiento_se_expone(cliente):
    cliente.post("/api/v1/mantenciones", json={**PAUTA, "semana": semana_iso()})

    respuesta = cliente.get("/api/v1/parkings/plaza-italia/cumplimiento")

    assert respuesta.status_code == 200
    assert respuesta.json()["al_dia"] is True


def test_sin_rondas_la_ultima_es_nula(cliente):
    respuesta = cliente.get("/api/v1/rondas/ultima", params={"parking_id": "plaza-italia"})

    assert respuesta.status_code == 200
    assert respuesta.json() is None


def test_la_clave_de_semana_tiene_el_formato_iso():
    assert semana_iso().startswith("20")
    assert "-W" in semana_iso()
