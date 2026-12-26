plugins {
    id("com.diffplug.spotless") version "8.3.0"
    id("com.android.application") version "8.13.2" apply false
    kotlin("android") version "2.2.21" apply false
    kotlin("jvm") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("com.google.devtools.ksp") version "2.2.21-2.0.4" apply false
}

spotless {
    kotlin {
        target("app/src/**/*.kt", "solver/src/**/*.kt")
        ktlint("1.8.0")
    }
    kotlinGradle {
        target("*.gradle.kts", "app/*.gradle.kts", "solver/*.gradle.kts")
        ktlint("1.8.0")
    }
}

// Detekt's stable CLI analyzes source independently of the project's Kotlin compiler.
val detektCli by configurations.creating {
    isTransitive = false
}
dependencies {
    detektCli("io.gitlab.arturbosch.detekt:detekt-cli:1.23.8:all")
}
val detekt by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Detect complexity and code-quality regressions."
    classpath = detektCli
    mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
    args(
        "--input",
        "app/src/main,solver/src/main",
        "--config",
        "config/detekt.yml",
        "--build-upon-default-config",
        "--baseline",
        "config/detekt-baseline.xml"
    )
    workingDir = rootDir
}
