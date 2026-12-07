"""
Anuncio del servicio en la red local (mDNS / Bonjour).

Permite que la aplicación móvil encuentre el servidor sola, sin que nadie
escriba una dirección IP: el servicio publica en la red un registro
`_sabaterreno._tcp` con su IP, su puerto y qué servicio es, y la app lo
busca al abrir. Es el mismo mecanismo con que aparecen solas las impresoras
o un Chromecast.

Se usa la variante **asíncrona** de zeroconf a propósito: el ciclo de vida de
FastAPI corre dentro de un bucle de eventos, y la API síncrona se niega a
trabajar ahí (`EventLoopBlocked`).

El anuncio es **opcional por diseño**: si la red lo bloquea, si no hay Wi-Fi
o si la biblioteca falla, el servicio arranca igual y sigue respondiendo por
HTTP. Lo único que se pierde es el descubrimiento automático, y para eso la
app permite escribir la dirección a mano.
"""
from __future__ import annotations

import logging
import socket

registro = logging.getLogger("anuncio")

TIPO_SERVICIO = "_sabaterreno._tcp.local."


def ip_local() -> str | None:
    """
    IP de este computador en la red local.

    Se abre un socket UDP hacia una dirección externa —sin enviar nada— y se
    pregunta qué interfaz habría usado el sistema. Es la forma fiable de saber
    cuál de las IP del equipo es la que ven los demás: `gethostname` suele
    devolver 127.0.0.1.
    """
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        sock.connect(("8.8.8.8", 80))
        return sock.getsockname()[0]
    except OSError:
        return None
    finally:
        sock.close()


class AnuncioRed:
    """Publica el servicio en la red mientras la aplicación está arriba."""

    def __init__(self, nombre_servicio: str, puerto: int) -> None:
        self.nombre_servicio = nombre_servicio
        self.puerto = puerto
        self.ip: str | None = None
        self._aiozc = None
        self._info = None

    async def publicar(self) -> bool:
        """Devuelve True si quedó anunciado. Nunca lanza: es un extra."""
        self.ip = ip_local()
        if self.ip is None:
            registro.warning("sin red local: el servicio no se anunciará")
            return False

        try:
            from zeroconf import ServiceInfo
            from zeroconf.asyncio import AsyncZeroconf
        except ImportError:
            registro.warning("zeroconf no está instalado: el servicio no se anunciará")
            return False

        try:
            self._info = ServiceInfo(
                TIPO_SERVICIO,
                f"{self.nombre_servicio}.{TIPO_SERVICIO}",
                addresses=[socket.inet_aton(self.ip)],
                port=self.puerto,
                # La app lee estas propiedades para saber cuál de los dos
                # servicios encontró y a qué contrato responde.
                properties={
                    "servicio": self.nombre_servicio,
                    "version": "1.0.0",
                },
                server=f"saba-{self.nombre_servicio}.local.",
            )
            self._aiozc = AsyncZeroconf()
            await self._aiozc.async_register_service(self._info)
            registro.info(
                "anunciado como %s en %s:%s", self.nombre_servicio, self.ip, self.puerto
            )
            return True
        except Exception as error:  # noqa: BLE001 - el anuncio nunca debe tumbar el servicio
            registro.warning(
                "no se pudo anunciar en la red (%s): %s", type(error).__name__, error
            )
            await self._cerrar()
            return False

    async def retirar(self) -> None:
        """Quita el anuncio al apagar, para no dejar un registro fantasma."""
        if self._aiozc is None:
            return
        try:
            if self._info is not None:
                await self._aiozc.async_unregister_service(self._info)
        except Exception as error:  # noqa: BLE001
            registro.warning("no se pudo retirar el anuncio: %s", error)
        finally:
            await self._cerrar()

    async def _cerrar(self) -> None:
        try:
            if self._aiozc is not None:
                await self._aiozc.async_close()
        except Exception:  # noqa: BLE001
            pass
        self._aiozc = None
        self._info = None
