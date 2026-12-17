package dev.daybrief.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import dev.daybrief.R

/** A Gemini model from Google AI Studio's live model list that can write the brief. */
data class CloudModel(
    val id: String,              // e.g. "gemini-flash-lite-latest" (without the "models/" prefix)
    val displayName: String,
    val description: String,
    val tier: Tier,
) {
    enum class Tier(@androidx.annotation.StringRes val label: Int) {
        ALIAS(dev.daybrief.R.string.tier_alias),
        STABLE(dev.daybrief.R.string.tier_stable),
        PREVIEW(dev.daybrief.R.string.tier_preview),
    }
}

/** Result of the most recent cloud summary attempt, shown under the model row in settings. */
data class CloudStatus(val ok: Boolean, val message: String, val at: Long, val modelGone: Boolean = false)

/**
 * Optional bring-your-own-key brief summaries through the Google AI Studio (Gemini API) REST endpoints.
 * The key is read from [SecretStore] and sent only in the `x-goog-api-key` header over HTTPS, never in a URL.
 *
 * Google adds and retires models often, so the model is never hard-coded: settings fetch the live list,
 * [isUsableTextModel] keeps the text models that can write a short summary, and the person picks one.
 */
object CloudBrief {
    private const val TAG = "DayBriefCloud"
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta"
    private const val STATUS_PREFS = "cloud_ai_status"

    class ApiException(val code: Int, val status: String?, message: String) : Exception(message)

    // Anything that is not a plain text-in/text-out chat model: embeddings, speech, image/video generation,
    // realtime audio, retrieval QA, robotics/computer-use agents, and other specialised variants.
    private val EXCLUDED = Regex(
        """embedding|embed|tts|speech|audio|native|live|image|imagen|veo|vision|aqa|robotics|computer-use|""" +
            """learnlm|research|search|diffusion|guard|nano-banana|transcribe|customtools""",
        RegexOption.IGNORE_CASE,
    )

    /** True for Gemini text models that support `generateContent` and can return at least a few hundred tokens. */
    fun isUsableTextModel(id: String, methods: List<String>, outputTokenLimit: Int?): Boolean =
        id.startsWith("gemini-") &&                       // Gemma etc. lack system instructions; keep to Gemini
            "generateContent" in methods &&
            !EXCLUDED.containsMatchIn(id) &&
            (outputTokenLimit == null || outputTokenLimit >= 256)

    private fun tierOf(id: String): CloudModel.Tier = when {
        id.endsWith("-latest") -> CloudModel.Tier.ALIAS
        Regex("""preview|exp|experimental|\d{2}-\d{2,4}$""").containsMatchIn(id) -> CloudModel.Tier.PREVIEW
        else -> CloudModel.Tier.STABLE
    }

    /** Newest version first within a tier (gemini-3 > 2.5 > 2.0), lighter/faster variants first within a version. */
    private fun sortKey(m: CloudModel): String {
        val version = Regex("""gemini-(\d+(?:\.\d+)?)""").find(m.id)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val weight = when {
            "flash-lite" in m.id -> 0
            "flash" in m.id -> 1
            "pro" in m.id -> 2
            else -> 3
        }
        return "${m.tier.ordinal}|${String.format(Locale.US, "%06.2f", 999.0 - version)}|$weight|${m.id}"
    }

    /** Live, filtered, sorted list of models this key can use for the brief. */
    suspend fun listModels(apiKey: String): List<CloudModel> = withContext(Dispatchers.IO) {
        val out = mutableListOf<CloudModel>()
        var pageToken: String? = null
        var pages = 0
        do {
            val url = "$BASE/models?pageSize=1000" + (pageToken?.let { "&pageToken=" + java.net.URLEncoder.encode(it, "UTF-8") } ?: "")
            val j = JSONObject(request("GET", url, apiKey, null))
            val arr = j.optJSONArray("models") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val id = m.optString("name").removePrefix("models/")
                val methods = m.optJSONArray("supportedGenerationMethods")
                    ?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                val outLimit = if (m.has("outputTokenLimit")) m.optInt("outputTokenLimit") else null
                if (isUsableTextModel(id, methods, outLimit)) {
                    out += CloudModel(
                        id = id,
                        displayName = m.optString("displayName").ifBlank { id },
                        description = m.optString("description"),
                        tier = tierOf(id),
                    )
                }
            }
            pageToken = j.optString("nextPageToken").takeIf { it.isNotBlank() }
            pages++
        } while (pageToken != null && pages < 5)
        out.distinctBy { it.id }.sortedBy(::sortKey)
    }

    /**
     * Writes the outlook with the chosen cloud model, or null when there is nothing to summarize.
     * Throws [ApiException] / IOException on failure so the caller can record why and fall back.
     */
    suspend fun summarize(
        apiKey: String,
        model: String,
        events: List<Event>,
        summary: SummaryLength,
        showHolidays: Boolean,
        nowMs: Long,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
    ): String? = withContext(Dispatchers.IO) {
        if (summary == SummaryLength.OFF) return@withContext null
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val upcoming = AiBrief.upcomingEvents(events, showHolidays, today, nowMs, zone)
        if (upcoming.isEmpty()) return@withContext null
        val (prompt, maxTokens) = AiBrief.buildPrompt(upcoming, summary, zone, locale) ?: return@withContext null

        // Thinking off keeps it fast and inside the small token cap. Some models reject that (400), and some
        // accept it but still think and spend the whole cap, returning no text: either way, retry once with
        // thinking left on and a roomier cap.
        val first = try {
            generate(apiKey, model, prompt, maxOutputTokens = maxTokens * 2, thinkingOff = true)
        } catch (e: ApiException) {
            if (e.code != 400) throw e
            null
        }
        val raw = first?.takeIf { it.isNotBlank() }
            ?: generate(apiKey, model, prompt, maxOutputTokens = 2048, thinkingOff = false)
        if (raw.isBlank()) throw ApiException(200, "EMPTY", "Model returned no text")
        AiBrief.cleanOutput(raw).also { Log.d(TAG, "Cloud summary ($model): $it") }
            ?: throw ApiException(200, "UNUSABLE", "Model reply didn't fit the widget")
    }

    private fun generate(apiKey: String, model: String, prompt: String, maxOutputTokens: Int, thinkingOff: Boolean): String {
        val config = JSONObject()
            .put("temperature", 0.2)
            .put("candidateCount", 1)
            .put("maxOutputTokens", maxOutputTokens)
        if (thinkingOff) config.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", AiBrief.SYSTEM_RULES))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", config)

        val j = JSONObject(request("POST", "$BASE/models/$model:generateContent", apiKey, body.toString()))
        j.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotBlank() }?.let {
            throw ApiException(200, "BLOCKED", it)
        }
        val parts = j.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            ?: return ""
        return (0 until parts.length())
            .map { parts.getJSONObject(it) }
            .filterNot { it.optBoolean("thought") }               // skip any thought-summary parts
            .joinToString("") { it.optString("text") }
    }

    /**
     * HTTPS call with the key in a header; non-2xx responses become [ApiException] with Google's message.
     * Larger Flash models think for 30-60 s+ even for a one-line outlook, so generation gets a long read
     * timeout (it runs in the background worker); listing models stays short for the settings dialog.
     */
    private fun request(method: String, url: String, apiKey: String, body: String?): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15_000
        c.readTimeout = if (body != null) 150_000 else 20_000
        c.setRequestProperty("User-Agent", "Dayline/0.1 (Android)")
        c.setRequestProperty("x-goog-api-key", apiKey)
        try {
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            if (code in 200..299) return c.inputStream.bufferedReader().use { it.readText() }
            val err = runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
            val e = err?.let { runCatching { JSONObject(it).optJSONObject("error") }.getOrNull() }
            throw ApiException(code, e?.optString("status"), e?.optString("message")?.takeIf { it.isNotBlank() } ?: "HTTP $code")
        } finally {
            c.disconnect()
        }
    }

    /** Short, human message for a failure, as shown in settings, in the language of [res]. */
    fun describe(res: android.content.res.Resources, t: Throwable): Pair<String, Boolean> = when {
        // The list still includes some models that 404 for newer keys ("no longer available to new users").
        t is ApiException && t.code == 404 && t.message?.contains("new users", ignoreCase = true) == true ->
            res.getString(R.string.cloud_err_new_users) to true
        t is ApiException && t.code == 404 -> res.getString(R.string.cloud_err_gone) to true
        // Free-tier keys get 0 quota on Pro and some preview models: the API answers 429 RESOURCE_EXHAUSTED at once.
        t is ApiException && t.code == 429 && t.message?.contains("quota", ignoreCase = true) == true ->
            res.getString(R.string.cloud_err_quota) to false
        t is ApiException && t.code == 400 && t.message?.contains("instruction", ignoreCase = true) == true ->
            res.getString(R.string.cloud_err_instructions) to true
        t is ApiException && (t.code == 503 || t.code == 500) -> res.getString(R.string.cloud_err_busy) to false
        t is java.net.SocketTimeoutException -> res.getString(R.string.cloud_err_timeout) to false
        t is ApiException && t.status == "EMPTY" -> res.getString(R.string.cloud_err_empty) to false
        t is ApiException && t.status == "UNUSABLE" -> res.getString(R.string.cloud_err_unusable) to false
        t is ApiException && t.status == "BLOCKED" -> res.getString(R.string.cloud_err_blocked, t.message.orEmpty()) to false
        t is ApiException && (t.code == 400 && t.message?.contains("API key", ignoreCase = true) == true) ->
            res.getString(R.string.cloud_err_key_invalid) to false
        t is ApiException && (t.code == 401 || t.code == 403) -> res.getString(R.string.cloud_err_key_rejected, t.code) to false
        t is ApiException && t.code == 429 -> res.getString(R.string.cloud_err_rate) to false
        // Anything else is Google's own message, which comes in English.
        t is ApiException -> (t.message ?: res.getString(R.string.cloud_err_code, t.code)).take(90) to false
        else -> res.getString(R.string.cloud_err_network, t.javaClass.simpleName) to false
    }

    fun saveStatus(context: Context, status: CloudStatus) {
        context.getSharedPreferences(STATUS_PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("ok", status.ok)
            .putString("message", status.message)
            .putLong("at", status.at)
            .putBoolean("gone", status.modelGone)
            .apply()
    }

    fun loadStatus(context: Context): CloudStatus? {
        val p = context.getSharedPreferences(STATUS_PREFS, Context.MODE_PRIVATE)
        val at = p.getLong("at", 0L).takeIf { it > 0 } ?: return null
        return CloudStatus(p.getBoolean("ok", false), p.getString("message", "").orEmpty(), at, p.getBoolean("gone", false))
    }

    fun clearStatus(context: Context) {
        context.getSharedPreferences(STATUS_PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
