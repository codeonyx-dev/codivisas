plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

import java.util.Properties

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

fun prop(name: String): String =
    keystoreProperties.getProperty(name)
        ?: error("Missing '$name' in keystore.properties")

android {
    namespace = "com.codeonyx.codivisas"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.codeonyx.codivisas"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.4.2"
    }

    signingConfigs {
        // Keystore fijo de depuración (solo debug, seguro en el repo) para que `adb install -r`
        // actualice sin desinstalar entre builds de CI y se conserven los datos.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(prop("storeFile"))
                storePassword = prop("storePassword")
                keyAlias = prop("keyAlias")
                keyPassword = prop("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            // Nunca firmar el release con la clave de debug: ese APK no podría
            // actualizar el que los usuarios ya tienen instalado.
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Falla con un mensaje claro si se intenta empaquetar el release sin keystore.
gradle.taskGraph.whenReady {
    val buildsRelease = allTasks.any { task ->
        task.project == project && Regex("^(assemble|bundle|package|sign)Release.*").matches(task.name)
    }
    if (buildsRelease && !keystorePropertiesFile.exists()) {
        throw GradleException(
            "Falta keystore.properties en la raíz del proyecto. El release no se firma con la clave " +
                "de debug. Copia keystore.properties.example, complétalo y vuelve a compilar."
        )
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)
    implementation(libs.androidx.splashscreen)

    debugImplementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
}

// Robolectric, en CI, bajaba estos SDK al correr los tests y fallaba si Maven cortaba la conexión.
// Gradle los resuelve antes y los tests los leen en local.
// Configuraciones separadas: si van juntas, Gradle se queda solo con la versión más alta.
val robolectricSdk9 = configurations.create("robolectricSdk9")
val robolectricSdk14 = configurations.create("robolectricSdk14")
val robolectricSdk15 = configurations.create("robolectricSdk15")
dependencies {
    robolectricSdk9("org.robolectric:android-all-instrumented:9-robolectric-4913185-2-i7") { isTransitive = false }
    robolectricSdk14("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7") { isTransitive = false }
    robolectricSdk15("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7") { isTransitive = false }
}

tasks.withType<Test>().configureEach {
    val sdkDir = layout.buildDirectory.dir("robolectric-sdk")
    val sdkJars = listOf(robolectricSdk9, robolectricSdk14, robolectricSdk15)
    inputs.files(sdkJars)
    doFirst {
        val dir = sdkDir.get().asFile.apply { mkdirs() }
        sdkJars.flatMap { it.files }.forEach { file ->
            file.copyTo(dir.resolve(file.name), overwrite = true)
        }
    }
    systemProperty("robolectric.dependency.dir", sdkDir.get().asFile.absolutePath)
    systemProperty("robolectric.offline", "true")
}
