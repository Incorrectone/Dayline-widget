package dev.daybrief.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Every switch of the settings screen. Defaults follow what the person chose in the prototype. */
data class Settings(
    val background: Background = Background.TRANSPARENT,
    val solidUseTheme: Boolean = true,
    val solidThemeTone: ThemeTone = ThemeTone.SURFACE,
    val solidColor: Int = 0xFF000000.toInt(),
    val glassStyle: GlassStyle = GlassStyle.CLASSIC,
    val glassColor: Int = 0xFF101418.toInt(),
    val glassAmount: Float = 0.55f,
    val refreshHours: Int = 3,
    val showWeather: Boolean = true,
    val showAqi: Boolean = true,
    val showWind: Boolean = true,
    val showUt1: Boolean = true,
    val showDots: Boolean = true,
    val dotUseTheme: Boolean = true,
    val dotColor: Int = 0xFFA9F0D0.toInt(),
    val birthdayStyle: BirthdayStyle = BirthdayStyle.CAKE,
    val birthdayUseTheme: Boolean = true,
    val birthdayColor: Int = 0xFFFFB4C8.toInt(),
    val flightMarkerStyle: FlightMarkerStyle = FlightMarkerStyle.PLANE,
    val flightUseTheme: Boolean = true,
    val flightColor: Int = 0xFF8EC5FC.toInt(),
    val tapDots: Boolean = false,       // small targets are off by default: mistaps are annoying
    val tapRows: Boolean = true,
    val contextCards: Boolean = true,   // a flight soon takes over the right side
    val showNowPlaying: Boolean = true, // Pixel Now Playing ambient song bubble alternating with busy count
    val flightProvider: FlightProvider = FlightProvider.AVIATIONSTACK,
    val aiSummary: Boolean = true,      // on-device Gemini Nano summary when available
    val aiEngine: AiEngine = AiEngine.ON_DEVICE,
    val cloudModel: String = "",        // Google AI Studio model id picked from the live, filtered model list
    val showHolidays: Boolean = true,   // include public/regional holiday calendars in dots and brief
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val summary: SummaryLength = SummaryLength.COMPACT,
    val briefMode: BriefMode = BriefMode.SCROLL,
    val dotsBeside: Boolean = true,      // brief Off: the 30-day grid takes the right side, weather fills the left
    val placeName: String = "Madanpur Khadar",
    val lat: Double = 28.53,
    val lon: Double = 77.30,
)

enum class Background(val label: String) {
    TRANSPARENT("Transparent"),
    BLACK("Solid color"),
    GLASS("Tinted glass"),
}

enum class GlassStyle(val label: String, val description: String) {
    CLASSIC("Classic", "Clean translucent tint — fast and lightweight"),
    LIQUID("Glossy Glass", "Curved glass bevel, corner sheen, and raised elements"),
}

enum class ThemeTone(val label: String, val description: String) {
    SURFACE("Surface", "Neutral wallpaper-tinted card"),
    PRIMARY("Primary", "Accent container from your wallpaper"),
    SECONDARY("Secondary", "Muted secondary accent tone"),
    TERTIARY("Tertiary", "Complementary accent tone"),
}

enum class BirthdayStyle(val label: String, val description: String) {
    CAKE("Cake icon", "Show a small cake on birthday dates"),
    DOT("Simple dot", "Show a regular busy dot on birthday dates"),
}

enum class FlightMarkerStyle(val label: String, val description: String) {
    PLANE("Plane icon", "Show a small plane on flight dates"),
    DOT("Simple dot", "Show a regular busy dot on flight dates"),
}

enum class FlightProvider(val label: String, val hint: String) {
    AVIATIONSTACK("Aviationstack", "aviationstack.com · 100 free req/mo, direct signup"),
    AERODATABOX("AeroDataBox", "via RapidAPI · free monthly tier, date-aware"),
    AIRLABS("AirLabs", "airlabs.co · for existing API keys"),
}

enum class TempUnit(val label: String, val symbol: String) {
    CELSIUS("Celsius", "°C"),
    FAHRENHEIT("Fahrenheit", "°F"),
    KELVIN("Kelvin", "K"),
}

enum class AiEngine(val label: String, val description: String) {
    ON_DEVICE("On-device", "Gemini Nano only · nothing leaves the phone"),
    AUTO("On-device, cloud fallback", "Gemini Nano; your AI Studio model when Nano is unavailable"),
    CLOUD("Google AI Studio", "Your AI Studio model · sends upcoming event titles and dates to Google"),
}

enum class BriefMode(val label: String, val description: String) {
    SCROLL("Scrollable", "Outlook, headline and every upcoming event; scroll for more"),
    SHORT("Short", "Fits without scrolling: outlook, headline and the next events"),
    OFF("Off", "No brief: date, weather and the 30-day dots fill the widget"),
}

enum class SummaryLength(val label: String, val items: Int) {
    OFF("Off", 0),
    ONE("One line", 1),
    COMPACT("Compact", 3),
    FULL("Full", 6),
}

object SettingsStore {
    private object K {
        val background = stringPreferencesKey("background")
        val solidUseTheme = booleanPreferencesKey("solid_use_theme")
        val solidThemeTone = stringPreferencesKey("solid_theme_tone")
        val solidColor = intPreferencesKey("solid_color")
        val glassStyle = stringPreferencesKey("glass_style")
        val glassColor = intPreferencesKey("glass_color")
        val glassAmount = floatPreferencesKey("glass_amount")
        val refreshHours = intPreferencesKey("refresh_hours")
        val showWeather = booleanPreferencesKey("show_weather")
        val showAqi = booleanPreferencesKey("show_aqi")
        val showWind = booleanPreferencesKey("show_wind")
        val showUt1 = booleanPreferencesKey("show_ut1")
        val showDots = booleanPreferencesKey("show_dots")
        val dotUseTheme = booleanPreferencesKey("dot_use_theme")
        val dotColor = intPreferencesKey("dot_color")
        val birthdayStyle = stringPreferencesKey("birthday_style")
        val birthdayUseTheme = booleanPreferencesKey("birthday_use_theme")
        val birthdayColor = intPreferencesKey("birthday_color")
        val flightMarkerStyle = stringPreferencesKey("flight_marker_style")
        val flightUseTheme = booleanPreferencesKey("flight_use_theme")
        val flightColor = intPreferencesKey("flight_color")
        val tapDots = booleanPreferencesKey("tap_dots")
        val tapRows = booleanPreferencesKey("tap_rows")
        val contextCards = booleanPreferencesKey("context_cards")
        val showNowPlaying = booleanPreferencesKey("show_now_playing")
        val flightProvider = stringPreferencesKey("flight_provider")
        val aiSummary = booleanPreferencesKey("ai_summary")
        val aiEngine = stringPreferencesKey("ai_engine")
        val cloudModel = stringPreferencesKey("cloud_model")
        val showHolidays = booleanPreferencesKey("show_holidays")
        val fahrenheit = booleanPreferencesKey("fahrenheit")
        val tempUnit = stringPreferencesKey("temp_unit")
        val summary = stringPreferencesKey("summary")
        val briefMode = stringPreferencesKey("brief_mode")
        val dotsBeside = booleanPreferencesKey("dots_beside")
        val placeName = stringPreferencesKey("place_name")
        val lat = doublePreferencesKey("lat")
        val lon = doublePreferencesKey("lon")
    }

    private fun from(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            background = runCatching { Background.valueOf(p[K.background] ?: "") }.getOrDefault(d.background),
            solidUseTheme = p[K.solidUseTheme] ?: d.solidUseTheme,
            solidThemeTone = runCatching { ThemeTone.valueOf(p[K.solidThemeTone] ?: "") }.getOrDefault(d.solidThemeTone),
            solidColor = p[K.solidColor] ?: d.solidColor,
            glassStyle = runCatching { GlassStyle.valueOf(p[K.glassStyle] ?: "") }.getOrDefault(d.glassStyle),
            glassColor = p[K.glassColor] ?: d.glassColor,
            glassAmount = (p[K.glassAmount] ?: d.glassAmount).coerceIn(0.15f, 0.90f),
            refreshHours = p[K.refreshHours] ?: d.refreshHours,
            showWeather = p[K.showWeather] ?: d.showWeather,
            showAqi = p[K.showAqi] ?: d.showAqi,
            showWind = p[K.showWind] ?: d.showWind,
            showUt1 = p[K.showUt1] ?: d.showUt1,
            showDots = p[K.showDots] ?: d.showDots,
            dotUseTheme = p[K.dotUseTheme] ?: d.dotUseTheme,
            dotColor = p[K.dotColor] ?: d.dotColor,
            birthdayStyle = runCatching { BirthdayStyle.valueOf(p[K.birthdayStyle] ?: "") }.getOrDefault(d.birthdayStyle),
            birthdayUseTheme = p[K.birthdayUseTheme] ?: d.birthdayUseTheme,
            birthdayColor = p[K.birthdayColor] ?: d.birthdayColor,
            flightMarkerStyle = runCatching { FlightMarkerStyle.valueOf(p[K.flightMarkerStyle] ?: "") }.getOrDefault(d.flightMarkerStyle),
            flightUseTheme = p[K.flightUseTheme] ?: d.flightUseTheme,
            flightColor = p[K.flightColor] ?: d.flightColor,
            tapDots = p[K.tapDots] ?: d.tapDots,
            tapRows = p[K.tapRows] ?: d.tapRows,
            contextCards = p[K.contextCards] ?: d.contextCards,
            showNowPlaying = p[K.showNowPlaying] ?: d.showNowPlaying,
            flightProvider = runCatching { FlightProvider.valueOf(p[K.flightProvider] ?: "") }.getOrDefault(d.flightProvider),
            aiSummary = p[K.aiSummary] ?: d.aiSummary,
            aiEngine = runCatching { AiEngine.valueOf(p[K.aiEngine] ?: "") }.getOrDefault(d.aiEngine),
            cloudModel = p[K.cloudModel] ?: d.cloudModel,
            showHolidays = p[K.showHolidays] ?: d.showHolidays,
            tempUnit = p[K.tempUnit]?.let { runCatching { TempUnit.valueOf(it) }.getOrNull() }
                ?: if (p[K.fahrenheit] == true) TempUnit.FAHRENHEIT else d.tempUnit,
            summary = runCatching { SummaryLength.valueOf(p[K.summary] ?: "") }.getOrDefault(d.summary),
            briefMode = runCatching { BriefMode.valueOf(p[K.briefMode] ?: "") }.getOrDefault(d.briefMode),
            dotsBeside = p[K.dotsBeside] ?: d.dotsBeside,
            placeName = p[K.placeName] ?: d.placeName,
            lat = p[K.lat] ?: d.lat,
            lon = p[K.lon] ?: d.lon,
        )
    }

    fun flow(context: Context): Flow<Settings> = context.dataStore.data.map(::from)

    suspend fun read(context: Context): Settings = flow(context).first()

    suspend fun update(context: Context, change: (Settings) -> Settings): Settings {
        var result = Settings()
        context.dataStore.edit { p ->
            val n = change(from(p))
            p[K.background] = n.background.name
            p[K.solidUseTheme] = n.solidUseTheme
            p[K.solidThemeTone] = n.solidThemeTone.name
            p[K.solidColor] = n.solidColor
            p[K.glassStyle] = n.glassStyle.name
            p[K.glassColor] = n.glassColor
            p[K.glassAmount] = n.glassAmount.coerceIn(0.15f, 0.90f)
            p[K.refreshHours] = n.refreshHours
            p[K.showWeather] = n.showWeather
            p[K.showAqi] = n.showAqi
            p[K.showWind] = n.showWind
            p[K.showUt1] = n.showUt1
            p[K.showDots] = n.showDots
            p[K.dotUseTheme] = n.dotUseTheme
            p[K.dotColor] = n.dotColor
            p[K.birthdayStyle] = n.birthdayStyle.name
            p[K.birthdayUseTheme] = n.birthdayUseTheme
            p[K.birthdayColor] = n.birthdayColor
            p[K.flightMarkerStyle] = n.flightMarkerStyle.name
            p[K.flightUseTheme] = n.flightUseTheme
            p[K.flightColor] = n.flightColor
            p[K.tapDots] = n.tapDots
            p[K.tapRows] = n.tapRows
            p[K.contextCards] = n.contextCards
            p[K.showNowPlaying] = n.showNowPlaying
            p[K.flightProvider] = n.flightProvider.name
            p[K.aiSummary] = n.aiSummary
            p[K.aiEngine] = n.aiEngine.name
            p[K.cloudModel] = n.cloudModel
            p[K.showHolidays] = n.showHolidays
            p[K.tempUnit] = n.tempUnit.name
            p[K.summary] = n.summary.name
            p[K.briefMode] = n.briefMode.name
            p[K.dotsBeside] = n.dotsBeside
            p[K.placeName] = n.placeName
            p[K.lat] = n.lat
            p[K.lon] = n.lon
            result = n
        }
        return result
    }
}
