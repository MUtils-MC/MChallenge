plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

group = "de.miraculixx"

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":challenge-api"))
}

kotlin {
    jvmToolchain(25)
}
