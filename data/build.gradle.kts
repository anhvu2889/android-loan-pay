plugins {
    alias(libs.plugins.android.library)
}

// ARCH: :data owns everything between the domain interfaces and the outside
// world — DTOs, mappers, the single ErrorMapper, fake and Retrofit
// repositories, cache, outbox, connectivity. Nothing above this module ever
// sees a transport type.
android {
    namespace = "com.anhvu.loanpay.data"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    // ARCH: `api` because :data's public surface (repository implementations,
    // DI wiring) exposes domain types; consumers of :data always need :domain.
    api(project(":domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
