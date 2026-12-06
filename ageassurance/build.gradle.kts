plugins {
    id("com.android.library")
}
android {
    namespace = "com.joaosant0s.weatherapp.ageassurance"
    compileSdk = 37
    defaultConfig {
        minSdk = 24
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11; isCoreLibraryDesugaringEnabled = true }
}
kotlin { jvmToolchain(21); compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) } }
dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":core:domain"))
    implementation(libs.coroutines.android)
    implementation(libs.play.age.signals)
}

