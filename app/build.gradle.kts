plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "br.patcode.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "br.patcode.app"
        minSdk = 24          // Android 7.0 ou superior
        targetSdk = 34
        versionCode = 13
        versionName = "2.11"
    }

    // Chave fixa: todo APK sai com a mesma assinatura, e o Android aceita atualizar por cima.
    // NUNCA troque nem apague o arquivo app/patcode.p12.
    signingConfigs {
        create("patcode") {
            storeFile = file("patcode.p12")
            storeType = "PKCS12"
            storePassword = "patcode2026"
            keyAlias = "patcode"
            keyPassword = "patcode2026"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("patcode")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.activity:activity-ktx:1.9.2")
    // Leitor de código de barras (ZXing) – funciona offline, sem Google Play Services
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
}
