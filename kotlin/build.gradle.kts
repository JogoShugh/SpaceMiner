plugins {
    kotlin("jvm") version "2.5.0"
}

repositories {
    maven("https://repo1.maven.org/maven2")
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.platform:junit-platform-suite")
    testImplementation("io.cucumber:cucumber-java:8.1.0")
    testImplementation("io.cucumber:cucumber-junit-platform-engine:8.1.0")
    testImplementation(kotlin("test"))
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin { jvmToolchain(21) }

tasks.test {
    useJUnitPlatform()
    // A missing step definition is a failure, not a skip: red means red.
    systemProperty("cucumber.junit-platform.discovery.as-root-engine", "false")
    testLogging { events("passed", "failed", "skipped"); showStandardStreams = true }
}
