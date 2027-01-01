plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kmp.library)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.maven.publish)
  alias(libs.plugins.testballoon)
}

description =
  "Variable-font axis animation for Remote Compose, for rc-players' Compose Multiplatform creation library."

// One source, two bindings. flexpress-remote's sources are copied here as the module is built, with
// AndroidX's packages replaced by rc-players' ones; nothing generated is committed. What the two
// libraries' document writers do differently is in `Writer.kt`, under `src/shared`.

/** Copies flexpress-remote's Kotlin against rc-players' creation library. */
@CacheableTask
abstract class GenerateCmpBinding : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.NAME_ONLY)
  abstract val sources: ConfigurableFileCollection

  /** Names, or their prefixes, and what each becomes; the first that matches is used. */
  @get:Input abstract val names: ListProperty<Pair<String, String>>

  @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

  @TaskAction
  fun generate() {
    val out = outputDirectory.get().asFile
    out.deleteRecursively()
    val directory = out.resolve("ee/schimke/flexpress/cmp").apply { mkdirs() }
    val rules =
      names.get().map { (from, to) ->
        Regex("(?<![A-Za-z0-9_.])" + Regex.escape(from) + "(?![A-Za-z0-9_])") to to
      }
    sources.files.sorted().forEach { file ->
      val text = file.readText()
      check("\npackage ee.schimke.flexpress\n" in text) { "$file is in another package" }
      val renamed =
        text
          // Android's lint, for AndroidX's restricted API.
          .replace("import android.annotation.SuppressLint\n", "")
          .replace(Regex("""@SuppressLint\("RestrictedApi"\)\s+"""), "")
          .let { rules.fold(it) { source, (from, to) -> from.replace(source, to) } }
          .replace(
            "\npackage ee.schimke.flexpress\n",
            "\npackage ee.schimke.flexpress.cmp\n\nimport ee.schimke.flexpress.*",
          )
      check("androidx.compose.remote" !in renamed) { "$file still names AndroidX's library" }
      directory
        .resolve(file.name)
        .writeText("// Generated from flexpress-remote's ${file.name}. Do not edit.\n$renamed")
    }
  }
}

val androidxNames =
  listOf(
    "androidx.compose.remote.creation.RemotePath" to
      "ee.schimke.composeai.rccreation.compose.path.RemotePath",
    "androidx.compose.remote.creation.compose" to "ee.schimke.composeai.rccreation.compose",
    "androidx.compose.remote.core.operations.paint.PaintBundle" to
      "ee.schimke.composeai.rccreation.common.PaintBundle",
    "androidx.compose.remote.core.operations.Utils" to
      "ee.schimke.composeai.rccreation.common.Utils",
    "androidx.compose.remote.core.operations.utilities.AnimatedFloatExpression" to
      "ee.schimke.composeai.rccreation.common.AnimatedFloatExpression",
    "androidx.compose.remote.core.operations.ConditionalOperations" to
      "ee.schimke.composeai.rccreation.common.ConditionalOperations",
    "androidx.compose.remote.core.PaintOperation" to
      "ee.schimke.composeai.rccreation.document.MaybeDereferencedId",
    "PaintOperation" to "MaybeDereferencedId",
    // Its paint has fewer setters: see Writer.kt.
    "RemoteImageBitmap(ImageBitmap(1, 1))" to "glyphPixel()",
  )

val generateCmpBinding =
  tasks.register<GenerateCmpBinding>("generateCmpBinding") {
    description = "Writes flexpress-remote's sources against rc-players' creation library."
    sources.from(
      fileTree(rootProject.file("flexpress-remote/src/main/kotlin/ee/schimke/flexpress")) {
        include("*.kt")
        // A check on the others, for flexpress-remote's own tests.
        exclude("RemoteVariableFontTweenText.kt")
      },
    )
    names.set(androidxNames)
    outputDirectory.set(layout.buildDirectory.dir("generated/cmpBinding/kotlin"))
  }

// The parity test's content, which is written against AndroidX's library too.
val generateCmpTestContent =
  tasks.register<GenerateCmpBinding>("generateCmpTestContent") {
    description = "Writes the parity test's content against rc-players' creation library."
    sources.from("src/androidHostTest/kotlin/ee/schimke/flexpress/BindingContent.kt")
    names.set(androidxNames)
    outputDirectory.set(layout.buildDirectory.dir("generated/cmpTestContent/kotlin"))
  }

kotlin {
  explicitApi()
  @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class) abiValidation()

  jvm()

  android {
    namespace = "ee.schimke.flexpress.cmp"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    minSdk = 29
    withHostTest { isIncludeAndroidResources = true }
  }

  sourceSets {
    // The same files for both targets, rather than a common source set: flexpress-core is a JVM
    // library, so there is nothing for other targets to share yet.
    for (target in listOf(jvmMain, androidMain)) {
      target {
        kotlin.srcDir("src/shared/kotlin")
        kotlin.srcDir(generateCmpBinding.flatMap { it.outputDirectory })
        dependencies {
          api(projects.flexpressCore)
          api(libs.rc.creation.compose.ui)
        }
      }
    }
    for (target in listOf(jvmTest, named("androidHostTest"))) {
      target {
        kotlin.srcDir(generateCmpTestContent.flatMap { it.outputDirectory })
        dependencies {
          implementation(project.dependencies.testFixtures(projects.flexpressCore))
          implementation(projects.flexpressMaterialSymbols)
          implementation(libs.testballoon.framework.core)
          implementation(libs.truth)
          implementation(libs.rc.player.protocol)
        }
      }
    }
    named("androidHostTest") {
      dependencies {
        implementation(projects.flexpressRemote)
        implementation(libs.compose.remote.player.core)
        implementation(libs.compose.remote.player.view)
        implementation(libs.junit)
        implementation(libs.robolectric)
        implementation(libs.testballoon.robolectric)
      }
    }
  }
}

// As the root build script has it for the other modules' `testRuntimeOnly`.
dependencies {
  for (test in listOf("jvmTest", "androidHostTest")) {
    "${test}RuntimeOnly"(platform(libs.junit.bom))
    "${test}RuntimeOnly"(libs.junit.platform.launcher)
  }
  "androidHostTestRuntimeOnly"(libs.junit.vintage.engine)
}

tasks
  .withType<Test>()
  .matching { it.name == "testAndroidHostTest" }
  .configureEach { systemProperty("robolectric.graphicsMode", "NATIVE") }

tasks.named("check") { dependsOn("checkKotlinAbi") }

// What the other modules run their unit tests with, and CI with them.
tasks.register("test") { dependsOn("jvmTest", "testAndroidHostTest") }
