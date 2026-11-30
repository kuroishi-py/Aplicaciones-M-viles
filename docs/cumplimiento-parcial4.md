# Cumplimiento de la pauta: Evaluación Parcial 4 (DSY1105)

Revisión indicador por indicador. Cada fila indica qué hay en el repositorio y
qué falta cerrar antes de entregar. Estados: **Cumple**, **Pendiente** (hay una
acción por hacer) y **Riesgo** (puede costar nota si no se resuelve).

| IE | Pide | Estado | Evidencia | Pendiente |
|---|---|---|---|---|
| 3.1.1 (15 %) | App con todas las pantallas, formularios y flujos, sin errores de navegación | Pendiente | Navegación por rol en `ui/SabaApp.kt`: operador (Turno, Incidencias, Agenda, Guías), supervisión (Red, Alertas, Agenda, Reportes) y proveedor (Servicios, Tickets, Agenda). Formularios con validación: login, reportar falla, ronda, pauta, programar agenda e intervención. | Las pantallas nuevas (agenda, evento, programar, alertas, red, reportes, servicios) se escribieron sin compilar. Abrir en Android Studio, compilar y recorrer cada rol antes de entregar. |
| 3.1.2 (15 %) | Microservicios con base de datos y endpoints funcionales | Cumple | Dos microservicios en FastAPI (aprobado por el docente) con base de datos SQLite (PostgreSQL por variable de entorno) y 71 pruebas. | Dejar constancia de la aprobación del docente si la piden en la defensa. |
| 3.1.3 (15 %) | App integrada con los microservicios, CRUD completo desde la interfaz | Cumple | Retrofit (`data/remote`) con Room como caché. CRUD de incidencias (crear, ver, actualizar, eliminar) y de agenda, rondas y pautas. Lo que se escribe va primero al servicio. | Probar con los servicios levantados y con la IP del equipo en `local.properties`. |
| 3.1.4 (15 %) | API externa vía Retrofit mostrada en la interfaz, sin interferir con los datos propios | Cumple | Open-Meteo (`ApiClima`): clima del sector en la pantalla de turno, con advertencia operativa. | Ninguno. |
| 3.2.1 (15 %) | Pruebas unitarias que cubran al menos el 80 % de la lógica | Pendiente | 352 pruebas en ViewModel, Repository y dominio (JUnit, MockK y Turbine) y JaCoCo configurado (`./gradlew jacocoInforme`). | Ejecutar `./gradlew test jacocoInforme` y anotar el porcentaje real en el README. Si baja del 80 %, revisar en el informe HTML qué clases quedan sin cubrir. |
| 3.3.1 (10 %) | APK firmado con su configuración (`build.gradle`, `.jks`) | Riesgo | `app/keystore/saba-terreno.jks`, `keystore.properties` y firma `release` en `app/build.gradle.kts`. | `entrega/SabaTerreno.apk` es anterior a los cambios de esta entrega: regenerarlo con `./gradlew assembleRelease`, reemplazarlo y actualizar `docs/evidencia-apk.md`. |
| 3.3.2 (15 %) | GitHub y Trello con commits técnicos y tareas distribuidas | Riesgo | `docs/trello.md` y `trello-tarjetas.csv` con el reparto. | Pegar el enlace del tablero, hacer commits separados por integrante (no un solo commit con todo) y agregar al tablero las tarjetas de agenda, supervisión y proveedor. |

## Formato de entrega

La pauta no pide un documento Word. La documentación se entrega como
**`README.md` en el repositorio público de GitHub**, con estos seis puntos:

1. Nombre del proyecto.
2. Integrantes.
3. Funcionalidades.
4. Endpoints utilizados (API externa y microservicios).
5. Pasos para ejecutar.
6. Captura del APK firmado y del `.jks`.

Además se entregan: evidencia de Trello, código fuente de la app y de los
microservicios con los commits de cada integrante, y el APK firmado con su
llave. El mismo código fuente se sube al enlace grupal de AVA.

## Puntos que pueden costar la nota

1. **Captura del APK y del `.jks`.** El punto 6 del README pide una captura
   (imagen). Hoy el README tiene la tabla de rutas y `docs/evidencia-apk.md`
   tiene la salida en texto, pero falta la imagen. Después de regenerar el APK,
   tomar una captura de la verificación de firma (o de Android Studio mostrando
   `SabaTerreno.apk` y `saba-terreno.jks`), guardarla como
   `docs/captura-apk-firmado.png` y agregar al README, en la sección 7:
   `![APK firmado y llave](docs/captura-apk-firmado.png)`.
2. **Datos pendientes del README:** número de equipo y RUT de cada integrante.
3. **Cambios después de la fecha límite** asignan 1.0. Subir todo antes y no
   tocar el repositorio después.
4. **AVA:** un integrante sube el código fuente al enlace grupal y cada uno
   activa su enlace individual (nombre, apellido, equipo y nombre de la app).
5. **Si el proyecto no se ejecuta en la defensa**, los ítems siguientes quedan
   en cero. Dejar los microservicios listos para levantarse con un comando
   (`backend/iniciar.sh`, ver README sección 5.1) y probar en el equipo donde
   se va a defender.

## Orden sugerido para cerrar

1. Abrir en Android Studio, sincronizar Gradle y compilar.
2. Ejecutar `./gradlew test jacocoInforme` y anotar el porcentaje.
3. Levantar los microservicios y recorrer los tres roles.
4. Ejecutar `./gradlew assembleRelease`, reemplazar `entrega/SabaTerreno.apk`
   y actualizar la evidencia de firma.
5. Tomar la captura del APK y del `.jks` y agregarla al README.
6. Completar el tablero de Trello y los datos del README, con commits por
   integrante.
