package dev.daybrief.data

import android.content.Context
import androidx.annotation.StringRes
import dev.daybrief.R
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
    val background: Background = Background.BLACK,   // Solid (Material You surface): visible on any wallpaper at first try
    val solidUseTheme: Boolean = true,
    val solidThemeTone: ThemeTone = ThemeTone.SURFACE,
    val solidColor: Int = 0xFF000000.toInt(),
    val glassStyle: GlassStyle = GlassStyle.CLASSIC,
    val glassColor: Int = 0xFF101418.toInt(),
    val glassAmount: Float = 0.55f,
    // Lock screen (widgets the system shows on the lock screen report host category "keyguard"):
    // off = same background as the home screen; on = these fields, seeded from the home look.
    val lockSameAsHome: Boolean = true,
    val lockBackground: Background = Background.TRANSPARENT,
    val lockSolidUseTheme: Boolean = true,
    val lockSolidThemeTone: ThemeTone = ThemeTone.SURFACE,
    val lockSolidColor: Int = 0xFF000000.toInt(),
    val lockGlassStyle: GlassStyle = GlassStyle.CLASSIC,
    val lockGlassColor: Int = 0xFF101418.toInt(),
    val lockGlassAmount: Float = 0.55f,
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
    val briefMode: BriefMode = BriefMode.AUTO,  // Off on the slim 4x1, Scrollable on bigger sizes
    val dotsBeside: Boolean = true,      // brief Off: the 30-day grid takes the right side, weather fills the left
    val addEventButton: Boolean = false, // "+" on Large widgets: off by default, easy to mistap
    val showAlarm: Boolean = true,       // next alarm (within 24 h) on the AQI/wind line
    val language: AppLanguage = AppLanguage.SYSTEM,
    val aiInPhoneLanguage: Boolean = false, // phone language Dayline has no text for: write only the AI outlook in it
    val locationMode: LocationMode = LocationMode.MANUAL,
    val placeName: String = "Times Square",   // neutral default until the person sets a place or turns on Live
    val lat: Double = 40.76,
    val lon: Double = -73.99,
    // Last Live-location fix, kept apart so switching back to Manual restores the typed place.
    val liveLat: Double? = null,
    val liveLon: Double? = null,
    val livePlace: String = "",
) {
    private val usingLive get() = locationMode == LocationMode.LIVE && liveLat != null && liveLon != null

    /** Where the weather is for: the Live fix when Live is on and has one, otherwise the manual place. */
    val weatherLat: Double get() = if (usingLive) liveLat!! else lat
    val weatherLon: Double get() = if (usingLive) liveLon!! else lon
    val weatherPlace: String get() = if (usingLive) livePlace else placeName

    /** These settings with the lock screen's background in the home background fields (itself when shared). */
    fun lockLook(): Settings = if (lockSameAsHome) this else copy(
        background = lockBackground,
        solidUseTheme = lockSolidUseTheme,
        solidThemeTone = lockSolidThemeTone,
        solidColor = lockSolidColor,
        glassStyle = lockGlassStyle,
        glassColor = lockGlassColor,
        glassAmount = lockGlassAmount,
    )

    /** Stores [look]'s background fields as the lock screen's own background. */
    fun withLockLook(look: Settings): Settings = copy(
        lockSameAsHome = false,
        lockBackground = look.background,
        lockSolidUseTheme = look.solidUseTheme,
        lockSolidThemeTone = look.solidThemeTone,
        lockSolidColor = look.solidColor,
        lockGlassStyle = look.glassStyle,
        lockGlassColor = look.glassColor,
        lockGlassAmount = look.glassAmount,
    )
}

enum class Background(@StringRes val label: Int) {
    TRANSPARENT(R.string.bg_transparent),
    BLACK(R.string.bg_solid),
    GLASS(R.string.bg_glass),
}

enum class GlassStyle(@StringRes val label: Int, @StringRes val description: Int) {
    CLASSIC(R.string.glass_classic, R.string.glass_classic_desc),
    LIQUID(R.string.glass_glossy, R.string.glass_glossy_desc),
}

enum class ThemeTone(@StringRes val label: Int, @StringRes val description: Int) {
    SURFACE(R.string.tone_surface, R.string.tone_surface_desc),
    PRIMARY(R.string.tone_primary, R.string.tone_primary_desc),
    SECONDARY(R.string.tone_secondary, R.string.tone_secondary_desc),
    TERTIARY(R.string.tone_tertiary, R.string.tone_tertiary_desc),
}

enum class BirthdayStyle(@StringRes val label: Int, @StringRes val description: Int) {
    CAKE(R.string.marker_cake, R.string.marker_cake_desc),
    DOT(R.string.marker_dot, R.string.marker_dot_birthday_desc),
}

enum class FlightMarkerStyle(@StringRes val label: Int, @StringRes val description: Int) {
    PLANE(R.string.marker_plane, R.string.marker_plane_desc),
    DOT(R.string.marker_dot, R.string.marker_dot_flight_desc),
}

/** Provider names are brands and stay untranslated; the hint is translated. */
enum class FlightProvider(val label: String, @StringRes val hint: Int) {
    AVIATIONSTACK("Aviationstack", R.string.provider_aviationstack_hint),
    AERODATABOX("AeroDataBox", R.string.provider_aerodatabox_hint),
    AIRLABS("AirLabs", R.string.provider_airlabs_hint),
}

enum class TempUnit(@StringRes val label: Int, val symbol: String) {
    CELSIUS(R.string.unit_celsius, "°C"),
    FAHRENHEIT(R.string.unit_fahrenheit, "°F"),
    KELVIN(R.string.unit_kelvin, "K"),
}

enum class AiEngine(@StringRes val label: Int, @StringRes val description: Int) {
    ON_DEVICE(R.string.engine_on_device, R.string.engine_on_device_desc),
    AUTO(R.string.engine_auto, R.string.engine_auto_desc),
    CLOUD(R.string.engine_cloud, R.string.engine_cloud_desc),
}

enum class BriefMode(@StringRes val label: Int, @StringRes val description: Int) {
    AUTO(R.string.brief_auto, R.string.brief_auto_desc),
    SCROLL(R.string.brief_scroll, R.string.brief_scroll_desc),
    SHORT(R.string.brief_short, R.string.brief_short_desc),
    OFF(R.string.brief_off, R.string.brief_off_desc),
}

enum class SummaryLength(@StringRes val label: Int, val items: Int) {
    OFF(R.string.length_off, 0),
    ONE(R.string.length_one, 1),
    COMPACT(R.string.length_compact, 3),
    FULL(R.string.length_full, 6),
}

/** Manual: the place typed in settings. Live: follows the phone's approximate location on each refresh. */
enum class LocationMode(@StringRes val label: Int, @StringRes val description: Int) {
    MANUAL(R.string.loc_manual, R.string.loc_manual_desc),
    LIVE(R.string.loc_live, R.string.loc_live_desc),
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
        val lockSameAsHome = booleanPreferencesKey("lock_same_as_home")
        val lockBackground = stringPreferencesKey("lock_background")
        val lockSolidUseTheme = booleanPreferencesKey("lock_solid_use_theme")
        val lockSolidThemeTone = stringPreferencesKey("lock_solid_theme_tone")
        val lockSolidColor = intPreferencesKey("lock_solid_color")
        val lockGlassStyle = stringPreferencesKey("lock_glass_style")
        val lockGlassColor = intPreferencesKey("lock_glass_color")
        val lockGlassAmount = floatPreferencesKey("lock_glass_amount")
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
        val addEventButton = booleanPreferencesKey("add_event_button")
        val showAlarm = booleanPreferencesKey("show_alarm")
        val language = stringPreferencesKey("language")
        val aiInPhoneLanguage = booleanPreferencesKey("ai_in_phone_language")
        val locationMode = stringPreferencesKey("location_mode")
        val placeName = stringPreferencesKey("place_name")
        val lat = doublePreferencesKey("lat")
        val lon = doublePreferencesKey("lon")
        val liveLat = doublePreferencesKey("live_lat")
        val liveLon = doublePreferencesKey("live_lon")
        val livePlace = stringPreferencesKey("live_place")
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
            lockSameAsHome = p[K.lockSameAsHome] ?: d.lockSameAsHome,
            lockBackground = runCatching { Background.valueOf(p[K.lockBackground] ?: "") }.getOrDefault(d.lockBackground),
            lockSolidUseTheme = p[K.lockSolidUseTheme] ?: d.lockSolidUseTheme,
            lockSolidThemeTone = runCatching { ThemeTone.valueOf(p[K.lockSolidThemeTone] ?: "") }.getOrDefault(d.lockSolidThemeTone),
            lockSolidColor = p[K.lockSolidColor] ?: d.lockSolidColor,
            lockGlassStyle = runCatching { GlassStyle.valueOf(p[K.lockGlassStyle] ?: "") }.getOrDefault(d.lockGlassStyle),
            lockGlassColor = p[K.lockGlassColor] ?: d.lockGlassColor,
            lockGlassAmount = (p[K.lockGlassAmount] ?: d.lockGlassAmount).coerceIn(0.15f, 0.90f),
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
            addEventButton = p[K.addEventButton] ?: d.addEventButton,
            showAlarm = p[K.showAlarm] ?: d.showAlarm,
            language = runCatching { AppLanguage.valueOf(p[K.language] ?: "") }.getOrDefault(d.language),
            aiInPhoneLanguage = p[K.aiInPhoneLanguage] ?: d.aiInPhoneLanguage,
            locationMode = runCatching { LocationMode.valueOf(p[K.locationMode] ?: "") }.getOrDefault(d.locationMode),
            placeName = p[K.placeName] ?: d.placeName,
            lat = p[K.lat] ?: d.lat,
            lon = p[K.lon] ?: d.lon,
            liveLat = p[K.liveLat],
            liveLon = p[K.liveLon],
            livePlace = p[K.livePlace] ?: d.livePlace,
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
            p[K.lockSameAsHome] = n.lockSameAsHome
            p[K.lockBackground] = n.lockBackground.name
            p[K.lockSolidUseTheme] = n.lockSolidUseTheme
            p[K.lockSolidThemeTone] = n.lockSolidThemeTone.name
            p[K.lockSolidColor] = n.lockSolidColor
            p[K.lockGlassStyle] = n.lockGlassStyle.name
            p[K.lockGlassColor] = n.lockGlassColor
            p[K.lockGlassAmount] = n.lockGlassAmount.coerceIn(0.15f, 0.90f)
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
            p[K.addEventButton] = n.addEventButton
            p[K.showAlarm] = n.showAlarm
            p[K.language] = n.language.name
            p[K.aiInPhoneLanguage] = n.aiInPhoneLanguage
            p[K.locationMode] = n.locationMode.name
            p[K.placeName] = n.placeName
            p[K.lat] = n.lat
            p[K.lon] = n.lon
            if (n.liveLat != null && n.liveLon != null) {
                p[K.liveLat] = n.liveLat
                p[K.liveLon] = n.liveLon
            } else {
                p.remove(K.liveLat)
                p.remove(K.liveLon)
            }
            p[K.livePlace] = n.livePlace
            result = n
        }
        return result
    }
}
