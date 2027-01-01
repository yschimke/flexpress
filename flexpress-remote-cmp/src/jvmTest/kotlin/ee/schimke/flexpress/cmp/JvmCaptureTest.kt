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

package ee.schimke.flexpress.cmp

import com.google.common.truth.Truth.assertThat
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.composeai.rccreation.compose.capture.RemoteCreationDisplayInfo
import ee.schimke.composeai.rccreation.compose.capture.captureCommonRemoteDocument
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcPathData

/** Every composable makes its document on a plain JVM, with no Android. */
val JvmCaptureTest by testSuite {
  for ((name, content) in bindingContent) {
    // Takes a Compose `Path`, which on the JVM needs Skia's native library, as a desktop app has.
    if (name == "path warp") continue
    test(name) {
      val document =
        captureCommonRemoteDocument(RemoteCreationDisplayInfo(300, 120, 160), content = content)
      val operations = RcDocumentCodec.decode(document).operations
      assertThat(operations.filterIsInstance<RcPathData>()).isNotEmpty()
    }
  }
}
