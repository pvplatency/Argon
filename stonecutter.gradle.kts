import groovy.json.JsonSlurper
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.compile.JavaCompile

plugins {
    id("dev.kikugie.stonecutter")
    id("net.fabricmc.fabric-loom") version "1.20-SNAPSHOT" apply false
    id("org.jetbrains.kotlin.jvm") version "2.5.0" apply false
}

stonecutter active "26.4"

val collectBuildJars = tasks.register("collectBuildJars") {
    group = "project"
    doLast {
        val outRoot = rootProject.layout.projectDirectory.dir("build-jars").asFile
        if (outRoot.exists()) {
            outRoot.deleteRecursively()
        }
        outRoot.mkdirs()

        subprojects.forEach { sub ->
            val libsDir = sub.layout.buildDirectory.dir("libs").get().asFile
            if (!libsDir.exists()) return@forEach

            val verDir = outRoot.resolve(sub.name)
            verDir.mkdirs()

            libsDir.listFiles { f -> f.isFile && f.extension == "jar" && !f.name.endsWith("-dev.jar") }
                ?.forEach { jarFile ->
                    jarFile.copyTo(verDir.resolve(jarFile.name), overwrite = true)
                }
        }
    }
}

val bundleClassesDir = layout.buildDirectory.dir("bundle/classes")
val bundleResDir = layout.buildDirectory.dir("bundle/resources")

val compileUniversalBundle = tasks.register<JavaCompile>("compileUniversalBundle") {
    group = "project"
    dependsOn(":26.4:compileJava")
    val javaVersion = project(":26.4").property("java_version").toString().toInt()
    source(fileTree("bundle/src/main/java"))
    destinationDirectory.set(bundleClassesDir)
    sourceCompatibility = javaVersion.toString()
    targetCompatibility = javaVersion.toString()
    options.release.set(javaVersion)
    options.encoding = "UTF-8"
    classpath = files(project(":26.4").configurations.getByName("compileClasspath"))
}

val prepareUniversalResources = tasks.register("prepareUniversalResources") {
    group = "project"
    dependsOn(subprojects.map { "${it.path}:jar" })
    inputs.file(rootProject.file("bundle/src/main/resources/argon.bundle.mixins.json"))
    val accessWidenerSrc = rootProject.file("src/main/resources/argon.accesswidener")
    if (accessWidenerSrc.exists()) {
        inputs.file(accessWidenerSrc)
    }
    inputs.dir(rootProject.file("src/main/resources/assets"))
    inputs.files(subprojects.map { it.tasks.named<Jar>("jar").flatMap { j -> j.archiveFile } })
    outputs.dir(bundleResDir)
    doLast {
        val resRoot = bundleResDir.get().asFile
        if (resRoot.exists()) {
            resRoot.deleteRecursively()
        }
        val argonMeta = resRoot.resolve("META-INF/argon")
        argonMeta.mkdirs()

        val modId = rootProject.property("mod_id").toString()
        val modName = rootProject.property("mod_name").toString()
        val modAuthor = rootProject.property("mod_author").toString()
        val modVersion = rootProject.property("version").toString()
        val license = rootProject.property("license").toString()
        val description = rootProject.property("description").toString()
        val fabricLoaderVersion = rootProject.property("fabric_loader_version").toString()
        val fabricKotlinVersion = rootProject.property("fabric_kotlin_version").toString()
        val javaVersion = project(":26.4").property("java_version").toString()

        val versionList = mutableListOf<String>()
        val manifestLines = mutableListOf<String>()

        subprojects.sortedBy { it.name }.forEach { sub ->
            val libsDir = sub.layout.buildDirectory.dir("libs").get().asFile
            val runtimeJar = libsDir.listFiles { f ->
                f.isFile && f.extension == "jar" && !f.name.endsWith("-sources.jar") && !f.name.endsWith("-dev.jar")
            }?.firstOrNull() ?: error("Missing runtime jar for subproject ${sub.name} in $libsDir")

            val targetName = "${modId}-${sub.name}.jar"
            val dst = argonMeta.resolve(targetName)
            runtimeJar.copyTo(dst, overwrite = true)

            val digest = MessageDigest.getInstance("SHA-256")
            dst.inputStream().use { input ->
                val buf = ByteArray(8192)
                var read = input.read(buf)
                while (read >= 0) {
                    if (read > 0) digest.update(buf, 0, read)
                    read = input.read(buf)
                }
            }
            val sha = HexFormat.of().formatHex(digest.digest())

            versionList.add(sub.name)
            manifestLines.add("jar.${sub.name}=/META-INF/argon/$targetName")
            manifestLines.add("sha256.${sub.name}=$sha")
        }

        manifestLines.add(0, "versions=${versionList.joinToString(",")}")
        argonMeta.resolve("manifest.properties").writeText(manifestLines.joinToString("\n") + "\n", Charsets.UTF_8)

        val mcVersionsJson = versionList.joinToString(", ") { ver ->
            val dep = project(":$ver").findProperty("minecraft_depends")?.toString() ?: ver
            "\"$dep\""
        }
        val awFile = rootProject.file("src/main/resources/${modId}.accesswidener")
        val awLine = if (awFile.exists()) "\n              \"accessWidener\": \"${modId}.accesswidener\"," else ""
        val fabricModJson = """
            {
              "schemaVersion": 1,
              "id": "$modId",
              "version": "$modVersion",
              "name": "$modName",
              "description": "$description",
              "authors": [
                "$modAuthor"
              ],
              "license": "$license",
              "environment": "client",
              "entrypoints": {
                "client": [
                  "dev.qborder.argon.ArgonClient"
                ],
                "modmenu": [
                  "dev.qborder.argon.compat.ModMenuIntegration"
                ],
                "sodium:config_api_user": [
                  "dev.qborder.argon.compat.SodiumConfigIntegration"
                ]
              },
              "mixins": [
                "${modId}.bundle.mixins.json"
              ],$awLine
              "depends": {
                "fabricloader": ">=$fabricLoaderVersion",
                "fabric-language-kotlin": ">=$fabricKotlinVersion",
                "minecraft": [$mcVersionsJson],
                "java": ">=$javaVersion"
              }
            }
        """.trimIndent() + "\n"
        resRoot.resolve("fabric.mod.json").writeText(fabricModJson, Charsets.UTF_8)

        if (awFile.exists()) {
            awFile.copyTo(resRoot.resolve("${modId}.accesswidener"), overwrite = true)
        }

        val bundleMixinSrc = rootProject.file("bundle/src/main/resources/argon.bundle.mixins.json")
        bundleMixinSrc.copyTo(resRoot.resolve("argon.bundle.mixins.json"), overwrite = true)

        val assetsSrc = rootProject.file("src/main/resources/assets")
        if (assetsSrc.exists()) {
            assetsSrc.copyRecursively(resRoot.resolve("assets"), overwrite = true)
        }
    }
}

val checkLangKeys = tasks.register("checkLangKeys") {
    group = "verification"
    val featuresFile = rootProject.file("src/main/java/dev/qborder/argon/cfg/ArgonFeatures.java")
    val langFile = rootProject.file("src/main/resources/assets/argon/lang/en_us.json")
    inputs.files(featuresFile, langFile)
    doLast {
        val featuresSrc = featuresFile.readText(Charsets.UTF_8)
        val featureIdRegex = Regex("""Feature\.define\(\s*"([^"]+)"\s*,""")
        val ids = featureIdRegex.findAll(featuresSrc).map { it.groupValues[1] }.toList()
        check(ids.isNotEmpty()) { "No Feature.define(...) entries found in ${featuresFile.name}" }
        @Suppress("UNCHECKED_CAST")
        val langMap = JsonSlurper().parse(langFile, "UTF-8") as Map<String, Any?>
        val missing = mutableListOf<String>()
        for (id in ids) {
            for (suffix in listOf("", ".summary", ".desc")) {
                val key = "argon.feature.$id$suffix"
                if (!langMap.containsKey(key)) {
                    missing.add(key)
                }
            }
        }
        check(missing.isEmpty()) {
            "Missing en_us.json keys for registered features: ${missing.joinToString(", ")}"
        }
    }
}

val copyUniversalToMods = tasks.register("copyUniversalToMods") {
    group = "project"
    val modId = rootProject.property("mod_id").toString()
    val modVersion = rootProject.property("version").toString()
    val jarName = "${modId}-26.x-${modVersion}.jar"
    val srcJar = rootProject.layout.projectDirectory.file("universal/$jarName")
    val targetDir = File("""C:\Users\luaud\AppData\Roaming\ModrinthApp\profiles\testing mods (2)\mods""")
    doLast {
        val jarFile = srcJar.asFile
        if (!jarFile.isFile) {
            logger.warn("universal jar not found at ${jarFile.absolutePath}, skipping copy")
            return@doLast
        }
        if (!targetDir.isDirectory) {
            logger.warn("testing mods dir not found at ${targetDir.absolutePath}, skipping copy")
            return@doLast
        }
        val dst = targetDir.resolve(jarName)
        jarFile.copyTo(dst, overwrite = true)
        logger.lifecycle("copied $jarName to ${dst.absolutePath}")
    }
}

val buildUniversalJar = tasks.register<Jar>("buildUniversalJar") {
    group = "project"
    dependsOn(compileUniversalBundle, prepareUniversalResources)
    finalizedBy(copyUniversalToMods)
    val modId = rootProject.property("mod_id").toString()
    val modName = rootProject.property("mod_name").toString()
    val modVersion = rootProject.property("version").toString()
    val outDir = rootProject.layout.projectDirectory.dir("universal")
    doFirst {
        val dir = outDir.asFile
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        dir.mkdirs()
    }
    destinationDirectory.set(outDir)
    archiveFileName.set("${modId}-26.x-${modVersion}.jar")
    from(bundleClassesDir)
    from(bundleResDir)
    from(rootProject.file("LICENSE")) {
        rename { "${it}_${modName}" }
    }
}

tasks.register("chiseledBuild") {
    group = "project"
    dependsOn(checkLangKeys)
    dependsOn(subprojects.map { "${it.path}:build" })
    finalizedBy(collectBuildJars, buildUniversalJar)
}
