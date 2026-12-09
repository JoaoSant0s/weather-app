plugins {
    id("com.android.library")
}
android {
    namespace = "com.joaosant0s.weatherapp.ageassurance"
    compileSdk = 37
    defaultConfig {
        minSdk = 24
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_25; targetCompatibility = JavaVersion.VERSION_25; isCoreLibraryDesugaringEnabled = true }
}
kotlin { jvmToolchain(25); compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25) } }
dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core:domain"))
    implementation(libs.coroutines.android)
    implementation(libs.play.age.signals)
}

