plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.joaosant0s.weatherapp.feature.location"
    compileSdk = 37
    defaultConfig {
        minSdk = 24
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_25; targetCompatibility = JavaVersion.VERSION_25; isCoreLibraryDesugaringEnabled = true }
    buildFeatures { compose = true }
}
kotlin { jvmToolchain(25); compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25) } }
dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core:domain"))
    implementation(libs.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(project(":core:ui"))
}

