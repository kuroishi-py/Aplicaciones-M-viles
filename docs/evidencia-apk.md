# Evidencia del APK firmado y la llave

Salida literal de las herramientas, capturada al generar la entrega. Para
reproducirla basta con ejecutar los comandos que encabezan cada bloque.

## 1. Archivos entregados

```
-rw-rw-r-- 17M    app/build/outputs/apk/release/app-release.apk
-rw-rw-r-- 2,3K   app/keystore/saba-terreno.jks
-rw-rw-r-- 432    keystore.properties
-rw-rw-r-- 17M    entrega/SabaTerreno.apk
```

## 2. Contenido del almacén de claves

```
$ keytool -list -v -keystore app/keystore/saba-terreno.jks

Keystore type: JKS
Keystore provider: SUN
Your keystore contains 1 entry
Alias name: saba-terreno
Creation date: Nov 28, 2026
Entry type: PrivateKeyEntry
Certificate chain length: 1
Certificate[1]:
Owner: CN=Saba Terreno, OU=DSY1105, O=Duoc UC, L=Santiago, ST=Region Metropolitana, C=CL
Issuer: CN=Saba Terreno, OU=DSY1105, O=Duoc UC, L=Santiago, ST=Region Metropolitana, C=CL
Serial number: ff3e233ba0d3cdc5
Valid from: Sat Nov 28 00:43:19 GMT-03:00 2026 until: Tue Apr 14 23:43:19 GMT-04:00 2054
Certificate fingerprints:
	 SHA1: E7:F6:34:88:F5:06:60:14:69:C1:A3:C1:40:14:22:EF:25:59:2D:DD
	 SHA256: B5:BC:20:4E:57:A5:5A:07:FA:8A:A7:ED:22:BC:A3:8E:60:9F:67:A0:34:65:2F:91:53:C2:53:E2:F9:8D:F0:B0
Signature algorithm name: SHA384withRSA
Subject Public Key Algorithm: 2048-bit RSA key
Version: 3
Extensions: 
#1: ObjectId: 2.5.29.14 Criticality=false
```

## 3. Verificación de la firma del APK

```
$ apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk

Verifies
Verified using v1 scheme (JAR signing): false
Verified using v2 scheme (APK Signature Scheme v2): true
Verified using v3 scheme (APK Signature Scheme v3): true
Verified using v3.1 scheme (APK Signature Scheme v3.1): false
Verified using v3.2 scheme (APK Signature Scheme v3.2): false
Verified using v4 scheme (APK Signature Scheme v4): false
Verified for SourceStamp: false
Number of signers: 1
V3.0 Signer: certificate DN: CN=Saba Terreno, OU=DSY1105, O=Duoc UC, L=Santiago, ST=Region Metropolitana, C=CL
V3.0 Signer: certificate SHA-256 digest: b5bc204e57a55a07fa8aa7ed22bca38e609f67a034652f9153c253e2f98df0b0
V3.0 Signer: certificate SHA-1 digest: e7f63488f506601469c1a3c1401422ef25592ddd
V3.0 Signer: certificate MD5 digest: 0fb8d51572e4ea984326f2254e6d2542
V3.0 Signer: key algorithm: RSA
V3.0 Signer: key size (bits): 2048
V3.0 Signer: public key SHA-256 digest: 3e6c43d5bb838eeae961a2184d420442a5dfaa0721d7ddb50e8a99b495702e7d
V3.0 Signer: public key SHA-1 digest: d77a78d8ca77bbf41bb74827807e9f08b8e9c178
V3.0 Signer: public key MD5 digest: d128ff7353e00c0de7d13a7acfdcc06d
```

## 4. Datos del APK

```
$ aapt2 dump badging app/build/outputs/apk/release/app-release.apk

package: name='cl.duoc.sabaterreno' versionCode='1' versionName='1.0' platformBuildVersionName='17' platformBuildVersionCode='37' compileSdkVersion='37' compileSdkVersionCodename='17'
targetSdkVersion:'37'
uses-permission: name='android.permission.INTERNET'
uses-permission: name='android.permission.ACCESS_NETWORK_STATE'
uses-permission: name='android.permission.CAMERA'
uses-permission: name='android.permission.USE_BIOMETRIC'
uses-permission: name='android.permission.USE_FINGERPRINT'
uses-permission: name='cl.duoc.sabaterreno.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
application-label:'Saba Terreno'
launchable-activity: name='cl.duoc.sabaterreno.MainActivity'  label='' icon=''
native-code: 'arm64-v8a' 'armeabi-v7a' 'x86' 'x86_64'
```

## Qué comprueba cada cosa

- **`keytool -list -v`** muestra que el almacén contiene la clave privada
  (`PrivateKeyEntry`) con el alias `saba-terreno`, su algoritmo (RSA 2048) y la
  validez del certificado.
- **`apksigner verify`** es la herramienta oficial del SDK. `Verifies` en la
  primera línea significa que la firma es válida; las líneas siguientes dicen
  con qué esquemas (v2 y v3) y con qué certificado se firmó.
- **`aapt2 dump badging`** confirma que el APK declara el `applicationId`, el
  rango de SDK, los permisos y la actividad de arranque que corresponden.

> Para la entrega en AVA conviene además una **captura de pantalla** de Android
> Studio en *Build ▸ Generate Signed App Bundle / APK* y del archivo `.jks` en
> el explorador de archivos. Este documento cubre la evidencia de línea de
> comandos, que es la que cualquiera puede reproducir.
