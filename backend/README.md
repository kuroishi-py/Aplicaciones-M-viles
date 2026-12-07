# Microservicios de Saba Terreno

Dos microservicios en **FastAPI**, cada uno con su propia base de datos.

| Servicio | Puerto | Base de datos | De qué es dueño |
|---|---|---|---|
| `servicio-incidencias` | 8001 | `incidencias.db` | Tickets y su historial de eventos |
| `servicio-operaciones` | 8002 | `operaciones.db` | Red de parkings, rondas de turno y pauta de mantención |

La regla de oro: **nadie entra a la base del vecino**. Si un servicio necesita
algo del otro, se lo pide por HTTP. Por eso son dos bases y no una con dos
esquemas.

---

## Por qué FastAPI y SQLAlchemy

- **FastAPI** valida la entrada con Pydantic antes de que los datos lleguen a
  la base, y genera la documentación interactiva (`/docs`) a partir del mismo
  código. Eso es importante en un proyecto con un cliente móvil: el contrato
  queda escrito en un solo lugar y se puede probar desde el navegador sin
  escribir un cliente.
- **SQLAlchemy** abstrae el motor. El mismo código corre contra SQLite en el
  computador de desarrollo y contra PostgreSQL en un servidor cambiando una
  variable de entorno.

---

## Puesta en marcha

```bash
cd backend
python3 -m venv .venv
.venv/bin/pip install -r requirements.txt
./iniciar.sh          # levanta los dos; --detener los apaga
```

Uno a uno, que es lo que conviene para explicarlos en una defensa:

```bash
cd servicio-incidencias
../.venv/bin/python -m uvicorn app.main:aplicacion --reload --port 8001
```

```bash
cd servicio-operaciones
../.venv/bin/python -m uvicorn app.main:aplicacion --reload --port 8002
```

`--host 0.0.0.0` (lo que usa `iniciar.sh`) hace falta para que el emulador y un
teléfono físico en la misma red Wi-Fi puedan entrar. Sin él, uvicorn sólo
escucha en `127.0.0.1` y el emulador no llega.

Al arrancar, cada servicio:

1. crea su esquema si no existe (`crear_tablas()`),
2. carga datos de ejemplo **sólo si su tabla principal está vacía**,
3. **se anuncia en la red local** por mDNS (`app/anuncio.py`), para que la
   aplicación móvil lo encuentre sin que nadie escriba una IP.

El anuncio usa la variante asíncrona de `zeroconf`: el ciclo de vida de
FastAPI corre dentro de un bucle de eventos y la API síncrona se niega a
trabajar ahí (`EventLoopBlocked`). Es un extra deliberadamente opcional: si la
red lo bloquea o la biblioteca falla, el servicio arranca igual y sigue
respondiendo por HTTP; lo único que se pierde es el descubrimiento
automático.

Para comprobar que se están anunciando:

```bash
avahi-browse -rt _sabaterreno._tcp
```

---

## Estructura de cada servicio

```
app/
├── main.py             FastAPI: ciclo de vida, CORS, sonda de salud
├── configuracion.py    URL de la base y puerto, leídos del entorno
├── base_datos.py       Motor, fábrica de sesiones, dependencia de FastAPI
├── modelos.py          Entidades ORM: las tablas
├── esquemas.py         Pydantic: validación de entrada y forma de salida
├── repositorio.py      Acceso a datos y reglas del servicio
├── rutas.py            Endpoints HTTP
├── semilla.py          Datos de ejemplo
└── catalogos.py        (sólo operaciones) equipos y pauta semanal
```

Las capas están separadas por la misma razón que en la app móvil:

- **`rutas.py` no habla con SQLAlchemy.** Recibe el cuerpo ya validado por
  Pydantic, llama al repositorio y traduce las excepciones del dominio a
  códigos HTTP. Es la única capa que conoce HTTP.
- **`repositorio.py` no conoce HTTP.** Lanza `TicketNoEncontrado` o
  `TicketYaCerrado`, no `HTTPException`. Por eso su lógica se prueba sin
  levantar el servidor.
- **`esquemas.py` está separado de `modelos.py`** a propósito: lo que viaja por
  la red no es lo mismo que lo que se guarda. Así el contrato de la API no
  cambia cuando cambia una columna.

---

## Modelo de datos

### servicio-incidencias

```
tickets                                eventos
├── id            TEXT  PK             ├── id         INTEGER PK autoincrement
│   (SAU-2026-0412)                    ├── ticket_id  TEXT FK → tickets.id
├── parking_id    TEXT  (índice)       │   ON DELETE CASCADE  (índice)
├── equipo_id     TEXT                 ├── instante   TIMESTAMP
├── falla         TEXT                 ├── autor      TEXT
├── severidad     TEXT  (índice)       └── detalle    TEXT
│   OPERATIVO | DEGRADADO |
│   FUERA_DE_SERVICIO                  Relación: un ticket tiene muchos
├── estado        TEXT  (índice)       eventos; al borrar el ticket se van
│   ESCALADO | EN_INTERVENCION |       sus eventos en cascada.
│   CERRADO
├── autor         TEXT
├── observacion   TEXT
├── creado        TIMESTAMP
├── cerrado       TIMESTAMP NULL
└── foto_uri      TEXT NULL
```

### servicio-operaciones

```
parkings                     rondas                      mantenciones
├── id        TEXT PK        ├── id         INTEGER PK   ├── id          INTEGER PK
├── nombre    TEXT           ├── parking_id TEXT (índice)├── parking_id  TEXT
├── comuna    TEXT           ├── autor      TEXT         ├── semana      TEXT
├── latitud   REAL           ├── instante   TIMESTAMP    │   (2026-W48)
├── longitud  REAL           └── resultados JSON         ├── etiqueta_semana TEXT
└── activo    BOOLEAN            {equipo: CONFORME|      ├── autor       TEXT
                                  OBSERVADO}            ├── instante    TIMESTAMP
Las coordenadas las usa la                               ├── respuestas  JSON
app para consultar el clima                              ├── observacion TEXT
en la API externa.                                       ├── foto_uri    TEXT NULL
                                                         └── firmada_con_biometria
                                                         UNIQUE(parking_id, semana)
```

**Por qué JSON para `resultados` y `respuestas`.** Son un mapa
`equipo → resultado` de largo variable. Normalizarlo a una tabla hija obligaría
a una consulta extra para dibujar una sola tarjeta, y JSON es un tipo nativo
tanto en SQLite como en PostgreSQL.

**Por qué `UNIQUE(parking_id, semana)`.** La pauta es un estado semanal, no un
historial de intentos: si llega otra vez la misma semana, se sobrescribe. La
restricción lo garantiza en la base, no sólo en el código.

---

## Reglas que hace cumplir el backend

| Regla | Dónde vive | Qué responde si se incumple |
|---|---|---|
| Un ticket no puede nacer `OPERATIVO` | validador de Pydantic | `422` |
| La resolución de cierre exige ≥ 10 caracteres | esquema `CierreEntrada` | `422` |
| Una ronda sin equipos revisados no se registra | validador de `RondaCrear` | `422` |
| Una pauta sin ítems respondidos no se registra | validador de `MantencionCrear` | `422` |
| No se interviene ni se cierra dos veces una incidencia | `repositorio.py` | `409` |
| El `id` del ticket lo asigna el servicio | `siguiente_id()` | — |
| Las coordenadas deben ser geográficamente posibles | `Field(ge=-90, le=90)` | `422` |
| El `id` de un parking sigue el formato de la red | `pattern=r"^[a-z0-9-]+$"` | `422` |

El correlativo se calcula sobre el máximo del año en curso, de modo que el
identificador siga siendo legible para quien atiende el SAU por teléfono:
`SAU-2026-0001`, `SAU-2026-0002`…

Las fechas se guardan y se devuelven **siempre en UTC con sufijo `Z`**. SQLite
no guarda la zona horaria, así que un valor leído de la base vuelve sin ella;
el serializador asume UTC —es lo único que el servicio escribe— y emite el
formato completo para que el cliente no tenga que adivinar.

---

## Pruebas

```bash
./pruebas.sh        # los dos servicios, con informe de cobertura
```

o uno solo:

```bash
cd servicio-incidencias && ../.venv/bin/python -m pytest -v
```

| Servicio | Pruebas |
|---|---|
| `servicio-incidencias` | 31 (16 de lógica + 15 de endpoints) |
| `servicio-operaciones` | 40 (22 de lógica + 18 de endpoints) |
| **Total** | **71** |

Cada prueba corre contra una base SQLite en un **archivo temporal** que se crea
y se borra con la sesión de pytest, nunca contra `incidencias.db`. Se usa
archivo y no `sqlite://` en memoria porque el cliente de pruebas de FastAPI
atiende en otro hilo, y una base en memoria no se comparte entre conexiones.

Las pruebas están en dos niveles a propósito:

- `tests/test_repositorio.py` prueba la **lógica** llamando al repositorio
  directamente. Es donde se verifican las reglas del negocio: que el
  correlativo avance, que el semáforo tome la peor severidad abierta, que no se
  cierre dos veces un ticket.
- `tests/test_api.py` prueba los **endpoints** con `TestClient`. Es donde se
  verifica el contrato HTTP: que el CRUD complete su ciclo, que un cierre
  repetido dé `409` y no `500`, que un cuerpo inválido dé `422`.

---

## Cambiar de motor de base de datos

SQLite es el valor por defecto porque no hay servidor que instalar y la
demostración arranca en frío. Para PostgreSQL basta con la variable de entorno
y el driver:

```bash
.venv/bin/pip install "psycopg[binary]"

export SABA_DB_INCIDENCIAS="postgresql+psycopg://saba:clave@localhost:5432/incidencias"
export SABA_DB_OPERACIONES="postgresql+psycopg://saba:clave@localhost:5432/operaciones"

./iniciar.sh
```

La sonda de salud informa qué motor está en uso, así que se puede verificar sin
entrar al código:

```bash
curl -s localhost:8001/salud
{"servicio":"servicio-incidencias","version":"1.0.0","estado":"arriba","base_datos":"postgresql"}
```

Otras variables:

| Variable | Para qué | Valor por defecto |
|---|---|---|
| `SABA_DB_INCIDENCIAS` | URL de la base de incidencias | SQLite local |
| `SABA_DB_OPERACIONES` | URL de la base de operaciones | SQLite local |
| `SABA_CORS` | Orígenes permitidos, separados por coma | `*` |
| `PUERTO` | Puerto del servicio | 8001 / 8002 |

---

## Probar a mano

Documentación interactiva, que es la forma más rápida de mostrarlos:

- <http://localhost:8001/docs>
- <http://localhost:8002/docs>

Desde la terminal, el ciclo completo de una incidencia:

```bash
# Crear
ID=$(curl -s -X POST localhost:8001/api/v1/tickets \
  -H 'Content-Type: application/json' \
  -d '{"parking_id":"plaza-italia","equipo_id":"cajero1",
       "falla":"Atasco de billetes / Sin vuelto","severidad":"DEGRADADO",
       "autor":"Camila Rojas","observacion":"Se traga los billetes."}' \
  | python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])')

# Leer con su historial
curl -s localhost:8001/api/v1/tickets/$ID | python3 -m json.tool

# Actualizar la severidad
curl -s -X PUT localhost:8001/api/v1/tickets/$ID \
  -H 'Content-Type: application/json' -d '{"severidad":"FUERA_DE_SERVICIO"}'

# Semáforo calculado en el servidor
curl -s localhost:8001/api/v1/parkings/plaza-italia/semaforo

# Intervenir y cerrar
curl -s -X PATCH localhost:8001/api/v1/tickets/$ID/intervencion \
  -H 'Content-Type: application/json' -d '{"autor":"Diego Fuentes"}'
curl -s -X PATCH localhost:8001/api/v1/tickets/$ID/cierre \
  -H 'Content-Type: application/json' \
  -d '{"resolucion":"Se liberó el atasco y se probó con tres billetes","autor":"Diego Fuentes"}'

# Eliminar (se lleva el historial en cascada)
curl -s -X DELETE localhost:8001/api/v1/tickets/$ID -w '%{http_code}\n'
```
