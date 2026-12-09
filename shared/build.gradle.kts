import com.ergonomics.convention.KmpErgoExtension
import org.gradle.api.publish.maven.MavenPublication
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.kotlinSerialization)
    id("com.ergonomics.kmp-library")
    `maven-publish`
}

fun androidSdkPresent(): Boolean {
    val candidates = mutableListOf<File>()
    System.getenv("ANDROID_HOME")?.let { candidates += File(it) }
    System.getenv("ANDROID_SDK_ROOT")?.let { candidates += File(it) }
    val local = rootProject.file("local.properties")
    if (local.isFile) {
        val props = Properties().apply { local.inputStream().use { load(it) } }
        props.getProperty("sdk.dir")?.let { candidates += File(it) }
    }
    val home = File(System.getProperty("user.home"))
    candidates += File(home, "Android/Sdk")
    candidates += File(home, "Library/Android/sdk")
    return candidates.any { it.resolve("platforms").isDirectory }
}

val enableAndroid = androidSdkPresent()
val enableIos = System.getProperty("os.name").orEmpty().lowercase().contains("mac")

if (enableAndroid) {
    apply(plugin = "com.android.library")
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    if (enableAndroid) {
        androidTarget {
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_17)
            }
        }
    }
    if (enableIos) {
        listOf(iosX64(), iosArm64(), iosSimulatorArm64()).forEach { target ->
            target.binaries.framework {
                baseName = "ErgonomicsCore"
                isStatic = true
            }
        }
    }
    sourceSets {
        getByName("commonMain").dependencies {
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.encoding)
            implementation(libs.ktor.serialization.json)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
        }
        getByName("commonTest").dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("jvmMain").dependencies {
            implementation(libs.ktor.client.java)
        }
    }
}

if (enableAndroid) {
    kotlin.sourceSets.getByName("androidMain").dependencies {
        implementation(libs.ktor.client.okhttp)
        implementation(libs.kable.core)
    }
}
if (enableIos) {
    kotlin.sourceSets.getByName("iosMain").dependencies {
        implementation(libs.ktor.client.darwin)
        implementation(libs.kable.core)
    }
}

if (enableAndroid) {
    extensions.configure<com.android.build.gradle.LibraryExtension>("android") {
        namespace = "com.ergonomics.core"
        compileSdk = 35
        defaultConfig {
            minSdk = 26
        }
        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }
}

val publishedArtifact = extensions.getByType(KmpErgoExtension::class.java).artifactId
publishing {
    publications.withType<MavenPublication>().configureEach {
        groupId = project.group.toString()
        artifactId = artifactId.replace(project.name, publishedArtifact.get())
    }
}
