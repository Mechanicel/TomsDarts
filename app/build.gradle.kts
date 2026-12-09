// AdMob-IDs (ADR-0047, docs/FIREBASE.md): Debug-Builds nutzen Googles offizielle TEST-IDs,
// damit beim Entwickeln keine echten Anzeigen geladen/geklickt werden (ungueltige Zugriffe);
// nur Release-Builds bekommen die echten IDs aus der AdMob-Konsole (App "TomsDarts").
val admobTestAppId = "ca-app-pub-3940256099942544~3347511713"
val admobTestBannerUnitId = "ca-app-pub-3940256099942544/9214589741"
val admobReleaseAppId = "ca-app-pub-5059424171471768~9876874374"
val admobReleaseBannerUnitId = "ca-app-pub-5059424171471768/2101104947"

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    // Liest app/google-services.json und erzeugt die Firebase-Ressourcen
    // (u.a. R.string.default_web_client_id); bindet selbst kein SDK ein.
    alias(libs.plugins.google.services)
}

// Release-Signierung (docs/RELEASE.md): Upload-Keystore und Passwoerter liegen NIE im Repo.
// Werte kommen aus Gradle-Properties (~/.gradle/gradle.properties oder -P...) bzw. gleichnamigen
// Umgebungsvariablen. Fehlt einer der vier Werte, bleibt der Release-Build unsigniert und baut trotzdem.
fun uploadSigningValue(name: String): String? =
    providers.gradleProperty(name).orElse(providers.environmentVariable(name)).orNull
        ?.takeIf { it.isNotBlank() }

val uploadStoreFile = uploadSigningValue("TOMSDARTS_UPLOAD_STORE_FILE")
val uploadStorePassword = uploadSigningValue("TOMSDARTS_UPLOAD_STORE_PASSWORD")
val uploadKeyAlias = uploadSigningValue("TOMSDARTS_UPLOAD_KEY_ALIAS")
val uploadKeyPassword = uploadSigningValue("TOMSDARTS_UPLOAD_KEY_PASSWORD")
val hasUploadSigning = listOf(uploadStoreFile, uploadStorePassword, uploadKeyAlias, uploadKeyPassword)
    .all { it != null }

android {
    namespace = "com.mechanicel.tomsdarts"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.mechanicel.tomsdarts"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        manifestPlaceholders["admobAppId"] = admobTestAppId
        buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"$admobTestBannerUnitId\"")
    }

    signingConfigs {
        if (hasUploadSigning) {
            create("release") {
                storeFile = file(uploadStoreFile!!)
                storePassword = uploadStorePassword
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (hasUploadSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            manifestPlaceholders["admobAppId"] = admobReleaseAppId
            buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"$admobReleaseBannerUnitId\"")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Robolectric benoetigt Zugriff auf Android-Ressourcen im JVM-Unit-Test.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    // Schema-Export-Verzeichnis als Asset registrieren, damit Room-Migrationstests
    // auf die exportierten Schemas zugreifen koennen:
    // - androidTest: fuer Instrumented-Tests (liest aus den androidTest-Assets).
    // - debug: die host-seitigen Robolectric-Tests (test) lesen ueber den
    //   Instrumentation-Context die *gemergten Debug-Assets* (mergeDebugAssets).
    //   Reine test-SourceSet-Assets werden dort nicht gemergt, daher landen die
    //   Schemas ueber den debug-BuildType in den fuer Robolectric sichtbaren
    //   Assets; das Release-APK bleibt davon unberuehrt.
    sourceSets {
        getByName("androidTest") {
            assets.srcDirs(files("$projectDir/schemas"))
        }
        getByName("debug") {
            assets.srcDirs(files("$projectDir/schemas"))
        }
    }
}

// Room: exportiert das DB-Schema als JSON nach app/schemas (versioniert im Repo).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    // App-Einstellungen (lokal, ADR-0040): DataStore Preferences, kein Netzwerk.
    implementation(libs.androidx.datastore.preferences)
    // Optionale Online-Schicht (ADR-0023/0044): gebuendelt, aber erst nach aktivem
    // Login initialisiert. Nur Auth + Firestore - KEIN Analytics/Crashlytics.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)
    // Google-Login ueber den Android Credential Manager.
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    // Werbung nur im Online-Modus (ADR-0047): erst nach Login + Online-Screen
    // initialisiert (kein Auto-Init-Provider, App-Measurement verzoegert).
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}