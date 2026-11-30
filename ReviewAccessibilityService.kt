package com.example.fsreview

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class ReviewAccessibilityService : AccessibilityService() {
    private val client = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS).build()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var busy = false
    private var lastAttempt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val p = getSharedPreferences("agent", MODE_PRIVATE)
        if (!p.getBoolean("running", false) || busy || System.currentTimeMillis()-lastAttempt < 5000) return
        val root = rootInActiveWindow ?: return
        val screenText = readTree(root).lowercase()
        if (!screenText.contains("match") || !screenText.contains("edit")) return
        if (p.getInt("processed", 0) >= AgentConfig.MAX_ITEMS) { stop("20-item batch limit reached."); return }
        lastAttempt = System.currentTimeMillis()
        busy = true
        capture()
    }

    private fun readTree(n: AccessibilityNodeInfo): String {
        val s = StringBuilder()
        n.text?.let { s.append(it).append(' ') }
        n.contentDescription?.let { s.append(it).append(' ') }
        for (i in 0 until n.childCount) n.getChild(i)?.let { s.append(readTree(it)) }
        return s.toString()
    }

    private fun capture() {
        if (Build.VERSION.SDK_INT < 30) { stop("Android 11+ required."); busy=false; return }
        takeScreenshot(Display.DEFAULT_DISPLAY, main.asExecutor(), object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                try {
                    val buffer = result.hardwareBuffer
                    val bitmap = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB))
                    buffer.close()
                    if (bitmap == null) throw IllegalStateException("Screenshot unavailable")
                    val out = ByteArrayOutputStream()
                    bitmap.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.JPEG, 88, out)
                    bitmap.recycle()
                    send(out.toByteArray())
                } catch (e: Exception) { stop("Screenshot error: ${e.message}"); busy=false }
            }
            override fun onFailure(errorCode: Int) { stop("Screenshot failed: $errorCode"); busy=false }
        })
    }

    private fun send(bytes: ByteArray) {
        Thread {
            try {
                val payload = JSONObject().put("image_base64", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
                val req = Request.Builder().url(AgentConfig.BACKEND_URL)
                    .header("Authorization", "Bearer ${AgentConfig.AGENT_TOKEN}")
                    .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("Backend HTTP ${res.code}")
                    val d = JSONObject(res.body?.string() ?: error("Empty response"))
                    main.post { act(d) }
                }
            } catch (e: Exception) { main.post { stop("Analysis failed: ${e.message}"); busy=false } }
        }.start()
    }

    private fun act(d: JSONObject) {
        val action = d.optString("action", "stop")
        val confidence = d.optDouble("confidence", 0.0)
        if (action == "stop" || confidence < if (action == "not_a_person") 0.97 else 0.94) {
            stop("Paused: " + d.optString("reason", "Uncertain handwriting.")); busy=false; return
        }
        when (action) {
            "match" -> if (!clickLabel("Match")) { stop("Match button not found."); busy=false; return }
            "not_a_person" -> {
                // In the supplied screenshots, "Not a person" appears inside the Flag sheet.
                if (!clickAny(listOf("Flag", "Flag as"))) {
                    stop("Could not open the Flag menu."); busy=false; return
                }
                main.postDelayed({
                    if (!clickLabel("Not a person")) stop("Not a person option not found in Flag menu.")
                    else increment()
                    busy = false
                }, 650)
                return
            }
            "edit" -> {
                val name = d.optString("corrected_name", "").trim()
                if (name.isEmpty() || !clickLabel("Edit")) { stop("Could not safely open Edit."); busy=false; return }
                main.postDelayed({
                    val field = findEditable(rootInActiveWindow)
                    if (field == null) { stop("Edit field not accessible."); busy=false; return@postDelayed }
                    field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
                        android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, name) })
                    main.postDelayed({
                        if (!clickAny(listOf("Save","Done","Submit","Confirm"))) stop("Could not verify edit confirmation.")
                        else increment()
                        busy=false
                    }, 700)
                }, 700)
                return
            }
            else -> { stop("Unsupported action."); busy=false; return }
        }
        increment()
        busy=false
    }

    private fun findEditable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isEditable) return n
        for (i in 0 until n.childCount) findEditable(n.getChild(i))?.let { return it }
        return null
    }

    private fun clickLabel(label: String) = clickAny(listOf(label))
    private fun clickAny(labels: List<String>): Boolean {
        val root = rootInActiveWindow ?: return false
        for (label in labels) for (node in root.findAccessibilityNodeInfosByText(label)) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                current = current.parent
            }
        }
        return false
    }

    private fun increment() {
        val p = getSharedPreferences("agent", MODE_PRIVATE)
        val n = p.getInt("processed", 0) + 1
        p.edit().putInt("processed", n).apply()
        if (n >= AgentConfig.MAX_ITEMS) stop("Completed 20 decisions.")
    }
    private fun stop(msg: String) {
        getSharedPreferences("agent", MODE_PRIVATE).edit().putBoolean("running", false).putString("last_status", msg).apply()
        android.util.Log.i("FSReviewAgent", msg)
    }
    override fun onInterrupt() { stop("Accessibility interrupted.") }
}
