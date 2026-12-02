plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

group = "de.miraculixx"

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(25)
}
