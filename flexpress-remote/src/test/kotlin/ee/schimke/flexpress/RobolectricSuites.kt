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

package ee.schimke.flexpress

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite

// Registered here rather than beside their contents: Robolectric loads a suite's contents again in
// its
// sandbox, and a `testSuite` property in the same file would be registered a second time.

val ClockDrivenAxesTest by testSuite {
  robolectricTestSuite<ClockDrivenAxesTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h900dp-xhdpi"
      },
  )
}

val DensityTest by testSuite {
  robolectricTestSuite<DensityTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h900dp-xhdpi"
      },
  )
}

val EmbeddedPlayerTest by testSuite {
  robolectricTestSuite<EmbeddedPlayerTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h900dp-xhdpi"
      },
  )
}

val KerningTest by testSuite {
  robolectricTestSuite<KerningTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

val LiveUpdateTest by testSuite {
  robolectricTestSuite<LiveUpdateTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h400dp-xhdpi"
      },
  )
}

val PlayerLoopProbeTest by testSuite {
  robolectricTestSuite<PlayerLoopProbeTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h400dp-mdpi"
      },
  )
}

val RemoteStringTextTest by testSuite {
  robolectricTestSuite<RemoteStringTextTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h400dp-xhdpi"
      },
  )
}

val RemoteTextEffectsTest by testSuite {
  robolectricTestSuite<RemoteTextEffectsTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h1600dp-mdpi"
      },
  )
}

val RenderFidelityTest by testSuite {
  robolectricTestSuite<RenderFidelityTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h400dp-xhdpi"
      },
  )
}

val SharedGlyphsTest by testSuite {
  robolectricTestSuite<SharedGlyphsTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h400dp-xhdpi"
      },
  )
}

val SimplifiedOutlineTest by testSuite {
  robolectricTestSuite<SimplifiedOutlineTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h900dp-xhdpi"
      },
  )
}

val RemoteSymbolTest by testSuite {
  robolectricTestSuite<RemoteSymbolTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h200dp-xhdpi"
      },
  )
}

val RemoteSymbolToggleTest by testSuite {
  robolectricTestSuite<RemoteSymbolToggleTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w400dp-h200dp-xhdpi"
      },
  )
}

val SiteDemosTest by testSuite {
  robolectricTestSuite<SiteDemosTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w700dp-h400dp-xhdpi"
      },
  )
}

val SizzleReelRecorder by testSuite {
  robolectricTestSuite<SizzleReelRecorderContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w227dp-h227dp-xhdpi"
      },
  )
}

val TweenGridTest by testSuite {
  robolectricTestSuite<TweenGridTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "w600dp-h900dp-xhdpi"
      },
  )
}
