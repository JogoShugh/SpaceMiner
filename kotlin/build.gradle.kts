plugins {
    // Kotlin 2.0.x: detekt 1.23 runs on 2.0.21 (bdd-gates kotlin-stack-v2). Move up with detekt 2.
    kotlin("jvm") version "2.0.21"
    id("bddgates.kotlin-quality")
    id("bddgates.bdd-log")
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("io.cucumber:cucumber-bom:7.18.0"))
    testImplementation(platform("org.junit:junit-bom:5.11.3"))
    testImplementation("io.cucumber:cucumber-java")
    testImplementation("io.cucumber:cucumber-junit-platform-engine")
    testImplementation("org.junit.platform:junit-platform-suite")
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin { jvmToolchain(21) }

tasks.test { useJUnitPlatform() }
