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


# --------------------------------------------------------------------------- #
# Agenda: mantención programada y eventos
# --------------------------------------------------------------------------- #

ENTRADA = {
    "parking_id": "plaza-italia",
    "tipo": "MANTENCION",
    "titulo": "Limpieza de lentes LPR",
    "inicio": "2026-11-30T13:30:00Z",
    "duracion_min": 20,
    "responsable": "Operador de turno",
    "repeticion": "SEMANAL",
}


def _con_parking(cliente):
    cliente.post("/api/v1/parkings", json=PARKING)


def test_se_programa_y_se_consulta_una_mantencion(cliente):
    _con_parking(cliente)

    creada = cliente.post("/api/v1/agenda", json=ENTRADA)
    lista = cliente.get("/api/v1/agenda", params={"parking_id": "plaza-italia"}).json()

    assert creada.status_code == 201
    assert creada.json()["completada"] is False
    assert [e["titulo"] for e in lista] == ["Limpieza de lentes LPR"]
    assert lista[0]["inicio"].endswith("Z")


def test_no_se_programa_en_un_parking_que_no_existe(cliente):
    r = cliente.post("/api/v1/agenda", json=ENTRADA)

    assert r.status_code == 404


def test_un_evento_guarda_su_preparacion_y_se_tilda(cliente):
    _con_parking(cliente)
    evento = {
        **ENTRADA,
        "tipo": "EVENTO",
        "titulo": "Partido Estadio Nacional",
        "repeticion": "NUNCA",
        "impacto": "Alta afluencia",
        "checklist": [{"texto": "Revisar barreras de salida"}, {"texto": "Reponer rollo"}],
    }
    agenda_id = cliente.post("/api/v1/agenda", json=evento).json()["id"]

    r = cliente.put(
        f"/api/v1/agenda/{agenda_id}",
        json={
            "checklist": [
                {"texto": "Revisar barreras de salida", "hecho": True},
                {"texto": "Reponer rollo", "hecho": False},
            ]
        },
    )

    assert r.status_code == 200
    assert [i["hecho"] for i in r.json()["checklist"]] == [True, False]


def test_se_marca_hecha_y_se_elimina(cliente):
    _con_parking(cliente)
    agenda_id = cliente.post("/api/v1/agenda", json=ENTRADA).json()["id"]

    hecha = cliente.put(f"/api/v1/agenda/{agenda_id}", json={"completada": True})
    borrada = cliente.delete(f"/api/v1/agenda/{agenda_id}")
    otra_vez = cliente.delete(f"/api/v1/agenda/{agenda_id}")

    assert hecha.json()["completada"] is True
    assert borrada.status_code == 204
    assert otra_vez.status_code == 404


def test_una_entrada_con_titulo_corto_se_rechaza(cliente):
    _con_parking(cliente)

    r = cliente.post("/api/v1/agenda", json={**ENTRADA, "titulo": "ab"})

    assert r.status_code == 422


def test_desde_omite_lo_pasado_pero_conserva_lo_que_se_repite(cliente):
    _con_parking(cliente)
    cliente.post("/api/v1/agenda", json={**ENTRADA, "titulo": "Pasada única",
                                         "inicio": "2020-01-01T10:00:00Z", "repeticion": "NUNCA"})
    cliente.post("/api/v1/agenda", json={**ENTRADA, "titulo": "Pasada semanal",
                                         "inicio": "2020-01-01T10:00:00Z", "repeticion": "SEMANAL"})

    lista = cliente.get("/api/v1/agenda", params={"desde": "2026-01-01T00:00:00Z"}).json()

    assert [e["titulo"] for e in lista] == ["Pasada semanal"]


def test_la_semilla_de_agenda_se_carga_una_sola_vez(sesion):
    from app.semilla import sembrar_agenda_si_hace_falta, sembrar_si_hace_falta

    sembrar_si_hace_falta(sesion)

    assert sembrar_agenda_si_hace_falta(sesion) is True
    assert sembrar_agenda_si_hace_falta(sesion) is False
