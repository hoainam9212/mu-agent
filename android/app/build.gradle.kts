plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
    kotlin("plugin.serialization")
    // Chụp ảnh màn hình Compose trên JVM (không cần máy thật): ./gradlew :app:recordPaparazziDebug
    id("app.cash.paparazzi")
}

// Chỉ bật Firebase khi đã có file cấu hình (không commit file này).
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "vn.vaohang"
    compileSdk = 35

    // Khoá debug công khai, chỉ để thử khi phát triển. APK phát hành là bản release, dựng ra chưa ký
    // rồi ký bằng khoá riêng trên máy chủ dự án: xem android/ky-apk.sh.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    defaultConfig {
        applicationId = "com.vnext.muagent" // trùng app đã đăng ký trong Firebase
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.3.0"
        buildConfigField("String", "SERVER_URL", "\"${project.property("vaohang.serverUrl")}\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
    implementation("vn.vaohang:core:0.1.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // Firebase kéo theo bản fragment cũ, làm lint của bản release báo lỗi xin quyền thông báo.
    constraints { implementation("androidx.fragment:fragment:1.8.5") }

    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
