"""
Catálogos fijos del negocio: la dotación de equipos es la misma en todos los
parkings de la red y la pauta semanal la define operaciones.

Viven en el servicio y no en la app para que cambiar la pauta sea desplegar el
microservicio, no publicar una versión nueva en la tienda.
"""
from . import esquemas

EQUIPOS = [
    esquemas.EquipoSalida(id="barrera-in", nombre="Barreras Entrada", tipo=esquemas.TipoEquipo.BARRERA),
    esquemas.EquipoSalida(id="barrera-out", nombre="Barreras Salida", tipo=esquemas.TipoEquipo.BARRERA),
    esquemas.EquipoSalida(id="lpr", nombre="Lectura LPR", tipo=esquemas.TipoEquipo.LPR),
    esquemas.EquipoSalida(id="pos", nombre="Terminales POS", tipo=esquemas.TipoEquipo.POS),
    esquemas.EquipoSalida(id="cajero1", nombre="Cajero N° 1", tipo=esquemas.TipoEquipo.CAJERO),
    esquemas.EquipoSalida(id="cajero2", nombre="Cajero N° 2", tipo=esquemas.TipoEquipo.CAJERO),
]

ITEMS_PAUTA = [
    esquemas.ItemPautaSalida(id="lpr", etiqueta="LPR", titulo="Limpieza lentes LPR"),
    esquemas.ItemPautaSalida(id="goma", etiqueta="Barreras", titulo="Prueba goma barrera"),
    esquemas.ItemPautaSalida(id="pos", etiqueta="POS", titulo="Verificación papel POS"),
    esquemas.ItemPautaSalida(id="caj", etiqueta="Cajeros", titulo="Revisión de billetes y rollo de boletas"),
    esquemas.ItemPautaSalida(id="sen", etiqueta="Accesos", titulo="Señalética y luminaria de accesos"),
]
