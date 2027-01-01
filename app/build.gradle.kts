import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val mapsApiKey: String = localProperties.getProperty("MAPS_API_KEY", "")
val escapedMapsApiKey = mapsApiKey.replace("\\", "\\\\").replace("\"", "\\\"")
// The personal key for the fuel prices in Germany, from tankerkoenig.de. It must not be published.
val tankerkoenigKey: String = localProperties.getProperty("TANKERKOENIG_API_KEY", "").trim()
val releaseStoreFile = localProperties.getProperty("WHEEL_RELEASE_STORE_FILE")
val releaseStorePassword = localProperties.getProperty("WHEEL_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = localProperties.getProperty("WHEEL_RELEASE_KEY_ALIAS")
val releaseKeyPassword = localProperties.getProperty("WHEEL_RELEASE_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.shennarwp.wheel"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.shennarwp.wheel"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
        buildConfigField("String", "MAPS_API_KEY", "\"$escapedMapsApiKey\"")
        buildConfigField("String", "TANKERKOENIG_API_KEY", "\"$tankerkoenigKey\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // As fast as a release, but with the key of the debug build, so that it installs over that one.
        create("fast") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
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
                // The pictures in src/test/screenshots are compared, or drawn again with -PrecordScreenshots.
                val records = providers.gradleProperty("recordScreenshots").isPresent
                it.systemProperty(if (records) "roborazzi.test.record" else "roborazzi.test.verify", "true")
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.inputs.dir(layout.projectDirectory.dir("src/test/screenshots")).withPropertyName("screenshots").withPathSensitivity(PathSensitivity.RELATIVE).optional()
                it.outputs.upToDateWhen { !records }
                it.maxHeapSize = "2g"
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Without the key the app would install and run, but show no Google map. Debug builds may do that.
val checkMapsKey = tasks.register("checkMapsKey") {
    val hasKey = mapsApiKey.isNotBlank()
    doLast {
        if (!hasKey) throw GradleException("There is no Google Maps key. Add MAPS_API_KEY=<your key> to local.properties, or build the debug version.")
    }
}
tasks.matching { it.name == "preFastBuild" || it.name == "preReleaseBuild" }.configureEach { dependsOn(checkMapsKey) }

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.google.maps.compose)
    implementation(libs.google.play.services.maps)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.car.app)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.androidx.work.testing)
    // The storage tests of the core run here too, with the database of Android.
    testImplementation(project(path = ":core", configuration = "tests"))
    testImplementation(kotlin("test-junit"))
}
