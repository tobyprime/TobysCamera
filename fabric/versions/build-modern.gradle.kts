import java.net.URI
import java.util.zip.ZipFile
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.bundling.AbstractArchiveTask

plugins {
    id("net.fabricmc.fabric-loom") version "1.15-SNAPSHOT"
    id("com.modrinth.minotaur")
}

val targetMinecraftVersion = property("minecraft_version").toString()
val minecraftVersionRange = property("minecraft_version_range").toString()
val fabricLoaderVersion = property("fabric_loader_version").toString()
val fabricApiVersion = property("fabric_api_version").toString()
val targetJavaVersion = property("java_version").toString().toInt()
val irisUrl = property("iris_url").toString()
val irisDownloadFile = layout.buildDirectory.file("dependencies/iris-$targetMinecraftVersion.jar")
val downloadIris = tasks.register("downloadIris") {
    outputs.file(irisDownloadFile)
    doLast {
        val destination = irisDownloadFile.get().asFile
        if (destination.exists() && destination.length() > 1024) return@doLast
        destination.parentFile.mkdirs()
        URI(irisUrl).toURL().openStream().use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        }
    }
}

val modrinthGameVersions = rootProject.providers.gradleProperty(
    "modrinth_game_versions_${targetMinecraftVersion.replace('.', '_')}"
)
    .orElse(targetMinecraftVersion)
    .get()
    .split(',')
    .map(String::trim)
    .filter(String::isNotEmpty)
val artifactVersion = providers.gradleProperty("artifact_version").orElse(rootProject.version.toString()).get()
val artifactFileName = "tobyscamera-$artifactVersion+mc$targetMinecraftVersion.jar"

modrinth {
    token.set(providers.environmentVariable("MODRINTH_TOKEN"))
    projectId.set(providers.environmentVariable("MODRINTH_PROJECT_ID"))
    versionNumber.set("$artifactVersion+mc$targetMinecraftVersion")
    versionName.set(artifactFileName.removeSuffix(".jar"))
    versionType.set("release")
    uploadFile.set(tasks.named("jar"))
    gameVersions.set(modrinthGameVersions)
    loaders.add("fabric")
}

val generatedRoot = layout.buildDirectory.dir("generated/versionedSrc/$targetMinecraftVersion")
val generatedMainRoot = generatedRoot.map { it.dir("main") }
val generatedTestRoot = generatedRoot.map { it.dir("test") }

val syncVersionedMainSources = tasks.register<Sync>("syncVersionedMainSources") {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    into(generatedMainRoot)
    from(layout.projectDirectory.dir("src/main/java")) { into("java") }
    from(layout.projectDirectory.dir("src/main/resources")) { into("resources") }
    from(rootProject.layout.projectDirectory.dir("fabric/src/main/java")) { into("java") }
    from(rootProject.layout.projectDirectory.dir("fabric/src/main/resources")) { into("resources") }
}

val syncVersionedTestSources = tasks.register<Sync>("syncVersionedTestSources") {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    into(generatedTestRoot)
    from(layout.projectDirectory.dir("src/test/java")) { into("java") }
    from(layout.projectDirectory.dir("src/test/resources")) { into("resources") }
    from(rootProject.layout.projectDirectory.dir("fabric/src/test/java")) { into("java") }
    from(rootProject.layout.projectDirectory.dir("fabric/src/test/resources")) { into("resources") }
}

the<SourceSetContainer>().apply {
    named("main") {
        java.setSrcDirs(listOf(generatedMainRoot.map { it.dir("java") }))
        resources.setSrcDirs(listOf(generatedMainRoot.map { it.dir("resources") }))
    }
    named("test") {
        java.setSrcDirs(listOf(generatedTestRoot.map { it.dir("java") }))
        resources.setSrcDirs(listOf(generatedTestRoot.map { it.dir("resources") }))
    }
}

tasks.named("compileJava") { dependsOn(syncVersionedMainSources) }
tasks.named("processResources") { dependsOn(syncVersionedMainSources) }
tasks.named("compileTestJava") { dependsOn(syncVersionedTestSources) }
tasks.named("processTestResources") { dependsOn(syncVersionedTestSources) }

dependencies {
    implementation(project(":common"))
    minecraft("com.mojang:minecraft:$targetMinecraftVersion")
    implementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    val localIrisJar = rootProject.file("libs/iris-$targetMinecraftVersion.jar")
    if (localIrisJar.exists()) {
        compileOnly(files(localIrisJar))
    } else {
        compileOnly(files(irisDownloadFile).builtBy(downloadIris))
    }
    val devIrisJar = rootProject.file("libs/iris-$targetMinecraftVersion.jar")
    if (devIrisJar.exists()) runtimeOnly(files(devIrisJar))
    val devSodiumJar = rootProject.file("libs/sodium-$targetMinecraftVersion.jar")
    if (devSodiumJar.exists()) runtimeOnly(files(devSodiumJar))
    testImplementation(platform("org.junit:junit-bom:${property("junit_version")}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    withSourcesJar()
}

tasks.withType<JavaExec>().configureEach {
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    })
}

tasks.test { useJUnitPlatform() }

tasks.processResources {
    inputs.properties(
        "version" to rootProject.version,
        "minecraft_version_range" to minecraftVersionRange,
        "fabric_loader_version" to fabricLoaderVersion,
        "java_version" to targetJavaVersion
    )
    filesMatching("fabric.mod.json") {
        expand(
            "version" to rootProject.version,
            "minecraft_version_range" to minecraftVersionRange,
            "fabric_loader_version" to fabricLoaderVersion,
            "java_version" to targetJavaVersion
        )
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    if (name == "jar") {
        archiveFileName.set(artifactFileName)
    }
}

tasks.named("sourcesJar") {
    dependsOn(syncVersionedMainSources)
}

tasks.jar {
    from(project(":common").the<SourceSetContainer>()["main"].output)
}

tasks.register("verifyPublishedJar") {
    dependsOn(tasks.named("jar"))
    doLast {
        val jar = layout.buildDirectory.file("libs/$artifactFileName").get().asFile
        ZipFile(jar).use { archive ->
            check(archive.getEntry("dev/tobyscamera/common/protocol/CameraPacket.class") != null) {
                "Published Fabric JAR is missing the embedded common protocol classes"
            }
            val modJsonEntry = requireNotNull(archive.getEntry("fabric.mod.json")) {
                "Published Fabric JAR is missing fabric.mod.json"
            }
            val modJson = archive.getInputStream(modJsonEntry).bufferedReader().use { it.readText() }
            check(modJson.contains("\"minecraft\": \"$minecraftVersionRange\"")) {
                "Published Fabric JAR has the wrong Minecraft dependency range"
            }
            check(modJson.contains("\"version\": \"${rootProject.version}\"")) {
                "Published Fabric JAR has the wrong mod version"
            }
        }
    }
}

tasks.register<Copy>("buildAndCollect") {
    dependsOn(tasks.named("jar"))
    from(layout.buildDirectory.file("libs/$artifactFileName"))
    into(rootProject.layout.buildDirectory.dir("libs/$targetMinecraftVersion"))
}
