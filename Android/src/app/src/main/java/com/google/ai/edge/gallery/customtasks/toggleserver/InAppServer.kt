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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.ui.llmchat.LlmChatModelHelper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.util.concurrent.CountDownLatch
import org.apache.commons.fileupload.FileUpload
import org.apache.commons.fileupload.RequestContext
import org.apache.commons.fileupload.disk.DiskFileItemFactory

/**
 * A lightweight HTTP server that exposes on-device LLM inference over a local port.
 *
 * Designed for use with USB tethering and ADB port forwarding:
 * ```
 * adb -d forward tcp:8080 tcp:8080
 * curl -X POST -F "prompt=Hello" http://localhost:8080
 * curl -X POST -F "prompt=Describe this" -F "image=@photo.jpg" http://localhost:8080
 * ```
 *
 * The server expects the model to be already initialized (via the CustomTask framework's
 * `initializeModelFn`). It uses the model's existing instance for inference.
 */
class InAppServer {

  private var serverSocket: ServerSocket? = null
  private var serverThread: Thread? = null

  @Volatile var isRunning: Boolean = false
    private set

  /** Starts the server with an already-initialized model. Listens on [PORT]. */
  fun start(model: Model) {
    if (isRunning) return

    serverThread =
      Thread {
        try {
          serverSocket = ServerSocket(PORT)
          isRunning = true
          Log.i(TAG, "Server started on port $PORT")

          while (isRunning) {
            try {
              val clientSocket = serverSocket!!.accept()
              handleClient(clientSocket, model)
            } catch (e: SocketException) {
              if (isRunning) {
                Log.e(TAG, "Error accepting connection", e)
              }
            }
          }
        } catch (e: IOException) {
          Log.e(TAG, "Error starting server", e)
          isRunning = false
        }
      }
    serverThread!!.start()
  }

  /** Stops the server. Does not clean up the model (handled by the CustomTask framework). */
  fun stop() {
    if (!isRunning) return
    isRunning = false
    try {
      serverSocket?.takeIf { !it.isClosed }?.close()
      serverThread?.interrupt()
      serverThread = null
      Log.i(TAG, "Server stopped")
    } catch (e: IOException) {
      Log.e(TAG, "Error stopping server", e)
    }
  }

  private fun handleClient(clientSocket: Socket, model: Model) {
    try {
      val inputStream = clientSocket.inputStream
      val writer = PrintWriter(clientSocket.outputStream, true)

      val requestLine = readLine(inputStream)
      if (requestLine.isBlank()) {
        clientSocket.close()
        return
      }

      val method = requestLine.split(" ")[0]

      var contentType = ""
      var contentLength = 0
      var headerLine = readLine(inputStream)
      while (headerLine.isNotEmpty()) {
        if (headerLine.startsWith("Content-Type:", ignoreCase = true)) {
          contentType = headerLine.substringAfter(":").trim()
        } else if (headerLine.startsWith("Content-Length:", ignoreCase = true)) {
          contentLength = headerLine.substringAfter(":").trim().toInt()
        }
        headerLine = readLine(inputStream)
      }

      var prompt = ""
      var imageData: ByteArray? = null

      if (method == "POST" && contentLength > 0) {
        val bodyBytes = ByteArray(contentLength)
        var bytesRead = 0
        while (bytesRead < contentLength) {
          val read = inputStream.read(bodyBytes, bytesRead, contentLength - bytesRead)
          if (read == -1) break
          bytesRead += read
        }

        if (contentType.startsWith("multipart/form-data", ignoreCase = true)) {
          val requestContext =
            MultipartRequestContext(
              inputStream = ByteArrayInputStream(bodyBytes),
              contentType = contentType,
              contentLength = contentLength,
            )
          val upload = FileUpload(DiskFileItemFactory())
          val items = upload.parseRequest(requestContext)
          for (item in items) {
            if (item.isFormField && item.fieldName == "prompt") {
              prompt = item.string
            } else if (!item.isFormField && item.fieldName == "image") {
              imageData = item.get()
            }
          }
        } else {
          prompt = String(bodyBytes)
        }
      } else if (method == "GET") {
        val queryParams = getQueryParams(requestLine)
        prompt = queryParams["prompt"] ?: ""
      }

      if (prompt.isBlank() && imageData == null) {
        sendResponse(writer, clientSocket, 400, "No prompt or image provided.")
        return
      }

      if (model.instance == null) {
        sendResponse(writer, clientSocket, 503, "Model not initialized.")
        return
      }

      writer.println("HTTP/1.1 200 OK")
      writer.println("Content-Type: text/plain")
      writer.println("Connection: close")
      writer.println()
      writer.flush()

      val latch = CountDownLatch(1)
      LlmChatModelHelper.resetConversation(
        model = model,
        supportImage = true,
        supportAudio = false,
      )

      val images: List<Bitmap> =
        imageData?.let {
          val bitmap = BitmapFactory.decodeByteArray(it, 0, it.size)
          if (bitmap != null) listOf(bitmap) else emptyList()
        } ?: emptyList()

      LlmChatModelHelper.runInference(
        model = model,
        input = prompt,
        images = images,
        resultListener = { partialResult, done ->
          writer.print(partialResult)
          writer.flush()
          if (done) {
            clientSocket.close()
            latch.countDown()
          }
        },
        cleanUpListener = {
          if (!clientSocket.isClosed) {
            writer.flush()
            clientSocket.close()
          }
          latch.countDown()
        },
        onError = { message ->
          Log.e(TAG, "Inference error: $message")
          if (!clientSocket.isClosed) {
            writer.flush()
            clientSocket.close()
          }
          latch.countDown()
        },
      )
      latch.await()
    } catch (e: Exception) {
      Log.e(TAG, "Error handling client", e)
    } finally {
      try {
        if (!clientSocket.isClosed) clientSocket.close()
      } catch (e: IOException) {
        Log.e(TAG, "Error closing client socket", e)
      }
    }
  }

  private fun sendResponse(writer: PrintWriter, socket: Socket, code: Int, body: String) {
    val status =
      when (code) {
        400 -> "400 Bad Request"
        503 -> "503 Service Unavailable"
        else -> "$code Error"
      }
    writer.println("HTTP/1.1 $status")
    writer.println("Content-Type: text/plain")
    writer.println()
    writer.println(body)
    writer.flush()
    socket.close()
  }

  private fun readLine(stream: InputStream): String {
    val buffer = ByteArrayOutputStream()
    while (true) {
      val b = stream.read()
      if (b == -1 || b == '\n'.code) break
      buffer.write(b)
    }
    val bytes = buffer.toByteArray()
    if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) {
      return String(bytes, 0, bytes.size - 1, Charsets.ISO_8859_1)
    }
    return String(bytes, Charsets.ISO_8859_1)
  }

  private fun getQueryParams(requestLine: String): Map<String, String> {
    val queryParams = mutableMapOf<String, String>()
    val urlParts = requestLine.split(" ")[1].split("?")
    if (urlParts.size > 1) {
      for (param in urlParts[1].split("&")) {
        val pair = param.split("=")
        if (pair.size > 1) {
          queryParams[URLDecoder.decode(pair[0], "UTF-8")] =
            URLDecoder.decode(pair[1], "UTF-8")
        }
      }
    }
    return queryParams
  }

  companion object {
    private const val TAG = "InAppServer"
    const val PORT = 8080
  }
}

/** Adapter for commons-fileupload to parse multipart requests without servlet dependency. */
private class MultipartRequestContext(
  private val inputStream: InputStream,
  private val contentType: String,
  private val contentLength: Int,
) : RequestContext {
  override fun getCharacterEncoding(): String = "UTF-8"

  override fun getContentType(): String = contentType

  @Deprecated("", replaceWith = ReplaceWith("contentLength"))
  override fun getContentLength(): Int = contentLength

  override fun getInputStream(): InputStream = inputStream
}
