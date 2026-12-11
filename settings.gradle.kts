pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
    }

    // Both Loom plugin ids come from the same release: fabric-loom remaps the obfuscated 1.21.x
    // targets, net.fabricmc.fabric-loom builds the unobfuscated 26.x targets. Keep them pinned together.
    val loomVersion = "1.17.14"
    plugins {
        id("fabric-loom") version loomVersion
        id("net.fabricmc.fabric-loom") version loomVersion
    }
}

dependencyResolutionManagement {
    // Loom contributes generated/local mapping repositories during Fabric setup.
    // Prefer project repositories so those repositories remain available.
    repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
    repositories {
        mavenCentral()
        maven("https://maven.fabricmc.net/")
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

rootProject.name = "TobysCamera"

include("common", "fabric", "folia")

providers.gradleProperty("supported_mc_versions")
    .orElse("1.21.11,26.1,26.2,26.3")
    .get()
    .split(',')
    .map(String::trim)
    .filter(String::isNotEmpty)
    .forEach { minecraftVersion ->
        val projectName = "fabric-$minecraftVersion"
        include(projectName)
        project(":$projectName").projectDir = file("fabric/versions/$minecraftVersion")
        val numericVersion = minecraftVersion
            .substringBefore('-')
            .split('.')
            .mapNotNull(String::toIntOrNull)
            .let { parts -> (parts.getOrElse(0) { 0 } * 10_000) + (parts.getOrElse(1) { 0 } * 100) + parts.getOrElse(2) { 0 } }
        project(":$projectName").buildFileName = if (numericVersion > 260_000) {
            "../build-modern.gradle.kts"
        } else {
            "../build.gradle.kts"
        }
    }
