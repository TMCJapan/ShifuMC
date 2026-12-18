// Shifu: Paper 1.17.1 の Paper-Server/build.gradle.kts(パッチを全部当てたあと)を元に、
// 依存と CraftBukkit の版付きパッケージを 1.16.5 の Paper-Server/pom.xml に合わせたもの。
// pom の shade は net.minecraft を net.minecraft.server.v1_16_R3 へ平らに寄せるが、Shifu は
// 実行時も mojang の名前なので寄せない(プラグインの側を dev.shifu.remap.PluginRemapper が写す)。
import com.github.jengelman.gradle.plugins.shadow.transformers.Log4j2PluginsCacheFileTransformer
import com.github.jengelman.gradle.plugins.shadow.transformers.Transformer
import io.papermc.paperweight.util.*
import shadow.org.apache.logging.log4j.core.config.plugins.processor.PluginProcessor.PLUGIN_CACHE_FILE
import java.util.Locale

plugins {
    java
    `maven-publish`
    id("com.github.johnrengelman.shadow")
}

repositories {
    maven("https://libraries.minecraft.net/")
}

dependencies {
    implementation(project(":Paper-API"))
    implementation(project(":Paper-MojangAPI"))
    implementation("net.minecrell:terminalconsoleappender:1.2.0")
    runtimeOnly("org.jline:jline-terminal-jansi:3.12.1")
    implementation("org.apache.logging.log4j:log4j-core:2.17.0")
    annotationProcessor("org.apache.logging.log4j:log4j-core:2.17.0")
    implementation("org.apache.logging.log4j:log4j-api:2.17.0")
    implementation("org.apache.logging.log4j:log4j-iostreams:2.17.0")
    runtimeOnly("org.apache.logging.log4j:log4j-slf4j-impl:2.17.0")
    runtimeOnly("com.lmax:disruptor:3.4.2")
    implementation("org.ow2.asm:asm:9.1")
    // Shifu: dev.shifu.remap.PluginRemapper が ClassRemapper を使う(1.17.1 の Paper は Commodore のために持つ)
    implementation("org.ow2.asm:asm-commons:9.1")
    implementation("co.aikar:cleaner:1.0-SNAPSHOT")
    implementation("io.netty:netty-all:4.1.50.Final")
    implementation("com.googlecode.json-simple:json-simple:1.1.1") {
        // This includes junit transitively for whatever reason
        isTransitive = false
    }
    runtimeOnly("org.xerial:sqlite-jdbc:3.34.0")
    runtimeOnly("mysql:mysql-connector-java:8.0.23")

    runtimeOnly("org.apache.maven:maven-resolver-provider:3.8.1")
    runtimeOnly("org.apache.maven.resolver:maven-resolver-connector-basic:1.6.2")
    runtimeOnly("org.apache.maven.resolver:maven-resolver-transport-http:1.6.2")
}

tasks.jar {
    archiveClassifier.set("dev")

    manifest {
        attributes(
            "Main-Class" to "org.bukkit.craftbukkit.Main",
            "Implementation-Title" to "CraftBukkit",
            "Implementation-Version" to "git-Paper-shifu",
            "Specification-Title" to "Bukkit",
            "Specification-Version" to project.version,
            "Specification-Vendor" to "Bukkit Team",
            "Multi-Release" to "true",
        )
        for (tld in setOf("net", "com", "org")) {
            attributes("$tld/bukkit", "Sealed" to true)
        }
    }
}

relocation {
    val packageVersion = "@CBVER@"
    relocate("org.bukkit.craftbukkit" to "org.bukkit.craftbukkit.v$packageVersion") {
        exclude("org.bukkit.craftbukkit.Main*")
    }
}

tasks.shadowJar {
    archiveClassifier.set("mojang-mapped")

    for (relocation in relocation.relocations.get()) {
        relocate(relocation.fromPackage, relocation.toPackage) {
            for (exclude in relocation.excludes) {
                exclude(exclude)
            }
        }
    }
    mergeServiceFiles()
    transform(ModifiedLog4j2PluginsCacheFileTransformer::class.java)
}

class ModifiedLog4j2PluginsCacheFileTransformer : Transformer by Log4j2PluginsCacheFileTransformer() {
    override fun canTransformResource(element: FileTreeElement): Boolean {
        return PLUGIN_CACHE_FILE == element.name || element.name == "Log4j2Plugins.dat"
    }
}
