package com.ergonomics.convention

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Property

/**
 * Convention stub for the ErgoCare KMP core and for downstream apps that want
 * the same module coordinates.
 *
 * Applying the plugin sets `group = com.ergonomics` and `version` from the
 * `ergo.version` Gradle property (default `1.1.0`). The published artifact id
 * lives on [KmpErgoExtension.artifactId] so composite substitution and
 * `publishToMavenLocal` stay aligned.
 */
class KmpErgoLibraryPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val version = project.providers.gradleProperty("ergo.version").orElse("1.1.0")
        project.group = "com.ergonomics"
        project.version = version.get()
        val extension = project.extensions.create("kmpErgo", KmpErgoExtension::class.java)
        extension.artifactId.convention("kmp-ergo-core")
        extension.version.convention(version)
    }
}

abstract class KmpErgoExtension {
    abstract val artifactId: Property<String>
    abstract val version: Property<String>
}
