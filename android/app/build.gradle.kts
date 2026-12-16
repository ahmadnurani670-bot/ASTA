plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Mode offline memakai pustaka model LiteRT-LM. Bila pustakanya bermasalah saat build, bangun dengan -Pasta.offline=false:
// Asta tetap jadi, tanpa model lokal (jalur cepat berbasis aturan tetap jalan).
val offlineAktif = (project.findProperty("asta.offline") as String?) != "false"

android {
    namespace = "id.asta.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.asta.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 15
        versionName = "1.11"
    }

    // Kunci tanda tangan tetap supaya APK baru bisa menimpa APK lama tanpa mencopot.
    signingConfigs {
        create("tetap") {
            storeFile = file("asta-debug.keystore")
            storePassword = "asta-debug"
            keyAlias = "asta"
            keyPassword = "asta-debug"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("tetap")
        }
    }

    sourceSets {
        getByName("main") {
            java.srcDir(if (offlineAktif) "src/litert/java" else "src/kosong/java")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // Pustaka model dibangun dengan Kotlin yang lebih baru (metadata 2.4) daripada kompiler proyek (2.0.20).
        // Tanpa ini kompiler menolak membaca kelasnya ("incompatible version of Kotlin").
        if (offlineAktif) freeCompilerArgs += "-Xskip-metadata-version-check"
    }
}

dependencies {
    if (offlineAktif) {
        implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")
    }
}
