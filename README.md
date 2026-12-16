# Saba Terreno

Aplicación móvil Android para la gestión de incidencias y continuidad
operacional en una red de estacionamientos, con **microservicios propios** y
consumo de una **API externa**.

**Asignatura:** DSY1105 — Desarrollo de Aplicaciones Móviles
**Evaluación:** Evaluación Final Transversal — Encargo (entrega grupal) y
Presentación (defensa individual)
**Equipo:** 7

| Integrante | RUT | Área de trabajo |
|---|---|---|
| Vicente Gutierrez | 21.149.601-0 | Microservicio de incidencias |
| Luciano Maldonado | 21.082.636-K | Microservicio de operaciones |
| Stefano Montoya | 22.022.199-7 | Capa de red de la app y API externa |
| Ivan Pavon | 21078269-9 | Repositorio, ViewModel y pruebas |



---

## 1. El problema

En un estacionamiento, cuando una barrera no sube o un cajero se traga los
billetes, el operador de turno pierde tiempo buscando a quién avisar y el
registro de la falla queda en un cuaderno o en un grupo de WhatsApp. No hay
trazabilidad, y la gerencia no tiene forma de ver el estado real de la red.

Saba Terreno resuelve eso: el operador reporta la falla desde el teléfono con
evidencia fotográfica, el ticket queda registrado **en el sistema central** con
su historial, y cada parking muestra un semáforo de estado que se calcula a
partir de los tickets abiertos.

---

## 2. Arquitectura general

```
┌─────────────────────────────┐        ┌──────────────────────────────────┐
│  App Android (Kotlin)       │        │  Microservicios propios (FastAPI)│
│                             │        │                                  │
│  ui/        Compose + MVVM  │  HTTP  │  servicio-incidencias  :8001     │
│  domain/    reglas puras    │◄──────►│    └── incidencias.db            │
│  data/repo  repositorio     │Retrofit│                                  │
│  data/local Room (caché)    │        │  servicio-operaciones  :8002     │
│  data/remote Retrofit       │        │    └── operaciones.db            │
└──────────┬──────────────────┘        └──────────────────────────────────┘
           │
           │ HTTPS  ┌────────────────────────────────┐
           └───────►│  API externa: Open-Meteo       │
                    │  clima del sector del parking  │
                    └────────────────────────────────┘
```

### Cómo se reparten las responsabilidades

| Pieza | Rol |
|---|---|
| **Microservicios propios** | Fuente de verdad. Toda escritura pasa por ellos. Cada uno tiene su propia base de datos y nadie entra a la base del vecino. |
| **Room (en el teléfono)** | Caché de lectura. La interfaz observa Room, no la red, así el listado sigue visible en un subterráneo sin señal. |
| **API externa** | Sólo alimenta la interfaz. No escribe en ninguna base. Si no responde, su tarjeta no se dibuja y el resto sigue igual. |

Tres decisiones que vale la pena justificar:

1. **El identificador del ticket lo asigna el servicio, no la app.** El SAU usa
   ese correlativo (`SAU-2026-0412`) por teléfono; dos operadores sin red
   generarían el mismo número. Por eso crear una incidencia sí exige conexión,
   y la pantalla lo dice con claridad.
2. **El login es local (Room).** Un operador tiene que poder entrar a la app en
   el subterráneo del parking, donde no hay señal. Un login contra el servidor
   lo dejaría afuera justo cuando más necesita reportar.
3. **El semáforo se calcula en los dos lados.** La app lo calcula con su caché
   para funcionar sin red; el microservicio lo expone en
   `/api/v1/parkings/{id}/semaforo` para que cualquier otro cliente del sistema
   vea el mismo número. La pantalla muestra el del servicio cuando hay red.

### Paquetes de la app móvil

```
cl.duoc.sabaterreno
├── domain/                 Kotlin puro, sin dependencias de Android
│   ├── model/              Modelos y catálogos del negocio
│   ├── rules/              Semáforo, permisos por rol, semana, clima
│   └── validation/         RUT módulo 11 y validadores de formulario
├── data/
│   ├── local/              Room: entidades, DAOs, conversores, semilla
│   ├── remote/             Retrofit: interfaces de API, DTO, mapeos, Resultado
│   └── repo/               Repositorio y mapeo entidad ↔ dominio
├── ui/
│   ├── theme/              Paleta y tipografía
│   ├── componentes/        Componentes reutilizables
│   └── pantallas/          Pantallas Compose y sus ViewModel
└── nativo/                 Cámara (CameraX) y biometría
```

### Paquetes de cada microservicio

```
backend/servicio-incidencias/
├── app/
│   ├── main.py             FastAPI: ciclo de vida, CORS, sonda de salud
│   ├── configuracion.py    URL de la base y puerto, desde el entorno
│   ├── base_datos.py       Motor SQLAlchemy, sesiones, dependencia de FastAPI
│   ├── modelos.py          Entidades ORM (tablas)
│   ├── esquemas.py         Pydantic: validación de entrada y forma de salida
│   ├── repositorio.py      Acceso a datos y reglas del servicio
│   ├── rutas.py            Endpoints HTTP
│   └── semilla.py          Datos de ejemplo al arrancar
├── conftest.py             Configuración de pruebas (base temporal)
└── tests/                  Pruebas de la lógica y de los endpoints
```

`servicio-operaciones` tiene la misma estructura, más `catalogos.py` (la
dotación de equipos y la pauta semanal, que define operaciones).

---

## 3. Funcionalidades

### En la app móvil

- **Autenticación por RUT y contraseña**, con validación real de dígito
  verificador (módulo 11) y contraseñas almacenadas como hash SHA-256.
- **Cuatro roles con permisos distintos** (Operación terreno, IT, Gerencia,
  Proveedor externo). El proveedor externo no tiene visibilidad sobre los
  cajeros, porque manejan dinero.
- **Semáforo operacional** por equipo y por parking, y contraste con el que
  calcula el microservicio.
- **CRUD completo de incidencias contra el microservicio**: reportar con
  catálogo de fallas según el tipo de equipo, consultar el detalle con su
  historial, actualizar severidad u observación, registrar intervención,
  cerrar con una resolución validada y **eliminar** (con confirmación, porque
  se lleva el historial completo).
- **Vista del operador de campo primero**: al entrar se ve su turno —semáforo
  del parking, ronda preventiva con progreso, agenda del día y el botón de
  reportar— y no la pantalla de un cliente que viene a estacionar.
- **Agenda de mantención programada y eventos**: semana con marcas por día,
  repetición (diaria, semanal, mensual), mantenciones que se marcan como
  hechas y **eventos de alta afluencia con preparación previa** (checklist
  que el operador tilda antes de que parta el partido o el concierto).
- **Supervisión** (antes «Gerencia»): panel de toda la red con el semáforo de
  cada parking, **alertas con plazo de atención (SLA)** donde puede **asignar**
  la incidencia a un proveedor o a TI y **escalarla**, **programar**
  mantenciones y eventos, y **reportes** de cumplimiento de rondas,
  mantenciones al día, tiempo medio de resolución y fallas más frecuentes.
- **Proveedor externo**: pantalla «Mis servicios» con el estado y el SLA de los
  equipos de su contrato y su lista de atención pendiente; al intervenir
  registra **diagnóstico, acción o repuesto y si requiere nueva visita**.
- **Navegación según el rol**: cada perfil ve solo las pestañas de su trabajo.
- **Guías de contingencia** con pasos y criterio de escalamiento al SAU.
- **Ronda de turno** con tarjetas deslizables: se recorre equipo por equipo
  marcando conforme u observado, con deshacer, y el recorrido completo se
  registra en el microservicio de operaciones.
- **Pauta de mantención semanal** firmada con huella digital (o el PIN del
  teléfono), una vez por semana, con historial de semanas anteriores.
- **Encuentra el servidor sola en la red.** Los microservicios se anuncian
  por mDNS y la app los descubre al abrir, sin que nadie escriba una IP. Si la
  red lo bloquea, la dirección se puede escribir a mano en ⋮ ▸ Servidor.
- **Clima del sector desde la API externa**, con advertencia operativa cuando
  las condiciones afectan a los equipos que están a la intemperie.
- **La sesión se recuerda** entre aperturas, retomando el parking en que se
  estaba trabajando.
- **Indicador de conexión**: la pantalla de estado dice si lo que se muestra
  viene del servidor o es la última copia guardada en el teléfono.

### En los microservicios

- Correlativo anual de tickets (`SAU-2026-0001`) asignado por el servicio.
- Historial de eventos automático: creación, escalamiento, notas,
  intervención y cierre, con autor e instante.
- Validación de entrada con Pydantic (un ticket no puede nacer `OPERATIVO`,
  una resolución de cierre exige al menos 10 caracteres, una ronda vacía no se
  registra).
- Conflictos como conflictos: cerrar dos veces una incidencia responde `409`,
  no un error del servidor.
- Borrado en cascada: al eliminar un ticket se eliminan sus eventos.
- Indicadores calculados en el servidor: semáforo por parking y cumplimiento
  de la pauta semanal.
- **Agenda** (operaciones): mantenciones programadas y eventos con repetición,
  responsable, impacto esperado y preparación previa; se siembra con datos de
  ejemplo relativos a la fecha actual.
- **Asignación y escalamiento** (incidencias): quedan en el historial del
  ticket con quién y cuándo; no se asigna ni se escala una incidencia cerrada
  (`409`). Una base ya existente recibe la columna `asignado_a` sin perder
  tickets.

---

## 4. Endpoints

### Microservicio propio: incidencias — `http://localhost:8001`

Documentación interactiva: <http://localhost:8001/docs>

| Método | Ruta | Qué hace | CRUD |
|---|---|---|---|
| `GET` | `/salud` | Sonda de salud (servicio, versión, motor de base) | |
| `GET` | `/api/v1/tickets` | Lista incidencias. Filtros: `parking_id`, `estado`, `solo_abiertos` | R |
| `GET` | `/api/v1/tickets/{id}` | Detalle con su historial de eventos | R |
| `GET` | `/api/v1/tickets/{id}/eventos` | Sólo el historial | R |
| `POST` | `/api/v1/tickets` | Crea la incidencia y asigna el correlativo | **C** |
| `PUT` | `/api/v1/tickets/{id}` | Actualiza falla, severidad, observación o evidencia | **U** |
| `PATCH` | `/api/v1/tickets/{id}/intervencion` | Marca en intervención; admite `diagnostico`, `accion` y `requiere_visita` | U |
| `PATCH` | `/api/v1/tickets/{id}/asignacion` | Supervisión asigna la incidencia (`asignado_a`, `autor`) | U |
| `PATCH` | `/api/v1/tickets/{id}/escalamiento` | Supervisión escala la incidencia (`autor`, `motivo`) | U |
| `PATCH` | `/api/v1/tickets/{id}/cierre` | Cierra con su resolución | U |
| `POST` | `/api/v1/tickets/{id}/eventos` | Agrega una nota al historial | C |
| `DELETE` | `/api/v1/tickets/{id}` | Elimina la incidencia y su historial | **D** |
| `GET` | `/api/v1/parkings/{id}/semaforo` | Semáforo operacional calculado en el servidor | R |

### Microservicio propio: operaciones — `http://localhost:8002`

Documentación interactiva: <http://localhost:8002/docs>

| Método | Ruta | Qué hace | CRUD |
|---|---|---|---|
| `GET` | `/salud` | Sonda de salud | |
| `GET` | `/api/v1/parkings` | Red de estacionamientos con sus coordenadas | R |
| `GET` | `/api/v1/parkings/{id}` | Un parking | R |
| `POST` | `/api/v1/parkings` | Incorpora un parking a la red | C |
| `GET` | `/api/v1/equipos` | Dotación de equipos (catálogo) | R |
| `GET` | `/api/v1/pauta` | Ítems de la pauta semanal (catálogo) | R |
| `GET` | `/api/v1/rondas` | Rondas de un parking (`parking_id`) | R |
| `GET` | `/api/v1/rondas/ultima` | Última ronda registrada (`parking_id`) | R |
| `POST` | `/api/v1/rondas` | Registra la ronda de turno | **C** |
| `DELETE` | `/api/v1/rondas/{id}` | Elimina una ronda registrada por error | **D** |
| `GET` | `/api/v1/mantenciones` | Historial de pautas (`parking_id`) | R |
| `POST` | `/api/v1/mantenciones` | Registra la pauta de la semana | **C** |
| `PUT` | `/api/v1/mantenciones/{id}` | Corrige una pauta ya registrada | **U** |
| `DELETE` | `/api/v1/mantenciones/{id}` | Elimina una pauta | **D** |
| `GET` | `/api/v1/agenda` | Mantenciones y eventos (`parking_id`, `desde`) | R |
| `POST` | `/api/v1/agenda` | Programa una mantención o un evento | **C** |
| `PUT` | `/api/v1/agenda/{id}` | Marca hecha o tilda la preparación previa | **U** |
| `DELETE` | `/api/v1/agenda/{id}` | Quita una entrada de la agenda | **D** |
| `GET` | `/api/v1/parkings/{id}/cumplimiento` | Indicador de cumplimiento semanal | R |

### API externa: Open-Meteo — `https://api.open-meteo.com`

| Método | Ruta | Qué entrega |
|---|---|---|
| `GET` | `/v1/forecast` | Clima actual del punto: temperatura, precipitación, código WMO y viento |

Parámetros usados: `latitude`, `longitude`,
`current=temperature_2m,precipitation,weather_code,wind_speed_10m`,
`timezone=auto`.

**Por qué el clima en una app de estacionamientos.** Las barreras, las cámaras
LPR y la señalética de los accesos están a la intemperie: con lluvia la lectura
de patentes falla más y la ronda de turno cambia de prioridad. Las coordenadas
de cada parking las entrega el microservicio propio; el clima lo entrega la API
externa. El dato se muestra como contexto en la pantalla de estado y **no se
guarda en ninguna base**.

**Diferencia con los microservicios propios.** Son dos clientes Retrofit
distintos, con URL base distinta y rutas distintas. La API externa es pública,
sin clave de acceso, de sólo lectura y sobre HTTPS; además es **prescindible**:
si no responde, la app funciona igual. Los microservicios propios, en cambio,
son la fuente de verdad de los datos del negocio y sí reciben escrituras.

---

## 5. Pasos para ejecutar

**Requisitos:** Android Studio Rabbit 2 (2026.2.2) o superior, JDK 17+,
Android SDK con API 37, Python 3.11+.

### 5.1 Levantar los microservicios (primero)

```bash
cd backend
python3 -m venv .venv
.venv/bin/pip install -r requirements.txt
./iniciar.sh
```

`iniciar.sh` deja ambos servicios escuchando en todas las interfaces y espera a
que respondan su sonda de salud:

```
servicio-incidencias  ->  http://localhost:8001/docs   (pid 13077)
servicio-operaciones  ->  http://localhost:8002/docs   (pid 13078)
  puerto 8001 arriba
  puerto 8002 arriba
```

Para apagarlos: `./iniciar.sh --detener`. Los registros quedan en
`backend/registros/`.

También se pueden levantar uno a uno, que es lo que conviene para explicarlos:

```bash
cd backend/servicio-incidencias && ../.venv/bin/python -m uvicorn app.main:aplicacion --reload --port 8001
cd backend/servicio-operaciones && ../.venv/bin/python -m uvicorn app.main:aplicacion --reload --port 8002
```

Al arrancar, cada servicio crea su esquema y carga datos de ejemplo si su tabla
principal está vacía.

### 5.2 Ejecutar la app

En el **emulador** no hay que configurar nada: la app apunta a `10.0.2.2`, que
es el alias con que el emulador llega al `localhost` del computador.

1. Abrir la carpeta del proyecto en Android Studio y esperar la sincronización.
2. Elegir un emulador con API 26 o superior.
3. Ejecutar con **Run ▸ app**.

Desde la terminal:

```bash
./gradlew installDebug
```

En un **teléfono físico conectado al mismo Wi-Fi no hay que configurar nada**:
los microservicios se anuncian solos en la red al arrancar y la app los
encuentra al abrir.

```bash
./gradlew installDebug
```

La primera vez, el teléfono pregunta si la aplicación puede **encontrar
dispositivos cercanos y conectarse a ellos**. Hay que decir que sí: desde
Android 16 ese permiso —`ACCESS_LOCAL_NETWORK`— es lo que separa salir a
internet de hablar con un equipo de la propia red. Si se rechaza, la tarjeta
del clima se llena igual, porque esa API está en internet, pero los
microservicios quedan inalcanzables y la pantalla se queda en «Sin conexión».
Se puede conceder más tarde desde ⋮ ▸ Servidor, y la app vuelve a
sincronizar sola en cuanto encuentra la dirección.

Si la red bloquea ese descubrimiento —muchas redes de universidad filtran el
tráfico multicast que usa mDNS— la app tiene **⋮ ▸ Servidor**, donde se puede
escribir la IP del computador a mano. La app la prueba antes de guardarla y la
recuerda entre aperturas.

Por **cable**, sin depender de la red:

```bash
adb reverse tcp:8001 tcp:8001 && adb reverse tcp:8002 tcp:8002
./gradlew installDebug -PsabaHost=localhost
```

> **Cómo decide la app a qué servidor apuntar**, en este orden: la dirección
> que alguien escribió a mano, lo que encuentre en la red, y por último la que
> quedó compilada (`10.0.2.2` para el emulador). La regla está en
> `data/remote/ResolucionDireccion.kt` y tiene sus pruebas.

### 5.3 Otros comandos

```bash
./gradlew test                  # 269 pruebas unitarias de la app
./gradlew jacocoInforme         # informe de cobertura
./gradlew assembleRelease       # APK firmado
cd backend && ./pruebas.sh      # 57 pruebas de los microservicios
```

### 5.4 Base de datos de los microservicios

Por defecto cada servicio usa SQLite en su propia carpeta
(`incidencias.db`, `operaciones.db`): no hay servidor que instalar y la
demostración arranca en frío. El motor se cambia por variable de entorno, sin
tocar código, porque SQLAlchemy abstrae el dialecto:

```bash
export SABA_DB_INCIDENCIAS="postgresql+psycopg://saba:clave@localhost:5432/incidencias"
export SABA_DB_OPERACIONES="postgresql+psycopg://saba:clave@localhost:5432/operaciones"
```

### Perfiles de prueba

Los datos son ficticios. Los RUT son válidos según módulo 11 para que pasen la
validación real de la aplicación.

| Perfil | RUT | Contraseña | Puede |
|---|---|---|---|
| Operación terreno | 15.420.895-K | terreno2026 | Reportar, anotar, ronda, pauta |
| Tecnología e IT | 10.234.577-0 | tisaba2026 | Todo el ciclo: intervenir, cerrar, eliminar |
| Gestión y dirección | 98.765.432-5 | gestion2026 | Sólo consultar |
| Proveedor externo | 13.456.789-9 | soporte2026 | Intervenir y anotar; no ve cajeros |

> Para probar la biometría, el emulador necesita una huella inscrita:
> *Settings ▸ Security ▸ Fingerprint*, y luego `adb -e emu finger touch 1`
> cuando la aplicación pida la huella.

---

## 6. Pruebas unitarias

| Suite | Pruebas |
|---|---|
| App móvil (`./gradlew test`) | **436** |
| Microservicios (`backend/pruebas.sh`) | **71** |

### Cobertura de la app

```bash
./gradlew jacocoInforme
# app/build/reports/jacoco/jacocoInforme/html/index.html
```

| Métrica | Cobertura |
|---|---|
| Instrucciones | **85,1 %** |
| Líneas | **89,3 %** |
| Ramas | 78,1 % |

Se mide la **lógica**: dominio, repositorio, capa de red y ViewModel. Queda
fuera del informe lo que es sólo dibujo (los `@Composable`), el código generado
y las clases que dependen del framework de Android. Los DAO también quedan
fuera: su implementación la genera Room en tiempo de compilación y se valida
con pruebas instrumentadas sobre un dispositivo; lo que sí se prueba aquí es
que el repositorio los llame en el orden correcto.

### Qué se prueba y qué se simula

| Capa | Herramienta | Qué se simula |
|---|---|---|
| Dominio (`domain/`) | JUnit | Nada: es Kotlin puro |
| Repositorio | JUnit + **MockK** | Las tres interfaces de API y los DAO de Room |
| ViewModel | JUnit + **MockK** + `kotlinx-coroutines-test` | El repositorio completo |
| Microservicios | **pytest** + `TestClient` | Nada: corren contra una base SQLite temporal |

Las tres interfaces de API son interfaces precisamente para esto: con un doble
se puede forzar un `404`, un `409` o una caída de red sin levantar el backend.
Simular los DAO permite verificar la regla que de verdad importa: **la caché se
escribe sólo cuando el servicio aceptó la operación**.

Los ViewModel se prueban con `StandardTestDispatcher` a través de la regla
`ReglaDispatcherPrincipal`, que reemplaza `Dispatchers.Main`. Como las
corrutinas no avanzan solas, se puede comprobar el estado intermedio
(«enviando», «guardando») y no sólo el final.

---

## 7. APK firmado y llave

| Archivo | Ruta |
|---|---|
| APK firmado | [`entrega/SabaTerreno.apk`](entrega/SabaTerreno.apk) |
| Almacén de claves | [`app/keystore/saba-terreno.jks`](app/keystore/saba-terreno.jks) |
| Credenciales de firma | [`keystore.properties`](keystore.properties) |
| Evidencia de la verificación | [`docs/evidencia-apk.md`](docs/evidencia-apk.md) |
| Firma y Llave | [`docs\captura-apk-firmado.png`](docs\captura-apk-firmado.png) |

### Cómo se generó, paso a paso

**1. Crear el almacén de claves** (una sola vez; la llave sirve para toda la
vida de la app, porque Android exige que las actualizaciones vengan firmadas
con la misma):

```bash
keytool -genkeypair \
  -keystore app/keystore/saba-terreno.jks \
  -alias saba-terreno \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storetype JKS \
  -dname "CN=Saba Terreno, OU=DSY1105, O=Duoc UC, L=Santiago, ST=Region Metropolitana, C=CL"
```

**2. Guardar las credenciales fuera del build**, en `keystore.properties`:

```properties
storeFile=app/keystore/saba-terreno.jks
storePassword=SabaTerreno2026
keyAlias=saba-terreno
keyPassword=SabaTerreno2026
```

**3. Declarar la configuración de firma** en `app/build.gradle.kts`. Se lee el
archivo de propiedades y, si no existe, la variante `release` se genera sin
firmar en vez de romper el build en el computador de otra persona:

```kotlin
val propiedadesFirma = Properties().apply {
    val archivo = rootProject.file("keystore.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}
val hayFirma = propiedadesFirma.getProperty("storeFile") != null

signingConfigs {
    if (hayFirma) {
        create("release") {
            storeFile = rootProject.file(propiedadesFirma.getProperty("storeFile"))
            storePassword = propiedadesFirma.getProperty("storePassword")
            keyAlias = propiedadesFirma.getProperty("keyAlias")
            keyPassword = propiedadesFirma.getProperty("keyPassword")
            enableV2Signing = true
            enableV3Signing = true
        }
    }
}

buildTypes {
    release {
        if (hayFirma) signingConfig = signingConfigs.getByName("release")
    }
}
```

**4. Generar el APK:**

```bash
./gradlew assembleRelease
```

**5. Verificar la firma** con la herramienta del SDK:

```bash
$ANDROID_HOME/build-tools/37.0.0/apksigner verify --verbose --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

```
Verifies
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): true
Number of signers: 1
V2 Signer: certificate DN: CN=Saba Terreno, OU=DSY1105, O=Duoc UC, ...
V2 Signer: key algorithm: RSA
V2 Signer: key size (bits): 2048
```

**Por qué v2 y v3 y no v1.** El proyecto exige Android 8 (`minSdk 26`). Desde
Android 7 el sistema valida la firma v2, que cubre todo el archivo y no sólo
sus entradas; v1 (JAR signing) sólo haría falta para equipos anteriores. v3
agrega la posibilidad de rotar la clave sin publicar la app de nuevo.

> **Nota de seguridad.** `keystore.properties` y el `.jks` se versionan aquí
> porque la pauta de la evaluación pide entregar el APK firmado y la llave
> generada. En un producto real ese archivo va en `.gitignore` y las
> credenciales se inyectan desde el servidor de integración continua.

---

## 8. Planificación y trabajo en equipo

- **GitHub:** historial de commits con mensajes técnicos por integrante.
  <https://github.com/kuroishi-py/Aplicaciones-M-viles>
- **Trello:** tablero con las tareas distribuidas en cinco listas y agrupadas
  por épica. <https://trello.com/b/e7DvvaaD/saba-terreno-dsy1105>
  El detalle de cada tarjeta está en [`docs/trello.md`](docs/trello.md).

---

## 9. Documentación adicional

| Documento | Contenido |
|---|---|
| [`backend/README.md`](backend/README.md) | Los microservicios en detalle: modelo de datos, validaciones, pruebas |
| [`docs/defensa.md`](docs/defensa.md) | Guía de la defensa individual, punto por punto |
| [`docs/trello.md`](docs/trello.md) | Tablero de planificación y su archivo importable |
| [`docs/evidencia-apk.md`](docs/evidencia-apk.md) | Salida completa de la verificación de firma |
| [`docs/cumplimiento-parcial4.md`](docs/cumplimiento-parcial4.md) | Cada indicador de la pauta del Parcial 4, con su evidencia y lo que falta |

---

## Stack

**Microservicios:** Python · FastAPI · SQLAlchemy · Pydantic · pytest
(tecnología aprobada por el docente de la asignatura)

**App móvil:** Kotlin · Jetpack Compose (Material 3) · Navigation Compose ·
MVVM · Room · DataStore · **Retrofit + kotlinx.serialization + OkHttp** ·
CameraX · AndroidX Biometric · JUnit + **MockK** + Turbine + JaCoCo ·
Gradle 9.8.2 con AGP 9.5.0

**Microservicios:** Python 3.12 · **FastAPI** · **SQLAlchemy 2** · Pydantic 2 ·
Uvicorn · SQLite (configurable a PostgreSQL/MySQL) · pytest
