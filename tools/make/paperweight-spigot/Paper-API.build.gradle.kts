// Shifu: Paper 1.17.1 の Paper-API/build.gradle.kts を元にしたもの。dependencies の中身はバージョンごとに違い、
// tools/make/setup-spigot.sh が versions/<バージョン>/version.toml の spigot_api_dependencies で埋める。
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
@DEPENDENCIES@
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
