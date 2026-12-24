plugins {
    alias(libs.plugins.hilt) apply (false)
    alias(libs.plugins.kotlin.ksp) apply (false)
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.secrets) apply false
}

buildscript {
    repositories {
        google()
        mavenCentral()
        maven { setUrl("https://jitpack.io") }
    }
    dependencies {
        classpath(libs.gradle)
        classpath(kotlin("gradle-plugin", libs.versions.kotlin.get()))
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

subprojects {
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions {
            freeCompilerArgs.add("-Xannotation-default-target=param-property")
            if (project.findProperty("enableComposeCompilerReports") == "true") {
                arrayOf("reports", "metrics").forEach {
                    freeCompilerArgs.add("-P")
                    freeCompilerArgs.add("plugin:androidx.compose.compiler.plugins.kotlin:${it}Destination=${project.layout.buildDirectory}/compose_metrics")
                }
            }
        }
    }
}

// Diagnostik CI sementara: cetak penyebab kegagalan task sebagai annotation
// agar baris error compiler terlihat tanpa akses log Actions.
gradle.addListener(object : org.gradle.api.execution.TaskExecutionListener {
    override fun beforeExecute(task: org.gradle.api.Task) {}
    override fun afterExecute(task: org.gradle.api.Task, state: org.gradle.api.tasks.TaskState) {
        val failure = state.failure ?: return
        var cause: Throwable? = failure
        var depth = 0
        while (cause != null && depth < 12) {
            val msg = (cause.message ?: cause.javaClass.name).replace("
", " | ")
            println("::error::DIAG ${task.path} [${cause.javaClass.simpleName}] ${msg.take(900)}")
            cause.suppressed.forEach { s ->
                val sm = (s.message ?: s.javaClass.name).replace("
", " | ")
                println("::error::DIAG-SUPPRESSED ${task.path} [${s.javaClass.simpleName}] ${sm.take(900)}")
            }
            cause = cause.cause
            depth++
        }
    }
})
