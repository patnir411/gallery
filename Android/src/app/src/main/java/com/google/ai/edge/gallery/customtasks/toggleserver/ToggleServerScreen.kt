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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel

/**
 * The main screen for the Toggle Server custom task.
 *
 * This composable is rendered inside the framework's pre-configured Scaffold (with app bar, model
 * selector, etc.). It only provides the content area: server start/stop controls and usage
 * instructions.
 */
@Composable
fun ToggleServerScreen(
  modelManagerViewModel: ModelManagerViewModel,
  viewModel: ToggleServerViewModel = hiltViewModel(),
) {
  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val model = modelManagerUiState.selectedModel
  val uiState by viewModel.uiState.collectAsState()

  if (modelManagerUiState.isModelInitialized(model = model)) {
    Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text =
          "Start a local HTTP server to interact with this model from your computer via curl " +
            "over USB.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(8.dp))

      Button(
        onClick = { viewModel.toggleServer(model) },
        colors =
          if (uiState.isServerRunning) {
            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
          } else {
            ButtonDefaults.buttonColors()
          },
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(if (uiState.isServerRunning) "Stop Server" else "Start Server")
      }

      if (uiState.isServerRunning) {
        Text(
          text = "Server running on port ${InAppServer.PORT}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text =
            "Forward port with:\n  adb -d forward tcp:${InAppServer.PORT} tcp:${InAppServer.PORT}" +
              "\n\nSend requests:\n  curl -X POST -F \"prompt=Hello\" http://localhost:${InAppServer.PORT}" +
              "\n\nWith image:\n  curl -X POST -F \"prompt=Describe this\" " +
              "-F \"image=@photo.jpg\" http://localhost:${InAppServer.PORT}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  } else {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
      CircularProgressIndicator(
        modifier = Modifier.size(24.dp),
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
        strokeWidth = 3.dp,
      )
    }
  }
}
