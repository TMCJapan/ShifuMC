// Shifu: Paper 1.17.1 の paperweight 1.2.0 の組み立てを、1.16.5 以前の Paper に使う形にしたもの。
// Spigot と Paper のパッチは tools/make/setup_spigot.py が spigot 名のまま当てて work/Spigot/Spigot-API と
// Spigot-Server に置く。paperweight にはそこから先(mojang の名前への写し、vanilla の逆コンパイル)だけをさせる。
plugins {
    java
    `maven-publish`
    id("com.github.johnrengelman.shadow") version "7.1.0" apply false
    id("io.papermc.paperweight.core") version "1.2.0"
}

allprojects {
    apply(plugin = "java")
    apply(plugin = "maven-publish")

    java {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(17))
        }
    }
}

subprojects {
    tasks.withType<JavaCompile> {
        options.encoding = Charsets.UTF_8.name()
        options.release.set(16)
    }
    tasks.withType<Javadoc> {
        options.encoding = Charsets.UTF_8.name()
    }
    tasks.withType<ProcessResources> {
        filteringCharset = Charsets.UTF_8.name()
    }

    if (name == "Paper-MojangAPI") {
        return@subprojects
    }

    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

val spigotDecompiler: Configuration by configurations.creating

repositories {
    mavenCentral()
    // 1.15.2 以前の yarn は mergedv2 が無い。tools/make/setup_spigot.py が intermediary と v2 から作ってここに置く
    maven(file("shifu-maven").toURI()) {
        content {
            includeGroup("shifu.local")
        }
    }
    maven("https://repo.papermc.io/repository/maven-public/") {
        content {
            onlyForConfigurations(
                configurations.paperclip.name,
                spigotDecompiler.name,
            )
        }
    }
}

dependencies {
    paramMappings(providers.gradleProperty("yarnMappings").get())
    remapper("net.fabricmc:tiny-remapper:0.6.0:fat")
    decompiler("net.minecraftforge:forgeflower:1.5.498.12")
    spigotDecompiler("io.papermc:patched-spigot-fernflower:0.1+build.4")
    paperclip("io.papermc:paperclip:2.0.1")
}

paperweight {
    minecraftVersion.set(providers.gradleProperty("mcVersion"))
    serverProject.set(project(":Paper-Server"))

    paramMappingsRepo.set("https://maven.fabricmc.net/")
    remapRepo.set("https://maven.fabricmc.net/")
    decompileRepo.set("https://files.minecraftforge.net/maven/")

    craftBukkit {
        fernFlowerJar.set(layout.file(spigotDecompiler.elements.map { it.single().asFile }))
    }

    paper {
        spigotApiPatchDir.set(layout.projectDirectory.dir("patches/api"))
        spigotServerPatchDir.set(layout.projectDirectory.dir("patches/server"))

        mappingsPatch.set(layout.projectDirectory.file("build-data/mappings-patch.tiny"))
        reobfMappingsPatch.set(layout.projectDirectory.file("build-data/reobf-mappings-patch.tiny"))

        additionalSpigotMemberMappings.set(layout.projectDirectory.file("build-data/additional-spigot-member-mappings.csrg"))
        craftBukkitPatchPatchesDir.set(layout.projectDirectory.dir("build-data/craftbukkit-patch-patches"))

        reobfPackagesToFix.addAll(
            "co.aikar.timings",
            "com.destroystokyo.paper",
            "com.mojang",
            "io.papermc.paper",
            "net.kyori.adventure.bossbar",
            "net.minecraft",
            "org.bukkit.craftbukkit",
            "org.spigotmc"
        )
    }
}

tasks.generateDevelopmentBundle {
    apiCoordinates.set("io.papermc.paper:paper-api")
    mojangApiCoordinates.set("io.papermc.paper:paper-mojangapi")
    libraryRepositories.addAll(
        "https://repo.maven.apache.org/maven2/",
        "https://libraries.minecraft.net/",
        "https://papermc.io/repo/repository/maven-public/",
    )
}

publishing {
    if (project.providers.gradleProperty("publishDevBundle").forUseAtConfigurationTime().isPresent) {
        publications.create<MavenPublication>("devBundle") {
            artifact(tasks.generateDevelopmentBundle) {
                artifactId = "dev-bundle"
            }
        }
    }
}

allprojects {
    publishing {
        repositories {
            maven("https://papermc.io/repo/repository/maven-snapshots/") {
                name = "paperSnapshots"
                credentials(PasswordCredentials::class)
            }
        }
    }
}

// Shifu: 1.15.2 以前の BuildData の SpecialSource-2 は class file 61 を読めず、Java 17 で動かすと
// JDK のクラスを引いたところで「Unsupported class file major version 61」で落ちる。この段だけ Java 8 で動かす
// (JDK 8 は gradle.properties の org.gradle.java.installations.paths で見せる)
tasks.withType<io.papermc.paperweight.tasks.SpigotRemapJar>().configureEach {
    launcher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(8)) })
}

tasks.register("printMinecraftVersion") {
    doLast {
        println(providers.gradleProperty("mcVersion").get().trim())
    }
}

// Shifu: 1.14.3 以前は Mojang がサーバーの対応表を配っておらず、バージョンの manifest に downloads.server_mappings が無い。
// tools/make/setup_spigot.py が 1.14.4 の対応表から作ったもの(tools/make/borrow_mappings.py)を置き、downloadMappings は落とさずにそれを写す
providers.gradleProperty("shifuServerMappings").orNull?.let { local ->
    tasks.withType<io.papermc.paperweight.tasks.DownloadTask>().matching { it.name == "downloadMappings" }.configureEach {
        url.set(file(local).toURI().toString())
        // url は変わらないので、中身を作り直したときに up-to-date で飛ばされないよう、ファイルも入力にする
        inputs.file(local)
        actions.clear()
        doLast {
            file(local).copyTo(outputFile.get().asFile, overwrite = true)
        }
    }
}
