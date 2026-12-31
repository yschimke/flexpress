/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ee.schimke.flexpress.materialsymbols

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.flexpress.Symbol
import ee.schimke.flexpress.codegen.SymbolNamesCodegen
import ee.schimke.flexpress.materialSymbols
import java.io.File

val MaterialSymbolsTest by testSuite {
  test("the source is what names.txt generates") {
    val update = System.getenv("CODEGEN_WRITE") == "1"
    val upToDate =
      SymbolNamesCodegen.write(
        File("src/main/kotlin"),
        "ee.schimke.flexpress.materialsymbols",
        "MaterialSymbols",
        File("names.txt").readLines().filter { it.isNotBlank() },
        "Material Symbols 2.978",
        fileHeader = File("license-header.txt").readText(),
        update = update,
      )
    assertWithMessage("stale: run this test with CODEGEN_WRITE=1").that(upToDate || update).isTrue()
  }

  test("a constant is the icon the font names") {
    assertThat(MaterialSymbols.AddCircle).isEqualTo(Symbol("add_circle"))
    assertThat(MaterialSymbols._3dRotation).isEqualTo(Symbol("3d_rotation"))
    assertThat(materialSymbols.parts(MaterialSymbols.Schedule)).hasSize(3)
  }
}
