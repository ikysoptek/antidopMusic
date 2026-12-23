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

// Diagnostik CI sementara: tampilkan penyebab gagal build sebagai annotation
// GitHub Actions (log mentah tidak bisa diakses dari lingkungan pengembangan).
gradle.buildFinished {
    var e: Throwable? = failure
    var depth = 0
    while (e != null && depth < 6) {
        e.message?.lines()?.take(40)?.forEach { line ->
            if (line.isNotBlank()) println("::error::" + line.replace("%", "%25").trim())
        }
        e = e.cause
        depth++
    }
}

// Tangkap pesan error compiler Kotlin (baris "e: ...") sebagai annotation.
gradle.beforeProject {
    val capture = org.gradle.api.logging.StandardOutputListener { message ->
        message.toString().lines().forEach { line ->
            val t = line.trim()
            if (t.startsWith("e: ") && !t.startsWith("::")) {
                println("::error::" + t.replace("%", "%25"))
            }
        }
    }
    logging.addStandardOutputListener(capture)
    logging.addStandardErrorListener(capture)
}
