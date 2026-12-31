plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.maven.publish)
  alias(libs.plugins.metalava)
  alias(libs.plugins.testballoon)
}

description = "A Symbol for every icon in Material Symbols, by name."

metalava { filename.set("api/current.api") }

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

tasks.test {
  // Whether MaterialSymbolsTest writes the source again or only checks it.
  environment("CODEGEN_WRITE", providers.environmentVariable("CODEGEN_WRITE").getOrElse(""))
}

dependencies {
  api(projects.flexpressCore)

  testImplementation(testFixtures(projects.flexpressCore))
  testImplementation(projects.flexpressCodegen)
  testImplementation(libs.testballoon.framework.core)
  testImplementation(libs.truth)
}
