"""Pruebas de la lógica del servicio de operaciones."""
import pytest

from app import esquemas, repositorio


def parking(**extra) -> esquemas.ParkingCrear:
    datos = dict(
        id="plaza-italia",
        nombre="Parking Plaza Italia",
        comuna="Santiago",
        latitud=-33.4372,
        longitud=-70.6344,
    )
    datos.update(extra)
    return esquemas.ParkingCrear(**datos)


def ronda(**extra) -> esquemas.RondaCrear:
    datos = dict(
        parking_id="plaza-italia",
        autor="Camila Rojas",
        resultados={
            "barrera-in": esquemas.ResultadoRonda.CONFORME,
            "lpr": esquemas.ResultadoRonda.OBSERVADO,
            "pos": esquemas.ResultadoRonda.CONFORME,
        },
    )
    datos.update(extra)
    return esquemas.RondaCrear(**datos)


def pauta(**extra) -> esquemas.MantencionCrear:
    datos = dict(
        parking_id="plaza-italia",
        semana="2026-W48",
        etiqueta_semana="Semana 48: 24/11 al 30/11",
        autor="Camila Rojas",
        respuestas={
            "lpr": esquemas.RespuestaPauta.CONFORME,
            "caj": esquemas.RespuestaPauta.OBSERVADO,
        },
        observacion="Rollo de boletas al 20%.",
        firmada_con_biometria=True,
    )
    datos.update(extra)
    return esquemas.MantencionCrear(**datos)


# --------------------------------------------------------------------------- #
# Parkings
# --------------------------------------------------------------------------- #

def test_se_crea_el_parking_con_sus_coordenadas(sesion):
    creado = repositorio.crear_parking(sesion, parking())

    assert creado.id == "plaza-italia"
    assert creado.latitud == pytest.approx(-33.4372)
    assert creado.activo is True


def test_no_se_repite_un_parking(sesion):
    repositorio.crear_parking(sesion, parking())

    with pytest.raises(repositorio.YaExiste):
        repositorio.crear_parking(sesion, parking())


def test_un_parking_inactivo_no_sale_en_la_lista_por_defecto(sesion):
    repositorio.crear_parking(sesion, parking())
    repositorio.crear_parking(sesion, parking(id="bellavista", nombre="Parking Bellavista", activo=False))

    assert len(repositorio.listar_parkings(sesion)) == 1
    assert len(repositorio.listar_parkings(sesion, solo_activos=False)) == 2


def test_pedir_un_parking_inexistente_falla(sesion):
    with pytest.raises(repositorio.NoEncontrado):
        repositorio.obtener_parking(sesion, "no-existe")


def test_una_latitud_imposible_es_rechazada():
    with pytest.raises(ValueError):
        parking(latitud=120.0)


def test_el_id_del_parking_sigue_el_formato_de_la_red():
    with pytest.raises(ValueError):
        parking(id="Plaza Italia")


# --------------------------------------------------------------------------- #
# Rondas
# --------------------------------------------------------------------------- #

def test_la_ronda_cuenta_conformes_y_observados(sesion):
    guardada = repositorio.crear_ronda(sesion, ronda())

    assert guardada.conformes == 2
    assert guardada.observados == 1


def test_la_ultima_ronda_es_la_mas_reciente(sesion):
    repositorio.crear_ronda(sesion, ronda())
    segunda = repositorio.crear_ronda(
        sesion,
        ronda(resultados={"barrera-in": esquemas.ResultadoRonda.CONFORME}),
    )

    assert repositorio.ultima_ronda(sesion, "plaza-italia").id == segunda.id


def test_sin_rondas_no_hay_ultima(sesion):
    assert repositorio.ultima_ronda(sesion, "plaza-italia") is None


def test_una_ronda_vacia_no_se_registra():
    with pytest.raises(ValueError):
        ronda(resultados={})


def test_las_rondas_no_se_mezclan_entre_parkings(sesion):
    repositorio.crear_ronda(sesion, ronda())
    repositorio.crear_ronda(sesion, ronda(parking_id="apumanque"))

    assert len(repositorio.listar_rondas(sesion, "plaza-italia")) == 1


def test_se_elimina_una_ronda_registrada_por_error(sesion):
    guardada = repositorio.crear_ronda(sesion, ronda())

    repositorio.eliminar_ronda(sesion, guardada.id)

    assert repositorio.listar_rondas(sesion, "plaza-italia") == []


def test_eliminar_una_ronda_inexistente_falla(sesion):
    with pytest.raises(repositorio.NoEncontrado):
        repositorio.eliminar_ronda(sesion, 9999)


# --------------------------------------------------------------------------- #
# Mantenciones
# --------------------------------------------------------------------------- #

def test_la_pauta_guarda_los_observados(sesion):
    guardada = repositorio.guardar_mantencion(sesion, pauta())

    assert guardada.observados == 1
    assert guardada.firmada_con_biometria is True


def test_la_pauta_de_la_semana_se_sobrescribe_en_vez_de_duplicarse(sesion):
    repositorio.guardar_mantencion(sesion, pauta())
    repositorio.guardar_mantencion(sesion, pauta(autor="Diego Fuentes", observacion="Corregida."))

    registros = repositorio.listar_mantenciones(sesion, "plaza-italia")

    assert len(registros) == 1
    assert registros[0].autor == "Diego Fuentes"


def test_semanas_distintas_conviven_en_el_historial(sesion):
    repositorio.guardar_mantencion(sesion, pauta())
    repositorio.guardar_mantencion(sesion, pauta(semana="2026-W47", etiqueta_semana="Semana 47"))

    assert len(repositorio.listar_mantenciones(sesion, "plaza-italia")) == 2


def test_una_pauta_sin_respuestas_es_rechazada():
    with pytest.raises(ValueError):
        pauta(respuestas={})


def test_se_corrige_la_observacion_de_una_pauta(sesion):
    guardada = repositorio.guardar_mantencion(sesion, pauta())

    actualizada = repositorio.actualizar_mantencion(
        sesion,
        guardada.id,
        esquemas.MantencionActualizar(observacion="Rollo reemplazado el mismo día."),
    )

    assert actualizada.observacion == "Rollo reemplazado el mismo día."


def test_se_elimina_una_pauta(sesion):
    guardada = repositorio.guardar_mantencion(sesion, pauta())

    repositorio.eliminar_mantencion(sesion, guardada.id)

    assert repositorio.listar_mantenciones(sesion, "plaza-italia") == []


def test_el_cumplimiento_marca_al_dia_cuando_coincide_la_semana(sesion):
    repositorio.guardar_mantencion(sesion, pauta())

    resultado = repositorio.cumplimiento(sesion, "plaza-italia", "2026-W48")

    assert resultado.al_dia is True
    assert resultado.semanas_registradas == 1
    assert resultado.items_observados == 1


def test_el_cumplimiento_marca_atrasado_si_la_semana_no_esta_registrada(sesion):
    repositorio.guardar_mantencion(sesion, pauta(semana="2026-W40", etiqueta_semana="Semana 40"))

    resultado = repositorio.cumplimiento(sesion, "plaza-italia", "2026-W48")

    assert resultado.al_dia is False
    assert resultado.ultima_semana == "2026-W40"


def test_un_parking_sin_pautas_no_esta_al_dia(sesion):
    resultado = repositorio.cumplimiento(sesion, "plaza-italia", "2026-W48")

    assert resultado.al_dia is False
    assert resultado.ultima_semana is None
