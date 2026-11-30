"""Pruebas de los endpoints HTTP del servicio de incidencias."""

CUERPO = {
    "parking_id": "plaza-italia",
    "equipo_id": "cajero1",
    "falla": "Atasco de billetes / Sin vuelto",
    "severidad": "DEGRADADO",
    "autor": "Camila Rojas",
    "observacion": "Se traga los billetes de $5.000.",
}


def test_la_sonda_de_salud_responde(cliente):
    respuesta = cliente.get("/salud")

    assert respuesta.status_code == 200
    assert respuesta.json()["servicio"] == "servicio-incidencias"


def test_el_crud_completo_sobre_un_ticket(cliente):
    # Create
    creado = cliente.post("/api/v1/tickets", json=CUERPO)
    assert creado.status_code == 201
    ticket_id = creado.json()["id"]

    # Read
    leido = cliente.get(f"/api/v1/tickets/{ticket_id}")
    assert leido.status_code == 200
    assert leido.json()["estado"] == "ESCALADO"

    # Update
    actualizado = cliente.put(
        f"/api/v1/tickets/{ticket_id}",
        json={"severidad": "FUERA_DE_SERVICIO"},
    )
    assert actualizado.status_code == 200
    assert actualizado.json()["severidad"] == "FUERA_DE_SERVICIO"

    # Delete
    borrado = cliente.delete(f"/api/v1/tickets/{ticket_id}")
    assert borrado.status_code == 204
    assert cliente.get(f"/api/v1/tickets/{ticket_id}").status_code == 404


def test_el_ciclo_de_vida_por_los_endpoints(cliente):
    ticket_id = cliente.post("/api/v1/tickets", json=CUERPO).json()["id"]

    intervenido = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/intervencion", json={"autor": "Diego Fuentes"}
    )
    assert intervenido.json()["estado"] == "EN_INTERVENCION"

    cerrado = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/cierre",
        json={"resolucion": "Se liberó el atasco de billetes", "autor": "Diego Fuentes"},
    )
    assert cerrado.json()["estado"] == "CERRADO"

    # Cerrar de nuevo es un conflicto, no un error del servidor.
    repetido = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/cierre",
        json={"resolucion": "Se liberó el atasco de billetes", "autor": "Diego Fuentes"},
    )
    assert repetido.status_code == 409


def test_una_resolucion_demasiado_corta_es_rechazada(cliente):
    ticket_id = cliente.post("/api/v1/tickets", json=CUERPO).json()["id"]

    respuesta = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/cierre",
        json={"resolucion": "listo", "autor": "Diego Fuentes"},
    )

    assert respuesta.status_code == 422


def test_un_ticket_operativo_es_rechazado_por_el_esquema(cliente):
    respuesta = cliente.post("/api/v1/tickets", json={**CUERPO, "severidad": "OPERATIVO"})

    assert respuesta.status_code == 422


def test_el_semaforo_del_parking_se_expone(cliente):
    cliente.post("/api/v1/tickets", json={**CUERPO, "severidad": "FUERA_DE_SERVICIO"})

    respuesta = cliente.get("/api/v1/parkings/plaza-italia/semaforo")

    assert respuesta.status_code == 200
    assert respuesta.json()["severidad"] == "FUERA_DE_SERVICIO"


def test_filtrar_solo_abiertos(cliente):
    primero = cliente.post("/api/v1/tickets", json=CUERPO).json()["id"]
    cliente.post("/api/v1/tickets", json={**CUERPO, "equipo_id": "lpr"})
    cliente.patch(
        f"/api/v1/tickets/{primero}/cierre",
        json={"resolucion": "Se liberó el atasco de billetes", "autor": "Diego Fuentes"},
    )

    abiertos = cliente.get("/api/v1/tickets", params={"solo_abiertos": True}).json()

    assert len(abiertos) == 1
    assert abiertos[0]["equipo_id"] == "lpr"


def test_agregar_nota_a_un_ticket_inexistente_da_404(cliente):
    respuesta = cliente.post(
        "/api/v1/tickets/SAU-1900-0001/eventos",
        json={"nota": "algo", "autor": "Camila Rojas"},
    )

    assert respuesta.status_code == 404


# --------------------------------------------------------------------------- #
# Supervisión: asignar, escalar e intervención con detalle
# --------------------------------------------------------------------------- #

def _crear(cliente) -> str:
    return cliente.post("/api/v1/tickets", json=CUERPO).json()["id"]


def test_un_ticket_nuevo_nace_sin_asignar(cliente):
    ticket = cliente.post("/api/v1/tickets", json=CUERPO).json()

    assert ticket["asignado_a"] is None


def test_supervision_asigna_y_queda_en_el_historial(cliente):
    ticket_id = _crear(cliente)

    r = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/asignacion",
        json={"asignado_a": "TechPark SpA", "autor": "Marcela Pinto"},
    )

    assert r.status_code == 200
    assert r.json()["asignado_a"] == "TechPark SpA"
    assert any("Asignada a TechPark SpA" in e["detalle"] for e in r.json()["eventos"])


def test_no_se_asigna_ni_escala_un_ticket_cerrado(cliente):
    ticket_id = _crear(cliente)
    cliente.patch(
        f"/api/v1/tickets/{ticket_id}/cierre",
        json={"resolucion": "Se reemplazó el rodillo.", "autor": "IT"},
    )

    asignar = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/asignacion",
        json={"asignado_a": "TechPark SpA", "autor": "Marcela Pinto"},
    )
    escalar = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/escalamiento", json={"autor": "Marcela Pinto"}
    )

    assert asignar.status_code == 409
    assert escalar.status_code == 409


def test_escalar_deja_constancia_con_el_motivo(cliente):
    ticket_id = _crear(cliente)

    r = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/escalamiento",
        json={"autor": "Marcela Pinto", "motivo": "SLA por vencer"},
    )

    assert r.status_code == 200
    ultimo = r.json()["eventos"][-1]["detalle"]
    assert "Escalada por supervisión" in ultimo and "SLA por vencer" in ultimo


def test_asignar_un_ticket_inexistente_da_404(cliente):
    r = cliente.patch(
        "/api/v1/tickets/SAU-2026-9999/asignacion",
        json={"asignado_a": "TechPark SpA", "autor": "Marcela Pinto"},
    )

    assert r.status_code == 404


def test_la_intervencion_acepta_diagnostico_y_nueva_visita(cliente):
    ticket_id = _crear(cliente)

    r = cliente.patch(
        f"/api/v1/tickets/{ticket_id}/intervencion",
        json={
            "autor": "TechPark SpA",
            "diagnostico": "Rodillo desgastado",
            "accion": "Limpieza y ajuste",
            "requiere_visita": True,
        },
    )

    assert r.status_code == 200
    assert r.json()["estado"] == "EN_INTERVENCION"
    detalle = r.json()["eventos"][-1]["detalle"]
    assert "Rodillo desgastado" in detalle and "Requiere nueva visita" in detalle


def test_la_intervencion_sigue_funcionando_solo_con_el_autor(cliente):
    ticket_id = _crear(cliente)

    r = cliente.patch(f"/api/v1/tickets/{ticket_id}/intervencion", json={"autor": "IT"})

    assert r.status_code == 200
    assert r.json()["eventos"][-1]["detalle"] == "Intervención registrada en el sitio."
