# Guía de la defensa individual (Parcial 5)

15 minutos por estudiante. La defensa es **individual**: la nota depende de lo
que cada uno demuestre, aunque el proyecto se haya trabajado en parejas. No se
permite IA ni material de apoyo durante la defensa, así que esta guía es para
**estudiarla antes**, no para leerla ahí.

El orden sigue los nueve puntos de la pauta.

---

## Antes de empezar: deja todo listo

```bash
# 1. Microservicios arriba (esto primero, siempre)
cd backend && ./iniciar.sh

# 2. Comprobar que responden
curl -s localhost:8001/salud
curl -s localhost:8002/salud

# 3. Emulador y app
cd .. && ./gradlew installDebug
```

Ten abiertas en el navegador <http://localhost:8001/docs> y
<http://localhost:8002/docs>: son la forma más rápida de mostrar los endpoints.

> **Si el proyecto no se ejecuta en la defensa, los ítems posteriores al error
> valen cero.** Dedica los primeros minutos a dejarlo corriendo.

---

## 1. Inicio del proyecto y entorno

**Qué mostrar:** la app corriendo en el emulador y los dos microservicios
respondiendo.

**Qué explicar:**

- Los microservicios se levantan con `uvicorn app.main:aplicacion --port 8001`.
  Son dos procesos independientes, cada uno con su base de datos.
- La app apunta a `10.0.2.2`, que es el alias con que el emulador llega al
  `localhost` del computador. En un teléfono físico se pasa la IP del equipo
  con `-PsabaHost=192.168.1.x`, sin tocar código, porque las URL están en
  `BuildConfig` y se definen en `app/build.gradle.kts`.
- Dependencias de la app: Compose y Material 3 para la interfaz, Room para la
  caché local, **Retrofit + kotlinx.serialization + OkHttp** para la red,
  CameraX y Biometric para los recursos nativos, y MockK + JaCoCo para las
  pruebas. Están declaradas en `gradle/libs.versions.toml`, un catálogo de
  versiones, para que la versión se escriba una sola vez.
- Dependencias del backend: FastAPI, SQLAlchemy, Pydantic y Uvicorn, en
  `backend/requirements.txt`, instaladas en un entorno virtual.

---

## 2. Arquitectura general

**Qué explicar — la app móvil (MVVM):**

| Capa | Paquete | Qué hace |
|---|---|---|
| Modelo | `domain/` | Kotlin puro: modelos, reglas, validadores. No conoce Android. |
| | `data/local/` | Room: la caché en el teléfono |
| | `data/remote/` | Retrofit: interfaces de API, DTO, mapeos |
| | `data/repo/` | El repositorio: única puerta de entrada a los datos |
| Vista-Modelo | `ui/pantallas/*ViewModel` | Expone un `UiState` como `StateFlow` |
| Vista | `ui/pantallas/*Screen` | Compose: dibuja el estado y avisa de los gestos |

La frase que resume el diseño: **la validación vive en el dominio, no en la
interfaz**. Los validadores son objetos sin estado que reciben los datos del
formulario y devuelven un `ResultadoValidacion`. El ViewModel sólo orquesta:
pide la validación y expone el resultado. La pantalla decide cómo dibujar el
error. Por eso las reglas se prueban sin levantar un `Activity`.

El flujo de datos es unidireccional: Room emite `Flow`, el repositorio los
traduce a modelos de dominio, el ViewModel los expone como `StateFlow` y
Compose se recompone solo.

**Qué explicar — los microservicios:**

Mismo principio de capas:

- `rutas.py` es la única capa que conoce HTTP. Traduce las excepciones del
  dominio (`TicketYaCerrado`) a códigos (`409`).
- `repositorio.py` tiene la lógica y no conoce HTTP, así que se prueba sin
  levantar el servidor.
- `esquemas.py` (Pydantic) está separado de `modelos.py` (ORM) porque lo que
  viaja por la red no es lo mismo que lo que se guarda.

---

## 3. Microservicios creados

**Qué mostrar:** `/docs` de cada servicio, y el código de una ruta.

**`servicio-incidencias` (8001)** — dueño de los tickets y su historial.

- `POST /api/v1/tickets` — crea y **asigna el correlativo**
- `GET /api/v1/tickets` — lista, con filtros `parking_id`, `estado`, `solo_abiertos`
- `GET /api/v1/tickets/{id}` — detalle con historial
- `PUT /api/v1/tickets/{id}` — actualiza falla, severidad, observación, evidencia
- `PATCH .../intervencion` y `PATCH .../cierre` — mueven el estado
- `POST .../eventos` — agrega una nota
- `DELETE /api/v1/tickets/{id}` — elimina en cascada
- `GET /api/v1/parkings/{id}/semaforo` — métrica calculada en el servidor

**`servicio-operaciones` (8002)** — dueño de la red, las rondas y la pauta.

- `GET /api/v1/parkings` — la red **con sus coordenadas**
- `GET /api/v1/equipos` y `GET /api/v1/pauta` — catálogos
- `POST /api/v1/rondas`, `GET /api/v1/rondas/ultima`, `DELETE /api/v1/rondas/{id}`
- `POST`, `PUT`, `DELETE` `/api/v1/mantenciones` y `GET` con `parking_id`
- `GET /api/v1/parkings/{id}/cumplimiento` — indicador para gerencia

**Por qué dos servicios y no uno.** Porque son dos dominios con ciclos de vida
distintos: las incidencias son transaccionales y de alta frecuencia, la red de
parkings y la pauta son datos de configuración que cambian poco. Separarlos
permite escalar y desplegar el de incidencias sin tocar el otro. Cada uno tiene
**su propia base de datos** y se hablan por HTTP, nunca por tablas compartidas.

**Por qué el `PATCH` de cierre no es un `PUT`.** `PUT` reemplaza los datos del
ticket; cerrar es una **transición de estado** que además genera un evento en
el historial y fija la fecha de cierre. Son operaciones distintas, con
validaciones distintas: la de cierre exige una resolución de al menos 10
caracteres.

---

## 4. Consumo de API externa

**Qué mostrar:** la tarjeta de clima en la pantalla de estado, y
`data/remote/ApiClima.kt`.

**La API:** Open-Meteo, `GET https://api.open-meteo.com/v1/forecast`, con
`latitude`, `longitude`, `current=temperature_2m,precipitation,weather_code,wind_speed_10m`.
Es pública y **sin clave de acceso**, así que no hay credenciales que proteger
en la app.

**Por qué el clima en una app de estacionamientos.** Las barreras, las cámaras
LPR y la señalética de los accesos están a la intemperie: con lluvia la lectura
de patentes falla más y la ronda de turno cambia de prioridad. La app muestra
una advertencia operativa concreta: *«Está lloviendo: la lectura LPR puede
fallar y los lentes se ensucian más rápido»*.

**La estructura del servicio Retrofit.** Hay un `Retrofit` por destino porque
cada uno tiene su URL base, pero **comparten el mismo `OkHttpClient`** para
reutilizar el pool de conexiones y tener tiempos de espera uniformes
(`ClienteHttp.kt`). El conversor es `kotlinx.serialization` con
`ignoreUnknownKeys = true`: si mañana el servicio agrega un campo, la app no se
rompe.

**Diferencias entre la API externa y los microservicios propios:**

| | API externa (Open-Meteo) | Microservicios propios |
|---|---|---|
| Quién la controla | Un tercero | Nosotros |
| Operaciones | Sólo lectura | Lectura y escritura (CRUD) |
| Esquema | Lo define el tercero; puede cambiar sin avisar | Lo definimos nosotros |
| Autenticación | Ninguna, es pública | — (en producción iría un token) |
| Protocolo | HTTPS obligatorio | HTTP en claro en desarrollo, permitido sólo para los hosts locales en `network_security_config.xml` |
| Persistencia | **No se guarda en ninguna base** | Son la fuente de verdad |
| Si se cae | La tarjeta no se dibuja; la app funciona igual | No se puede crear ni modificar incidencias |

Esa última fila es la clave: la API externa es **prescindible** y está aislada
en su propia corrutina, de modo que una caída de Open-Meteo no impide ver las
incidencias (`EstadoViewModel.kt`).

---

## 5. Persistencia remota

**Qué mostrar:** el flujo completo de una incidencia, de la app a la base.

Sigue este guion, que es exactamente lo que pide la pauta (insertar, actualizar
y eliminar desde la app):

1. **Insertar.** Reporta una falla desde la app. Muestra en `/docs` o con
   `curl` que el ticket ya está en el microservicio, con el correlativo que
   **el servicio** asignó.
2. **Actualizar.** Registra la intervención y luego ciérrala con una
   resolución. Muestra cómo el historial creció en el servicio.
3. **Eliminar.** Entra con el perfil de IT, abre la incidencia y usa *Eliminar
   incidencia*. Muestra que `GET /api/v1/tickets/{id}` ahora responde `404` y
   que los eventos se fueron en cascada.

**Cómo explicar la lógica de persistencia (esto es lo que más pesa):**

> «Los microservicios son la fuente de verdad. Toda escritura va primero al
> servicio; sólo si el servicio la acepta, se guarda en la caché del teléfono.
> Room no es la base de datos del sistema: es la caché de lectura. La interfaz
> observa Room, no la red, y por eso el listado sigue visible en un subterráneo
> sin señal y la pantalla se refresca sola cuando llega la respuesta.»

Y la decisión que conviene justificar sin que te la pregunten:

> «El identificador del ticket lo asigna el servicio, no la app. El SAU usa ese
> correlativo por teléfono; dos operadores sin red generarían el mismo número.
> Por eso crear una incidencia sí exige conexión, y la pantalla lo dice con
> claridad en vez de fingir que se guardó.»

El código que lo demuestra está en `SabaRepository.eliminarTicket()`: se borra
primero en el servicio y **sólo después** en la caché. Y en
`SabaRepositoryTest`, la prueba
`si el servicio no acepta el borrado la cache queda intacta`.

**Si te preguntan por qué el login es local:** porque un operador tiene que
poder entrar a la app en el subterráneo del parking, donde no hay señal. Un
login contra el servidor lo dejaría afuera justo cuando más necesita reportar.

---

## 6. Pruebas unitarias

**Qué mostrar:**

```bash
./gradlew test              # 269 pruebas de la app
./gradlew jacocoInforme     # cobertura: 84,6 % instrucciones, 89,2 % líneas
cd backend && ./pruebas.sh  # 57 pruebas de los microservicios
```

El informe HTML queda en
`app/build/reports/jacoco/jacocoInforme/html/index.html`.

**Qué lógica se prueba:**

| Capa | Qué se verifica |
|---|---|
| `domain/` | Módulo 11 del RUT, validadores, semáforo, permisos por rol, interpretación del clima |
| `data/remote/` | Traducción de errores de red, mapeo DTO → dominio con datos corruptos |
| `data/repo/` | Que la caché se escriba **sólo** si el servicio aceptó |
| `ui/*ViewModel` | Orquestación: validar antes de enviar, estados de carga, manejo de fallos |
| Backend | Reglas del servicio y contrato HTTP |

**Qué se simula y cómo (esto es lo que te van a preguntar):**

- **Las tres interfaces de API se simulan con MockK.** Son interfaces
  precisamente para esto: con un doble se puede forzar un `404`, un `409` o una
  caída de red sin levantar el backend, y la prueba no depende de que el
  servidor esté corriendo.
- **Los DAO de Room también se simulan.** Room genera su implementación en
  tiempo de compilación y necesita un dispositivo para correr. Simular el DAO
  deja la prueba en la JVM y, más importante, permite **verificar que la caché
  se escribe sólo cuando el servicio aceptó** la operación, con
  `coVerify(exactly = 0) { tickets.guardarConEventos(any(), any()) }`.
- **En los ViewModel se simula el repositorio completo**, que es su frontera.
- **El dominio no se simula**: es Kotlin puro, se le pasan datos y se comprueba
  el resultado.
- **En el backend no se simula nada.** Las pruebas corren contra una base
  SQLite en un archivo temporal, así que prueban la lógica *y* el SQL real.

**La regla de JUnit `ReglaDispatcherPrincipal`.** Los ViewModel lanzan sus
corrutinas en `viewModelScope`, que corre en `Dispatchers.Main`. En una prueba
unitaria ese dispatcher no existe —no hay Looper de Android— así que la regla lo
reemplaza por un `StandardTestDispatcher`. Como con ese dispatcher las
corrutinas **no avanzan solas**, se puede comprobar el estado intermedio
(«enviando», «guardando») con `advanceTimeBy` y no sólo el final.

**Una prueba concreta que conviene tener lista para ejecutar en vivo:**
`SabaRepositoryTest > si el servicio no responde, el ticket no se guarda en la cache`.
Es corta, demuestra el mock, y la regla que verifica es el corazón del diseño.

---

## 7. Firma y generación del APK

**Qué mostrar:** el `.jks`, el `keystore.properties`, el bloque
`signingConfigs` de `app/build.gradle.kts` y la salida de `apksigner verify`.

**Los pasos, en orden:**

1. `keytool -genkeypair` crea el almacén de claves. Una sola vez: Android exige
   que todas las actualizaciones de la app vengan firmadas con **la misma**
   llave, y si se pierde no se puede volver a publicar.
2. Las credenciales van en `keystore.properties`, fuera del `build.gradle.kts`.
3. `signingConfigs { create("release") { ... } }` lee ese archivo. Si no
   existe, la variante `release` se genera sin firmar en vez de romper el build
   en el computador de otra persona.
4. `buildTypes { release { signingConfig = ... } }` asocia la firma.
5. `./gradlew assembleRelease` genera el APK.
6. `apksigner verify --verbose --print-certs` lo comprueba.

El detalle completo, con los comandos y la salida, está en el
[README](../README.md#7-apk-firmado-y-llave) y en
[`evidencia-apk.md`](evidencia-apk.md).

**Por qué v2 y v3 y no v1.** El proyecto exige Android 8 (`minSdk 26`). Desde
Android 7 el sistema valida la firma **v2**, que cubre todo el archivo en vez de
sus entradas una por una; v1 (JAR signing) sólo haría falta para equipos
anteriores. **v3** agrega la posibilidad de rotar la clave sin publicar la app
de nuevo.

**Si preguntan por el `.jks` versionado en el repositorio:** la pauta pide
entregar el APK firmado y la llave generada, así que aquí va a propósito. En un
producto real ese archivo va en `.gitignore` y las credenciales se inyectan
desde el servidor de integración continua; en Play Store, además, se usa *Play
App Signing*, donde Google custodia la llave de firma final.

---

## 8. Colaboración

**Qué mostrar:** `git log` con los commits, las ramas, y el tablero de Trello.

```bash
git log --oneline --graph --all | head -30
git log --pretty='%an: %s' | head -20      # commits por integrante
git shortlog -sn                            # cuántos hizo cada uno
```

Ten claro **qué hiciste tú**: qué archivos, qué decisión técnica defendiste, qué
problema resolviste. La pauta evalúa que expongas *tu* participación, no la del
equipo.

El tablero y las tarjetas están en [`trello.md`](trello.md).

---

## 9. Modificación en tiempo real (40 % de la nota)

Es el ítem que más pesa. Piden integrar o modificar una funcionalidad que
afecte **a la app, a la base de datos y a los microservicios** a la vez.

### Ensaya este cambio completo

Agregar un campo nuevo al ticket —por ejemplo `patente`, la patente del
vehículo afectado cuando la falla es de una barrera— toca las tres capas:

**1. Microservicio** (`backend/servicio-incidencias/`):

```python
# modelos.py — la columna
patente: Mapped[str | None] = mapped_column(String(10), nullable=True)

# esquemas.py — entrada y salida
class TicketCrear(BaseModel):
    ...
    patente: str | None = Field(default=None, max_length=10)

class TicketSalida(BaseModel):
    ...
    patente: str | None = None

# repositorio.py — al crear
patente=datos.patente,
```

Borra `incidencias.db` para que se vuelva a crear el esquema, o añade la
columna con `ALTER TABLE`. Reinicia el servicio y muéstralo en `/docs`.

**2. App — capa de red** (`data/remote/ApiIncidencias.kt`):

```kotlin
@Serializable
data class TicketDto(
    ...
    val patente: String? = null
)
```

**3. App — base local** (`data/local/Entidades.kt` + migración):

```kotlin
// TicketEntity
val patente: String? = null

// SabaDatabase: subir a version = 4 y agregar
private val MIGRACION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tickets ADD COLUMN patente TEXT")
    }
}
```

**4. App — mapeos, dominio, ViewModel y pantalla**, siguiendo el campo hacia
arriba hasta un `OutlinedTextField` en `NuevoTicketScreen`.

**5. Una prueba** que lo cubra, en `MapeosRemotosTest` o
`NuevoTicketViewModelTest`.

### Otras variantes que podrían pedirte

| Petición | Dónde tocar |
|---|---|
| Un endpoint nuevo (p. ej. tickets por equipo) | `rutas.py` + `repositorio.py` → `ApiIncidencias.kt` → repositorio → ViewModel |
| Un campo más de la API externa (humedad) | `ApiClima.kt` (`current=...,relative_humidity_2m`) → `ClimaActualDto` → `Clima` → `TarjetaClima` |
| Una validación nueva en el backend | `esquemas.py` con un `field_validator`, y su prueba en `tests/` |
| Un filtro nuevo en el listado | `Query` en `rutas.py` → `repositorio.listar_tickets` → interfaz Retrofit |
| Una prueba nueva | Copia una existente del archivo que corresponda y cambia el caso |

### Consejos para ese momento

- **Anota los pasos antes de tocar el teclado.** La pauta lo permite
  explícitamente y evita que te pierdas a mitad de camino.
- **Haz el cambio de atrás hacia adelante**: primero el microservicio, luego el
  DTO, luego Room, luego la pantalla. Así cada paso se puede probar solo.
- **Ejecuta algo después de cada capa**: `pytest` o `curl` para el backend,
  `./gradlew test` para la app. Es más rápido que descubrir el error al final.
- Si no compila y se te acaba el tiempo, **explica en voz alta qué falta**. La
  pauta valora tanto lo que haces como lo que explicas.

---

## Preguntas que es probable que te hagan

**¿Por qué FastAPI y no Spring Boot?**
Son dos formas de construir el mismo microservicio REST: controlador, capa de
servicio, repositorio y entidades. FastAPI resuelve la validación de entrada
con Pydantic y genera la documentación OpenAPI desde el mismo código, lo que
acortó el ciclo con el cliente móvil. La arquitectura por capas —rutas,
repositorio, modelos, esquemas— es la misma que tendría en Spring con
`@RestController`, `@Service`, `@Repository` y `@Entity`.

**¿Por qué Room si los datos están en el servidor?**
Porque un operador de terreno trabaja en subterráneos sin señal. Room es la
caché de lectura: la interfaz la observa y por eso el listado sigue visible sin
red. No es la base del sistema.

**¿Qué pasa si se cae un microservicio?**
Las lecturas siguen funcionando con la última copia guardada, y la pantalla de
estado lo dice: *«Sin conexión: se muestra la última copia guardada»*. Las
escrituras se rechazan con un mensaje claro en vez de fingir que se guardaron.

**¿Por qué el semáforo se calcula dos veces?**
La app lo calcula con su caché para funcionar sin red; el microservicio lo
expone en un endpoint para que cualquier otro cliente del sistema vea el mismo
número. La pantalla muestra el del servicio cuando hay red, y tener los dos
permite notar de inmediato si no coinciden.

**¿Cómo evitas que la app se caiga si el servicio manda algo raro?**
Todas las llamadas pasan por `llamar { }`, que traduce las excepciones a un
`Resultado` sellado; el ViewModel está obligado a decidir qué mostrar. Y en el
mapeo, un enum desconocido cae en un valor por defecto en vez de lanzar: un
solo registro corrupto no debe dejar al operador sin su listado. Hay pruebas
para los dos casos.

**¿Por qué los DAO no aparecen en el informe de cobertura?**
Porque su implementación la genera Room en tiempo de compilación: medir
cobertura sobre código generado no dice nada. Lo que sí se prueba es que el
repositorio los llame en el orden correcto, con `coVerify`.

**¿Cómo sabe la app dónde está el servidor?**
No lo lleva escrito. Los dos microservicios se anuncian solos en la red al
arrancar por **mDNS**, con el tipo `_sabaterreno._tcp` —el mismo mecanismo con
que aparecen las impresoras—, y la app pregunta por ese tipo al abrir. Basta
con encontrar uno: los dos corren en el mismo computador y sus puertos son
fijos. Si la red filtra el multicast, la app barre su propia subred probando el
puerto 8001 y confirma con `/salud`; y si tampoco, queda **⋮ ▸ Servidor** para
escribir la dirección a mano. La precedencia —a mano, descubierta, compilada—
está en `ResolucionDireccion.kt` y tiene sus pruebas.

**¿Por qué no usas `NsdManager`, que es la API de Android para esto?**
Fue la primera versión. Desde Android 16 el sistema dejó de buscar en silencio:
`discoverServices()` abre un diálogo del sistema —`NsdPickerActivity`— para que
la persona elija a mano el dispositivo, y la app sólo recibe lo que se haya
elegido ahí. Es razonable como medida de privacidad —una app no debería poder
inventariar la red sin que nadie se entere—, pero choca con lo que aquí se
busca: que un operador en terreno no tenga que entender un diálogo del sistema.
Se comprobó en un Galaxy con Android 17: el diálogo aparece, nadie lo toca y la
búsqueda vuelve vacía. Por eso el protocolo se habla directamente en
`MensajeMdns.kt`: una consulta DNS por UDP al grupo `224.0.0.251:5353`. Como
sale desde un puerto cualquiera, los responders la tratan como *legacy unicast
query* y contestan directo, con el PTR, el SRV y el registro A en un solo
paquete.

**¿Y por qué hace falta un permiso nuevo para hablar con tu propio servidor?**
Por la **protección de red local**, de Android 16 en adelante. Hasta Android 15
`INTERNET` servía para todo; ahora el sistema separa salir a internet de hablar
con un equipo de la red del propio teléfono, y lo segundo exige
`ACCESS_LOCAL_NETWORK`, que es un permiso peligroso y se pide en caliente. El
síntoma cuando falta es engañoso y conviene saberlo: la tarjeta del clima se
llena, porque Open-Meteo está en internet, y todo lo demás dice «Sin conexión».
Medido en el teléfono: `ping` al servidor, 100 % de paquetes perdidos, mientras
una petición a internet respondía 200. Al concederlo, la app no obliga a
refrescar: la dirección del servidor es estado observable (`DireccionServidor.cambios`)
y las pantallas que viven de la red se vuelven a sincronizar solas.

**¿Cómo pruebas algo que depende de la red?**
Separando lo que sí se puede probar. El formato de los mensajes mDNS está en un
objeto sin Android ni sockets, y se prueba contra una **captura real** de los
microservicios anunciándose: que de ahí salga `192.168.100.214`, que se ignore
la respuesta a la pregunta de otro, que un paquete cortado o basura no tumbe la
app, que se descarte un servidor anunciado en loopback. La precedencia de
direcciones y el umbral de versión del permiso también son funciones puras. Lo
que queda —escuchar la red, hablar con el sistema— depende del teléfono y se
valida ejecutando la app.
