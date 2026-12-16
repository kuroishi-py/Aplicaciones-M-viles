# Armar el tablero en cinco minutos

La importación de CSV es función de pago en Trello. En el plan gratis se hace
pegando: el campo de «Añadir tarjeta» acepta varias líneas y ofrece **crear una
tarjeta por línea**. Es más rápido que importar.

---

## 1 · Crea el tablero

Nombre: **Saba Terreno — DSY1105**

Y estas cinco listas, en este orden:

```
Backlog
Por hacer
En curso
En revisión
Hecho
```

## 2 · Crea las etiquetas

En cualquier tarjeta → Etiquetas → Crear:

```
backend        api-externa    entrega
app            pruebas
```

## 3 · Pega las tarjetas

En la lista **Hecho**, pulsa «Añadir una tarjeta», pega **todo** este bloque de
una vez y acepta cuando ofrezca crear una tarjeta por línea:

```
Definir el límite de cada microservicio y su base de datos
`servicio-incidencias`: esquema, modelos ORM y conexión
`servicio-incidencias`: CRUD de tickets con correlativo anual
`servicio-incidencias`: ciclo de vida (intervención, cierre, notas)
`servicio-incidencias`: endpoint de semáforo operacional
`servicio-operaciones`: esquema de parkings, rondas y mantenciones
`servicio-operaciones`: CRUD de rondas y pauta semanal
`servicio-operaciones`: catálogos de equipos y pauta
`servicio-operaciones`: indicador de cumplimiento
Validaciones de entrada con Pydantic en los dos servicios
Script `iniciar.sh` para levantar los dos servicios
Agregar Retrofit, OkHttp y kotlinx.serialization al catálogo de versiones
`ClienteHttp`: un Retrofit por destino, un OkHttpClient compartido
Interfaces `ApiIncidencias` y `ApiOperaciones` con sus DTO
`Resultado` sellado: traducir errores de red a algo que la interfaz explique
Mapeos DTO ↔ dominio tolerantes a datos inesperados
Repositorio: escritura contra el servicio, Room como caché de lectura
URL de los servicios en `BuildConfig`, configurables sin tocar código
Permiso de internet y política de tráfico en claro para los hosts locales
Migración de Room a la versión 3 (coordenadas del parking)
Eliminar incidencia desde la app, con confirmación
Indicador de conexión y botón de refrescar en la pantalla de estado
Mensajes de error cuando el servicio rechaza o no responde
Elegir la API externa y justificar su lugar en el flujo
`ApiClima`: interfaz Retrofit y DTO de Open-Meteo
Interpretar el código WMO como regla del dominio
Tarjeta de clima con advertencia para equipos a la intemperie
Aislar la API externa: que su caída no afecte a los datos propios
Agregar MockK, Turbine y JaCoCo; configurar el informe
`ReglaDispatcherPrincipal` para probar ViewModel con corrutinas
Pruebas del repositorio: la caché se escribe sólo si el servicio aceptó
Pruebas de los mapeos remotos con datos corruptos
Pruebas de `NuevoTicketViewModel` y `TicketViewModel`
Pruebas de `MantencionViewModel`, `RondaViewModel` y `EstadoViewModel`
Pruebas de los conversores de Room y de los permisos por rol
Pruebas de los microservicios con pytest (lógica y endpoints)
Llegar a 80 % de cobertura de la lógica y documentar las exclusiones
Generar el `.jks` y configurar la firma en `build.gradle.kts`
Generar y verificar el APK firmado con `apksigner`
README: funcionalidades, endpoints, pasos para ejecutar
README del backend: modelo de datos y reglas del servicio
Guía de la defensa individual
Evidencia del APK y de la llave
Revisión cruzada final y subida a AVA
Descubrimiento de los microservicios por mDNS en la red Wi-Fi
Protección de red local de Android 16: permiso ACCESS_LOCAL_NETWORK
Pantalla Servidor para escribir la dirección a mano
Alta de cuenta con validación de RUT y contraseña hasheada
Recuperación de contraseña con pregunta de seguridad
Perfil: cambiar el nombre visible y la contraseña
Migración de Room a la versión 5 (pregunta de seguridad)
Preseleccionar el equipo al reportar desde su tarjeta
Arreglar los textos que se partían en las filas sin scroll
Alcance de red por rol: una cuenta nueva no hereda la red
Pruebas del formato mDNS contra una captura real
Pruebas de los ViewModel de cuenta y del repositorio
Regenerar el APK firmado con los cambios de diciembre
```

Y en la lista **Por hacer**, este:

```
Pegar el enlace del tablero en la documentación
Completar el número de equipo en el README
Confirmar con el docente el uso de FastAPI en vez de Spring Boot
```

## 4 · Invita al equipo y comparte

- Tablero → Compartir → invita a tus compañeros con su correo Duoc
- Tablero → Compartir → **Crear enlace** → copia el enlace
- Pega ese enlace en [`trello.md`](trello.md), donde dice `(pegar aquí)`

> El enlace tiene que ser **público o visible para el docente**. Un tablero
> privado sin invitación es lo mismo que no tener tablero.

---

## Lo que queda armado

| Lista | Tarjetas |
|---|---|
| Hecho | 57 |
| Por hacer | 3 |

Las tres de **Por hacer** son de verdad lo que falta. Déjalas ahí: un tablero
donde todo está hecho y nada pendiente se ve inventado.

Si quieres afinarlo, arrastra una o dos de **Hecho** a **En revisión**. Las
etiquetas y los responsables están en [`trello-tarjetas.csv`](trello-tarjetas.csv)
si prefieres asignarlos a mano después.
