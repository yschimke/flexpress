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

import android.content.Context
import androidx.compose.remote.core.CoreDocument
import androidx.compose.remote.core.RemoteComposeBuffer
import androidx.compose.remote.core.operations.NamedVariable
import androidx.compose.remote.creation.compose.capture.RemoteDensity
import androidx.compose.remote.creation.compose.capture.captureSingleRemoteDocument
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Writes each of the site's demos ([siteDemos]) to `build/site-demos` as `<name>.rc`, with
 * `<name>.json` describing it, and checks that the document has the values its controls set.
 */
internal class SiteDemosTestContent :
  RobolectricTestSuiteContent({
    for (demo in SiteDemoList.all) {
      test(demo.name) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fonts = SiteFonts(context)
        // Sizes stay in dp, for the page's player to scale to any screen.
        val bytes =
          captureSingleRemoteDocument(context, remoteDensity = RemoteDensity.Host) {
              demo.content(fonts)
            }
            .bytes

        val document = CoreDocument()
        document.initFromBuffer(RemoteComposeBuffer.fromInputStream(bytes.inputStream()))
        val named =
          DocumentStats.flatten(document.operations).filterIsInstance<NamedVariable>().map {
            it.mVarName
          }
        assertThat(named).containsAtLeastElementsIn(demo.controls.map { "USER:${it.name}" })

        val out = File("build/site-demos").apply { mkdirs() }
        File(out, "${demo.name}.rc").writeBytes(bytes)
        File(out, "${demo.name}.json").writeText(describe(demo, bytes.size).toString(2) + "\n")
      }
    }
  })

/** Read while registering tests, so in an object: see `AGENTS.md`. */
private object SiteDemoList {
  val all = siteDemos
}

private fun describe(demo: SiteDemo, bytes: Int): JSONObject =
  JSONObject()
    .put("name", demo.name)
    .put("description", demo.description)
    .put("width", demo.width)
    .put("height", demo.height)
    .put("bytes", bytes)
    .put("moves", demo.moves)
    .put("controls", JSONArray(demo.controls.map(::describe)))

private fun describe(control: SiteControl): JSONObject {
  val json = JSONObject().put("name", control.name).put("label", control.label)
  return when (control) {
    is SiteControl.Range ->
      json
        .put("min", number(control.min))
        .put("max", number(control.max))
        .put("value", number(control.value))
        .put("step", number(control.step))
    is SiteControl.Text ->
      json
        .put("characters", control.characters)
        .put("maxLength", control.maxLength)
        .put("value", control.value)
  }
}

/** As written in the source: 10.15, not 10.149999618530273. */
private fun number(value: Float): Any = value.toString().toBigDecimal().stripTrailingZeros()
