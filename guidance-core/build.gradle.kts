import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

kotlin {
    jvmToolchain(21)

    compilerOptions {
        // PlatformLocale is an expect class (a type alias to java.util.Locale on the JVM).
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    // Built with Java 21, for Java 17: apps that embed SenseScan need nothing newer, and the
    // release flag keeps out the APIs that only 21 has.
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            freeCompilerArgs.add("-Xjdk-release=17")
        }
    }
    // The iOS app links the core as one static XCFramework, built on
    // the macOS CI because Windows cannot build Apple targets.
    val coreFramework = XCFramework("SenseScanCore")
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "SenseScanCore"
            isStatic = true
            coreFramework.add(this)
        }
    }

    sourceSets {
        // The product lookup reads its JSON responses in the
        // core through the JsonElement tree API, so no serialization compiler plugin is needed.
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Shared code must not use JVM-only APIs. The metadata compilation of
// commonMain checks that on any host, so the documented test task runs it first.
tasks.named("jvmTest") {
    dependsOn("compileCommonMainKotlinMetadata", checkKotlinNativeNames)
}

// Kotlin/Native rejects some characters in backticked names that the JVM accepts, so a common
// test named `a, b` or `x (y)` only fails on the macOS iOS build. Catch it on Windows instead.
val commonTestSources = layout.projectDirectory.dir("src/commonTest/kotlin")
val checkKotlinNativeNames = tasks.register("checkKotlinNativeNames") {
    inputs.dir(commonTestSources)
    inputs.dir(layout.projectDirectory.dir("src"))
    doLast {
        val illegal = Regex("""[,.;:()\[\]/<>\\]""")
        val backticked = Regex("""fun\s+`([^`]*)`""")
        val problems = commonTestSources.asFileTree.matching { include("**/*.kt") }.flatMap { file ->
            file.readLines().withIndex().flatMap { (index, line) ->
                backticked.findAll(line)
                    .filter { illegal.containsMatchIn(it.groupValues[1]) }
                    .map { "${file.relativeTo(commonTestSources.asFile)}:${index + 1}: `${it.groupValues[1]}`" }
                    .toList()
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Common test names may not contain , . ; : ( ) [ ] / < > or \\ (Kotlin/Native):\n" +
                    problems.joinToString("\n"),
            )
        }
        // A platform file named like a common file in the same package (Gs1Date.kt in commonMain
        // and in jvmMain) compiles to two top-level classes with one name. Platform files take a
        // distinct name, such as Gs1DateFormat.kt or the *.jvm.kt / *.ios.kt suffix.
        val commonFiles = relativeKotlinFiles(sourceDir("commonMain"))
        val clashes = listOf("jvmMain", "iosMain").flatMap { platform ->
            (relativeKotlinFiles(sourceDir(platform)) intersect commonFiles).map { "$platform/kotlin/$it" }
        }
        if (clashes.isNotEmpty()) {
            throw GradleException(
                "Platform files must not share a name with a commonMain file in the same package:\n" +
                    clashes.joinToString("\n"),
            )
        }
    }
}

fun sourceDir(sourceSet: String): File = layout.projectDirectory.dir("src/$sourceSet/kotlin").asFile

fun relativeKotlinFiles(root: File): Set<String> =
    if (!root.exists()) {
        emptySet()
    } else {
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(root).invariantSeparatorsPath }.toSet()
    }

// iOS has no class-path resources: the public suffix list that the JVM reads from
// jvmMain/resources is compiled into the iOS binary as a Kotlin string instead.
val pslSource = layout.projectDirectory.file("src/jvmMain/resources/com/sensescan/guidance/content/public_suffix_list.dat")
val generatedPslDir = layout.buildDirectory.dir("generated/psl/iosMain/kotlin")
val generatePslSource = tasks.register("generatePslSource") {
    inputs.file(pslSource)
    outputs.dir(generatedPslDir)
    doLast {
        val text = pslSource.asFile.readText(Charsets.UTF_8)
        // Split into 8,000-character literals so no single string constant grows large.
        val pieces = text.chunked(8_000).joinToString(",\n") { piece ->
            val escaped = buildString {
                for (char in piece) {
                    when (char) {
                        '\\' -> append("\\\\")
                        '"' -> append("\\\"")
                        '$' -> append("\\$")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        else -> append(char)
                    }
                }
            }
            "    \"$escaped\""
        }
        val file = generatedPslDir.get().file("com/sensescan/guidance/content/BundledPsl.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package com.sensescan.guidance.content\n\n" +
                "// Generated by :guidance-core:generatePslSource from public_suffix_list.dat. Do not edit.\n" +
                "internal val BUNDLED_PSL_TEXT: String = listOf(\n$pieces,\n).joinToString(\"\")\n",
            Charsets.UTF_8,
        )
    }
}
kotlin {
    sourceSets {
        iosMain {
            kotlin.srcDir(generatePslSource)
        }
    }
}

// The core catalog as JSON for tools/translation-sheet/export_sheet.py.
val wordingJson = layout.buildDirectory.file("wording/catalog.json")
val exportWording = tasks.register<JavaExec>("exportWording") {
    group = "wording"
    description = "Writes the announced wording catalog to build/wording/catalog.json."
    val jvmMainCompilation = kotlin.jvm().compilations.getByName("main")
    classpath = files(jvmMainCompilation.output.allOutputs, jvmMainCompilation.runtimeDependencyFiles)
    mainClass.set("com.sensescan.guidance.wording.WordingExportKt")
    args(wordingJson.get().asFile.path)
    outputs.file(wordingJson)
}
