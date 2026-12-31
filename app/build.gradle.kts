import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun localProp(key: String, default: String = ""): String =
    localProps.getProperty(key, default).replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "dev.mehedi.buzhidao"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.mehedi.buzhidao"
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "0.2.0"

        buildConfigField("String", "SPOTIFY_CLIENT_ID", "\"${localProp("spotify.clientId")}\"")
        buildConfigField("String", "SPOTIFY_CLIENT_SECRET", "\"${localProp("spotify.clientSecret")}\"")
        buildConfigField("String", "SPOTIFY_REDIRECT_URI", "\"${localProp("spotify.redirectUri", "http://localhost:7768/callback")}\"")
    }

    buildTypes {
        release {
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

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
