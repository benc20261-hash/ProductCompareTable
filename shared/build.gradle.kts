import java.util.Base64

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}



val javaToolchains = extensions.getByType<JavaToolchainService>()

afterEvaluate {
    val desktopLauncher = javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
    tasks.named<JavaExec>("run") {
        javaLauncher.set(desktopLauncher)
        executable(desktopLauncher.get().executablePath.asFile.absolutePath)
    }
}

abstract class GenerateEmbeddedReviewEditorAssetsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val jsInputFile: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cssInputFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val outPackageDir = outputDir.get().dir("com/example/ui/components").asFile
        outPackageDir.mkdirs()

        fun chunkBase64(bytes: ByteArray): List<String> =
            Base64.getEncoder().encodeToString(bytes).chunked(8192)

        val jsChunks = chunkBase64(jsInputFile.get().asFile.readBytes())
        val cssChunks = chunkBase64(cssInputFile.get().asFile.readBytes())

        val outFile = outPackageDir.resolve("EmbeddedReviewEditorAssets.ios.kt")
        outFile.writeText(
            buildString {
                appendLine("package com.example.ui.components")
                appendLine()
                appendLine("import kotlin.io.encoding.Base64")
                appendLine("import kotlin.io.encoding.ExperimentalEncodingApi")
                appendLine()
                appendLine("@OptIn(ExperimentalEncodingApi::class)")
                appendLine("internal object EmbeddedReviewEditorAssets {")
                appendLine("    private val jsChunks = listOf(")
                jsChunks.forEachIndexed { index, chunk ->
                    val comma = if (index < jsChunks.lastIndex) "," else ""
                    appendLine("        \"$chunk\"$comma")
                }
                appendLine("    )")
                appendLine()
                appendLine("    private val cssChunks = listOf(")
                cssChunks.forEachIndexed { index, chunk ->
                    val comma = if (index < cssChunks.lastIndex) "," else ""
                    appendLine("        \"$chunk\"$comma")
                }
                appendLine("    )")
                appendLine()
                appendLine("    fun javascript(): String = Base64.decode(jsChunks.joinToString(\"\")).decodeToString()")
                appendLine()
                appendLine("    fun stylesheet(): String = Base64.decode(cssChunks.joinToString(\"\")).decodeToString()")
                appendLine("}")
            }
        )
    }
}

val generateIosReviewEditorAssets = tasks.register<GenerateEmbeddedReviewEditorAssetsTask>("generateIosReviewEditorAssets") {
    jsInputFile.set(layout.projectDirectory.file("src/commonMain/composeResources/files/review-editor.js"))
    cssInputFile.set(layout.projectDirectory.file("src/commonMain/composeResources/files/review-editor.css"))
    outputDir.set(layout.buildDirectory.dir("generated/reviewEditorAssets/iosMain/kotlin"))
}

kotlin {
    jvmToolchain(17)

    androidLibrary {
        namespace = "com.example.shared"
        compileSdk = 36
        minSdk = 24
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "SharedApp"
            isStatic = true
            binaryOption("bundleId", "com.example.SharedApp")
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.okio)
            implementation(libs.coil3.compose)
            implementation(libs.coil3.network.ktor3)
            implementation(libs.filekit.compose)
            implementation(libs.compose.webview.multiplatform)
            implementation(libs.ksoup)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        iosMain {
            kotlin.srcDir(generateIosReviewEditorAssets.flatMap { it.outputDir })
        }
        val desktopMain by getting {
            resources.srcDir("../app/src/main/assets")
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kcef)
            }
        }
    }
}

configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group.startsWith("org.jetbrains.compose.") &&
            requested.name != "compiler" &&
            !requested.name.startsWith("material-icons") &&
            !requested.group.startsWith("org.jetbrains.compose.compiler")
        ) {
            useVersion("1.8.0")
        }
    }
}

fun findJdkWithJpackage(): String? {
    val osName = System.getProperty("os.name").lowercase()
    val isWindows = osName.contains("win")
    val isMac = osName.contains("mac")
    val isLinux = osName.contains("nux") || osName.contains("nix")
    val jpackageRelPath = if (isWindows) "bin/jpackage.exe" else "bin/jpackage"

    fun isValidJdk(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val home = file(path)
        return home.isDirectory && file("$home/$jpackageRelPath").exists()
    }

    val envJdkHome = System.getenv("JDK_HOME")
    if (isValidJdk(envJdkHome)) return envJdkHome

    val envJavaHome = System.getenv("JAVA_HOME")
    if (isValidJdk(envJavaHome)) return envJavaHome

    val sysJavaHome = System.getProperty("java.home")
    if (isValidJdk(sysJavaHome)) return sysJavaHome

    if (isMac) {
        val macJdksDir = file("/Library/Java/JavaVirtualMachines")
        if (macJdksDir.exists() && macJdksDir.isDirectory) {
            macJdksDir.listFiles()?.sortedByDescending { it.name }?.forEach { jdkDir ->
                val homePath = "${jdkDir.absolutePath}/Contents/Home"
                if (isValidJdk(homePath)) return homePath
            }
        }
    }

    if (isLinux) {
        val linuxJdksDir = file("/usr/lib/jvm")
        if (linuxJdksDir.exists() && linuxJdksDir.isDirectory) {
            linuxJdksDir.listFiles()?.sortedByDescending { it.name }?.forEach { jdkDir ->
                if (isValidJdk(jdkDir.absolutePath)) return jdkDir.absolutePath
            }
        }
    }

    val userHome = System.getProperty("user.home")
    val userJdksDir = file("$userHome/.jdks")
    if (userJdksDir.exists() && userJdksDir.isDirectory) {
        userJdksDir.listFiles()?.sortedByDescending { it.name }?.forEach { jdkDir ->
            if (isValidJdk(jdkDir.absolutePath)) return jdkDir.absolutePath
            val contentsHome = "${jdkDir.absolutePath}/Contents/Home"
            if (isValidJdk(contentsHome)) return contentsHome
        }
    }

    val gradleJdksDir = file("$userHome/.gradle/jdks")
    if (gradleJdksDir.exists()) {
        gradleJdksDir.walkTopDown().firstOrNull { it.name == "jpackage" || it.name == "jpackage.exe" }?.let { jpackageFile ->
            val binDir = jpackageFile.parentFile
            val homeDir = binDir?.parentFile
            if (homeDir != null && homeDir.isDirectory) {
                return homeDir.absolutePath
            }
        }
    }

    return null
}

compose.desktop {
    application {
        findJdkWithJpackage()?.let { jdkHome ->
            javaHome = jdkHome
        }
        mainClass = "com.example.desktop.MainKt"
        jvmArgs(
            "--add-opens",
            "java.desktop/sun.awt=ALL-UNNAMED",
            "--add-opens",
            "java.desktop/java.awt.peer=ALL-UNNAMED"
        )
        if (System.getProperty("os.name").contains("Mac", ignoreCase = true)) {
            jvmArgs(
                "--add-opens",
                "java.desktop/sun.lwawt=ALL-UNNAMED",
                "--add-opens",
                "java.desktop/sun.lwawt.macosx=ALL-UNNAMED"
            )
        }
        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb
            )
            packageName = "ProductCompareKMP"
            packageVersion = "1.0.0"
            macOS {
                iconFile.set(project.file("src/desktopMain/resources/ProductCompareKMP.icns"))
            }
        }
    }
}
