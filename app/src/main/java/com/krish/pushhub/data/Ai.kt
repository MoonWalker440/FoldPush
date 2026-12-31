package com.krish.pushhub.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The AI agents a claudecodeui server can run. */
enum class AiProvider(val id: String, val label: String) {
    CLAUDE("claude", "Claude"),
    CODEX("codex", "Codex"),
    CURSOR("cursor", "Cursor"),
    OPENCODE("opencode", "OpenCode"),
}

/** What the user wants the AI to do. */
enum class AiTask(val label: String, val hint: String) {
    ASK("Ask", "Ask anything about the code"),
    EXPLAIN("Explain", "Explain how the project works"),
    REVIEW("Review", "Review the code and list problems"),
    EDIT("Edit code", "Make changes on a new branch"),
    PR("Edit + PR", "Make changes and open a pull request"),
}

data class AiConfig(
    val url: String = "",
    val key: String = "",
    val provider: AiProvider = AiProvider.CLAUDE,
    val task: AiTask = AiTask.ASK,
    val model: String = "",
    val shareGithubToken: Boolean = false,
)

/** Server address and API key, kept encrypted on the device. */
class AiStore(private val context: Context) {
    private val prefs: SharedPreferences? = open()

    fun load(): AiConfig {
        val p = prefs ?: return AiConfig()
        return AiConfig(
            url = p.getString("url", "") ?: "",
            key = p.getString("key", "") ?: "",
            provider = AiProvider.values().firstOrNull { it.name == p.getString("provider", null) } ?: AiProvider.CLAUDE,
            task = AiTask.values().firstOrNull { it.name == p.getString("task", null) } ?: AiTask.ASK,
            model = p.getString("model", "") ?: "",
            shareGithubToken = p.getBoolean("share", false),
        )
    }

    fun save(c: AiConfig) {
        prefs?.edit()
            ?.putString("url", c.url)
            ?.putString("key", c.key)
            ?.putString("provider", c.provider.name)
            ?.putString("task", c.task.name)
            ?.putString("model", c.model)
            ?.putBoolean("share", c.shareGithubToken)
            ?.apply()
    }

    private fun open(): SharedPreferences? {
        repeat(2) { attempt ->
            try {
                val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
                return EncryptedSharedPreferences.create(
                    context, "foldpush_ai", key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            } catch (e: Exception) {
                if (attempt == 0) context.deleteSharedPreferences("foldpush_ai")
            }
        }
        return null
    }
}

sealed interface AiEvent {
    data class Session(val id: String) : AiEvent
    data class Status(val text: String, val projectPath: String = "") : AiEvent
    data class Text(val text: String) : AiEvent
    data class Delta(val text: String) : AiEvent
    data object StreamEnd : AiEvent
    data class Tool(val name: String) : AiEvent
    data class Error(val text: String) : AiEvent
}

class AiRequest(
    val message: String,
    val githubUrl: String?,
    val projectPath: String?,
    val provider: AiProvider,
    val model: String,
    val sessionId: String?,
    val createBranch: Boolean,
    val createPR: Boolean,
    val readOnly: Boolean,
    val githubToken: String?,
)

/** Talks to the Agent API of a claudecodeui server (POST /api/agent, server-sent events). */
class AiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // the stream stays open while the agent works
        .build()

    @Volatile
    private var call: Call? = null

    fun cancel() {
        call?.cancel()
    }

    private fun base(url: String): String = url.trim().trimEnd('/')

    /** Throws when the server can't be reached or the key is wrong. */
    fun ping(url: String, key: String) {
        val req = Request.Builder().url(base(url) + "/api/agent/capabilities").header("x-api-key", key.trim()).build()
        client.newCall(req).execute().use { r ->
            when {
                r.code == 401 -> throw IOException("The API key was refused")
                !r.isSuccessful -> throw IOException("Server answered ${r.code}")
            }
        }
    }

    /** Blocking. Calls [onEvent] for each piece of the run; returns when the run ends. */
    fun run(url: String, key: String, r: AiRequest, onEvent: (AiEvent) -> Unit) {
        val body = JSONObject()
            .put("message", r.message)
            .put("provider", r.provider.id)
            .put("stream", true)
            .put("unattended", true)
        if (!r.githubUrl.isNullOrBlank()) body.put("githubUrl", r.githubUrl)
        if (!r.projectPath.isNullOrBlank()) body.put("projectPath", r.projectPath)
        if (r.model.isNotBlank()) body.put("model", r.model.trim())
        if (!r.sessionId.isNullOrBlank()) body.put("sessionId", r.sessionId)
        if (r.createBranch) body.put("createBranch", true)
        if (r.createPR) body.put("createPR", true)
        if (!r.githubToken.isNullOrBlank()) body.put("githubToken", r.githubToken)
        if (r.readOnly && r.provider == AiProvider.CLAUDE) body.put("permissionMode", "plan")

        val req = Request.Builder()
            .url(base(url) + "/api/agent")
            .header("x-api-key", key.trim())
            .header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val c = client.newCall(req)
        call = c
        try {
            c.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val msg = try {
                        JSONObject(resp.body?.string().orEmpty()).optString("error")
                    } catch (e: Exception) {
                        ""
                    }
                    onEvent(AiEvent.Error(msg.ifBlank { "Server answered ${resp.code}" }))
                    return
                }
                val source = resp.body?.source() ?: return
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data.isEmpty()) continue
                    parse(data)?.let(onEvent)
                    if (data.contains("\"type\":\"done\"")) break
                }
            }
        } finally {
            call = null
        }
    }

    private fun parse(data: String): AiEvent? {
        val o = try {
            JSONObject(data)
        } catch (e: Exception) {
            return null
        }
        if (o.has("type") && !o.has("kind")) {
            return when (o.optString("type")) {
                "session-id" -> AiEvent.Session(o.optString("sessionId"))
                "status" -> AiEvent.Status(o.optString("message"), o.optString("projectPath"))
                "error" -> AiEvent.Error(o.optString("message").ifBlank { o.optString("error") })
                else -> null
            }
        }
        return when (o.optString("kind")) {
            "text" -> if (o.optString("role") == "assistant") AiEvent.Text(o.optString("content")) else null
            "stream_delta" -> AiEvent.Delta(o.optString("content"))
            "stream_end" -> AiEvent.StreamEnd
            "tool_use" -> AiEvent.Tool(o.optString("toolName").ifBlank { "tool" })
            "error" -> AiEvent.Error(o.optString("content").ifBlank { "The agent reported an error" })
            "session_created" -> o.optString("newSessionId").ifBlank { o.optString("sessionId") }.takeIf { it.isNotBlank() }?.let { AiEvent.Session(it) }
            else -> null
        }
    }
}

/** Where cleartext (http) is acceptable: only this phone itself. Everything else needs https. */
fun aiUrlProblem(url: String): String? {
    val u = url.trim().lowercase()
    if (u.isBlank()) return "Enter the server address"
    if (u.startsWith("https://")) return null
    if (u.startsWith("http://localhost") || u.startsWith("http://127.0.0.1") || u.startsWith("http://10.0.2.2")) return null
    return "Use https:// (or http://localhost for a server on this phone)"
}
