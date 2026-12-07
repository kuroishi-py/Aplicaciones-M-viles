import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    jacoco
}

/**
 * Dirección de los microservicios propios.
 *
 * 10.0.2.2 es el alias con que el emulador de Android llega al `localhost` del
 * computador que lo hospeda. Para probar en un teléfono físico basta con pasar
 * la IP del computador en la red Wi-Fi, sin editar código:
 *
 *     ./gradlew installDebug -PsabaHost=192.168.1.25
 */
val sabaHost: String = (project.findProperty("sabaHost") as String?) ?: "10.0.2.2"

/**
 * Credenciales de firma. Se leen de keystore.properties para no tenerlas
 * escritas en este archivo. Si el archivo no existe —por ejemplo en el
 * computador de otra persona que sólo quiere compilar— la variante release se
 * genera sin firmar en vez de fallar el build.
 */
val propiedadesFirma = Properties().apply {
    val archivo = rootProject.file("keystore.properties")
    if (archivo.exists()) archivo.inputStream().use { load(it) }
}
val hayFirma = propiedadesFirma.getProperty("storeFile") != null

android {
    namespace = "cl.duoc.sabaterreno"
    compileSdk = 37

    defaultConfig {
        applicationId = "cl.duoc.sabaterreno"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Los endpoints quedan en BuildConfig: una sola fuente de verdad, y
        // cambiar de entorno no obliga a tocar el código de la app.
        // El host de estas URL es sólo el punto de partida: InterceptorDeHost
        // lo reescribe en caliente con el servidor que la app descubra o que
        // se escriba a mano. Lo que sí se conserva de aquí es el puerto.
        buildConfigField("String", "HOST_POR_DEFECTO", "\"$sabaHost\"")
        buildConfigField("String", "URL_INCIDENCIAS", "\"http://$sabaHost:8001/\"")
        buildConfigField("String", "URL_OPERACIONES", "\"http://$sabaHost:8002/\"")
        // API externa (Open-Meteo): pública, sin clave de acceso, por HTTPS.
        buildConfigField("String", "URL_CLIMA", "\"https://api.open-meteo.com/\"")
    }

    signingConfigs {
        if (hayFirma) {
            create("release") {
                storeFile = rootProject.file(propiedadesFirma.getProperty("storeFile"))
                storePassword = propiedadesFirma.getProperty("storePassword")
                keyAlias = propiedadesFirma.getProperty("keyAlias")
                keyPassword = propiedadesFirma.getProperty("keyPassword")
                // Esquemas de firma. El proyecto exige Android 8 (minSdk 26),
                // así que v1 (JAR signing) no aporta: desde Android 7 el
                // sistema valida v2, y v3 habilita la rotación de la clave sin
                // tener que publicar la app de nuevo.
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // En depuración se habla con los microservicios por HTTP en claro
            // contra la máquina de desarrollo; en release no se permite.
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hayFirma) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.useJUnit()
                // JaCoCo necesita instrumentar las clases para medir cobertura.
                it.extensions.configure(JacocoTaskExtension::class) {
                    isIncludeNoLocationClasses = true
                    excludes = listOf("jdk.internal.*")
                }
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

/**
 * Informe de cobertura de las pruebas unitarias.
 *
 *     ./gradlew jacocoInforme
 *     app/build/reports/jacoco/jacocoInforme/html/index.html
 *
 * Se mide la lógica: dominio, repositorio, capa de red y ViewModel. Se excluye
 * lo que es sólo dibujo (Compose), código generado y las clases de Android,
 * porque medir cobertura sobre una pantalla no dice nada sobre su corrección.
 */
val excluidosDeCobertura = listOf(
    // Código generado
    "**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*",
    "**/*_Factory*.*", "**/*_Impl*.*", "**/*\$\$serializer*.*",
    // Interfaz: se valida mirándola y con pruebas de UI, no con cobertura
    "**/ui/pantallas/**Screen*.*", "**/ui/componentes/**", "**/ui/theme/**",
    "**/ui/SabaApp*.*", "**/ui/pantallas/PasosTicket*.*",
    "**/ui/pantallas/SelectorParking*.*", "**/ui/pantallas/CapturaEvidencia*.*",
    "**/ui/Seccion*.*",
    // Dependen del framework de Android, no de nuestra lógica
    "**/MainActivity*.*", "**/SabaApplication*.*", "**/nativo/**",
    "**/data/local/SabaDatabase*.*", "**/data/local/SesionStore*.*",
    "**/data/local/Semilla*.*", "**/data/remote/ClienteHttp*.*",
    "**/data/local/AjustesStore*.*",
    // Sockets, multicast y servicios del sistema: lo que hace sólo ocurre
    // con una red real debajo. Lo que sí se puede probar en la JVM —el
    // formato de los mensajes mDNS— vive aparte en MensajeMdns, y ahí se
    // prueba contra una captura real (ver MensajeMdnsTest).
    "**/data/remote/DescubridorServicios*.*",
    // Los DAO los implementa Room en tiempo de compilación: su código real es
    // generado y se valida con pruebas instrumentadas sobre un dispositivo, no
    // con pruebas unitarias en la JVM. Lo que sí se prueba aquí es que el
    // repositorio los llame en el orden correcto (ver SabaRepositoryTest).
    "**/data/local/Daos*.*", "**/data/local/*Dao.class", "**/data/local/*Dao\$*.class",
    // Composables de pantallas que viven en archivos de ViewModel
    "**/*ComposableSingletons*.*", "**/*\$*\$*.class"
)

tasks.register<JacocoReport>("jacocoInforme") {
    dependsOn("testDebugUnitTest")
    group = "verification"
    description = "Informe de cobertura de las pruebas unitarias (lógica de la app)."

    reports {
        html.required.set(true)
        xml.required.set(true)
        csv.required.set(false)
    }

    // AGP 9 compila Kotlin en `built_in_kotlinc`; se incluyen también las
    // rutas de versiones anteriores para que el informe funcione igual si el
    // proyecto se abre con otra versión del plugin.
    val clasesCompiladas = listOf(
        "intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes",
        "tmp/kotlin-classes/debug",
        "intermediates/javac/debug/compileDebugJavaWithJavac/classes"
    ).map { ruta ->
        fileTree("${layout.buildDirectory.get()}/$ruta") { exclude(excluidosDeCobertura) }
    }
    classDirectories.setFrom(files(clasesCompiladas))
    sourceDirectories.setFrom(files("src/main/java"))
    // Se apunta sólo a `build/jacoco`, donde las tareas de prueba escriben su
    // registro de ejecución. Rastrear todo `build/` haría que Gradle detecte
    // dependencias implícitas con las salidas de otras tareas y falle al
    // combinar objetivos, por ejemplo en `./gradlew clean test jacocoInforme`.
    executionData.setFrom(
        fileTree(layout.buildDirectory.dir("jacoco")) { include("**/*.exec", "**/*.ec") }
    )
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    // Red: microservicios propios (FastAPI) y API externa de clima
    implementation(libs.retrofit)
    implementation(libs.retrofit.serializacion)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp.logging)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.biometric)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
}
