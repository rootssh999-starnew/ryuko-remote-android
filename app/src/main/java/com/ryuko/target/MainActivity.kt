package com.ryuko.target

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val serverUrl = "wss://ryuko-remote-server.onrender.com/"
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var socket: WebSocket? = null
    private lateinit var codeView: TextView
    private lateinit var statusView: TextView
    private lateinit var connectButton: Button
    private var currentCode: String? = null
    private var pendingRequestId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        connectTarget()
    }

    private fun buildUi() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 36, 32, 36)
        }
        val title = TextView(this).apply {
            text = "RYUKO TARGET"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        codeView = TextView(this).apply {
            text = "------"
            textSize = 38f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 16)
        }
        statusView = TextView(this).apply {
            text = "Connecting to secure pairing server…"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 24)
        }
        connectButton = Button(this).apply {
            text = "Reconnect"
            setOnClickListener { connectTarget() }
        }
        val note = TextView(this).apply {
            text = "Keep this screen open. Each HOST request requires your approval. This app only performs pairing; it does not share your screen or control your phone."
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 0)
        }
        layout.addView(title)
        layout.addView(codeView)
        layout.addView(statusView)
        layout.addView(connectButton)
        layout.addView(note)
        setContentView(layout)
    }

    private fun connectTarget() {
        currentCode = null
        runOnUiThread {
            codeView.text = "------"
            statusView.text = "Connecting to secure pairing server…"
            connectButton.isEnabled = false
        }
        socket?.close(1000, "Reconnecting")
        val request = Request.Builder().url(serverUrl).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "target_register").toString())
                runOnUiThread { statusView.text = "Connected. Registering this device…" }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val msg = try { JSONObject(text) } catch (_: Exception) { return }
                when (msg.optString("type")) {
                    "registered" -> {
                        currentCode = msg.optString("code")
                        runOnUiThread {
                            codeView.text = currentCode ?: "------"
                            statusView.text = "Ready. Share this code with the HOST."
                            connectButton.isEnabled = true
                        }
                    }
                    "host_request" -> {
                        val requestId = msg.optString("requestId")
                        pendingRequestId = requestId
                        runOnUiThread { showApproval(requestId) }
                    }
                    "pairing_result" -> {
                        runOnUiThread {
                            statusView.text = "Pairing result: ${msg.optString("result")}"
                        }
                    }
                    "error" -> runOnUiThread {
                        statusView.text = "Server error: ${msg.optString("message")}"
                        connectButton.isEnabled = true
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                runOnUiThread {
                    statusView.text = "Connection failed: ${t.message ?: "unknown error"}"
                    connectButton.isEnabled = true
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                runOnUiThread {
                    statusView.text = "Disconnected ($code): $reason"
                    connectButton.isEnabled = true
                }
            }
        })
    }

    private fun showApproval(requestId: String) {
        AlertDialog.Builder(this)
            .setTitle("HOST pairing request")
            .setMessage("A HOST wants to pair with this TARGET. No screen or device access is granted by pairing. Do you approve?")
            .setCancelable(false)
            .setPositiveButton("Approve") { _, _ -> decide(requestId, true) }
            .setNegativeButton("Decline") { _, _ -> decide(requestId, false) }
            .show()
        statusView.text = "A HOST is requesting permission. Choose Approve or Decline."
    }

    private fun decide(requestId: String, approved: Boolean) {
        val payload = JSONObject()
            .put("type", "target_decision")
            .put("requestId", requestId)
            .put("approved", approved)
        val sent = socket?.send(payload.toString()) ?: false
        statusView.text = if (sent) {
            if (approved) "Pairing approved." else "Pairing declined."
        } else {
            "Could not send your decision. Reconnect and try again."
        }
        pendingRequestId = null
    }

    override fun onDestroy() {
        socket?.close(1000, "TARGET app closed")
        client.dispatcher.executorService.shutdown()
        super.onDestroy()
    }
}
