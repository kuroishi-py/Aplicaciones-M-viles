# Entrega

| Archivo | Qué es |
|---|---|
| `SabaTerreno.apk` | APK de release **firmado**, listo para instalar |

La llave con que se firmó está en [`../app/keystore/saba-terreno.jks`](../app/keystore/saba-terreno.jks)
y su configuración en [`../keystore.properties`](../keystore.properties). La
verificación de la firma, con la salida literal de las herramientas del SDK,
está en [`../docs/evidencia-apk.md`](../docs/evidencia-apk.md).

Para instalarlo en un dispositivo o emulador conectado:

```bash
adb install -r entrega/SabaTerreno.apk
```

Para regenerarlo desde el código:

```bash
./gradlew assembleRelease
# queda en app/build/outputs/apk/release/app-release.apk
```

> La app necesita que los microservicios estén corriendo para crear o
> modificar incidencias. Levántalos antes con `cd backend && ./iniciar.sh`;
> los pasos completos están en el [README](../README.md#5-pasos-para-ejecutar).
