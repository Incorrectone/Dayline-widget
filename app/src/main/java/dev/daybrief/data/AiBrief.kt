package dev.daybrief.data

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class NanoAvailability {
    AVAILABLE,
    DOWNLOADABLE,
    DOWNLOADING,
    UNAVAILABLE,
}

/**
 * On-device brief summarizer powered by Gemini Nano via the ML Kit GenAI Prompt API.
 * Fails silently to null so the widget always falls back to the deterministic calendar outlook.
 */
object AiBrief {
    private const val TAG = "DayBriefAI"

    internal const val SYSTEM_RULES =
        "Write an ultra-brief phone widget outlook summarizing upcoming calendar events.\n" +
            "Rules:\n" +
            "- Output ONLY the summary text. No intro, quotes, bullets, or markdown.\n" +
            "- Collapse multi-day series into compact ranges like \"18-23 Dec\".\n" +
            "- Prioritize work, travel, deadlines, personal events, and personal birthdays over public holidays.\n" +
            "- Only mention public holidays if there are few personal events."

    suspend fun checkStatus(): NanoAvailability = withContext(Dispatchers.IO) {
        val client = Generation.getClient()
        try {
            when (client.checkStatus()) {
                FeatureStatus.AVAILABLE -> NanoAvailability.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> NanoAvailability.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> NanoAvailability.DOWNLOADING
                else -> NanoAvailability.UNAVAILABLE
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Gemini Nano status check failed: ${t.message}")
            NanoAvailability.UNAVAILABLE
        } finally {
            runCatching { client.close() }
        }
    }

    fun download(): Flow<DownloadStatus> = flow {
        val client = Generation.getClient()
        try {
            emitAll(client.download())
        } finally {
            runCatching { client.close() }
        }
    }

    /** Which engine/model/language produced a summary: part of the cache key, so switching any regenerates. */
    fun engineTag(st: Settings): String {
        val engine = if (st.aiEngine == AiEngine.ON_DEVICE) st.aiEngine.name else "${st.aiEngine.name}:${st.cloudModel}"
        return engine + ":" + Lang.aiLocale(st).toLanguageTag()
    }

    /** Stable fingerprint of the inputs to avoid redundant AI inferences across widget redraws. */
    fun inputKey(
        events: List<Event>,
        summary: SummaryLength,
        showHolidays: Boolean,
        nowMs: Long,
        zone: ZoneId,
        engineTag: String,
    ): String {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val upcoming = upcomingEvents(events, showHolidays, today, nowMs, zone)
        return buildString {
            append(today).append('|').append(summary.name).append('|').append(showHolidays).append('|').append(engineTag)
            upcoming.forEach { e ->
                append('|').append(e.id).append(':').append(e.begin).append(':').append(e.title.hashCode())
            }
        }.hashCode().toString()
    }

    suspend fun summarize(
        events: List<Event>,
        summary: SummaryLength,
        showHolidays: Boolean,
        nowMs: Long,
        zone: ZoneId,
        locale: Locale = Locale.getDefault(),
    ): String? = withContext(Dispatchers.IO) {
        if (summary == SummaryLength.OFF) return@withContext null
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val upcoming = upcomingEvents(events, showHolidays, today, nowMs, zone)
        if (upcoming.isEmpty()) return@withContext null

        val client = Generation.getClient()
        try {
            val status = client.checkStatus()
            if (status != FeatureStatus.AVAILABLE) {
                Log.d(TAG, "Gemini Nano not ready (status=$status); using fallback outlook")
                return@withContext null
            }

            val (prompt, maxTokens) = buildPrompt(upcoming, summary, zone, locale) ?: return@withContext null

            val request = generateContentRequest(
                systemInstruction = SystemInstruction(SYSTEM_RULES),
                text = TextPart(prompt),
            ) {
                temperature = 0.2f
                topK = 20
                candidateCount = 1
                maxOutputTokens = maxTokens
            }

            val response = client.generateContent(request)
            val raw = response.candidates.firstOrNull()?.text.orEmpty()
            val cleaned = cleanOutput(raw)
            Log.d(TAG, "Gemini Nano summary: $cleaned")
            cleaned
        } catch (t: Throwable) {
            Log.w(TAG, "Gemini Nano inference failed: ${t.message}")
            null
        } finally {
            runCatching { client.close() }
        }
    }

    /** Few-shot prompt + output-token cap shared by Gemini Nano and the cloud (AI Studio) path. */
    internal fun buildPrompt(
        upcoming: List<Event>,
        summary: SummaryLength,
        zone: ZoneId,
        locale: Locale,
    ): Pair<String, Int>? {
        // Dates in the prompt stay in English like the examples; the output language is set by the instruction.
        val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        val lines = upcoming.joinToString("\n") { e ->
            val start = Brief.dayOf(e, zone)
            val tag = when {
                e.isHoliday -> " (holiday)"
                e.isBirthdayCalendar -> " (birthday)"
                else -> ""
            }
            "${dayFmt.format(start)}: ${e.title}$tag"
        }

        val (constraint, maxTokens) = when (summary) {
            SummaryLength.ONE -> "1 short phrase, under 10 words." to 36
            SummaryLength.COMPACT -> "1 concise sentence, up to 3 key items, under 22 words." to 72
            SummaryLength.FULL -> "1 to 2 concise sentences, up to 6 key items, under 38 words." to 120
            SummaryLength.OFF -> return null
        }

        val prompt = buildString {
            appendLine("Example 1:")
            appendLine("<events>")
            appendLine("18 Dec: Introduction to Azure Databricks Training - Day 1")
            appendLine("19 Dec: Introduction to Azure Databricks Training - Day 2")
            appendLine("23 Dec: Introduction to Azure Databricks Training - Day 6")
            appendLine("23 Dec: Regional Holiday (holiday)")
            appendLine("24 Dec: Alex Wedding")
            appendLine("25 Dec: Alex Wedding")
            appendLine("5 Jan: COMSNET Talk Bengaluru")
            appendLine("</events>")
            appendLine("Output: Databricks 18-23 Dec, Alex wedding 24-25 Dec, COMSNET talk 5 Jan in Bengaluru.")
            appendLine()
            appendLine("Example 2:")
            appendLine("<events>")
            appendLine("20 Dec: Dentist")
            appendLine("21 Dec: Flight AI 101 to Mumbai")
            appendLine("25 Dec: Christmas Day (holiday)")
            appendLine("</events>")
            appendLine("Output: Dentist 20 Dec, Mumbai flight 21 Dec.")
            appendLine()
            appendLine("Constraint: $constraint")
            if (locale.language != "en") {
                // Event titles are the person's own words: only the connecting words change language.
                val language = locale.getDisplayLanguage(Locale.ENGLISH)
                appendLine(
                    "Language: write the output in $language, including dates and month names. " +
                        "Keep every event title exactly as written; do not translate it.",
                )
            }
            appendLine("<events>")
            appendLine(lines)
            appendLine("</events>")
            append("Output:")
        }
        // Most languages need more tokens than English for the same sentence.
        return prompt to (if (locale.language != "en") maxTokens * 3 / 2 else maxTokens)
    }

    internal fun upcomingEvents(
        events: List<Event>,
        showHolidays: Boolean,
        today: LocalDate,
        nowMs: Long,
        zone: ZoneId,
    ): List<Event> =
        events
            .filter { e ->
                val live = if (e.allDay) !Brief.dayOf(e, zone).isBefore(today) else e.end > nowMs
                live && Brief.dayOf(e, zone) > today && (showHolidays || !e.isHoliday)
            }
            .take(25)

    internal fun cleanOutput(raw: String): String? {
        val text = raw
            .replace(Regex("""^\s*(?:output|summary)\s*:\s*""", RegexOption.IGNORE_CASE), "")
            .replace("\r\n", " ")
            .replace('\n', ' ')
            .replace(Regex("""\s+"""), " ")
            .replace("**", "")
            .trim()
            .trim('"', '\'')
        return text.takeIf { it.length in 4..260 }
    }
}
