// Shifu: Paper 1.17.1 の Paper-MojangAPI/build.gradle.kts を元に、依存を 1.16.5 の Paper-MojangAPI/pom.xml に合わせたもの。
import java.util.Locale

plugins {
    `java-library`
    `maven-publish`
}

java {
    withSourcesJar()
}

repositories {
    mavenCentral()
    maven("https://libraries.minecraft.net")
}

dependencies {
    implementation(project(":Paper-API"))
    api("com.mojang:brigadier:1.0.17")

    compileOnly("it.unimi.dsi:fastutil:8.2.2")
    compileOnly("org.jetbrains:annotations:18.0.0")
}

configure<PublishingExtension> {
    publications.create<MavenPublication>("maven") {
        artifactId = project.name.toLowerCase(Locale.ENGLISH)
        from(components["java"])
    }
}
