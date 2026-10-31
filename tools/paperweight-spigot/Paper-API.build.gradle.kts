// Shifu: Paper 1.17.1 の Paper-API/build.gradle.kts を元に、依存を 1.16.3 の Paper-API/pom.xml に合わせたもの。
import java.util.Locale

plugins {
    `java-library`
    `maven-publish`
}

java {
    withSourcesJar()
}

repositories {
    maven("https://oss.sonatype.org/content/groups/public/")
}

dependencies {
    api("commons-lang:commons-lang:2.6")
    api("com.google.guava:guava:21.0")
    api("com.google.code.gson:gson:2.8.0")
    api("net.md-5:bungeecord-chat:1.16-R0.3")
    api("org.yaml:snakeyaml:1.26")
    api("com.googlecode.json-simple:json-simple:1.1.1") {
        isTransitive = false
    }
    api("it.unimi.dsi:fastutil:8.2.2")
    api("org.slf4j:slf4j-api:1.7.25")

    implementation("org.ow2.asm:asm:8.0.1")
    implementation("org.ow2.asm:asm-commons:8.0.1")

    compileOnly("com.google.code.findbugs:jsr305:1.3.9")
    compileOnly("org.jetbrains:annotations-java5:19.0.0")
}

configure<PublishingExtension> {
    publications.create<MavenPublication>("maven") {
        artifactId = project.name.toLowerCase(Locale.ENGLISH)
        from(components["java"])
    }
}

tasks.jar {
    manifest {
        attributes(
            "Automatic-Module-Name" to "org.bukkit"
        )
    }
}
