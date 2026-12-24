pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://s01.oss.sonatype.org/content/repositories/snapshots/") }
        maven { url = uri("https://s01.oss.sonatype.org/content/repositories/releases/") }
    }
}

rootProject.name = "Antidop"

include(":app")
include(":innertube")
include(":auravideo")
include(":kugou")
include(":lrclib")
include(":lastfm")
include(":betterlyrics")
include(":simpmusic")
include(":shazamkit")
include(":rush")
include(":paxsenix")
include(":musixmatch")

// Diagnostik CI sementara: tangkap pesan error compiler Kotlin sebagai annotation.
try {
    val logging = gradle.services.get(org.gradle.internal.logging.LoggingOutputInternal::class.java)
    val captured = java.util.Collections.synchronizedList(mutableListOf<String>())
    logging.addOutputEventListener { event ->
        val msg = (event as? org.gradle.internal.logging.events.LogEvent)?.message
        if (msg != null && (msg.startsWith("e:") || msg.contains(": error:"))) {
            synchronized(captured) { if (captured.size < 40) captured.add(msg) }
        }
    }
    gradle.buildFinished {
        captured.forEach { println("::error::KOTLIN " + it.replace("\n", " | ").take(950)) }
        if (captured.isEmpty()) println("::error::KOTLIN (tidak ada pesan e: tertangkap)")
    }
} catch (e: Exception) {
    println("::error::DIAG-LOG-FAIL " + e.javaClass.simpleName + " " + (e.message ?: ""))
}
