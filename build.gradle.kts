import net.fabricmc.loom.api.LoomGradleExtensionAPI
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

val mcVersion = property("minecraft_version").toString()

plugins {
    id("java")
    id("maven-publish")
}

apply(plugin = "net.fabricmc.fabric-loom")
apply(plugin = "org.jetbrains.kotlin.jvm")

version = property("version").toString()
group = property("group").toString()

val modId = property("mod_id").toString()
val modName = property("mod_name").toString()
val javaVersion = property("java_version").toString().toInt()

base {
    archivesName.set("${modId}-${mcVersion}")
}

repositories {
    mavenCentral()
    maven("https://maven.fabricmc.net/") { name = "Fabric" }
    maven("https://maven.terraformersmc.com/releases/") { name = "Terraformers" }
    maven("https://maven.caffeinemc.net/releases") { name = "CaffeineMC" }
    maven("https://maven.caffeinemc.net/snapshots") { name = "CaffeineMCSnapshots" }
    maven("https://api.modrinth.com/maven") { name = "Modrinth" }
}

dependencies {
    "minecraft"("com.mojang:minecraft:${mcVersion}")
    "implementation"("net.fabricmc:fabric-loader:${property("fabric_loader_version")}")
    "implementation"("net.fabricmc.fabric-api:fabric-api:${property("fabric_version")}")
    "implementation"("net.fabricmc:fabric-language-kotlin:${property("fabric_kotlin_version")}")
    "compileOnly"("com.terraformersmc:modmenu:${property("modmenu_version")}")
    "compileOnly"("net.caffeinemc:sodium-fabric-api:${property("sodium_api_version")}")
    "compileOnly"("net.caffeinemc:sodium-fabric:0.9.4+mc26.4")
    "compileOnly"("maven.modrinth:iris:1.12.3+26.4-fabric")
    "compileOnly"("maven.modrinth:entitytexturefeatures:7.2.9-fabric-26.4")
    "compileOnly"("maven.modrinth:entity-model-features:3.3.16-fabric-26.4")
    "compileOnly"("maven.modrinth:lootr:rl0d9B7P")
    "compileOnly"("maven.modrinth:more-chest-variants-lieonlion:1.5.14+26.1.1-Fabric")
    "compileOnly"("maven.modrinth:vulkanmod:0.6.8+26.1.2")
    "compileOnly"("maven.modrinth:immediatelyfast:1.18.0+26.4-fabric")
    "compileOnly"("maven.modrinth:entityculling:kPeEL9g4")
    "compileOnly"("maven.modrinth:nether-chested:2TZfPf82")
    "compileOnly"("maven.modrinth:echo-chest:OjnNXGkz")
    "compileOnly"("maven.modrinth:puzzles-lib:DD11hxwX")
    "compileOnly"("maven.modrinth:create-fly:26.3-6.0.9-2")
    "compileOnly"("maven.modrinth:fwa:JRzSDvfy")
}

project.extensions.configure<LoomGradleExtensionAPI>("loom") {
    val aw = rootProject.file("src/main/resources/${modId}.accesswidener")
    if (aw.exists()) {
        accessWidenerPath.set(aw)
    }
}

java {
    withSourcesJar()
    sourceCompatibility = JavaVersion.toVersion(javaVersion)
    targetCompatibility = JavaVersion.toVersion(javaVersion)
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(javaVersion)
    options.encoding = "UTF-8"
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(javaVersion.toString()))
    }
}

fun stripJavaCommentsAndStrings(src: String): String {
    val out = StringBuilder(src.length)
    var i = 0
    val n = src.length
    while (i < n) {
        val c = src[i]
        val next = if (i + 1 < n) src[i + 1] else '\u0000'
        when {
            c == '/' && next == '/' -> {
                i += 2
                while (i < n && src[i] != '\n') i++
            }
            c == '/' && next == '*' -> {
                i += 2
                while (i + 1 < n && !(src[i] == '*' && src[i + 1] == '/')) i++
                i += 2
            }
            c == '"' || c == '\'' -> {
                val quote = c
                i++
                while (i < n) {
                    val sc = src[i]
                    if (sc == '\\') {
                        i += 2
                        continue
                    }
                    i++
                    if (sc == quote) break
                }
            }
            else -> {
                out.append(c)
                i++
            }
        }
    }
    return out.toString()
}

val mixinPkgPath = "dev/qborder/argon/mixin"
val mixinAnnotationRegex = Regex("""@Mixin\b""")

fun discoverClientMixins(srcDirs: Collection<File>): List<String> {
    val found = sortedSetOf<String>()
    for (srcRoot in srcDirs) {
        val mixinRoot = srcRoot.resolve(mixinPkgPath)
        if (!mixinRoot.isDirectory) continue
        mixinRoot.walkTopDown()
            .filter { it.isFile && it.extension == "java" }
            .forEach { file ->
                val stripped = stripJavaCommentsAndStrings(file.readText(Charsets.UTF_8))
                if (mixinAnnotationRegex.containsMatchIn(stripped)) {
                    val rel = file.relativeTo(mixinRoot).invariantSeparatorsPath
                    found.add(rel.removeSuffix(".java").replace('/', '.'))
                }
            }
    }
    return found.toList()
}

tasks.named<ProcessResources>("processResources") {
    val mainJavaSrc = sourceSets.named("main").map { it.java }
    val mixinFiles = mainJavaSrc.map { it.matching { include("$mixinPkgPath/**/*.java") } }
    tasks.findByName("stonecutterGenerate")?.let { dependsOn(it) }
    inputs.files(mixinFiles)

    val expandProps = mapOf(
        "version" to project.version.toString(),
        "group" to project.group.toString(),
        "minecraft_version" to mcVersion,
        "minecraft_depends" to (project.findProperty("minecraft_depends")?.toString() ?: mcVersion),
        "fabric_version" to project.property("fabric_version").toString(),
        "fabric_loader_version" to project.property("fabric_loader_version").toString(),
        "fabric_kotlin_version" to project.property("fabric_kotlin_version").toString(),
        "mod_name" to modName,
        "mod_author" to project.property("mod_author").toString(),
        "mod_id" to modId,
        "license" to project.property("license").toString(),
        "description" to project.property("description").toString(),
        "java_version" to javaVersion.toString()
    )
    inputs.properties(expandProps)

    var resolvedClientMixins = ""
    doFirst {
        val discovered = discoverClientMixins(mainJavaSrc.get().srcDirs)
        check(discovered.isNotEmpty()) { "No @Mixin classes found under $mixinPkgPath for $mcVersion" }
        resolvedClientMixins = discovered.joinToString(",\n    ") { "\"$it\"" }
    }

    filesMatching("fabric.mod.json") {
        expand(expandProps)
    }
    filesMatching("*.mixins.json") {
        filter { line ->
            if (line.contains("\${client_mixins}")) {
                line.replace("\${client_mixins}", resolvedClientMixins)
            } else {
                line
            }
        }
    }
}

tasks.named<Jar>("jar") {
    from(rootProject.file("LICENSE")) {
        rename { "${it}_${modName}" }
    }
}

tasks.named<Jar>("sourcesJar") {
    from(rootProject.file("LICENSE")) {
        rename { "${it}_${modName}" }
    }
}
