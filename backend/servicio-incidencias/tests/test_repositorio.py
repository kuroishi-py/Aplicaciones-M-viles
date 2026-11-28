"""Pruebas de la lógica del servicio de incidencias, sin pasar por HTTP."""
import pytest

from app import esquemas, repositorio


def nuevo(**extra) -> esquemas.TicketCrear:
    datos = dict(
        parking_id="plaza-italia",
        equipo_id="cajero1",
        falla="Atasco de billetes / Sin vuelto",
        severidad=esquemas.Severidad.DEGRADADO,
        autor="Camila Rojas",
        observacion="Se traga los billetes de $5.000.",
    )
    datos.update(extra)
    return esquemas.TicketCrear(**datos)


def test_el_correlativo_parte_en_uno_y_avanza(sesion):
    primero = repositorio.crear_ticket(sesion, nuevo())
    segundo = repositorio.crear_ticket(sesion, nuevo())

    anio = repositorio.ahora().year
    assert primero.id == f"SAU-{anio}-0001"
    assert segundo.id == f"SAU-{anio}-0002"


def test_el_ticket_nace_escalado_y_con_dos_eventos(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())

    assert ticket.estado == "ESCALADO"
    assert ticket.cerrado is None
    assert len(ticket.eventos) == 2
    assert "Degradado" in ticket.eventos[0].detalle


def test_un_ticket_no_puede_nacer_operativo():
    with pytest.raises(ValueError):
        nuevo(severidad=esquemas.Severidad.OPERATIVO)


def test_la_intervencion_cambia_el_estado_y_deja_rastro(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())

    actualizado = repositorio.registrar_intervencion(sesion, ticket.id, "Diego Fuentes")

    assert actualizado.estado == "EN_INTERVENCION"
    assert actualizado.eventos[-1].autor == "Diego Fuentes"


def test_el_cierre_fija_la_fecha_y_guarda_la_resolucion(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())

    cerrado = repositorio.cerrar_ticket(sesion, ticket.id, "Se liberó el atasco", "Diego Fuentes")

    assert cerrado.estado == "CERRADO"
    assert cerrado.cerrado is not None
    assert "Se liberó el atasco" in cerrado.eventos[-1].detalle


def test_no_se_cierra_dos_veces(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())
    repositorio.cerrar_ticket(sesion, ticket.id, "Se liberó el atasco", "Diego Fuentes")

    with pytest.raises(repositorio.TicketYaCerrado):
        repositorio.cerrar_ticket(sesion, ticket.id, "Otra resolución", "Diego Fuentes")


def test_no_se_interviene_un_ticket_cerrado(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())
    repositorio.cerrar_ticket(sesion, ticket.id, "Se liberó el atasco", "Diego Fuentes")

    with pytest.raises(repositorio.TicketYaCerrado):
        repositorio.registrar_intervencion(sesion, ticket.id, "Diego Fuentes")


def test_actualizar_la_severidad_deja_el_cambio_en_el_historial(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())

    actualizado = repositorio.actualizar_ticket(
        sesion,
        ticket.id,
        esquemas.TicketActualizar(severidad=esquemas.Severidad.FUERA_DE_SERVICIO),
    )

    assert actualizado.severidad == "FUERA_DE_SERVICIO"
    assert "Degradado → Fuera de servicio" in actualizado.eventos[-1].detalle


def test_actualizar_sin_cambios_no_agrega_eventos(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())
    cuantos = len(ticket.eventos)

    actualizado = repositorio.actualizar_ticket(sesion, ticket.id, esquemas.TicketActualizar())

    assert len(actualizado.eventos) == cuantos


def test_eliminar_el_ticket_arrastra_sus_eventos(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())

    repositorio.eliminar_ticket(sesion, ticket.id)

    with pytest.raises(repositorio.TicketNoEncontrado):
        repositorio.obtener_ticket(sesion, ticket.id)
    assert repositorio.listar_tickets(sesion) == []


def test_pedir_un_ticket_inexistente_falla(sesion):
    with pytest.raises(repositorio.TicketNoEncontrado):
        repositorio.obtener_ticket(sesion, "SAU-1900-0001")


def test_el_semaforo_queda_operativo_sin_tickets_abiertos(sesion):
    resultado = repositorio.semaforo(sesion, "plaza-italia")

    assert resultado.severidad is esquemas.Severidad.OPERATIVO
    assert resultado.tickets_abiertos == 0


def test_el_semaforo_toma_la_peor_severidad_abierta(sesion):
    repositorio.crear_ticket(sesion, nuevo())
    repositorio.crear_ticket(
        sesion,
        nuevo(equipo_id="barrera-out", falla="Brazo no sube", severidad=esquemas.Severidad.FUERA_DE_SERVICIO),
    )

    resultado = repositorio.semaforo(sesion, "plaza-italia")

    assert resultado.severidad is esquemas.Severidad.FUERA_DE_SERVICIO
    assert resultado.tickets_abiertos == 2
    assert resultado.equipos_afectados == ["barrera-out", "cajero1"]


def test_el_semaforo_ignora_los_tickets_cerrados(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo(severidad=esquemas.Severidad.FUERA_DE_SERVICIO))
    repositorio.cerrar_ticket(sesion, ticket.id, "Equipo reparado en sitio", "Diego Fuentes")

    assert repositorio.semaforo(sesion, "plaza-italia").severidad is esquemas.Severidad.OPERATIVO


def test_el_filtro_por_parking_no_mezcla_la_red(sesion):
    repositorio.crear_ticket(sesion, nuevo())
    repositorio.crear_ticket(sesion, nuevo(parking_id="apumanque"))

    assert len(repositorio.listar_tickets(sesion, parking_id="plaza-italia")) == 1
    assert len(repositorio.listar_tickets(sesion)) == 2


def test_la_nota_se_suma_al_historial(sesion):
    ticket = repositorio.crear_ticket(sesion, nuevo())

    evento = repositorio.agregar_nota(sesion, ticket.id, "Se avisó al jefe de turno", "Camila Rojas")

    assert evento.detalle == "Nota: Se avisó al jefe de turno"
    assert len(repositorio.eventos_de(sesion, ticket.id)) == 3
