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

package ee.schimke.flexpress.compose

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite

// Registered here rather than beside their contents: Robolectric loads a suite's contents again in
// its
// sandbox, and a `testSuite` property in the same file would be registered a second time.

val AnimationTest by testSuite {
  robolectricTestSuite<AnimationTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h200dp-xhdpi"
      },
  )
}

val FrameCostBenchmarkTest by testSuite {
  robolectricTestSuite<FrameCostBenchmarkTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h200dp-xhdpi"
      },
  )
}

val RenderFidelityTest by testSuite {
  robolectricTestSuite<RenderFidelityTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w800dp-h400dp-xhdpi"
      },
  )
}

val VariableFontTextEffectsTest by testSuite {
  robolectricTestSuite<VariableFontTextEffectsTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h1000dp-xhdpi"
      },
  )
}

val VariableFontTextWarpTest by testSuite {
  robolectricTestSuite<VariableFontTextWarpTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h1000dp-xhdpi"
      },
  )
}

val VariableSymbolTest by testSuite {
  robolectricTestSuite<VariableSymbolTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h200dp-xhdpi"
      },
  )
}
