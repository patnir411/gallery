/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.ai.edge.gallery.customtasks.toggleserver

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.runtime.Composable
import com.google.ai.edge.gallery.customtasks.common.CustomTask
import com.google.ai.edge.gallery.customtasks.common.CustomTaskData
import com.google.ai.edge.gallery.data.BuiltInTaskId
import com.google.ai.edge.gallery.data.Category
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.data.Task
import com.google.ai.edge.gallery.ui.llmchat.LlmChatModelHelper
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope

/**
 * A custom task that runs a local HTTP server on the device for on-device inference over USB.
 *
 * After selecting and initializing a model, the user can start the server from the task screen. The
 * server accepts multipart/form-data POST requests with `prompt` and optional `image` fields,
 * allowing interaction via curl after ADB port forwarding.
 */
class ToggleServerTask @Inject constructor() : CustomTask {
  override val task =
    Task(
      id = BuiltInTaskId.TOGGLE_SERVER,
      label = "Toggle Server",
      category = Category.LLM,
      icon = Icons.Outlined.Dns,
      models = mutableListOf(),
      description =
        "Run a local HTTP server for on-device inference over USB. " +
          "Forward port 8080 via ADB, then interact with models using curl.",
    )

  override fun initializeModelFn(
    context: Context,
    coroutineScope: CoroutineScope,
    model: Model,
    onDone: (String) -> Unit,
  ) {
    LlmChatModelHelper.initialize(
      context = context,
      model = model,
      supportImage = true,
      supportAudio = false,
      onDone = onDone,
    )
  }

  override fun cleanUpModelFn(
    context: Context,
    coroutineScope: CoroutineScope,
    model: Model,
    onDone: () -> Unit,
  ) {
    LlmChatModelHelper.cleanUp(model = model, onDone = onDone)
  }

  @Composable
  override fun MainScreen(data: Any) {
    val myData = data as CustomTaskData
    ToggleServerScreen(modelManagerViewModel = myData.modelManagerViewModel)
  }
}
