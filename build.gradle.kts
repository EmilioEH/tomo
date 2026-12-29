buildscript {
    val coreOnly = project.providers.gradleProperty("tomo.coreOnly").orNull?.toBoolean() == true
    if (!coreOnly) {
        val tomlLines = project.file("gradle/libs.versions.toml").readLines()
        fun versionOf(key: String): String {
            var inVersions = false
            val re = Regex("""^\s*${Regex.escape(key)}\s*=\s*"([^"]+)"""")
            for (line in tomlLines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("[")) {
                    inVersions = trimmed == "[versions]"
                    continue
                }
                if (inVersions) {
                    re.find(line)?.let { return it.groupValues[1] }
                }
            }
            error("Missing version '$key' in gradle/libs.versions.toml")
        }

        repositories {
            google()
            mavenCentral()
            gradlePluginPortal()
        }
        dependencies {
            classpath("com.android.tools.build:gradle:${versionOf("agp")}")
            classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${versionOf("kotlin")}")
            classpath("io.github.takahirom.roborazzi:roborazzi-gradle-plugin:${versionOf("roborazzi")}")
        }
    }
}

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
