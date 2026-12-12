plugins {
    kotlin("jvm") version "2.5.0"
    application
}

repositories { maven("https://repo1.maven.org/maven2") }

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.5.0")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        // The gatekeeper parses kid code with the compiler's own (internal) parser.
        optIn.addAll("org.jetbrains.kotlin.CoreEnvironmentDeprecation", "org.jetbrains.kotlin.config.CompilerConfiguration.Internals", "org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi")
    }
}

application {
    mainClass = "lanternfleet.MainKt"
    applicationDefaultJvmArgs = listOf("-Dstdout.encoding=UTF-8")
}
