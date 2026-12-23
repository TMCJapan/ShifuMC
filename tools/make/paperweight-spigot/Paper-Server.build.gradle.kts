// Shifu: Paper 1.17.1 の Paper-Server/build.gradle.kts(パッチを全部当てたあと)を元に、
// CraftBukkit のバージョン付きパッケージを Paper-Server/pom.xml に合わせたもの。dependencies の中身はバージョンごとに違い、
// tools/make/setup-spigot.sh が versions/<バージョン>/version.toml の spigot_server_dependencies で埋める。
// pom の shade は net.minecraft を net.minecraft.server.v1_16_R3 などへ平らに寄せるが、Shifu は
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
@DEPENDENCIES@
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
