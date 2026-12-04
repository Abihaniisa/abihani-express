plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

val keystoreFile = file("${System.getProperty("user.home")}/abihani-keystore/abihani-release.jks")
val storePasswordProp: String? =
    (project.findProperty("ABIHANI_STORE_PASSWORD") as String?)
        ?: System.getenv("ABIHANI_STORE_PASSWORD")
val keyAliasProp: String =
    (project.findProperty("ABIHANI_KEY_ALIAS") as String?)
        ?: System.getenv("ABIHANI_KEY_ALIAS")
        ?: "abihani_release"
val keyPasswordProp: String? =
    (project.findProperty("ABIHANI_KEY_PASSWORD") as String?)
        ?: System.getenv("ABIHANI_KEY_PASSWORD")
        ?: storePasswordProp

android {
    applicationVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName = "AbihaniExpress-${name}.apk"
        }
    }
    namespace = "com.abihaniisa.abihaniexpress"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.abihaniisa.abihaniexpress"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "SUPABASE_URL", "\"https://xgavdjlwjzimmxrkpnfq.supabase.co\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"sb_publishable_fJ7rtMUhAOP6u_hlbcKvcg_BuYN_nui\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"abihani-express-application\"")
        buildConfigField("String", "ADMIN_EMAIL", "\"abihaniexpress@gmail.com\"")
    }

    signingConfigs {
        create("release") {
            if (keystoreFile.exists() && !storePasswordProp.isNullOrBlank() && !keyPasswordProp.isNullOrBlank()) {
                storeFile = keystoreFile
                storePassword = storePasswordProp
                keyAlias = keyAliasProp
                keyPassword = keyPasswordProp
            }
        }
    }

    buildTypes {
        debug {
            val hasReleaseSigning = keystoreFile.exists() &&
                !storePasswordProp.isNullOrBlank() &&
                !keyPasswordProp.isNullOrBlank()
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            val hasReleaseSigning = keystoreFile.exists() &&
                !storePasswordProp.isNullOrBlank() &&
                !keyPasswordProp.isNullOrBlank()
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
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
        freeCompilerArgs += listOf("-opt-in=androidx.compose.foundation.ExperimentalFoundationApi")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
}

dependencies {
    implementation("com.google.android.material:material:1.12.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-messaging-ktx")

    testImplementation("junit:junit:4.13.2")
}
