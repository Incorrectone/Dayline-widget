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
    val showUt1: Boolean = true,
    val showDots: Boolean = true,
    val tapDots: Boolean = false,       // small targets are off by default: mistaps are annoying
    val tapRows: Boolean = true,
    val contextCards: Boolean = true,   // a flight soon takes over the right side
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val summary: SummaryLength = SummaryLength.COMPACT,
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
    LIQUID("Liquid Glass", "iOS-style glossy sheen, depth, and specular rim"),
}

enum class ThemeTone(val label: String, val description: String) {
    SURFACE("Surface", "Neutral wallpaper-tinted card"),
    PRIMARY("Primary", "Accent container from your wallpaper"),
    SECONDARY("Secondary", "Muted secondary accent tone"),
    TERTIARY("Tertiary", "Complementary accent tone"),
}

enum class TempUnit(val label: String, val symbol: String) {
    CELSIUS("Celsius", "°C"),
    FAHRENHEIT("Fahrenheit", "°F"),
    KELVIN("Kelvin", "K"),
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
        val showUt1 = booleanPreferencesKey("show_ut1")
        val showDots = booleanPreferencesKey("show_dots")
        val tapDots = booleanPreferencesKey("tap_dots")
        val tapRows = booleanPreferencesKey("tap_rows")
        val contextCards = booleanPreferencesKey("context_cards")
        val fahrenheit = booleanPreferencesKey("fahrenheit")
        val tempUnit = stringPreferencesKey("temp_unit")
        val summary = stringPreferencesKey("summary")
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
            showUt1 = p[K.showUt1] ?: d.showUt1,
            showDots = p[K.showDots] ?: d.showDots,
            tapDots = p[K.tapDots] ?: d.tapDots,
            tapRows = p[K.tapRows] ?: d.tapRows,
            contextCards = p[K.contextCards] ?: d.contextCards,
            tempUnit = p[K.tempUnit]?.let { runCatching { TempUnit.valueOf(it) }.getOrNull() }
                ?: if (p[K.fahrenheit] == true) TempUnit.FAHRENHEIT else d.tempUnit,
            summary = runCatching { SummaryLength.valueOf(p[K.summary] ?: "") }.getOrDefault(d.summary),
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
            p[K.showUt1] = n.showUt1
            p[K.showDots] = n.showDots
            p[K.tapDots] = n.tapDots
            p[K.tapRows] = n.tapRows
            p[K.contextCards] = n.contextCards
            p[K.tempUnit] = n.tempUnit.name
            p[K.summary] = n.summary.name
            p[K.placeName] = n.placeName
            p[K.lat] = n.lat
            p[K.lon] = n.lon
            result = n
        }
        return result
    }
}
