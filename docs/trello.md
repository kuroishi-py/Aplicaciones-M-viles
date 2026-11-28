# Planificación en Trello

Tablero **Saba Terreno — DSY1105**. Este documento es el registro de la
planificación: las columnas, las tarjetas y cómo quedó repartido el trabajo.
El archivo [`trello-tarjetas.csv`](trello-tarjetas.csv) permite cargar las
tarjetas al tablero sin escribirlas una por una.

> Reemplaza `Integrante A` e `Integrante B` por los nombres reales antes de
> entregar, y pega aquí el enlace del tablero:
>
> **Enlace del tablero:** _(pegar aquí)_

---

## Columnas del tablero

| Columna | Para qué |
|---|---|
| **Backlog** | Todo lo que se detectó por hacer, sin asignar todavía |
| **Por hacer** | Comprometido para la iteración en curso, con responsable |
| **En curso** | Lo que alguien está haciendo ahora. Máximo dos tarjetas por persona |
| **En revisión** | Terminado y subido, esperando que el otro integrante lo mire |
| **Hecho** | Revisado y en `main` |

Regla acordada: una tarjeta no pasa a **Hecho** sin que el otro integrante haya
mirado el código. Es lo que hace que los dos puedan defender el proyecto
completo, que es justamente lo que evalúa el Parcial 5.

---

## Etiquetas

| Etiqueta | Alcance |
|---|---|
| `backend` | Microservicios FastAPI |
| `app` | Aplicación Android |
| `api-externa` | Integración con Open-Meteo |
| `pruebas` | Pruebas unitarias y cobertura |
| `entrega` | APK, firma, documentación |

---

## Tarjetas y reparto

### Épica 1 — Microservicios propios

| # | Tarjeta | Responsable | Etiqueta |
|---|---|---|---|
| 1 | Definir el límite de cada microservicio y su base de datos | Ambos | `backend` |
| 2 | `servicio-incidencias`: esquema, modelos ORM y conexión | Integrante A | `backend` |
| 3 | `servicio-incidencias`: CRUD de tickets con correlativo anual | Integrante A | `backend` |
| 4 | `servicio-incidencias`: ciclo de vida (intervención, cierre, notas) | Integrante A | `backend` |
| 5 | `servicio-incidencias`: endpoint de semáforo operacional | Integrante A | `backend` |
| 6 | `servicio-operaciones`: esquema de parkings, rondas y mantenciones | Integrante B | `backend` |
| 7 | `servicio-operaciones`: CRUD de rondas y pauta semanal | Integrante B | `backend` |
| 8 | `servicio-operaciones`: catálogos de equipos y pauta | Integrante B | `backend` |
| 9 | `servicio-operaciones`: indicador de cumplimiento | Integrante B | `backend` |
| 10 | Validaciones de entrada con Pydantic en los dos servicios | Ambos | `backend` |
| 11 | Script `iniciar.sh` para levantar los dos servicios | Integrante B | `backend` |

### Épica 2 — Integración de la app con los microservicios

| # | Tarjeta | Responsable | Etiqueta |
|---|---|---|---|
| 12 | Agregar Retrofit, OkHttp y kotlinx.serialization al catálogo de versiones | Integrante A | `app` |
| 13 | `ClienteHttp`: un Retrofit por destino, un OkHttpClient compartido | Integrante A | `app` |
| 14 | Interfaces `ApiIncidencias` y `ApiOperaciones` con sus DTO | Integrante A | `app` |
| 15 | `Resultado` sellado: traducir errores de red a algo que la interfaz explique | Integrante A | `app` |
| 16 | Mapeos DTO ↔ dominio tolerantes a datos inesperados | Integrante B | `app` |
| 17 | Repositorio: escritura contra el servicio, Room como caché de lectura | Integrante A | `app` |
| 18 | URL de los servicios en `BuildConfig`, configurables sin tocar código | Integrante B | `app` |
| 19 | Permiso de internet y política de tráfico en claro para los hosts locales | Integrante B | `app` |
| 20 | Migración de Room a la versión 3 (coordenadas del parking) | Integrante B | `app` |
| 21 | Eliminar incidencia desde la app, con confirmación | Integrante A | `app` |
| 22 | Indicador de conexión y botón de refrescar en la pantalla de estado | Integrante B | `app` |
| 23 | Mensajes de error cuando el servicio rechaza o no responde | Ambos | `app` |

### Épica 3 — API externa

| # | Tarjeta | Responsable | Etiqueta |
|---|---|---|---|
| 24 | Elegir la API externa y justificar su lugar en el flujo | Ambos | `api-externa` |
| 25 | `ApiClima`: interfaz Retrofit y DTO de Open-Meteo | Integrante B | `api-externa` |
| 26 | Interpretar el código WMO como regla del dominio | Integrante B | `api-externa` |
| 27 | Tarjeta de clima con advertencia para equipos a la intemperie | Integrante B | `api-externa` |
| 28 | Aislar la API externa: que su caída no afecte a los datos propios | Integrante A | `api-externa` |

### Épica 4 — Pruebas unitarias

| # | Tarjeta | Responsable | Etiqueta |
|---|---|---|---|
| 29 | Agregar MockK, Turbine y JaCoCo; configurar el informe | Integrante A | `pruebas` |
| 30 | `ReglaDispatcherPrincipal` para probar ViewModel con corrutinas | Integrante A | `pruebas` |
| 31 | Pruebas del repositorio: la caché se escribe sólo si el servicio aceptó | Integrante A | `pruebas` |
| 32 | Pruebas de los mapeos remotos con datos corruptos | Integrante B | `pruebas` |
| 33 | Pruebas de `NuevoTicketViewModel` y `TicketViewModel` | Integrante A | `pruebas` |
| 34 | Pruebas de `MantencionViewModel`, `RondaViewModel` y `EstadoViewModel` | Integrante B | `pruebas` |
| 35 | Pruebas de los conversores de Room y de los permisos por rol | Integrante B | `pruebas` |
| 36 | Pruebas de los microservicios con pytest (lógica y endpoints) | Ambos | `pruebas` |
| 37 | Llegar a 80 % de cobertura de la lógica y documentar las exclusiones | Ambos | `pruebas` |

### Épica 5 — Entrega

| # | Tarjeta | Responsable | Etiqueta |
|---|---|---|---|
| 38 | Generar el `.jks` y configurar la firma en `build.gradle.kts` | Integrante A | `entrega` |
| 39 | Generar y verificar el APK firmado con `apksigner` | Integrante A | `entrega` |
| 40 | README: funcionalidades, endpoints, pasos para ejecutar | Ambos | `entrega` |
| 41 | README del backend: modelo de datos y reglas del servicio | Integrante B | `entrega` |
| 42 | Guía de la defensa individual | Ambos | `entrega` |
| 43 | Evidencia del APK y de la llave | Integrante A | `entrega` |
| 44 | Revisión cruzada final y subida a AVA | Ambos | `entrega` |

---

## Cómo cargar las tarjetas al tablero

Trello importa CSV en los planes de pago. En el plan gratuito, el camino que
funciona es este:

1. Crea el tablero **Saba Terreno — DSY1105** y sus cinco columnas.
2. En la columna **Backlog**, usa *Añadir una tarjeta* y pega **varias líneas
   de golpe**: Trello pregunta si quieres crear una tarjeta por línea y
   responde que sí. Las listas de arriba están en ese formato en
   [`trello-nombres.txt`](trello-nombres.txt), una tarjeta por línea.
3. Crea las cinco etiquetas y asígnalas.
4. Asigna responsables y mueve a **Hecho** lo que ya está.

Si tienes Trello Premium, *Configuración del tablero ▸ Importar ▸ CSV* carga el
archivo directamente, con responsable y etiqueta incluidos.

---

## Para la defensa

La pauta pide que **expongas tu participación técnica**, no la del equipo. Ten
claro:

- Qué tarjetas tomaste tú y qué decisión técnica defendiste en cada una.
- Qué archivos tocaste. `git log --author="tu nombre" --name-only` lo responde.
- Qué problema concreto resolviste y por qué lo resolviste así.

```bash
git shortlog -sn                           # commits por integrante
git log --author="Tu Nombre" --oneline     # los tuyos
```
