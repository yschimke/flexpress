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

package ee.schimke.flexpress.codegen

import com.google.common.truth.Truth.assertThat
import de.infix.testBalloon.framework.core.testSuite

val SymbolNamesCodegenTest by testSuite {
  for ((name, property) in
    listOf("home" to "Home", "add_circle" to "AddCircle", "3d_rotation" to "_3dRotation")) {
    test("$name is $property") {
      assertThat(SymbolNamesCodegen.propertyName(name)).isEqualTo(property)
    }
  }

  test("only the icons given are generated, in order and once each") {
    val source =
      SymbolNamesCodegen.generate("a.b", "AppIcons", listOf("home", "add", "home"), "a subset")
    assertThat(Regex("Symbol\\(\"(\\w+)\"\\)").findAll(source).map { it.groupValues[1] }.toList())
      .containsExactly("add", "home")
      .inOrder()
  }

  test("a name that is not an icon's is refused") {
    val refused = runCatching { SymbolNamesCodegen.propertyName("home\"") }
    assertThat(refused.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
  }

  test("two icons that would share a property are refused") {
    val refused = runCatching {
      SymbolNamesCodegen.generate("a.b", "AppIcons", listOf("add_1", "add1"), "a subset")
    }
    assertThat(refused.exceptionOrNull()).isInstanceOf(IllegalArgumentException::class.java)
  }
}
