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

import androidx.lifecycle.ViewModel
import com.google.ai.edge.gallery.data.Model
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ToggleServerUiState(val isServerRunning: Boolean = false)

@HiltViewModel
class ToggleServerViewModel @Inject constructor() : ViewModel() {

  private val inAppServer = InAppServer()
  private val _uiState = MutableStateFlow(ToggleServerUiState())
  val uiState = _uiState.asStateFlow()

  fun toggleServer(model: Model) {
    if (inAppServer.isRunning) {
      inAppServer.stop()
    } else {
      inAppServer.start(model)
    }
    _uiState.update { it.copy(isServerRunning = inAppServer.isRunning) }
  }

  override fun onCleared() {
    super.onCleared()
    inAppServer.stop()
  }
}
