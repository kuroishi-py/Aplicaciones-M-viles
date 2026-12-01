# Guion de la presentación, por integrante

Acompaña a la presentación **Saba Terreno — Defensa DSY1105** (15 diapositivas).
Cada sección trae lo que dice esa persona, qué muestra en pantalla mientras
habla, el traspaso al siguiente y las preguntas que le pueden caer.

> ### Antes de nada: la defensa es individual
>
> La pauta del Parcial 5 es explícita: **15 minutos por estudiante**, el orden
> se sortea y *«cada estudiante será evaluado de forma personal, en base a su
> desempeño, claridad y dominio del proyecto»*. Si alguien no puede explicar
> una parte que no le tocó, *«se asumirá que no participó activamente en el
> desarrollo»*.
>
> Entonces este guion sirve para dos cosas: ordenar la presentación grupal, y
> que cada uno tenga por escrito su área a fondo. **Ninguno puede llegar
> sabiendo solo su parte.** Para el resto está [`defensa.md`](defensa.md), que
> recorre los nueve puntos completos.

---

## Orden y tiempos

Suma **15 minutos exactos**. Los bloques de Iván y Stefano están partidos a
propósito: cada uno vuelve cuando toca su área.

| # | Diapositivas | Quién | Tema | Min |
|---|---|---|---|---|
| 1 | 1 – 3 | **Iván Pavón** | Contexto y arquitectura general | 2:45 |
| 2 | 4 – 6 | **Stefano Montoya** | Material 3, formularios y navegación | 2:45 |
| 3 | 7 – 8 | **Iván Pavón** | Gestión de estado y almacenamiento local | 1:45 |
| 4 | 9 | **Stefano Montoya** | API externa | 1:15 |
| 5 | 10 – 11 | **Vicente Gutiérrez** | Microservicio de incidencias y CRUD | 2:15 |
| 6 | 10 (vuelta) | **Luciano Maldonado** | Microservicio de operaciones | 1:15 |
| 7 | 12 | **Iván Pavón** | Pruebas unitarias | 1:00 |
| 8 | 13 – 14 | **Luciano Maldonado** | APK firmado y documentación | 1:30 |
| 9 | 15 | Quien cierre | Los once puntos | 0:30 |

Por integrante: **Iván 5:30 · Stefano 4:00 · Luciano 2:45 · Vicente 2:15.**

El reparto no es parejo, y es porque la presentación tiene nueve diapositivas
de la app y dos del backend. Si quieren emparejarlo, lo más simple es que
Vicente y Luciano se queden con las demostraciones en pantalla —el CRUD
completo y el recorrido por `/docs`—, que es donde se va el tiempo de verdad.

**Montaje, antes de empezar.** Microservicios levantados
(`cd backend && ./iniciar.sh`), app corriendo en el emulador, y tres pestañas
abiertas en el navegador: `localhost:8001/docs`, `localhost:8002/docs` y el
repositorio en GitHub.

---

## Iván Pavón — Bloque 1: contexto y arquitectura

**Diapositivas 1 a 3 · 3 minutos**

### Diapositiva 1 — Portada

> «Buenas tardes. Somos el equipo de **Saba Terreno**, una aplicación de
> terreno para la operación de una red de estacionamientos. Yo soy Iván y me
> tocó la capa de datos: el repositorio, los ViewModel y las pruebas.
>
> Antes de empezar: los dos microservicios están corriendo y la app está en el
> emulador, así que todo lo que vamos a contar se puede ver funcionando.»

*En pantalla: la app abierta en el login.*

### Diapositiva 2 — El problema

> «Hoy, cuando en un estacionamiento una barrera no sube o un cajero se traga
> los billetes, el operador de turno pierde tiempo buscando a quién avisar, y
> la falla termina anotada en un cuaderno o en un grupo de WhatsApp.
>
> Eso tiene dos consecuencias. La primera es que no hay trazabilidad: nadie
> sabe cuánto demoró la reparación ni cuántas veces falló el mismo equipo. La
> segunda es que la gerencia no tiene forma de ver el estado real de la red.
>
> Saba Terreno resuelve eso: el operador reporta desde el teléfono con foto, el
> ticket queda en el sistema central con su historial, y cada parking muestra
> un semáforo que se calcula solo a partir de los tickets abiertos.»

### Diapositiva 3 — Arquitectura

> «La aplicación son tres piezas, y lo importante es que cada dato tiene un
> dueño claro.
>
> A la izquierda, la app Android en Kotlin con Jetpack Compose, en MVVM. Al
> centro, dos microservicios propios que escribimos nosotros, cada uno con su
> base de datos. A la derecha, una API externa de clima.
>
> La regla que ordena todo esto: **los microservicios son la fuente de verdad**.
> Toda escritura va primero al servicio, y solo si el servicio la acepta se
> guarda en el teléfono. Room no es la base de datos del sistema, es la caché
> de lectura: la interfaz observa Room y no la red, y por eso el listado sigue
> visible cuando el operador entra a un subterráneo sin señal.
>
> Dos decisiones que vale la pena justificar. Primero, **el número del ticket
> lo asigna el servicio, no la app**, porque el SAU lo usa por teléfono y dos
> operadores sin red generarían el mismo número; por eso crear una incidencia
> sí exige conexión, y la app lo dice con claridad en vez de fingir que se
> guardó. Segundo, **el login es local**, porque un operador tiene que poder
> entrar a la app justamente en el subterráneo donde no hay señal.»

**Traspaso:** «Stefano va a mostrar cómo se ve todo esto en la interfaz.»

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Por qué Room si los datos están en el servidor? | Porque un operador trabaja en subterráneos. Room es caché de lectura, no la base del sistema. |
| ¿Qué pasa si se cae un microservicio? | Las lecturas siguen con la última copia y la pantalla lo dice. Las escrituras se rechazan con un mensaje claro, no se fingen. |
| ¿Por qué dos microservicios y no uno? | Dos dominios con ciclos de vida distintos. Lo detalla Vicente. |

---

## Stefano Montoya — Bloque 2: la interfaz

**Diapositivas 4 a 6 · 3 minutos**

### Diapositiva 4 — Material 3

> «La interfaz son 15 pantallas en Jetpack Compose, todas con Material 3:
> `Scaffold` con barra superior e inferior, `Card`, `Badge`, `AlertDialog`,
> `DropdownMenu` y `LinearProgressIndicator`.
>
> Pero más que la lista de componentes, quiero mostrar dos decisiones. La
> primera: el semáforo operacional **nunca dice el estado solo con color**,
> siempre lleva la palabra al lado —"Degradado", "Fuera de servicio"— porque
> una persona con daltonismo no puede depender del color. La segunda: la ronda
> de turno usa tarjetas que se deslizan, pero el gesto **no es obligatorio**;
> los mismos resultados están en botones, para quien no pueda deslizar.»

*En pantalla: entrar con el operador y mostrar la pantalla de turno y la ronda.*

### Diapositiva 5 — Formularios validados

> «Los formularios no validan en la pantalla. La validación vive en el dominio:
> son objetos sin estado que reciben los datos y devuelven un
> `ResultadoValidacion` con la lista de campos que fallaron. El ViewModel solo
> orquesta y la pantalla decide cómo dibujar el error.
>
> Tenemos cinco validadores. El de login verifica el RUT con módulo 11 de
> verdad, no solo el formato. El de ticket exige foto y descripción con
> contexto cuando la falla es "fuera de servicio". El de cierre no acepta
> "listo" como resolución.
>
> Lo muestro: voy a reportar una falla fuera de servicio sin foto.»

*En pantalla: intentar enviar el reporte sin evidencia; la app marca el campo.*

> «Y como la regla vive en Kotlin puro, se prueba sin levantar un `Activity`.»

### Diapositiva 6 — Navegación

> «La navegación es un `NavHost` de Navigation Compose, y cada rol ve solo las
> pestañas de su trabajo. El operador ve Turno, Incidencias, Agenda y Guías.
> Supervisión ve Red, Alertas, Agenda y Reportes. El proveedor externo ve
> Servicios, Tickets y Agenda.
>
> Eso tampoco está resuelto con condicionales sueltos en la vista:
> `Permisos.de(rol)` devuelve las capacidades y la pantalla solo pregunta.
>
> El ejemplo que mejor lo explica: **el proveedor externo no ve los cajeros,
> porque manejan dinero.** Es una regla del negocio, está en `Permisos.kt` y
> tiene su prueba.»

*En pantalla: cerrar sesión, entrar como supervisión y mostrar que las
pestañas cambian.*

**Traspaso:** «Iván vuelve para contar qué pasa con los datos por debajo.»

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Cómo se maneja el permiso de cámara? | Se pide en el momento de usarla, no al abrir la app. Si lo rechazan, el formulario sigue siendo usable y se explica qué no se podrá hacer. |
| ¿Dónde se guardan las fotos? | En el almacenamiento interno de la app (`filesDir/evidencias`), no en la galería: son evidencia operacional. |
| ¿Qué pasa si agrego un rol nuevo? | Se agrega al enum `Rol` y a `Permisos.de()`; el `when` es exhaustivo, así que si se olvida un caso no compila. |

---

## Iván Pavón — Bloque 3: estado y persistencia local

**Diapositivas 7 a 8 · 2 minutos**

### Diapositiva 7 — Gestión de estado

> «El flujo de datos va en una sola dirección. Room emite `Flow`, el
> repositorio los traduce a modelos de dominio, el ViewModel los expone como
> `StateFlow` de un `UiState` inmutable, y Compose se recompone solo.
>
> Hay 11 ViewModel, cada uno con su `UiState`. Lo importante es que **la
> pantalla nunca cambia el estado a mano**. Por ejemplo, al cerrar una
> incidencia el ViewModel no toca el ticket: llama al servicio, el repositorio
> refresca la caché, y el estado nuevo vuelve por el `Flow`. Eso está probado.
>
> La interfaz recolecta con `collectAsStateWithLifecycle`, así que el estado
> sobrevive al giro de pantalla y la recolección se detiene cuando la pantalla
> no está visible.»

### Diapositiva 8 — Almacenamiento local

> «En el teléfono hay Room en la versión 4, con siete tablas, y tres
> migraciones. Las migraciones agregan columnas o crean la tabla nueva, en vez
> de recrear la base: quien ya tenía la app instalada no pierde sus tickets al
> actualizar.
>
> Los conversores que traducen enums y mapas a columnas de SQLite tienen 15
> pruebas de ida y vuelta, porque un error ahí no se nota al guardar, se nota
> al abrir la app otra vez y encontrar los datos corruptos.
>
> Y la sesión recordada va en DataStore, no en Room: guarda solo el RUT y el
> parking, **nunca la contraseña**. El usuario se vuelve a leer de la base en
> cada arranque, así que si le cambian el rol, se refleja de inmediato.»

**Traspaso:** «Stefano cuenta la única parte que no sale de nuestros
servicios.»

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Por qué migración y no `fallbackToDestructiveMigration`? | Porque borrar la base en una actualización le hace perder al operador los tickets que aún no se sincronizaron. |
| ¿Cómo se guardan las contraseñas? | Como hash SHA-256 con sal. En producción correspondería bcrypt o argon2 con sal por usuario y validación contra el servidor. |
| ¿Qué es un `UiState`? | Una `data class` inmutable con todo lo que la pantalla necesita dibujar. Se reemplaza entero, no se muta. |

---

## Stefano Montoya — Bloque 4: API externa

**Diapositiva 9 · 1 minuto 15**

> «Esta es la única tarjeta de la app que no sale de nuestros microservicios.
> Consumimos **Open-Meteo**, una API pública y sin clave, con Retrofit.
>
> ¿Por qué el clima en una app de estacionamientos? Porque las barreras, las
> cámaras LPR y la luminaria de los accesos están a la intemperie. Con lluvia
> la lectura de patentes falla más y la ronda de turno cambia de prioridad. La
> app no muestra el clima por mostrarlo: muestra una advertencia operativa
> concreta, "está lloviendo, la lectura LPR puede fallar".
>
> Y aquí está la integración entre las dos fuentes: **las coordenadas del
> parking las entrega nuestro microservicio** y el clima lo entrega la API
> externa; la app cruza las dos.
>
> La diferencia con un microservicio propio está en la tabla. La más
> importante es la última fila: la API externa es **prescindible**. Va en su
> propia corrutina, así que si Open-Meteo se cae, la tarjeta no se dibuja y las
> incidencias se siguen viendo igual. Y no escribe en ninguna base: es contexto
> que caduca en minutos.»

*En pantalla: la pantalla de turno con la tarjeta de clima.*

**Traspaso:** «Vicente y Luciano cuentan el backend que escribimos nosotros.»

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Cuál es la diferencia entre consumir una API y un microservicio? | La API externa es de un tercero, solo lectura, no persiste nada y es prescindible. Los microservicios son nuestros, reciben escrituras y son la fuente de verdad. |
| ¿Cómo está armado el `RetrofitService`? | Un `Retrofit` por URL base, pero un solo `OkHttpClient` compartido, para reutilizar el pool de conexiones y tener los mismos tiempos de espera. |
| ¿Qué pasa si la API cambia su formato? | `ignoreUnknownKeys` evita que un campo nuevo rompa la app, y el mapeo usa valores por defecto en vez de lanzar. |

---

## Vicente Gutiérrez — Bloque 5: microservicio de incidencias y CRUD

**Diapositivas 10 y 11 · 2 minutos 15**

### Diapositiva 10 — Los microservicios (mitad incidencias)

> «El backend son dos microservicios en FastAPI, cada uno con su propia base de
> datos. Antes de seguir: usamos FastAPI y no Spring Boot, **aprobado por el
> docente**. La arquitectura por capas es la misma que tendríamos en Spring:
> `rutas.py` es el controlador REST, equivale a `@RestController`;
> `repositorio.py` es la capa de servicio; y los modelos son las entidades.
>
> El mío es **servicio-incidencias**, en el puerto 8001. Es dueño de los
> tickets y de su historial. Tiene el correlativo anual —`SAU-2026-0412`—, los
> eventos del ciclo de vida, la intervención, el cierre, la asignación, el
> escalamiento y el semáforo calculado en el servidor.
>
> Las capas están separadas por una razón concreta: `rutas.py` es la única que
> conoce HTTP y traduce las excepciones del dominio a códigos. Si alguien
> intenta cerrar dos veces una incidencia, responde **409 y no un error del
> servidor**. Y `repositorio.py`, que tiene la lógica, no conoce HTTP, así que
> se prueba sin levantar uvicorn.»

*En pantalla: `localhost:8001/docs`.*

### Diapositiva 11 — El CRUD desde la app

> «Esto es el CRUD completo de una incidencia, hecho desde el teléfono. Lo
> muestro de verdad.»

*Demostración, en este orden:*

1. *Reportar una falla en la app.*
   > «Creado. Fíjense en el número: `SAU-2026-…`. Ese correlativo **lo asignó
   > el servicio**, no la app.»
2. *Mostrar el ticket en `localhost:8001/docs` con `GET /api/v1/tickets/{id}`.*
   > «Aquí está en el microservicio, con los dos eventos que generó solo.»
3. *Cerrarla desde la app, con su resolución.*
   > «Y el historial creció en el servidor.»
4. *Eliminarla (perfil de IT) y volver a consultar.*
   > «404. Y los eventos se fueron en cascada.»

> «El detalle que importa del borrado: en el repositorio se borra **primero en
> el servicio y solo después en la caché**. Si el servicio lo rechaza, el
> teléfono sigue mostrando lo que el sistema central tiene. Hay una prueba que
> verifica exactamente eso.»

**Traspaso:** «Luciano cuenta el otro servicio.»

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Por qué `PATCH` para el cierre y no `PUT`? | `PUT` reemplaza los datos; cerrar es una transición de estado que además genera un evento y fija la fecha. Son operaciones distintas con validaciones distintas. |
| ¿Cómo se valida la entrada? | Con Pydantic, antes de que llegue a la base. Un ticket no puede nacer `OPERATIVO` y la resolución de cierre exige al menos 10 caracteres. |
| ¿Cómo se genera el correlativo? | Sobre el máximo del año en curso, para que siga siendo legible para quien atiende el SAU por teléfono. |
| ¿Y si te pido agregar un endpoint? | Se agrega la función en `repositorio.py`, la ruta en `rutas.py` y su prueba en `tests/`. Está ensayado en `defensa.md`. |

---

## Luciano Maldonado — Bloque 6: microservicio de operaciones

**Diapositiva 10, vuelta · 1 minuto**

> «El segundo servicio es **servicio-operaciones**, en el 8002, y es dueño de
> la red de estacionamientos, de las rondas de turno, de la pauta de mantención
> semanal y de la agenda programada.
>
> Son dos servicios y no uno porque son dos dominios con ciclos de vida
> distintos: las incidencias son transaccionales y de alta frecuencia; la red y
> la pauta son configuración que cambia poco. Separados, uno se despliega sin
> tocar al otro. Y **cada uno es dueño de sus datos**: si uno necesita algo del
> otro se lo pide por HTTP, nunca entrando a su base.
>
> Dos detalles del modelo. Los resultados de la ronda y las respuestas de la
> pauta se guardan como **JSON**, porque son un mapa equipo → resultado de
> largo variable; normalizarlo a una tabla hija obligaría a una consulta extra
> para dibujar una sola tarjeta. Y la pauta tiene una restricción
> `UNIQUE(parking_id, semana)`, porque es un estado semanal y no un historial
> de intentos: la regla está en la base, no solo en el código.
>
> Este servicio entrega además las **coordenadas** de cada parking, que son las
> que usa la app para consultarle el clima a la API externa.»

*En pantalla: `localhost:8002/docs`.*

**Traspaso:** «Iván cuenta cómo probamos todo esto.»

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Qué base de datos usan? | SQLite por defecto, para que la demostración arranque en frío. SQLAlchemy abstrae el motor: con una variable de entorno corre contra PostgreSQL, y `/salud` informa cuál está en uso. |
| ¿Por qué JSON y no una tabla aparte? | Porque es un mapa de largo variable que siempre se lee junto con su ronda. Es un tipo nativo en SQLite y en PostgreSQL. |
| ¿Cómo se siembran los datos? | Al arrancar, cada servicio crea su esquema y carga datos de ejemplo solo si su tabla principal está vacía. |

---

## Iván Pavón — Bloque 7: pruebas unitarias

**Diapositiva 12 · 1 minuto 15**

> «Tenemos **425 pruebas**: 354 en la app con JUnit, MockK y Turbine, y 71 en
> los microservicios con pytest. La cobertura de la lógica es **84,5 % de
> instrucciones y 89,6 % de líneas**, sobre el 80 % que pide la pauta. En la
> última ejecución completa no falló ninguna.
>
> Sobre qué simulamos y por qué. Las **tres interfaces de API** se reemplazan
> por dobles de MockK: son interfaces precisamente para esto, así se puede
> forzar un 404, un 409 o una caída de red sin levantar el backend. Los **DAO
> de Room** también, porque su implementación la genera Room al compilar y
> necesitaría un dispositivo. El **dominio no se simula**: es Kotlin puro.
>
> Y lo que las pruebas verifican de verdad no es el camino feliz, es la regla
> que sostiene el diseño: **que la caché se escriba solo si el servicio aceptó
> la operación**.»

*En pantalla: ejecutar `./gradlew test` y, si hay tiempo, abrir
`SabaRepositoryTest` en la prueba «si el servicio no responde, el ticket no se
guarda en la cache».*

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Para qué sirven las pruebas? (punto 3.2.2) | Detectan la regresión antes que el usuario. Ejemplo real: una prueba verifica que un proveedor externo no vea un parking en rojo por un ticket de cajero que no tiene permiso de ver. |
| ¿Por qué los DAO no están en el informe de cobertura? | Su código real lo genera Room al compilar; medir cobertura sobre código generado no dice nada. Lo que sí se prueba es que el repositorio los llame en el orden correcto. |
| ¿Qué es `ReglaDispatcherPrincipal`? | Reemplaza `Dispatchers.Main`, que no existe en una prueba unitaria. Con `StandardTestDispatcher` las corrutinas no avanzan solas, así que se puede comprobar el estado intermedio. |

---

## Luciano Maldonado — Bloque 8: APK firmado y documentación

**Diapositivas 13 y 14 · 1 minuto 15**

### Diapositiva 13 — APK firmado

> «El APK de entrega está firmado y verificado. El proceso son cinco pasos:
> `keytool` crea el almacén de claves una sola vez; las credenciales van en
> `keystore.properties`, fuera del archivo de build; `signingConfigs` las lee
> en `build.gradle.kts`; `assembleRelease` genera el APK; y `apksigner verify`
> comprueba la firma.
>
> Está firmado con los esquemas **v2 y v3**. v1 no hace falta porque el
> proyecto exige Android 8, y desde Android 7 el sistema valida v2, que cubre
> todo el archivo en vez de sus entradas una por una. v3 permite rotar la clave
> sin publicar la app de nuevo.»

*En pantalla: la salida de `apksigner verify`, y el `.apk` y el `.jks` en el
explorador de archivos.*

### Diapositiva 14 — Documentación y trabajo en equipo

> «Todo está en el repositorio público de GitHub. El `README` tiene los seis
> puntos que pide la pauta. El `README` del backend entra en el modelo de datos
> de cada servicio. Y hay documentación de la defensa, del tablero de Trello
> con las 44 tarjetas repartidas, y de la evidencia de la firma.
>
> Los commits explican **por qué** se hizo cada cosa, no solo qué cambió.»

*En pantalla: el repositorio y el historial de commits.*

### Lo que te pueden preguntar

| Pregunta | Respuesta corta |
|---|---|
| ¿Por qué el `.jks` está en el repositorio? | Porque la pauta pide entregar la llave. En un producto real va en `.gitignore` y las credenciales se inyectan desde el servidor de integración; en Play Store además se usa Play App Signing. |
| ¿Qué pasa si pierden la llave? | No se puede volver a publicar la app: Android exige que toda actualización venga firmada con la misma. |
| ¿Cuál fue tu aporte? | Responder con tus tarjetas y tus archivos. `git log --author="…" --name-only` lo muestra. |

---

## Cierre — diapositiva 15

> «Eso es Saba Terreno. El proyecto compila, las 425 pruebas pasan sin fallos y
> los dos microservicios responden. Quedamos abiertos a cualquier cambio que
> quieran pedirnos en vivo.»

Esa última frase es a propósito: el punto 9 de la pauta es modificar algo en
tiempo real y vale el **40 %** de la nota individual. Mejor ofrecerlo que
esperar a que lo pidan. El paso a paso de un cambio que toca la app, la base y
el microservicio a la vez está en [`defensa.md`](defensa.md), punto 9.

---

## Antes de presentar

- [ ] Cada uno leyó [`defensa.md`](defensa.md) completo, no solo su bloque.
- [ ] Microservicios levantados y probados **en el computador donde se va a
      defender**.
- [ ] Credenciales a mano: operador `15.420.895-K` / `terreno2026` ·
      supervisión `98.765.432-5` / `gestion2026` · proveedor `13.456.789-9` /
      `soporte2026` · IT `10.234.577-0` / `tisaba2026`.
- [ ] Cada uno sabe qué tarjetas tomó y qué archivos tocó.
- [ ] Ensayar el traspaso entre bloques una vez: es donde se pierde tiempo.
