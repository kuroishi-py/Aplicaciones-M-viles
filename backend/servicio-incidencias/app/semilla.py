"""
Datos iniciales del servicio de incidencias.

Se cargan sólo si la tabla está vacía, para que el servicio arranque con
contenido en una demostración sin pisar datos reales si ya existen.
"""
from datetime import timedelta

from sqlalchemy import select
from sqlalchemy.orm import Session

from .modelos import Evento, Ticket, ahora

HORA = timedelta(hours=1)


def sembrar_si_hace_falta(sesion: Session) -> bool:
    """Devuelve True si efectivamente insertó los datos de ejemplo."""
    if sesion.scalar(select(Ticket.id).limit(1)) is not None:
        return False

    momento = ahora()
    anio = momento.year

    tickets = [
        (
            Ticket(
                id=f"SAU-{anio}-0412",
                parking_id="plaza-italia",
                equipo_id="cajero2",
                falla="Atasco de billetes / Sin vuelto",
                severidad="DEGRADADO",
                estado="EN_INTERVENCION",
                autor="Camila Rojas",
                observacion="Falla recurrente desde las 10:15. Pantalla congelada.",
                creado=momento - 3 * HORA,
            ),
            [
                (momento - 3 * HORA, "Camila Rojas", "Ticket creado desde la app (Degradado)."),
                (momento - 2 * HORA, "Diego Fuentes", "Técnico en camino. Se mantiene cobro en cajero N° 1."),
            ],
        ),
        (
            Ticket(
                id=f"SAU-{anio}-0413",
                parking_id="apumanque",
                equipo_id="lpr",
                falla="Lectura de patentes intermitente",
                severidad="DEGRADADO",
                estado="ESCALADO",
                autor="Camila Rojas",
                observacion="Falla 4 de cada 10 vehículos en la entrada.",
                creado=momento - 5 * HORA,
            ),
            [(momento - 5 * HORA, "Camila Rojas", "Ticket creado desde la app (Degradado).")],
        ),
        (
            Ticket(
                id=f"SAU-{anio}-0414",
                parking_id="antofagasta",
                equipo_id="barrera-out",
                falla="Brazo no sube",
                severidad="FUERA_DE_SERVICIO",
                estado="ESCALADO",
                autor="Operador de turno",
                observacion="Salida con contingencia manual, se cobra con POS portátil.",
                creado=momento - HORA,
            ),
            [(momento - HORA, "Operador de turno", "Ticket creado desde la app (Fuera de servicio).")],
        ),
        (
            Ticket(
                id=f"SAU-{anio}-0409",
                parking_id="bellavista",
                equipo_id="pos",
                falla="Sin conexión",
                severidad="DEGRADADO",
                estado="CERRADO",
                autor="Camila Rojas",
                observacion="Terminal sin red.",
                creado=momento - 30 * HORA,
                cerrado=momento - 26 * HORA,
            ),
            [
                (momento - 30 * HORA, "Camila Rojas", "Ticket creado desde la app (Degradado)."),
                (momento - 26 * HORA, "Diego Fuentes", "Cierre: se reemplazó el cable de red del terminal."),
            ],
        ),
    ]

    for ticket, eventos in tickets:
        sesion.add(ticket)
        for instante, autor, detalle in eventos:
            sesion.add(Evento(ticket_id=ticket.id, instante=instante, autor=autor, detalle=detalle))

    sesion.commit()
    return True
