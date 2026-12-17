package dev.daybrief.data

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/** Languages Dayline ships text for. Add one here plus a `values-xx/strings.xml`. */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    ENGLISH("en"),
    GERMAN("de"),
}

/**
 * Which language the app, the widget and the AI summary use.
 *
 * Only Dayline's own wording is translated (labels, weather, flight status, dates). Calendar event
 * titles are the person's own text and are never changed.
 */
object Lang {
    val SUPPORTED = AppLanguage.entries.mapNotNull { it.tag }.toSet()

    fun systemLocale(): Locale = Resources.getSystem().configuration.locales[0]

    fun systemSupported(): Boolean = systemLocale().language in SUPPORTED

    /** Locale for labels and dates: the chosen language, the phone's if Dayline has it, else English. */
    fun uiLocale(st: Settings): Locale {
        val sys = systemLocale()
        val lang = st.language.tag ?: sys.language.takeIf { it in SUPPORTED } ?: "en"
        return if (sys.language == lang) sys else Locale(lang, sys.country)
    }

    /** Locale the AI outlook is written in: the UI language, or the unsupported phone language if asked for. */
    fun aiLocale(st: Settings): Locale =
        if (st.language == AppLanguage.SYSTEM && !systemSupported() && st.aiInPhoneLanguage) systemLocale() else uiLocale(st)

    /** Native name of a language, capitalised for its own locale ("Deutsch", "Français"). */
    fun nativeName(locale: Locale): String =
        locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }

    fun context(base: Context, st: Settings): Context {
        val config = Configuration(base.resources.configuration)
        config.setLocale(uiLocale(st))
        return base.createConfigurationContext(config)
    }
}

/** Localized strings and the matching locale, for code outside Compose resources (widget, brief, worker). */
class L10n(val res: Resources, val locale: Locale) {
    fun s(@StringRes id: Int, vararg args: Any): String = res.getString(id, *args)
    fun q(@PluralsRes id: Int, n: Int, vararg args: Any): String = res.getQuantityString(id, n, *args)

    companion object {
        fun of(context: Context, st: Settings): L10n = L10n(Lang.context(context, st).resources, Lang.uiLocale(st))
    }
}
