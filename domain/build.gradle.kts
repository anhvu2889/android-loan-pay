import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// ARCH: :domain is a pure Kotlin/JVM module — no Android plugin, no Android
// imports. Business rules (money, loan states, error taxonomy) compile and
// test on any JVM, which keeps unit tests instant and makes the Android
// framework a replaceable detail. // VS-IOS: same idea as keeping the Domain
// SPM package free of UIKit/SwiftUI imports.
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}
