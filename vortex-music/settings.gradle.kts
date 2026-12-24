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

// Diagnostik CI sementara: annotation penyebab kegagalan build.
gradle.buildFinished {
    var cause: Throwable? = failure
    var depth = 0
    while (cause != null && depth < 14) {
        val msg = (cause.message ?: cause.javaClass.name).replace("\n", " | ")
        println("::error::DIAG [" + cause.javaClass.simpleName + "] " + msg.take(900))
        cause.suppressed.forEach { sup ->
            val sm = (sup.message ?: sup.javaClass.name).replace("\n", " | ")
            println("::error::DIAG-SUP [" + sup.javaClass.simpleName + "] " + sm.take(900))
        }
        cause = cause.cause
        depth++
    }
}
