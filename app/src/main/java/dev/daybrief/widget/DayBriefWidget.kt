package dev.daybrief.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.CalendarContract
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.LocalAppWidgetOptions
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.daybrief.R
import dev.daybrief.data.Background
import dev.daybrief.data.BirthdayStyle
import dev.daybrief.data.BriefMode
import dev.daybrief.data.Brief
import dev.daybrief.data.FlightDetector
import dev.daybrief.data.BriefRow
import dev.daybrief.data.BriefView
import dev.daybrief.data.Event
import dev.daybrief.data.FlightMarkerStyle
import dev.daybrief.data.GlassStyle
import dev.daybrief.data.LiveFlightStatus
import dev.daybrief.data.NowPlaying
import dev.daybrief.data.NowPlayingListener
import dev.daybrief.data.Settings
import dev.daybrief.data.SettingsStore
import dev.daybrief.data.Snapshot
import dev.daybrief.data.SnapshotStore
import dev.daybrief.data.TempUnit
import dev.daybrief.data.Ut1Source
import dev.daybrief.data.Weather
import dev.daybrief.ui.MainActivity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import dev.daybrief.data.L10n
import kotlin.math.ceil
import kotlin.math.roundToInt

private val ON_LEAF_DAY = Color(0xFF101418)

private fun style(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight)

private val STAMP = longPreferencesKey("stamp")

/**
 * Estimated width (dp) of [chars] characters at [sp]: ~0.48 dp per sp regular, 0.6 bold (measured on device),
 * times the font scale. Glance can't measure text, so every "does it fit" check shares this.
 */
private fun textW(chars: Int, sp: Int, fs: Float, bold: Boolean = false): Float = chars * sp * (if (bold) 0.6f else 0.48f) * fs

@Composable
private fun fontScale(): Float = LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f)

/** Width of the "UT1 − UTC: −0.106 s" footer text plus the gap before what follows it. */
@Composable
private fun ut1TextW(ut1: Double, sp: Int): Float = textW(("UT1 − UTC: " + signed(ut1, 3) + " s").length, sp, fontScale()) + 8f

/**
 * Narrowest widget that gets the wide layouts: the picker's `minWidth`, so every 4-column widget qualifies.
 * A 4-wide widget is only ~299 dp on a 5-column Lawnchair grid (and less on denser grids); 3-wide (~220 dp)
 * stays on Tall / Small.
 */
private val WIDE_MIN_W = 250.dp

/** Narrower flight cards put the status badge on its own line (side by side it clips: "LH 455 [ON"). */
private val FLIGHT_CARD_MIN_W = 165.dp

/** Narrower schedules lead rows with a bare icon instead of the 33 dp calendar tile, leaving room for the title. */
private val ROW_TILE_MIN_W = 150.dp

/** The optional add-event "+" circle on Large (bottom-right corner). */
private val ADD_BUTTON = 36.dp

/** New calendar event starting at the next full hour, one hour long (the calendar app lets you change both). */
private fun addEventIntent(now: Long, zone: ZoneId): Intent {
    val start = Instant.ofEpochMilli(now).atZone(zone).truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1)
    return Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.plusHours(1).toInstant().toEpochMilli())
}

/** Next alarm time text ("07:00") when one rings within 24 h and the setting is on; shown on the AQI/wind line. */
private val LocalAlarm = staticCompositionLocalOf<String?> { null }

private fun nextAlarmText(context: Context, st: Settings, now: Long, zone: ZoneId, locale: java.util.Locale): String? {
    if (!st.showAlarm) return null
    val at = if (DemoMode.active(context)) DemoMode.alarmAt(context, now, zone)
    else context.getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.triggerTime
    if (at == null || at - now !in 0L..24 * 3_600_000L) return null
    // Follow the phone's 12/24-hour switch like the clock and lock screen do, not the app language's default.
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return DateTimeFormatter.ofPattern(pattern, locale).withZone(zone).format(Instant.ofEpochMilli(at))
}

/** Dayline's own words in the chosen app language (event titles are never translated). */
private val LocalL10n = staticCompositionLocalOf<L10n> { error("LocalL10n not provided") }

@Composable
private fun tr(@StringRes id: Int, vararg args: Any): String = LocalL10n.current.s(id, *args)

// The busy line / Now Playing pill always occupies one fixed-height slot with fixed gaps around it,
// so swapping between plain text, the pill and the ViewFlipper never shifts the dots or the header.
private val SLOT_H = 20.dp
private val SLOT_GAP_TOP = 6.dp
private val SLOT_GAP_BOTTOM = 4.dp

private enum class LayoutMode {
    WIDE_THIN,    // Main hero 4x1 / 5x1 layout
    WIDE_MEDIUM,  // 4x2 / 5x2 wide layout (reference: Wide)
    LARGE,        // 4x3+ / 5x3+ dashboard layout (reference: Large)
    TALL,         // Narrow & tall column (reference: Tall)
    SMALL,        // Compact 2x1 / 2x2 / 3x2 (reference: Small)
}

class DayBriefWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Read persisted Settings before first composition so updates never flash default Background.TRANSPARENT.
        val initialSettings = SettingsStore.read(context)
        provideContent {
            val stamp = currentState(STAMP) ?: 0L                    // changes after each refresh, so the widget redraws
            val snap = remember(stamp) { SnapshotStore.load(context) }
            val settings by SettingsStore.flow(context).collectAsState(initial = initialSettings)
            Content(snap, settings)
        }
    }

    companion object {
        /** Redraws every placed Day Brief widget with the newest snapshot. */
        suspend fun refreshAll(context: Context) {
            val now = System.currentTimeMillis()
            GlanceAppWidgetManager(context).getGlanceIds(DayBriefWidget::class.java).forEach { id ->
                updateAppWidgetState(context, id) { it[STAMP] = now }
                DayBriefWidget().update(context, id)
            }
        }
    }
}

@Composable
private fun Content(realSnap: Snapshot, realSt: Settings) {
    val context = LocalContext.current
    val size = LocalSize.current
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val mode = when {
        size.width >= WIDE_MIN_W && size.height < 170.dp -> LayoutMode.WIDE_THIN
        size.width >= WIDE_MIN_W && size.height < 270.dp -> LayoutMode.WIDE_MEDIUM
        size.width >= WIDE_MIN_W -> LayoutMode.LARGE
        size.height >= 220.dp -> LayoutMode.TALL
        else -> LayoutMode.SMALL
    }
    // Debug-only screenshot mode (README / picker previews): made-up data and settings overrides.
    // Brief "Auto" resolves per widget: Off on the slim 4x1 (dots beside the date), Scrollable elsewhere.
    // The lock screen host (SystemUI) reports category KEYGUARD in each widget's options; it gets its own background.
    val onLockScreen = LocalAppWidgetOptions.current.getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, -1) ==
        AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
    val st = DemoMode.settings(context, if (onLockScreen) realSt.lockLook() else realSt).let {
        if (it.briefMode != BriefMode.AUTO) it
        else it.copy(briefMode = if (mode == LayoutMode.WIDE_THIN) BriefMode.OFF else BriefMode.SCROLL)
    }
    val snap = DemoMode.snapshot(context, st, now, zone) ?: realSnap
    val l10n = remember(st.language, st.aiInPhoneLanguage) { L10n.of(context, st) }
    val view = Brief.build(snap, st, now, zone, l10n)
    val palette = GlassBackdrop.paletteFor(context, st)

    val glossyBitmap = if (st.background == Background.GLASS && st.glassStyle == GlassStyle.LIQUID) {
        remember(size.width, size.height, st.glassColor, st.glassAmount) {
            GlassBackdrop.renderGlossyGlass(
                widthDp = size.width.value,
                heightDp = size.height.value,
                tintArgb = st.glassColor,
                amount = st.glassAmount,
            )
        }
    } else {
        null
    }

    val ground = when (st.background) {
        Background.TRANSPARENT -> GlanceModifier
        Background.BLACK -> GlanceModifier.background(GlassBackdrop.resolveSolidColor(context, st))
        Background.GLASS -> when (st.glassStyle) {
            GlassStyle.CLASSIC -> GlanceModifier.background(
                Color(st.glassColor or 0xFF000000.toInt()).copy(alpha = st.glassAmount),
            )
            GlassStyle.LIQUID -> GlanceModifier
        }
    }

    val horizontal = when (mode) {
        LayoutMode.WIDE_THIN, LayoutMode.WIDE_MEDIUM, LayoutMode.LARGE -> 18.dp
        LayoutMode.TALL, LayoutMode.SMALL -> if (size.width < 190.dp) 12.dp else 14.dp
    }
    val vertical = when (mode) {
        LayoutMode.WIDE_THIN -> if (size.height < 100.dp) 5.dp else if (size.height < 140.dp) 8.dp else 12.dp
        LayoutMode.WIDE_MEDIUM -> if (size.height < 215.dp) 12.dp else 15.dp
        LayoutMode.LARGE -> if (size.height < 340.dp) 13.dp else 16.dp
        LayoutMode.TALL -> if (size.height < 270.dp) 12.dp else 14.dp
        LayoutMode.SMALL -> if (size.height < 130.dp) 10.dp else 13.dp
    }
    val innerW = (size.width - horizontal * 2).coerceAtLeast(80.dp)
    val contentH = (size.height - vertical * 2).coerceAtLeast(64.dp)

    val alarm = nextAlarmText(context, st, now, zone, l10n.locale)
    CompositionLocalProvider(LocalL10n provides l10n, LocalAlarm provides alarm) {
    Box(
        GlanceModifier.fillMaxSize().then(ground).cornerRadius(24.dp)
            .clickable(
                // A tap anywhere else opens the calendar at today (settings live in the long-press menu);
                // until calendar access is granted it opens the app instead, where it can be allowed.
                if (snap.events != null) actionStartActivity(calendarTodayIntent(now)) else actionStartActivity<MainActivity>(),
            ),
    ) {
        if (glossyBitmap != null) {
            Image(
                provider = ImageProvider(glossyBitmap),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        Box(GlanceModifier.fillMaxSize().padding(horizontal = horizontal, vertical = vertical)) {
            val wide = mode == LayoutMode.WIDE_THIN || mode == LayoutMode.WIDE_MEDIUM || mode == LayoutMode.LARGE
            if (wide && st.briefMode == BriefMode.OFF) {
                NoBriefWideLayout(snap, st, view, palette, now, zone, innerW, contentH, mode)
            } else {
                when (mode) {
                    LayoutMode.WIDE_THIN -> WideThinLayout(snap, st, view, palette, now, zone, innerW, contentH, size.height < 140.dp)
                    LayoutMode.WIDE_MEDIUM -> WideMediumLayout(snap, st, view, palette, now, zone, innerW, contentH)
                    LayoutMode.LARGE -> LargeLayout(snap, st, view, palette, now, zone, innerW, size.height, contentH)
                    LayoutMode.TALL -> TallLayout(snap, st, view, palette, now, zone, innerW, contentH)
                    LayoutMode.SMALL -> SmallLayout(snap, st, view, palette, now, zone, innerW, size.height, contentH)
                }
            }
            // Optional "+" (Large only, off by default): opens the calendar's new-event screen.
            if (mode == LayoutMode.LARGE && st.addEventButton) {
                Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                    Box(
                        GlanceModifier.size(ADD_BUTTON).cornerRadius(ADD_BUTTON / 2).background(palette.leafHeader)
                            .clickable(actionStartActivity(addEventIntent(now, zone))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_add),
                            contentDescription = tr(R.string.add_event),
                            colorFilter = ColorFilter.tint(ColorProvider(palette.onLeaf)),
                            modifier = GlanceModifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
    }
}

/** Main hero layout (4x1 / 5x1): two columns with 2x15 dots on the left and centered flight/brief on the right. */
@Composable
private fun WideThinLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    contentH: Dp,
    compact: Boolean,
) {
    val leftW = (innerW.value * 0.46f).coerceIn(146f, 220f).dp
    Row(GlanceModifier.fillMaxSize()) {
        DayColumn(snap, st, view, palette, now, zone, leftW, compact, contentH, GlanceModifier.width(leftW).fillMaxHeight())
        Spacer(GlanceModifier.width(12.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = compact,
            cardHeight = contentH,
            includeFlight = true,
            includeOutlook = true,
            badgeIcons = false,
            narrowFlight = false,
            centerFlight = true,
            showScrollHint = true,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            availH = contentH,
            widthDp = innerW - leftW - 12.dp,
        )
    }
}

/** Wide 4x2 / 5x2 layout (reference: Wide): rich left weather/place/dots column + right brief with icon badges. */
@Composable
private fun WideMediumLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    contentH: Dp,
) {
    val leftW = (innerW.value * 0.42f).coerceIn(138f, 200f).dp
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = LocalL10n.current.locale
    val w = snap.weather
    val busy = view.busyDays
    val nowPlaying = activeNowPlaying(snap, st, now)
    val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null

    // Height budget for the left column (dp, measured on device): drop the place line first, then the
    // AQI/wind line, so the pinned UT1 footer is never pushed out on a short 4x2.
    val fs = fontScale()
    val weatherShown = st.showWeather && w != null
    val slotShown = (st.showDots && busy != null) || nowPlaying != null
    val base = 42f + (if (weatherShown) 19f * fs else 0f) +
        (if (slotShown) SLOT_GAP_TOP.value + SLOT_H.value else 0f) +
        (if (st.showDots && busy != null) SLOT_GAP_BOTTOM.value + 34f else 0f) +
        (if (ut1 != null) 16f * fs else 0f)
    val lineH = 16f * fs
    val airFits = hasAqiOrWind(w, st) && base + lineH <= contentH.value
    val placeFits = weatherShown && st.weatherPlace.isNotBlank() &&
        base + (if (airFits) lineH else 0f) + lineH <= contentH.value

    Row(GlanceModifier.fillMaxSize()) {
        // Grouped into sub-columns so direct children stay well under Glance's 10-child Column limit.
        Column(GlanceModifier.width(leftW).fillMaxHeight()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Leaf(today, palette, compactWidth = true)
                    Spacer(GlanceModifier.width(9.dp))
                    Column {
                        // Full weekday ("Friday") when it fits beside the leaf; "Fri" only on the narrowest columns.
                        val fullDay = DateTimeFormatter.ofPattern("EEEE", locale).format(today)
                        val dayText = if (textW(fullDay.length, 14, fs, bold = true) <= leftW.value - 49f) fullDay
                        else DateTimeFormatter.ofPattern("EEE", locale).format(today)
                        Text(dayText, style = style(14, palette.ink, FontWeight.Bold), maxLines = 1)
                        if (st.showWeather && w != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(15.dp))
                                Spacer(GlanceModifier.width(4.dp))
                                Text(degrees(w.tempC, st.tempUnit), style = style(15, palette.ink, FontWeight.Bold), maxLines = 1)
                            }
                        }
                    }
                }
                if (st.showWeather && w != null) {
                    val cond = if (w.hiC != null && w.loC != null) skyWord(w.code) + " · " + hiLo(w.hiC, w.loC, st.tempUnit) else skyWord(w.code)
                    Text(cond, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 4.dp))
                }
                if (airFits) {
                    AqiWindRow(
                        w = w,
                        st = st,
                        palette = palette,
                        fontSize = 11,
                        compactWind = false,
                        modifier = GlanceModifier.padding(top = if (st.showWeather && w != null) 1.dp else 4.dp),
                        roomDp = leftW.value,
                    )
                }
                if (placeFits) {
                    Text(st.weatherPlace, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 1.dp))
                }
            }
            if ((st.showDots && busy != null) || nowPlaying != null) {
                Column(GlanceModifier.padding(top = SLOT_GAP_TOP)) {
                    BusyOrNowPlayingSlot(
                        nowPlaying = nowPlaying,
                        altText = if (st.showDots && busy != null) busyWords(busy.size, leftW.value) else null,
                        altFontSize = 13,
                        palette = palette,
                        maxWidthDp = leftW.value,
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                    if (st.showDots && busy != null) {
                        Spacer(GlanceModifier.height(SLOT_GAP_BOTTOM))
                        Dots(
                            busy = busy,
                            birthdays = view.birthdayDays,
                            flights = view.flightDays,
                            birthdayStyle = st.birthdayStyle,
                            flightStyle = st.flightMarkerStyle,
                            today = today,
                            zone = zone,
                            tappable = st.tapDots,
                            room = leftW,
                            cols = 10,
                            palette = palette,
                        )
                    }
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            if (ut1 != null) Text("UT1 − UTC: " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
        }
        Spacer(GlanceModifier.width(14.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = false,
            cardHeight = 96.dp,
            includeFlight = true,
            includeOutlook = true,
            badgeIcons = innerW - leftW - 14.dp >= ROW_TILE_MIN_W,
            narrowFlight = false,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            availH = contentH,
            widthDp = innerW - leftW - 14.dp,
        )
    }
}

/**
 * Large 4x3+ dashboard layout (reference: Large):
 * Left column holds date, weather, place, 3x10 dots, AI/outlook summary, active flight card, and UT1;
 * Right column is a clean full-height schedule list (headline + upcoming events with icon badges).
 */
@Composable
private fun LargeLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    totalH: Dp,
    contentH: Dp,
) {
    val leftW = (innerW.value * 0.44f).coerceIn(146f, 216f).dp
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = LocalL10n.current.locale
    val w = snap.weather
    val busy = view.busyDays
    // Flight card + Now Playing card together need a tall dashboard; otherwise the song uses the compact slot pill.
    val useDedicatedNowPlayingCard = totalH >= 420.dp && (view.flight == null || totalH >= 560.dp)
    val cardNowPlaying = if (useDedicatedNowPlayingCard) activeNowPlaying(snap, st, now, includePaused = true) else null
    val pillNowPlaying = if (!useDedicatedNowPlayingCard) activeNowPlaying(snap, st, now, includePaused = false) else null
    // The left column holds the date, weather, busy slot and dots (~196 dp) plus the UT1 footer; a short 4x3
    // has only ~60 dp left under them, so the flight card then goes on top of the schedule instead.
    val leftCardH = if (leftW < 185.dp) 120.dp else 96.dp
    val flightOnLeft = view.flight != null && contentH - 214.dp >= leftCardH
    val outlookOnRight = flightOnLeft || cardNowPlaying != null

    Row(GlanceModifier.fillMaxSize()) {
        // Grouped into sub-columns (<= 6 direct children) so Glance never drops items past child #10.
        Column(GlanceModifier.width(leftW).fillMaxHeight()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Leaf(today, palette)
                    Spacer(GlanceModifier.width(10.dp))
                    Text(DateTimeFormatter.ofPattern("EEEE", locale).format(today), style = style(14, palette.soft, FontWeight.Medium), maxLines = 1)
                }
                if (st.showWeather && w != null) {
                    Row(GlanceModifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(20.dp))
                        Spacer(GlanceModifier.width(6.dp))
                        Text(degrees(w.tempC, st.tempUnit), style = style(19, palette.ink, FontWeight.Bold), maxLines = 1)
                    }
                    val cond = if (w.hiC != null && w.loC != null) skyWord(w.code) + " · " + hiLo(w.hiC, w.loC, st.tempUnit) else skyWord(w.code)
                    Text(cond, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 2.dp))
                }
                if (hasAqiOrWind(w, st)) {
                    AqiWindRow(
                        w = w,
                        st = st,
                        palette = palette,
                        fontSize = 11,
                        compactWind = false,
                        modifier = GlanceModifier.padding(top = if (st.showWeather && w != null) 1.dp else 8.dp),
                        roomDp = leftW.value,
                    )
                }
                if (st.showWeather && w != null && st.weatherPlace.isNotBlank()) {
                    Text(st.weatherPlace, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 1.dp))
                }
            }
            if ((st.showDots && busy != null) || pillNowPlaying != null) {
                Column(GlanceModifier.padding(top = SLOT_GAP_TOP)) {
                    BusyOrNowPlayingSlot(
                        nowPlaying = pillNowPlaying,
                        altText = if (st.showDots && busy != null) busyWords(busy.size, leftW.value) else null,
                        altFontSize = 13,
                        palette = palette,
                        maxWidthDp = leftW.value,
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                    if (st.showDots && busy != null) {
                        Spacer(GlanceModifier.height(SLOT_GAP_BOTTOM))
                        Dots(
                            busy = busy,
                            birthdays = view.birthdayDays,
                            flights = view.flightDays,
                            birthdayStyle = st.birthdayStyle,
                            flightStyle = st.flightMarkerStyle,
                            today = today,
                            zone = zone,
                            tappable = st.tapDots,
                            room = leftW,
                            cols = 10,
                            palette = palette,
                        )
                    }
                }
            }
            val hasLeftCards = (!outlookOnRight && view.outlook != null) || flightOnLeft || cardNowPlaying != null
            if (hasLeftCards) {
                LazyColumn(GlanceModifier.defaultWeight().fillMaxWidth().padding(top = 8.dp)) {
                    if (flightOnLeft) view.flight?.let { f ->
                        item(itemId = -11L) {
                            Box(GlanceModifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                FlightCard(
                                    e = f,
                                    live = view.flightStatus,
                                    palette = palette,
                                    narrow = leftW < 185.dp,
                                    modifier = GlanceModifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    if (cardNowPlaying != null) {
                        item(itemId = -12L) {
                            Box(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
                                NowPlayingCard(
                                    track = cardNowPlaying,
                                    palette = palette,
                                    modifier = GlanceModifier.fillMaxWidth(),
                                    widthDp = leftW,
                                )
                            }
                        }
                    }
                    if (!outlookOnRight) {
                        view.outlook?.let { o ->
                            item(itemId = -10L) {
                                Text(o, style = style(12, palette.soft), maxLines = 4, modifier = GlanceModifier.padding(bottom = 8.dp))
                            }
                        }
                    }
                }
            } else {
                Spacer(GlanceModifier.defaultWeight())
            }
            val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
            if (ut1 != null) {
                Text(
                    "UT1 − UTC: " + signed(ut1, 3) + " s",
                    style = style(10, palette.soft),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 4.dp),
                )
            }
        }
        Spacer(GlanceModifier.width(14.dp))
        BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = false,
            cardHeight = 96.dp,
            includeFlight = !flightOnLeft,      // on the left when it fits there, else on top of the schedule
            includeOutlook = outlookOnRight,    // moves to right column when flight or Now Playing uses left space
            badgeIcons = innerW - leftW - 14.dp >= ROW_TILE_MIN_W,
            narrowFlight = false,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            availH = contentH,
            widthDp = innerW - leftW - 14.dp,
            bottomClearance = if (st.addEventButton) ADD_BUTTON + 4.dp else 0.dp,
        )
    }
}

/** Narrow & tall layout (reference: Tall): static date/weather/dots/UT1 header on top, clean scrollable brief below. */
@Composable
private fun TallLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    contentH: Dp,
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = LocalL10n.current.locale
    val w = snap.weather
    val busy = view.busyDays
    val veryNarrow = innerW < 165.dp
    val briefOff = st.briefMode == BriefMode.OFF
    val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
    val dotsShown = st.showDots && busy != null
    val fs = fontScale()
    // Brief Off frees the lower half: expand the player into the full card there when it fits.
    val tallCard = if (briefOff) {
        activeNowPlaying(snap, st, now, includePaused = true)?.takeIf { np ->
            val header = 46f + (if (veryNarrow && hasAqiOrWind(w, st)) 18f else 0f) +
                (if (dotsShown) SLOT_GAP_TOP.value + SLOT_H.value + SLOT_GAP_BOTTOM.value + 32f else 0f) +
                (if (ut1 != null) 18f else 0f) + 10f
            header + 52f * fs + nowPlayingCardH(np, fs) <= contentH.value      // 52: sky + place lines
        }
    } else null
    // Rough height of the static header, for the non-scrolling Short brief and the Off details below it.
    val headerEstH = (46f +
        (if (veryNarrow && hasAqiOrWind(w, st)) 18f else 0f) +
        (if (dotsShown || activeNowPlaying(snap, st, now) != null) SLOT_GAP_TOP.value + SLOT_H.value else 0f) +
        (if (dotsShown) SLOT_GAP_BOTTOM.value + (if (innerW >= 150.dp && !briefOff) 20f else 32f) else 0f) +
        (if (ut1 != null) 18f else 0f) + 6f).dp

    // Brief Off: header + details float as one centered group instead of leaving the bottom empty.
    Column(GlanceModifier.fillMaxSize(), verticalAlignment = if (briefOff) Alignment.CenterVertically else Alignment.Top) {
        Column {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Leaf(today, palette, compactWidth = veryNarrow)
                Spacer(GlanceModifier.width(8.dp))
                Column {
                    if (st.showWeather && w != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(16.dp))
                            Spacer(GlanceModifier.width(4.dp))
                            Text(degrees(w.tempC, st.tempUnit), style = style(16, palette.ink, FontWeight.Bold), maxLines = 1)
                        }
                    }
                    Text(
                        DateTimeFormatter.ofPattern(if (veryNarrow) "EEE" else "EEEE", locale).format(today),
                        style = style(12, palette.soft, FontWeight.Medium),
                        maxLines = 1,
                    )
                }
                if (!veryNarrow && hasAqiOrWind(w, st)) {
                    val lightBg = palette.ink.luminance() < 0.5f
                    Spacer(GlanceModifier.defaultWeight())
                    Column(horizontalAlignment = Alignment.End) {
                        if (st.showAqi && w?.aqi != null) {
                            Text(
                                "AQI ${w.aqi}",
                                style = style(11, aqiColor(w.aqi, lightBg), FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                        if (st.showWind && w?.windKmh != null) {
                            Text(
                                windText(w, st.tempUnit, compact = false),
                                style = style(10, palette.soft),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            if (veryNarrow && hasAqiOrWind(w, st)) {
                AqiWindRow(
                    w = w,
                    st = st,
                    palette = palette,
                    fontSize = 10,
                    compactWind = true,
                    modifier = GlanceModifier.padding(top = 5.dp),
                    roomDp = innerW.value,
                )
            }
            val nowPlaying = if (tallCard != null) null else activeNowPlaying(snap, st, now)
            if ((st.showDots && busy != null) || nowPlaying != null) {
                Spacer(GlanceModifier.height(SLOT_GAP_TOP))
                BusyOrNowPlayingSlot(
                    nowPlaying = nowPlaying,
                    altText = if (st.showDots && busy != null) busyWords(busy.size, innerW.value) else null,
                    altFontSize = 13,
                    palette = palette,
                    maxWidthDp = innerW.value,
                    modifier = GlanceModifier.fillMaxWidth(),
                )
                if (st.showDots && busy != null) {
                    Spacer(GlanceModifier.height(SLOT_GAP_BOTTOM))
                    Dots(
                        busy = busy,
                        birthdays = view.birthdayDays,
                        flights = view.flightDays,
                        birthdayStyle = st.birthdayStyle,
                        flightStyle = st.flightMarkerStyle,
                        today = today,
                        zone = zone,
                        tappable = st.tapDots,
                        room = innerW,
                        cols = if (innerW >= 150.dp && !briefOff) 15 else 10,
                        palette = palette,
                        spacious = briefOff,   // no brief below: let the grid grow into the space
                    )
                }
            }
            if (ut1 != null) {
                Text(
                    "UT1 − UTC: " + signed(ut1, 3) + " s",
                    style = style(10, palette.soft),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = SLOT_GAP_BOTTOM),
                )
            }
        }
        Spacer(GlanceModifier.height(if (briefOff) 10.dp else 6.dp))
        if (briefOff) {
            // Header already shows AQI/wind and UT1: the freed space gets sky, range, place and any flight.
            DetailsPanel(
                snap = snap, st = st, view = view, palette = palette, ut1 = null,
                widthDp = innerW, availH = contentH - headerEstH, large = true, showAir = false,
                modifier = GlanceModifier.fillMaxWidth(),
            )
            if (tallCard != null) {
                Spacer(GlanceModifier.height(10.dp))
                NowPlayingCard(track = tallCard, palette = palette, modifier = GlanceModifier.fillMaxWidth(), widthDp = innerW)
            }
        } else BriefColumn(
            view = view,
            st = st,
            palette = palette,
            compact = false,
            cardHeight = 96.dp,
            includeFlight = true,
            includeOutlook = true,
            badgeIcons = false,
            narrowFlight = innerW < 185.dp,
            modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
            availH = contentH - headerEstH,
            widthDp = innerW,
        )
    }
}

/** Small 2x1 / 2x2 / 3x2 layout (reference: Small): leaf + 3x10 dots beside it, brief below, UT1 at bottom. */
@Composable
private fun SmallLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    totalH: Dp,
    contentH: Dp,
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = LocalL10n.current.locale
    val w = snap.weather
    val busy = view.busyDays
    val tiny = totalH < 140.dp
    val veryNarrow = innerW < 165.dp

    if (tiny) {
        // 2x1 / 3x1 compact pill: leaf + temp/day on top, scrollable flight strip + headline + events below.
        val rowIcons = rememberRowIcons(st, palette)

        val flight = view.flight
        // Header (~46 dp leaf) + gap + strip (~34 dp) needs ~86 dp; shorter tiles get a one-line flight label.
        val stripFits = contentH >= 86.dp
        if (veryNarrow) {
            // Narrowest 2x1: no room for a readable brief, so only date, weather and air
            // (an active flight briefly takes the air line's place).
            Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                TinyHeader(today, w, st, palette, airOnRight = false)
                if (flight != null && !stripFits) {
                    FlightLine(flight, view.flightStatus, palette, GlanceModifier.padding(top = 4.dp))
                } else if (flight != null) {
                    Spacer(GlanceModifier.height(6.dp))
                    CompactFlightStrip(e = flight, live = view.flightStatus, palette = palette, showScrollCue = false)
                } else if (hasAqiOrWind(w, st)) {
                    AqiWindRow(
                        w = w,
                        st = st,
                        palette = palette,
                        fontSize = 11,
                        compactWind = innerW < 130.dp,
                        modifier = GlanceModifier.padding(top = 6.dp),
                        roomDp = innerW.value,
                    )
                }
            }
            return
        }

        if (st.briefMode != BriefMode.SCROLL) {
            // Off: just the header (air on the right). Short: plus one non-scrolling line — the flight or today's headline.
            Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                TinyHeader(today, w, st, palette, airOnRight = true)
                if (flight != null && !stripFits) {
                    FlightLine(flight, view.flightStatus, palette, GlanceModifier.padding(top = 4.dp))
                } else if (flight != null) {
                    Spacer(GlanceModifier.height(6.dp))
                    CompactFlightStrip(e = flight, live = view.flightStatus, palette = palette, showScrollCue = false)
                } else if (st.briefMode == BriefMode.SHORT) {
                    Spacer(GlanceModifier.height(6.dp))
                    Text(view.headline, style = style(11, palette.ink, FontWeight.Bold), maxLines = 1)
                }
            }
            return
        }

        Column(GlanceModifier.fillMaxSize()) {
            TinyHeader(today, w, st, palette, airOnRight = true)
            Spacer(GlanceModifier.height(6.dp))
            LazyColumn(GlanceModifier.defaultWeight().fillMaxWidth()) {
                if (flight != null) {
                    item(itemId = -3L) {
                        Box(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
                            if (!stripFits) FlightLine(flight, view.flightStatus, palette) else CompactFlightStrip(
                                e = flight,
                                live = view.flightStatus,
                                palette = palette,
                                showScrollCue = view.rows.isNotEmpty() || view.headline.isNotBlank(),
                            )
                        }
                    }
                }
                item(itemId = -1L) {
                    Row(
                        GlanceModifier.fillMaxWidth().padding(top = if (flight != null) 2.dp else 0.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            view.headline,
                            style = style(11, palette.ink, FontWeight.Bold),
                            maxLines = 2,
                            modifier = GlanceModifier.defaultWeight(),
                        )
                        if (flight == null && view.rows.isNotEmpty()) {
                            Spacer(GlanceModifier.width(4.dp))
                            Image(
                                provider = ImageProvider(R.drawable.ic_chevron_down),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(ColorProvider(palette.soft.copy(alpha = 0.78f))),
                                modifier = GlanceModifier.size(11.dp),
                            )
                        }
                    }
                }
                items(view.rows, itemId = { it.id }) { r ->
                    EventRow(r, st.tapRows, palette, badgeIcon = false, icons = rowIcons, widthDp = innerW)
                }
            }
        }
        return
    }

    // Reference Small (2x2 / 3x2 square): Leaf + (Temp & 3x10 dots) on top, scrollable brief in middle, UT1/busy footer.
    val leafW = if (veryNarrow) 40.dp else 46.dp
    Column(GlanceModifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Leaf(today, palette, compactWidth = veryNarrow)
            Spacer(GlanceModifier.width(8.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (st.showWeather && w != null) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(16.dp))
                        Spacer(GlanceModifier.width(4.dp))
                        Text(degrees(w.tempC, st.tempUnit), style = style(16, palette.ink, FontWeight.Bold), maxLines = 1)
                        Spacer(GlanceModifier.width(4.dp))
                    }
                    Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(12, palette.soft, FontWeight.Medium), maxLines = 1)
                }
                if (st.showDots && busy != null) {
                    Spacer(GlanceModifier.height(4.dp))
                    Dots(
                        busy = busy,
                        birthdays = view.birthdayDays,
                        flights = view.flightDays,
                        birthdayStyle = st.birthdayStyle,
                        flightStyle = st.flightMarkerStyle,
                        today = today,
                        zone = zone,
                        tappable = st.tapDots,
                        room = (innerW - leafW - 8.dp).coerceAtLeast(60.dp),
                        cols = 10,
                        palette = palette,
                    )
                }
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
        val showEnv = hasAqiOrWind(w, st)
        val footerH = if (ut1 != null || showEnv || (st.showDots && busy != null)) 22.dp else 0.dp
        if (st.briefMode == BriefMode.OFF) {
            // Footer keeps UT1 and AQI/wind: the middle gets sky, range, place and any flight.
            DetailsPanel(
                snap = snap, st = st, view = view, palette = palette, ut1 = null,
                widthDp = innerW, availH = contentH - 54.dp - footerH, large = true, showAir = false,
                modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
                center = true,
            )
        } else {
            BriefColumn(
                view = view,
                st = st,
                palette = palette,
                compact = false,
                cardHeight = 84.dp,
                includeFlight = true,
                includeOutlook = true,
                badgeIcons = false,
                narrowFlight = innerW < 190.dp,
                showScrollHint = true,
                modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
                availH = contentH - 54.dp - footerH,
                widthDp = innerW,
            )
        }
        if (ut1 != null || showEnv || (st.showDots && busy != null)) {
            Spacer(GlanceModifier.height(4.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (ut1 != null) {
                    Text("UT1 − UTC: " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
                } else if (st.showDots && busy != null) {
                    Text(busyWords(busy.size, innerW.value * 0.6f), style = style(13, palette.accent, FontWeight.Bold), maxLines = 1)
                }
                if (showEnv) {
                    if (ut1 != null || (st.showDots && busy != null)) Spacer(GlanceModifier.defaultWeight())
                    AqiWindRow(w, st, palette, fontSize = 10, compactWind = true, roomDp = innerW.value - (if (ut1 != null) ut1TextW(ut1, 10) else 0f))
                }
            }
        }
    }
}

/**
 * Brief Off on the wide sizes (4x1 / 4x2 / 4x3+): no event list, two panels instead.
 * Dots beside (default): date + weather details on the left, a large 30-day grid on the right.
 * Otherwise the dots stay under the date and the weather details take the right side.
 */
@Composable
private fun NoBriefWideLayout(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    innerW: Dp,
    contentH: Dp,
    mode: LayoutMode,
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val busy = view.busyDays
    val dotsShown = st.showDots && busy != null
    val beside = st.dotsBeside && dotsShown
    val leftW = (innerW.value * 0.46f).coerceIn(146f, 230f).dp
    val gap = 14.dp
    val rightW = innerW - leftW - gap
    val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
    // With no brief, spare height goes to the full Now Playing card (with controls) whenever it fits;
    // otherwise the track stays in the compact slot.
    val fs = fontScale()
    val anyNp = activeNowPlaying(snap, st, now, includePaused = true)
    val cardNp = anyNp?.takeIf { np ->
        val need = if (beside) {
            SLOT_H.value + SLOT_GAP_BOTTOM.value + rightW.value * 2f / 15f + 2f      // card under at least a 2x15 grid
        } else {
            46f + SLOT_GAP_TOP.value + SLOT_H.value + SLOT_GAP_BOTTOM.value + 32f    // header, slot, 3x10 dots
        }
        mode != LayoutMode.WIDE_THIN && need + nowPlayingCardH(np, fs) <= contentH.value
    }
    val slotNp = if (cardNp == null) activeNowPlaying(snap, st, now) else null
    val noDots = st.copy(showDots = false)   // DayHead without its inline dots: temp + full weekday
    val headerH = 46.dp

    if (mode == LayoutMode.WIDE_THIN && !dotsShown) {
        WideThinOneColumn(snap, st, view, palette, today, ut1, slotNp, innerW, contentH)
        return
    }

    if (mode == LayoutMode.WIDE_THIN && beside) {
        // 4x1 with the dots on the side: the left only needs the date + temperature/weekday, so it is sized
        // to that and the UT1/AQI footer runs along the whole bottom; the grid starts right after the date.
        val w = snap.weather
        // Head: "☁ 12°C Fri" over today's range "19° / 11°" (weekday stays put; the busy line swaps with the pill).
        // Measured on device: 18 sp bold temperature ~9 dp a character, 13 sp weekday ~5.6 dp, 12 sp range ~5 dp.
        val locale = LocalL10n.current.locale
        val weather = st.showWeather && w != null
        val shortDay = DateTimeFormatter.ofPattern("EEE", locale).format(today)
        val fullDay = DateTimeFormatter.ofPattern("EEEE", locale).format(today)
        val range = if (weather && w!!.hiC != null && w.loC != null) hiLo(w.hiC, w.loC, st.tempUnit) else null
        val topW = if (weather) 23f + degrees(w!!.tempC, st.tempUnit).length * 9f * fs + 4f + shortDay.length * 5.6f * fs
        else fullDay.length * 5.6f * fs
        val rangeW = (range?.length ?: 0) * 5f * fs
        val leafW = if (contentH < 84.dp) 40f else 46f
        val headW = (leafW + 8f + maxOf(topW, rangeW) + 2f).coerceAtMost(innerW.value * 0.5f)
        val showEnv = hasAqiOrWind(w, st)
        val flight = view.flight
        val footerH = if (ut1 != null || showEnv || flight != null) 14f * fs else 0f
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.defaultWeight().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Leaf(today, palette, compactWidth = contentH < 84.dp)
                    Spacer(GlanceModifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (weather) {
                                Image(ImageProvider(skyIcon(w!!)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(19.dp))
                                Spacer(GlanceModifier.width(4.dp))
                                Text(degrees(w.tempC, st.tempUnit), style = style(18, palette.ink, FontWeight.Bold), maxLines = 1)
                                Spacer(GlanceModifier.width(4.dp))
                            }
                            Text(if (weather) shortDay else fullDay, style = style(13, palette.soft, FontWeight.Medium), maxLines = 1)
                        }
                        if (range != null) {
                            Text(range, style = style(12, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 2.dp))
                        }
                    }
                }
                Spacer(GlanceModifier.width(gap))
                DotsPanel(
                    view = view, st = st, palette = palette, today = today, zone = zone,
                    slotNp = slotNp, cardNp = null, widthDp = innerW - headW.dp - gap,
                    availH = contentH - footerH.dp,
                    modifier = GlanceModifier.defaultWeight(),
                    flushEnd = true,
                )
            }
            if (footerH > 0f || flight != null) {
                // An active flight joins the footer: "✈ LH 455 · ON TIME · Gate G94" between UT1 and AQI/wind.
                // Too long for the width: drop the wind unit, then UT1 (the gate matters more during a flight),
                // then the gate. Widths measured on device at 10 sp: regular ~4.8 dp a character, bold ~6 dp.
                val ut1Text = ut1?.let { "UT1 − UTC: " + signed(it, 3) + " s" }
                val display = flight?.let { buildFlightDisplay(it, view.flightStatus, palette) }
                val flightBase = flight?.let { (it.flightNumber ?: tr(R.string.flight)) + " · " + display!!.badgeLabel }
                val gate = view.flightStatus?.depGate?.let { " · " + tr(R.string.flight_gate, it) }.orEmpty()
                val alarmText = LocalAlarm.current
                fun airW(compact: Boolean) = if (!showEnv) 0f else textW(
                    (w?.aqi?.let { "AQI $it".length } ?: 0) + (if (w?.windKmh != null && st.showWind) (if (compact) 7 else 13) else 0) +
                        (alarmText?.let { it.length + 6 } ?: 0),
                    10, fs,
                )
                fun flightW(g: Boolean) = flightBase?.let { 14f + textW(it.length + if (g) gate.length else 0, 10, fs, bold = true) } ?: 0f
                fun fits(u: Boolean, g: Boolean, compact: Boolean): Boolean {
                    val ut1W = if (u && ut1Text != null) textW(ut1Text.length, 10, fs) else 0f
                    val flightW = flightW(g)
                    return ut1W + flightW + airW(compact) + 24f <= innerW.value
                }
                val compactWind = flight != null && !fits(true, true, false)
                val showUt1 = ut1Text != null && (flight == null || fits(true, true, true))
                val showGate = flight != null && fits(showUt1, true, compactWind)
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (showUt1) Text(ut1Text!!, style = style(10, palette.soft), maxLines = 1)
                    // Without UT1 the flight starts at the left edge instead of floating mid-row.
                    if (showUt1 || flight == null) Spacer(GlanceModifier.defaultWeight())
                    if (flight != null) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_plane),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(ColorProvider(display!!.accent)),
                            modifier = GlanceModifier.size(11.dp),
                        )
                        Spacer(GlanceModifier.width(3.dp))
                        Text(flightBase + (if (showGate) gate else ""), style = style(10, display.accent, FontWeight.Bold), maxLines = 1)
                        Spacer(GlanceModifier.defaultWeight())
                    }
                    if (showEnv) {
                        val used = (if (showUt1) textW(ut1Text!!.length, 10, fs) else 0f) + flightW(showGate) + 24f
                        AqiWindRow(w = w, st = st, palette = palette, fontSize = 10, compactWind = compactWind, boldAqi = false, roomDp = innerW.value - used)
                    }
                }
            }
        }
        return
    }

    Row(GlanceModifier.fillMaxSize()) {
        if (beside) {
            Column(GlanceModifier.width(leftW).fillMaxHeight()) {
                DayHead(snap, noDots, view, palette, now, zone, leftW, compact = false)
                Spacer(GlanceModifier.height(6.dp))
                val roomy = mode != LayoutMode.WIDE_THIN
                DetailsPanel(
                    snap = snap, st = st, view = view, palette = palette, ut1 = ut1,
                    widthDp = leftW, availH = contentH - headerH - 6.dp, large = roomy, showAir = true,
                    modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
                    center = roomy,
                )
            }
            Spacer(GlanceModifier.width(gap))
            DotsPanel(
                view = view, st = st, palette = palette, today = today, zone = zone,
                slotNp = slotNp, cardNp = cardNp, widthDp = rightW, availH = contentH,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            )
        } else if (mode == LayoutMode.WIDE_THIN) {
            // 4x1 special case, every fact shown once. Left: leaf + temp/weekday (+ inline 2x15 dots and the
            // busy/Now Playing slot), UT1 at the foot. Right: sky, range + place, AQI/wind (+ the player when dots are off).
            val compact = contentH < 124.dp
            val tight = contentH < 84.dp
            val textLineFits = !tight || (39f + 2f + SLOT_H.value + 14f * fs) <= contentH.value
            Column(GlanceModifier.width(leftW).fillMaxHeight()) {
                DayHead(snap, st, view, palette, now, zone, leftW, compact, tight)
                if (dotsShown && (textLineFits || slotNp != null)) {
                    Spacer(GlanceModifier.height(if (tight) 2.dp else if (compact) 4.dp else SLOT_GAP_TOP))
                    BusyOrNowPlayingSlot(
                        nowPlaying = slotNp,
                        altText = if (textLineFits) busyWords(busy!!.size, leftW.value) else null,
                        altFontSize = 13,
                        palette = palette,
                        maxWidthDp = leftW.value,
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                }
                Spacer(GlanceModifier.defaultWeight())
                if (ut1 != null) Text("UT1 − UTC: " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
            }
            Spacer(GlanceModifier.width(gap))
            WideThinWeather(
                snap = snap, st = st, view = view, palette = palette,
                nowPlaying = if (dotsShown) null else slotNp,
                widthDp = rightW, availH = contentH,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            )
        } else {
            Column(GlanceModifier.width(leftW).fillMaxHeight()) {
                DayHead(snap, noDots, view, palette, now, zone, leftW, compact = false)
                if (dotsShown || slotNp != null) {
                    Spacer(GlanceModifier.height(SLOT_GAP_TOP))
                    BusyOrNowPlayingSlot(
                        nowPlaying = slotNp,
                        altText = if (dotsShown) busyWords(busy!!.size, leftW.value) else null,
                        altFontSize = 13,
                        palette = palette,
                        maxWidthDp = leftW.value,
                        modifier = GlanceModifier.fillMaxWidth(),
                    )
                }
                if (dotsShown) {
                    Spacer(GlanceModifier.height(SLOT_GAP_BOTTOM))
                    Dots(
                        busy = busy!!,
                        birthdays = view.birthdayDays,
                        flights = view.flightDays,
                        birthdayStyle = st.birthdayStyle,
                        flightStyle = st.flightMarkerStyle,
                        today = today,
                        zone = zone,
                        tappable = st.tapDots,
                        room = leftW,
                        cols = 10,
                        palette = palette,
                    )
                }
                if (cardNp != null) {
                    Spacer(GlanceModifier.height(10.dp))
                    NowPlayingCard(track = cardNp, palette = palette, modifier = GlanceModifier.fillMaxWidth(), widthDp = leftW)
                }
            }
            Spacer(GlanceModifier.width(gap))
            DetailsPanel(
                snap = snap, st = st, view = view, palette = palette, ut1 = ut1,
                widthDp = rightW, availH = contentH, large = true, showAir = true,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                center = true,
            )
        }
    }
}

/**
 * 4x1 with Brief and dots both off: one centered group, the leaf beside a single column of wide lines:
 *   ☁ 14°C  19° / 8°
 *   Thursday · Mostly clear · Place
 *   AQI · wind · UT1 − UTC
 *   (flight strip / Now Playing pill)
 * Each fact appears once; the place joins line 2 only when it fits, and on a short widget the
 * bottom lines drop out first.
 */
@Composable
private fun WideThinOneColumn(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    today: LocalDate,
    ut1: Double?,
    nowPlaying: NowPlaying?,
    innerW: Dp,
    contentH: Dp,
) {
    val fs = fontScale()
    val locale = LocalL10n.current.locale
    val w = snap.weather?.takeIf { st.showWeather }
    val flight = view.flight
    val textW = innerW - 46.dp - 14.dp

    val range = if (w?.hiC != null && w.loC != null) hiLo(w.hiC, w.loC, st.tempUnit) else null
    val weekday = DateTimeFormatter.ofPattern("EEEE", locale).format(today)
    val line2Parts = listOfNotNull(weekday, w?.let { skyWord(it.code) })
    val withPlace = st.weatherPlace.takeIf { w != null && it.isNotBlank() }
        ?.let { line2Parts + it }
        ?.takeIf { parts -> parts.joinToString(" · ").length * 6.3f * fs <= textW.value }
    val line2 = (withPlace ?: line2Parts).joinToString(" · ")
    val ut1Text = ut1?.let { "UT1 − UTC: " + signed(it, 3) + " s" }
    val showAir = hasAqiOrWind(snap.weather, st)

    var budget = contentH.value - (24f + 16f) * fs                   // temp row + line 2
    val line3 = (showAir || ut1Text != null) && budget >= 16f * fs
    if (line3) budget -= 16f * fs
    val extra = (flight != null || nowPlaying != null) && budget >= (SLOT_GAP_BOTTOM.value + SLOT_H.value) * fs

    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Leaf(today, palette)
            Spacer(GlanceModifier.width(14.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (w != null) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(19.dp))
                        Spacer(GlanceModifier.width(5.dp))
                        Text(degrees(w.tempC, st.tempUnit), style = style(18, palette.ink, FontWeight.Bold), maxLines = 1)
                        if (range != null) {
                            Spacer(GlanceModifier.width(8.dp))
                            Text(range, style = style(13, palette.soft), maxLines = 1)
                        }
                    } else {
                        Text(weekday, style = style(16, palette.ink, FontWeight.Bold), maxLines = 1)
                    }
                }
                Text(line2, style = style(12, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 2.dp))
                if (line3) {
                    Row(GlanceModifier.padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (showAir) AqiWindRow(snap.weather, st, palette, fontSize = 12, compactWind = false, roomDp = innerW.value - 60f - textW(ut1Text?.length ?: 0, 12, fontScale()))
                        if (ut1Text != null) {
                            Text((if (showAir) " · " else "") + ut1Text, style = style(12, palette.soft), maxLines = 1)
                        }
                    }
                }
                if (extra) {
                    Spacer(GlanceModifier.height(SLOT_GAP_BOTTOM))
                    if (flight != null) {
                        CompactFlightStrip(e = flight, live = view.flightStatus, palette = palette, showScrollCue = false)
                    } else {
                        BusyOrNowPlayingSlot(
                            nowPlaying = nowPlaying,
                            altText = null,
                            altFontSize = 13,
                            palette = palette,
                            maxWidthDp = textW.value,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Right side of the 4x1 with Brief Off: condition, range + place, AQI/wind and (when the dots are off) the
 * Now Playing pill, vertically centered. Lower-priority lines drop out first when the widget is short.
 */
@Composable
private fun WideThinWeather(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    nowPlaying: NowPlaying?,
    widthDp: Dp,
    availH: Dp,
    modifier: GlanceModifier,
) {
    val fs = fontScale()
    val w = snap.weather?.takeIf { st.showWeather }
    val lineH = 16f * fs
    val flight = view.flight
    var budget = availH.value - (if (nowPlaying != null) SLOT_GAP_TOP.value + SLOT_H.value else 0f) -
        (if (flight != null) 28f * fs else 0f)
    val sky = w != null
    if (sky) budget -= 20f * fs
    val air = hasAqiOrWind(snap.weather, st) && budget >= lineH
    if (air) budget -= lineH
    val range = if (w?.hiC != null && w.loC != null) hiLo(w.hiC, w.loC, st.tempUnit) else null
    val place = st.weatherPlace.takeIf { w != null && it.isNotBlank() }
    val second = listOfNotNull(range, place).joinToString(" · ").takeIf { it.isNotEmpty() && budget >= lineH }

    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (flight != null) {
            CompactFlightStrip(e = flight, live = view.flightStatus, palette = palette, showScrollCue = false)
            Spacer(GlanceModifier.height(4.dp))
        }
        if (sky && w != null) {
            val word = skyWord(w.code)
            Text(word, style = style(fitSp(word, widthDp.value, 15), palette.ink, FontWeight.Bold), maxLines = 1)
        }
        if (second != null) Text(second, style = style(12, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 1.dp))
        if (air) {
            AqiWindRow(snap.weather, st, palette, fontSize = 12, compactWind = false, modifier = GlanceModifier.padding(top = 1.dp), roomDp = widthDp.value)
        }
        if (nowPlaying != null) {
            Spacer(GlanceModifier.height(SLOT_GAP_TOP))
            BusyOrNowPlayingSlot(
                nowPlaying = nowPlaying,
                altText = null,
                altFontSize = 13,
                palette = palette,
                maxWidthDp = widthDp.value,
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Weather & context lines for Brief Off, in priority order (flight, sky + range, AQI/wind, place),
 * each shown only if it fits whole in [availH]; UT1 (when given) is pinned to the bottom.
 */
@Composable
private fun DetailsPanel(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    ut1: Double?,
    widthDp: Dp,
    availH: Dp,
    large: Boolean,
    showAir: Boolean,
    modifier: GlanceModifier,
    center: Boolean = false,     // float the lines in the middle of the free space instead of top-aligning them
) {
    val fs = fontScale()
    val w = snap.weather
    val lineH = (if (large) 18f else 15f) * fs
    val flight = view.flight
    val narrow = widthDp < 185.dp
    val cardH = (if (narrow) 88f else 74f) * fs + 8f
    val stripFlight = flight != null && cardH > availH.value * 0.6f   // short panels: one-line strip, not the card
    var budget = availH.value -
        (if (flight != null) (if (stripFlight) 28f * fs else cardH) else 0f) -
        (if (ut1 != null) 16f * fs else 0f)
    // In the narrow (left) panel, AQI/wind share UT1's footer row, as in the usual 4x1 footer.
    val footerAir = !large && showAir && ut1 != null && hasAqiOrWind(w, st)
    val skyH = (if (large) 34f else 15f) * fs
    val sky = st.showWeather && w != null && budget >= skyH
    if (sky) budget -= skyH
    val air = showAir && !footerAir && hasAqiOrWind(w, st) && budget >= lineH
    if (air) budget -= lineH
    val place = st.showWeather && w != null && st.weatherPlace.isNotBlank() && budget >= lineH

    Column(modifier) {
        if (center) Spacer(GlanceModifier.defaultWeight())
        if (flight != null && stripFlight) {
            CompactFlightStrip(e = flight, live = view.flightStatus, palette = palette, showScrollCue = false)
            Spacer(GlanceModifier.height(4.dp))
        } else if (flight != null) {
            FlightCard(e = flight, live = view.flightStatus, palette = palette, narrow = narrow, modifier = GlanceModifier.fillMaxWidth())
            Spacer(GlanceModifier.height(8.dp))
        }
        if (sky && w != null) {
            val range = if (w.hiC != null && w.loC != null) hiLo(w.hiC, w.loC, st.tempUnit) else null
            if (large) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Narrow panels (slim Tall) skip the icon, which the header already shows, so the condition fits.
                    if (widthDp >= 170.dp) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(24.dp))
                        Spacer(GlanceModifier.width(8.dp))
                    }
                    Column {
                        val sky = skyWord(w.code)
                        Text(sky, style = style(fitSp(sky, widthDp.value, 14), palette.ink, FontWeight.Bold), maxLines = 1)
                        if (range != null) Text(tr(R.string.high_low, range), style = style(11, palette.soft), maxLines = 1)
                    }
                }
            } else {
                Text(if (range != null) skyWord(w.code) + " · " + range else skyWord(w.code), style = style(11, palette.soft), maxLines = 1)
            }
        }
        if (air) {
            AqiWindRow(
                w = w,
                st = st,
                palette = palette,
                fontSize = if (large) 12 else 11,
                compactWind = false,
                modifier = GlanceModifier.padding(top = if (large) 5.dp else 1.dp),
                roomDp = widthDp.value,
            )
        }
        if (place) {
            Text(st.weatherPlace, style = style(if (large) 12 else 11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = if (large && !air) 5.dp else 1.dp))
        }
        Spacer(GlanceModifier.defaultWeight())
        if (ut1 != null) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("UT1 − UTC: " + signed(ut1, 3) + " s", style = style(if (footerAir) 9 else 10, palette.soft), maxLines = 1)
                if (footerAir) {
                    Spacer(GlanceModifier.defaultWeight())
                    AqiWindRow(w, st, palette, fontSize = 9, compactWind = true, boldAqi = false, roomDp = widthDp.value - ut1TextW(ut1, 9))
                }
            }
        }
    }
}

/** Rough rendered height of [NowPlayingCard] (plus its top gap), for deciding whether it fits. */
private fun nowPlayingCardH(np: NowPlaying, fontScale: Float): Float =
    (if (np.isControllable) 104f else 72f) * fontScale + 10f

/** Brief Off with dots beside: busy count / Now Playing slot over a large, evenly spread 30-day grid, centered in its side. */
@Composable
private fun DotsPanel(
    view: BriefView,
    st: Settings,
    palette: WidgetPalette,
    today: LocalDate,
    zone: ZoneId,
    slotNp: NowPlaying?,
    cardNp: NowPlaying?,
    widthDp: Dp,
    availH: Dp,
    modifier: GlanceModifier,
    flushEnd: Boolean = false,   // last dot ends at the panel edge (lines up with the footer text below)
) {
    val busy = view.busyDays ?: return
    val fs = fontScale()
    val cardH = if (cardNp != null) nowPlayingCardH(cardNp, fs) else 0f
    val dotsAvail = availH.value - SLOT_H.value - SLOT_GAP_BOTTOM.value - cardH - 2f
    val w = widthDp.value
    // 3x10 when it fits the height, else 2x15; shrink the grid's width only if even 2x15 is too tall.
    val (cols, room) = when {
        w * 3f / 10f <= dotsAvail -> 10 to w
        w * 2f / 15f <= dotsAvail -> 15 to w
        else -> 15 to (dotsAvail * 15f / 2f).coerceAtLeast(60f)
    }.let { (c, r) ->
        // Spacious dots sit centred in their cells (0.2 of a cell spare each side): widen the grid by that
        // margin so the last dot, not its empty cell edge, meets the panel's end. The spare cell edge is clipped.
        if (flushEnd && r == w) c to w * c / (c - 0.2f) else c to r
    }

    Column(modifier, verticalAlignment = Alignment.CenterVertically) {
        BusyOrNowPlayingSlot(
            nowPlaying = slotNp,
            altText = busyWords(busy.size, w),
            altFontSize = 13,
            palette = palette,
            maxWidthDp = w,
            modifier = GlanceModifier.fillMaxWidth(),
        )
        Spacer(GlanceModifier.height(SLOT_GAP_BOTTOM))
        Dots(
            busy = busy,
            birthdays = view.birthdayDays,
            flights = view.flightDays,
            birthdayStyle = st.birthdayStyle,
            flightStyle = st.flightMarkerStyle,
            today = today,
            zone = zone,
            tappable = st.tapDots,
            room = room.dp,
            cols = cols,
            palette = palette,
            spacious = true,
        )
        if (cardNp != null) {
            Spacer(GlanceModifier.height(10.dp))
            NowPlayingCard(track = cardNp, palette = palette, modifier = GlanceModifier.fillMaxWidth(), widthDp = widthDp)
        }
    }
}

/**
 * Brief Short: a non-scrolling brief holding only what fits whole in [availH]. The headline always shows;
 * the outlook gets as many lines as remain above it, then the next events, never cut mid-row.
 */
@Composable
private fun ShortBrief(
    view: BriefView,
    st: Settings,
    palette: WidgetPalette,
    compact: Boolean,
    includeFlight: Boolean,
    includeOutlook: Boolean,
    badgeIcons: Boolean,
    narrowFlight: Boolean,
    availH: Dp,
    widthDp: Dp,
    rowIcons: RowIcons,
    modifier: GlanceModifier,
) {
    val fs = fontScale()
    val w = widthDp.value.coerceAtLeast(60f)
    fun lines(text: String, charW: Float, room: Float): Int =
        ceil(text.length * charW * fs / room.coerceAtLeast(40f)).toInt().coerceAtLeast(1)

    var budget = availH.value
    val flight = if (includeFlight) view.flight else null
    if (flight != null) budget -= (if (compact) 62f else if (narrowFlight) 88f else 74f) * fs + 6f

    val headLines = lines(view.headline, 7.2f, w).coerceAtMost(2)
    budget -= headLines * 17.5f * fs + (if (compact) 2f else 6f)

    // With a flight card up, the outlook gives way so the card and headline stay whole.
    val outlook = if (includeOutlook && flight == null) view.outlook else null
    val outLineH = 16f * fs
    val outPad = if (compact) 6f else 10f
    val outLines = if (outlook == null) 0 else minOf(
        lines(outlook, 6.1f, w).coerceAtMost(if (compact) 3 else 4),
        ((budget - outPad) / outLineH).toInt(),
    ).coerceAtLeast(0)
    if (outLines > 0) budget -= outLines * outLineH + outPad

    val iconW = if (badgeIcons) 41f else 21f
    val rows = mutableListOf<BriefRow>()
    // Glance keeps at most 10 children per Column: outlook + headline (+ flight card & spacer) + rows.
    val maxRows = if (flight != null) 6 else 8
    for (r in view.rows) {
        if (rows.size >= maxRows) break
        val titleLines = lines(r.title, 6.1f, w - iconW).coerceAtMost(2)
        val rowH = maxOf((titleLines * 16f + 15f) * fs, if (badgeIcons) 33f else 0f) + (if (badgeIcons) 8f else 6f)
        if (rowH > budget) break
        budget -= rowH
        rows += r
    }

    Column(modifier) {
        if (flight != null) {
            FlightCard(
                e = flight,
                live = view.flightStatus,
                palette = palette,
                narrow = narrowFlight,
                compactLines = compact,
                modifier = GlanceModifier.fillMaxWidth(),
            )
            Spacer(GlanceModifier.height(6.dp))
        }
        if (outlook != null && outLines > 0) {
            Text(
                outlook,
                style = style(12, palette.soft),
                maxLines = outLines,
                modifier = GlanceModifier.padding(top = if (compact) 1.dp else 2.dp, bottom = if (compact) 5.dp else 8.dp),
            )
        }
        Text(
            view.headline,
            style = style(13, palette.ink, FontWeight.Bold),
            maxLines = headLines,
            modifier = GlanceModifier.padding(bottom = if (compact) 2.dp else 6.dp),
        )
        rows.forEach { r -> EventRow(r, st.tapRows, palette, badgeIcons, rowIcons, widthDp) }
    }
}

/** Header of the tiny (h < 140 dp) layouts: leaf + temp/weekday, with AQI and wind stacked at the right edge when wide enough. */
@Composable
private fun TinyHeader(
    today: LocalDate,
    w: Weather?,
    st: Settings,
    palette: WidgetPalette,
    airOnRight: Boolean,
) {
    val locale = LocalL10n.current.locale
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Leaf(today, palette, compactWidth = true)
        Spacer(GlanceModifier.width(8.dp))
        Column {
            if (st.showWeather && w != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(16.dp))
                    Spacer(GlanceModifier.width(4.dp))
                    Text(degrees(w.tempC, st.tempUnit), style = style(16, palette.ink, FontWeight.Bold), maxLines = 1)
                }
            }
            Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(12, palette.soft, FontWeight.Medium), maxLines = 1)
        }
        if (airOnRight && hasAqiOrWind(w, st)) {
            val lightBg = palette.ink.luminance() < 0.5f
            Spacer(GlanceModifier.defaultWeight())
            Column(horizontalAlignment = Alignment.End) {
                if (st.showAqi && w?.aqi != null) {
                    Text("AQI ${w.aqi}", style = style(11, aqiColor(w.aqi, lightBg), FontWeight.Bold), maxLines = 1)
                }
                if (st.showWind && w?.windKmh != null) {
                    Text(windText(w, st.tempUnit, compact = false), style = style(11, palette.soft), maxLines = 1)
                }
            }
        }
    }
}

/** Left side of WideThinLayout: the date leaf with weather/weekday, 2x15 dots (or sky/range when dots off), UT1 + AQI/wind at foot. */
@Composable
private fun DayColumn(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    width: Dp,
    compact: Boolean,
    contentH: Dp,
    modifier: GlanceModifier,
) {
    // A one-row 4x1 (~87 dp) has ~77 dp inside: small leaf, tight gap, and the busy text line only if it
    // still fits above the footer (the dots already show the busy days; a playing song keeps its pill).
    val tight = contentH < 84.dp
    val fs = fontScale()
    val textLineFits = !tight || (39f + 2f + SLOT_H.value + 13f * fs) <= contentH.value
    Column(modifier) {
        DayHead(snap, st, view, palette, now, zone, width, compact, tight)
        val busy = view.busyDays
        val nowPlaying = activeNowPlaying(snap, st, now)
        val altLine = if (!textLineFits) {
            null
        } else if (st.showDots && busy != null) {
            busyWords(busy.size, width.value)
        } else {
            val w = snap.weather
            when {
                st.showWeather && w != null && w.hiC != null && w.loC != null ->
                    skyWord(w.code) + " · " + hiLo(w.hiC, w.loC, st.tempUnit)
                st.showWeather && w != null -> skyWord(w.code)
                st.showWeather && st.weatherPlace.isNotBlank() -> st.weatherPlace
                else -> null
            }
        }
        val altSize = if (st.showDots && busy != null) 13 else 12
        if (altLine != null || nowPlaying != null) {
            Spacer(GlanceModifier.height(if (tight) 2.dp else if (compact) 4.dp else SLOT_GAP_TOP))
            BusyOrNowPlayingSlot(
                nowPlaying = nowPlaying,
                altText = altLine,
                altFontSize = altSize,
                palette = palette,
                maxWidthDp = width.value,
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
        val showEnv = hasAqiOrWind(snap.weather, st)
        if (ut1 != null || showEnv) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (ut1 != null) {
                    // Same size as the AQI/wind text beside it so the footer reads as one line.
                    Text("UT1 − UTC: " + signed(ut1, 3) + " s", style = style(if (showEnv) 9 else 10, palette.soft), maxLines = 1)
                }
                if (showEnv) {
                    if (ut1 != null) Spacer(GlanceModifier.defaultWeight())
                    AqiWindRow(
                        w = snap.weather,
                        st = st,
                        palette = palette,
                        fontSize = if (ut1 != null) 9 else 10,
                        compactWind = ut1 != null,
                        // Bold glyphs sit ~1px lower than regular ones: keep the shared footer line one weight.
                        boldAqi = ut1 == null,
                        roomDp = width.value - (if (ut1 != null) ut1TextW(ut1, 9) else 0f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHead(
    snap: Snapshot,
    st: Settings,
    view: BriefView,
    palette: WidgetPalette,
    now: Long,
    zone: ZoneId,
    width: Dp,
    compact: Boolean,
    tight: Boolean = false,
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = LocalL10n.current.locale
    val busy = view.busyDays
    val showDots = st.showDots && busy != null
    val w = snap.weather

    Row(verticalAlignment = Alignment.CenterVertically) {
        Leaf(today, palette, compactWidth = tight)
        Spacer(GlanceModifier.width(8.dp))
        Column {
            if (showDots) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (st.showWeather && w != null) {
                        Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(19.dp))
                        Spacer(GlanceModifier.width(4.dp))
                        Text(degrees(w.tempC, st.tempUnit), style = style(18, palette.ink, FontWeight.Bold), maxLines = 1)
                        Spacer(GlanceModifier.width(4.dp))
                    }
                    Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(13, palette.soft, FontWeight.Medium), maxLines = 1)
                }
                Spacer(GlanceModifier.height(if (compact) 4.dp else 6.dp))
                Dots(
                    busy = busy,
                    birthdays = view.birthdayDays,
                    flights = view.flightDays,
                    birthdayStyle = st.birthdayStyle,
                    flightStyle = st.flightMarkerStyle,
                    today = today,
                    zone = zone,
                    tappable = st.tapDots,
                    room = width - 54.dp,
                    cols = 15,
                    palette = palette,
                )
            } else if (st.showWeather && w != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(skyIcon(w)), contentDescription = skyWord(w.code), modifier = GlanceModifier.size(19.dp))
                    Spacer(GlanceModifier.width(5.dp))
                    Text(degrees(w.tempC, st.tempUnit), style = style(18, palette.ink, FontWeight.Bold), maxLines = 1)
                }
                Spacer(GlanceModifier.height(2.dp))
                Text(DateTimeFormatter.ofPattern("EEEE", locale).format(today), style = style(12, palette.soft, FontWeight.Medium), maxLines = 1)
            } else {
                Text(DateTimeFormatter.ofPattern("EEEE", locale).format(today), style = style(15, palette.ink, FontWeight.Bold), maxLines = 1)
                Spacer(GlanceModifier.height(2.dp))
                Text(DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(today), style = style(11, palette.soft), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Leaf(day: LocalDate, palette: WidgetPalette, compactWidth: Boolean = false) {
    val locale = LocalL10n.current.locale
    val w = if (compactWidth) 40.dp else 46.dp
    Column(
        GlanceModifier.width(w).cornerRadius(10.dp).background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(GlanceModifier.fillMaxWidth().background(palette.leafHeader), contentAlignment = Alignment.Center) {
            Text(
                DateTimeFormatter.ofPattern("LLL", locale).format(day),
                style = style(if (compactWidth) 11 else 12, palette.onLeaf, FontWeight.Bold),
                maxLines = 1,
            )
        }
        Text(
            day.dayOfMonth.toString(),
            style = style(if (compactWidth) 15 else 17, ON_LEAF_DAY, FontWeight.Bold),
            maxLines = 1,
            modifier = GlanceModifier.padding(vertical = 1.dp),
        )
    }
}

/**
 * 30 days rendered either as 2x15 (cols=15) or 3x10 (cols=10).
 * Groups every 5 dots into nested Rows so each Glance Row stays strictly under the 10-child cap.
 */
@Composable
private fun Dots(
    busy: Set<Int>,
    birthdays: Set<Int>,
    flights: Set<Int>,
    birthdayStyle: BirthdayStyle,
    flightStyle: FlightMarkerStyle,
    today: LocalDate,
    zone: ZoneId,
    tappable: Boolean,
    room: Dp,
    cols: Int,
    palette: WidgetPalette,
    spacious: Boolean = false,   // a whole side panel: bigger dots, row spacing equal to column spacing
) {
    val context = LocalContext.current
    val rows = 30 / cols
    val chunksPerRow = cols / 5
    val projected = palette.projectedGlass
    val iconExtra = 1.8f
    fun hasIcon(idx: Int) =
        (idx in flights && flightStyle == FlightMarkerStyle.PLANE) ||
            (idx in birthdays && birthdayStyle == BirthdayStyle.CAKE)
    // Every day gets an equal-width cell spanning the whole [room]: the grid spreads evenly edge to edge,
    // and columns stay aligned across rows even where a (slightly larger) cake or plane icon sits.
    val cellW = (((room.value - 1f) / cols * 10f).toInt() / 10f).coerceAtLeast(4f)
    val minGap = if (projected) 0.8f else 1.5f
    val maxDot = (if (cols == 10) 6.8f else 6.2f) + (if (projected) 1.5f else 0f)
    val dotF = if (spacious) {
        (cellW * 0.6f).coerceIn(4f, 13f)
    } else {
        (cellW - maxOf(minGap, iconExtra))
            .coerceIn(if (projected) 5.0f else 4f, maxDot)
            .coerceAtMost(cellW)
    }
    val dot = dotF.dp
    val iconSize = (if (spacious) dotF * 1.25f else dotF + iconExtra).coerceAtMost(cellW).dp
    val cellH = if ((0 until 30).any(::hasIcon)) iconSize else dot
    val baseRowGap = if (projected) (if (cols == 10) 2.5f else 2f) else (if (cols == 10) 3.5f else 3f)
    val rowGap = if (spacious) {
        (cellW - cellH.value).coerceAtLeast(0.5f).dp
    } else {
        (baseRowGap - (cellH.value - dotF)).coerceAtLeast(0.5f).dp
    }

    val todayRingColor = when {
        0 in flights -> palette.flight
        0 in birthdays -> palette.birthday
        else -> palette.ink
    }
    val busyDotBmp = if (projected) remember(palette.busyDot) { GlassBackdrop.renderProjectedDot(palette.busyDot.toArgb(), isQuiet = false) } else null
    val quietDotBmp = if (projected) remember(palette.dim) { GlassBackdrop.renderProjectedDot(palette.dim.toArgb(), isQuiet = true) } else null
    val bdayDotBmp = if (projected) remember(palette.birthday) { GlassBackdrop.renderProjectedDot(palette.birthday.toArgb(), isQuiet = false) } else null
    val flightDotBmp = if (projected) remember(palette.flight) { GlassBackdrop.renderProjectedDot(palette.flight.toArgb(), isQuiet = false) } else null
    val planeBmp = if (projected && flightStyle == FlightMarkerStyle.PLANE && flights.isNotEmpty()) {
        remember(palette.flight) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_dot_plane, palette.flight.toArgb(), 40) }
    } else null
    val cakeBmp = if (projected && birthdayStyle == BirthdayStyle.CAKE && birthdays.isNotEmpty()) {
        remember(palette.birthday) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_dot_cake, palette.birthday.toArgb(), 40) }
    } else null
    val todayBmp = if (projected) {
        remember(todayRingColor) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_dot_today, todayRingColor.toArgb(), 40) }
    } else null

    Column {
        for (r in 0 until rows) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (chunk in 0 until chunksPerRow) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        for (c in 0 until 5) {
                            val i = r * cols + chunk * 5 + c
                            val isFlight = i in flights
                            val isBirthday = i in birthdays
                            var cell: GlanceModifier = GlanceModifier.width(cellW.dp).height(cellH)
                            if (tappable) {
                                val ms = today.plusDays(i.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
                                cell = cell.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/$ms"))))
                            }
                            Box(cell, contentAlignment = Alignment.Center) {
                                when {
                                    // Today is always the hollow ring (tinted for a flight/birthday today), never replaced by an icon.
                                    i == 0 -> {
                                        if (todayBmp != null) {
                                            Image(ImageProvider(todayBmp), contentDescription = null, modifier = GlanceModifier.size(dot))
                                        } else {
                                            Image(
                                                provider = ImageProvider(R.drawable.ic_dot_today),
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(ColorProvider(todayRingColor)),
                                                modifier = GlanceModifier.size(dot),
                                            )
                                        }
                                    }
                                    isFlight && flightStyle == FlightMarkerStyle.PLANE -> {
                                        if (planeBmp != null) {
                                            Image(ImageProvider(planeBmp), contentDescription = null, modifier = GlanceModifier.size(iconSize))
                                        } else {
                                            Image(
                                                provider = ImageProvider(R.drawable.ic_dot_plane),
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(ColorProvider(palette.flight)),
                                                modifier = GlanceModifier.size(iconSize),
                                            )
                                        }
                                    }
                                    isBirthday && birthdayStyle == BirthdayStyle.CAKE -> {
                                        if (cakeBmp != null) {
                                            Image(ImageProvider(cakeBmp), contentDescription = null, modifier = GlanceModifier.size(iconSize))
                                        } else {
                                            Image(
                                                provider = ImageProvider(R.drawable.ic_dot_cake),
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(ColorProvider(palette.birthday)),
                                                modifier = GlanceModifier.size(iconSize),
                                            )
                                        }
                                    }
                                    isFlight -> {
                                        if (flightDotBmp != null) {
                                            Image(ImageProvider(flightDotBmp), contentDescription = null, modifier = GlanceModifier.size(dot))
                                        } else {
                                            Box(modifier = GlanceModifier.size(dot).cornerRadius(dot / 2).background(palette.flight)) {}
                                        }
                                    }
                                    isBirthday -> {
                                        if (bdayDotBmp != null) {
                                            Image(ImageProvider(bdayDotBmp), contentDescription = null, modifier = GlanceModifier.size(dot))
                                        } else {
                                            Box(modifier = GlanceModifier.size(dot).cornerRadius(dot / 2).background(palette.birthday)) {}
                                        }
                                    }
                                    else -> {
                                        val dotBmp = if (i in busy) busyDotBmp else quietDotBmp
                                        if (dotBmp != null) {
                                            Image(ImageProvider(dotBmp), contentDescription = null, modifier = GlanceModifier.size(dot))
                                        } else {
                                            Box(modifier = GlanceModifier.size(dot).cornerRadius(dot / 2).background(if (i in busy) palette.busyDot else palette.dim)) {}
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (r < rows - 1) Spacer(GlanceModifier.height(rowGap))
        }
    }
}

/** Scrollable brief list: optional flight card on top, optional outlook, headline, and upcoming events. */
@Composable
private fun BriefColumn(
    view: BriefView,
    st: Settings,
    palette: WidgetPalette,
    compact: Boolean,
    cardHeight: Dp,
    includeFlight: Boolean,
    includeOutlook: Boolean,
    badgeIcons: Boolean,
    narrowFlight: Boolean,
    modifier: GlanceModifier,
    availH: Dp,
    widthDp: Dp,
    centerFlight: Boolean = false,
    showScrollHint: Boolean = false,
    bottomClearance: Dp = 0.dp,   // room kept free under the last row (the add-event "+" sits there)
) {
    val rowIcons = rememberRowIcons(st, palette)
    val narrowCard = narrowFlight || widthDp < FLIGHT_CARD_MIN_W
    if (st.briefMode == BriefMode.SHORT) {
        ShortBrief(
            view, st, palette, compact, includeFlight, includeOutlook, badgeIcons, narrowCard,
            availH - bottomClearance, widthDp, rowIcons, modifier,
        )
        return
    }
    val moreLabel = when {
        view.rows.isNotEmpty() -> LocalL10n.current.q(R.plurals.upcoming_count, view.upcomingCount, view.upcomingCount)
        includeOutlook && view.outlook != null -> tr(R.string.more_below)
        else -> null
    }

    LazyColumn(modifier) {
        if (includeFlight) {
            view.flight?.let { f ->
                item(itemId = -3L) {
                    if (centerFlight) {
                        Column(
                            GlanceModifier.fillMaxWidth().height(cardHeight.coerceAtLeast(90.dp)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(GlanceModifier.defaultWeight())
                            FlightCard(
                                e = f,
                                live = view.flightStatus,
                                palette = palette,
                                narrow = narrowCard,
                                compactLines = true,
                                modifier = GlanceModifier.fillMaxWidth(),
                            )
                            Spacer(GlanceModifier.defaultWeight())
                            if (showScrollHint && moreLabel != null) {
                                ScrollHintRow(moreLabel, palette)
                            }
                        }
                    } else {
                        Column(
                            GlanceModifier.fillMaxWidth().padding(bottom = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            FlightCard(
                                e = f,
                                live = view.flightStatus,
                                palette = palette,
                                narrow = narrowCard,
                                modifier = GlanceModifier.fillMaxWidth(),
                            )
                            if (showScrollHint && moreLabel != null) {
                                Spacer(GlanceModifier.height(2.dp))
                                ScrollHintRow(moreLabel, palette)
                            }
                        }
                    }
                }
            }
        }
        if (includeOutlook) {
            view.outlook?.let { o ->
                item(itemId = -2L) {
                    Text(
                        o,
                        style = style(12, palette.soft),
                        maxLines = if (compact) 3 else 4,
                        modifier = GlanceModifier.padding(
                            top = if (compact) 1.dp else 2.dp,
                            bottom = if (compact) 6.dp else 10.dp,
                        ),
                    )
                }
            }
        }
        item(itemId = -1L) {
            Text(
                view.headline,
                style = style(13, palette.ink, FontWeight.Bold),
                maxLines = if (compact) 2 else 3,
                modifier = GlanceModifier.padding(bottom = if (compact) 2.dp else 8.dp),
            )
        }
        items(view.rows, itemId = { it.id }) { r ->
            EventRow(r, st.tapRows, palette, badgeIcons, rowIcons, widthDp)
        }
        // Lets the last row scroll clear of the "+".
        if (bottomClearance > 0.dp) item(itemId = -20L) { Spacer(GlanceModifier.height(bottomClearance)) }
    }
}

/**
 * Leading icons for brief rows: the calendar tile (Large) or bare icon (compact rows) as before, with the
 * symbol inside matching the 30-day dots: a cake for personal birthdays, a plane for flights, the calendar
 * otherwise. With the dot grid set to plain dots, those rows keep the calendar in the marker's colour.
 * Built once per list so every row shares the same few bitmaps.
 */
private class RowIcons(
    val birthdayStyle: BirthdayStyle,
    val flightMarkerStyle: FlightMarkerStyle,
    val tile: Bitmap?,              // Glossy tile behind the symbol (Large rows); null = flat tile
    val glossy: Map<Int, Bitmap>,   // Glossy symbols by colour key (see [RowSymbol.key]); empty = tinted vectors
)

/** What a row shows inside its tile: which vector and which colour. */
private data class RowSymbol(val drawable: Int, val color: Color, val key: Int)

private fun rowSymbol(e: Event, icons: RowIcons, palette: WidgetPalette): RowSymbol {
    val isFlight = FlightDetector.isDetected(e)
    val isBirthday = !isFlight && Brief.isBirthday(e)
    return when {
        isFlight && icons.flightMarkerStyle == FlightMarkerStyle.PLANE -> RowSymbol(R.drawable.ic_dot_plane, palette.flight, 1)
        isBirthday && icons.birthdayStyle == BirthdayStyle.CAKE -> RowSymbol(R.drawable.ic_dot_cake, palette.birthday, 2)
        isFlight -> RowSymbol(R.drawable.ic_event, palette.flight, 3)
        isBirthday -> RowSymbol(R.drawable.ic_event, palette.birthday, 4)
        else -> RowSymbol(R.drawable.ic_event, palette.soft, 0)
    }
}

@Composable
private fun rememberRowIcons(st: Settings, palette: WidgetPalette): RowIcons {
    val context = LocalContext.current
    val p = palette.projectedGlass
    val lightBg = palette.ink.luminance() < 0.5f
    return remember(p, lightBg, palette.soft, palette.birthday, palette.flight, st.birthdayStyle, st.flightMarkerStyle) {
        fun icon(res: Int, c: Color) = GlassBackdrop.renderProjectedIcon(context, res, c.toArgb(), 36)
        RowIcons(
            birthdayStyle = st.birthdayStyle,
            flightMarkerStyle = st.flightMarkerStyle,
            tile = if (p) GlassBackdrop.renderProjectedTile(lightBg) else null,
            glossy = if (!p) emptyMap() else buildMap {
                put(0, icon(R.drawable.ic_event, palette.soft))
                if (st.flightMarkerStyle == FlightMarkerStyle.PLANE) put(1, icon(R.drawable.ic_dot_plane, palette.flight))
                else put(3, icon(R.drawable.ic_event, palette.flight))
                if (st.birthdayStyle == BirthdayStyle.CAKE) put(2, icon(R.drawable.ic_dot_cake, palette.birthday))
                else put(4, icon(R.drawable.ic_event, palette.birthday))
            },
        )
    }
}

@Composable
private fun RowSymbolImage(sym: RowSymbol, icons: RowIcons, size: Dp, glossySize: Dp, modifier: GlanceModifier = GlanceModifier) {
    val bmp = icons.glossy[sym.key]
    if (bmp != null) {
        Image(ImageProvider(bmp), contentDescription = null, modifier = modifier.size(glossySize))
    } else {
        Image(
            provider = ImageProvider(sym.drawable),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(sym.color)),
            modifier = modifier.size(size),
        )
    }
}

@Composable
private fun EventRow(
    r: BriefRow,
    tappable: Boolean,
    palette: WidgetPalette,
    badgeIcon: Boolean,
    icons: RowIcons,
    widthDp: Dp = Dp.Infinity,   // the whole row; the date drops its weekday when the full one won't fit
) {
    val textRoom = widthDp.value - (if (badgeIcon) 41f else 21f)
    val meta = if (textW(r.meta.length, 11, fontScale()) <= textRoom) r.meta else r.metaShort
    var m = GlanceModifier.fillMaxWidth().padding(vertical = if (badgeIcon) 4.dp else 3.dp)
    if (tappable) m = m.clickable(actionStartActivity(eventIntent(r.event)))
    val sym = rowSymbol(r.event, icons, palette)
    Row(m, verticalAlignment = Alignment.CenterVertically) {
        if (badgeIcon) {
            if (icons.tile != null) {
                Box(GlanceModifier.size(33.dp), contentAlignment = Alignment.Center) {
                    Image(
                        provider = ImageProvider(icons.tile),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxSize(),
                    )
                    RowSymbolImage(sym, icons, size = 15.dp, glossySize = 17.dp, modifier = GlanceModifier.padding(bottom = 2.dp))
                }
                Spacer(GlanceModifier.width(8.dp))
            } else {
                Box(
                    GlanceModifier.size(28.dp).cornerRadius(8.dp).background(palette.ink.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    RowSymbolImage(sym, icons, size = 15.dp, glossySize = 17.dp)
                }
                Spacer(GlanceModifier.width(10.dp))
            }
        } else {
            RowSymbolImage(sym, icons, size = 14.dp, glossySize = 16.dp)
            Spacer(GlanceModifier.width(7.dp))
        }
        Column(GlanceModifier.defaultWeight()) {
            Text(r.title, style = style(12, palette.ink), maxLines = 2)
            Text(meta, style = style(11, palette.soft), maxLines = 1)
        }
    }
}

private data class FlightDisplay(
    val accent: Color,
    val badgeLabel: String,
    val statusLine: String,
)

@Composable
private fun buildFlightDisplay(e: Event, live: LiveFlightStatus?, palette: WidgetPalette): FlightDisplay {
    val l = LocalL10n.current
    val now = System.currentTimeMillis()
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(l.locale).withZone(ZoneId.systemDefault())
    fun inTime(mins: Int) = if (mins >= 60) l.s(R.string.in_hours_minutes, mins / 60, mins % 60) else l.s(R.string.in_minutes, mins)
    val mins = ((e.begin - now) / 60_000L).toInt()
    val delay = live?.delayMinutes?.takeIf { it > 0 }
    val lightBg = palette.ink.luminance() < 0.5f

    val (accent, badgeLabel) = when (live?.status) {
        "cancelled" -> (if (lightBg) Color(0xFFB3261E) else Color(0xFFFF8A80)) to l.s(R.string.flight_cancelled)
        "landed" -> (if (lightBg) Color(0xFF0B6B4F) else Color(0xFFA9F0D0)) to l.s(R.string.flight_landed)
        "en-route", "active" -> if (delay != null) {
            (if (lightBg) Color(0xFFA85400) else Color(0xFFFFB74D)) to l.s(R.string.flight_late, delay)
        } else {
            (if (lightBg) Color(0xFF155A9C) else Color(0xFF8EC5FC)) to l.s(R.string.flight_in_air)
        }
        "scheduled" -> if (delay != null) {
            (if (lightBg) Color(0xFFA85400) else Color(0xFFFFB74D)) to l.s(R.string.flight_late, delay)
        } else {
            (if (lightBg) Color(0xFF0B6B4F) else Color(0xFF6EE7B7)) to l.s(R.string.flight_on_time)
        }
        else -> (if (lightBg) Color(0xFF8A5A00) else Color(0xFFFFD66B)) to (if (mins > 0) l.s(R.string.flight_soon) else l.s(R.string.flight_in_air))
    }

    val gateInfo = buildList {
        live?.depTerminal?.let { add("T$it") }
        live?.depGate?.let { add(l.s(R.string.flight_gate, it)) }
    }.joinToString(" ")
    val route = if (live?.depIata != null && live.arrIata != null) "${live.depIata} → ${live.arrIata}" else null

    val statusLine = when (live?.status) {
        "cancelled" -> listOfNotNull(route, l.s(R.string.flight_rebook)).joinToString(" · ")
        "landed" -> listOfNotNull(route, live.arrEstTime?.let { l.s(R.string.flight_arrived_at, it) } ?: l.s(R.string.flight_arrived)).joinToString(" · ")
        "en-route", "active" -> listOfNotNull(
            route,
            live.arrEstTime?.let { l.s(R.string.flight_est_arrival, it) } ?: l.s(R.string.flight_lands, time.format(Instant.ofEpochMilli(e.end))),
        ).joinToString(" · ")
        "scheduled" -> listOfNotNull(
            live.depEstTime?.let { l.s(if (delay != null) R.string.flight_est_departure else R.string.flight_departs, it) }
                ?: l.s(R.string.flight_departs, time.format(Instant.ofEpochMilli(e.begin))),
            gateInfo.takeIf { it.isNotBlank() } ?: if (mins > 0) inTime(mins) else null,
        ).joinToString(" · ")
        else -> if (mins > 0) {
            l.s(R.string.flight_departs, time.format(Instant.ofEpochMilli(e.begin))) + " · " + inTime(mins)
        } else {
            l.s(R.string.flight_lands, time.format(Instant.ofEpochMilli(e.end)))
        }
    }
    return FlightDisplay(accent, badgeLabel, statusLine)
}

@Composable
private fun ScrollHintRow(label: String, palette: WidgetPalette) {
    val hintColor = palette.soft.copy(alpha = 0.78f)
    Row(
        GlanceModifier.padding(top = 2.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_chevron_down),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(hintColor)),
            modifier = GlanceModifier.size(10.dp),
        )
        Spacer(GlanceModifier.width(3.dp))
        Text(label, style = style(10, hintColor, FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun FlightCard(
    e: Event,
    live: LiveFlightStatus?,
    palette: WidgetPalette,
    narrow: Boolean,
    modifier: GlanceModifier,
    compactLines: Boolean = false,
) {
    val lightBg = palette.ink.luminance() < 0.5f
    val display = buildFlightDisplay(e, live, palette)
    val cardTint = display.accent.copy(alpha = if (lightBg) 0.14f else 0.15f)
    val badgeBg = display.accent.copy(alpha = if (lightBg) 0.20f else 0.24f)
    val titleLabel = e.flightNumber ?: tr(R.string.flight)
    val projected = palette.projectedGlass
    val cardBmp = if (projected) {
        remember(display.accent, lightBg, narrow) {
            GlassBackdrop.renderProjectedCard(
                widthDp = if (narrow) 156f else 220f,
                heightDp = if (narrow) 114f else 88f,
                accentArgb = display.accent.toArgb(),
                lightSurface = lightBg,
                cornerRadiusDp = 14f,
            )
        }
    } else null
    val pillBmp = if (projected) {
        remember(display.accent, lightBg) {
            GlassBackdrop.renderProjectedPill(display.accent.toArgb(), lightBg)
        }
    } else null

    val cardModifier = if (cardBmp != null) {
        modifier
            .background(ImageProvider(cardBmp), ContentScale.FillBounds)
            .padding(
                start = if (narrow) 10.dp else 12.dp,
                end = if (narrow) 10.dp else 12.dp,
                top = if (compactLines) 6.dp else if (narrow) 7.dp else 8.dp,
                bottom = if (compactLines) 9.dp else if (narrow) 10.dp else 11.dp,
            )
            .clickable(actionStartActivity(eventIntent(e)))
    } else {
        modifier
            .cornerRadius(14.dp)
            .background(cardTint)
            .padding(
                horizontal = if (narrow) 9.dp else 11.dp,
                vertical = if (compactLines) 6.dp else if (narrow) 7.dp else 9.dp,
            )
            .clickable(actionStartActivity(eventIntent(e)))
    }

    Column(cardModifier, verticalAlignment = Alignment.CenterVertically) {
        if (narrow) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    provider = ImageProvider(R.drawable.ic_plane),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(display.accent)),
                    modifier = GlanceModifier.size(14.dp),
                )
                Spacer(GlanceModifier.width(4.dp))
                Text(titleLabel, style = style(11, display.accent, FontWeight.Bold), maxLines = 1)
            }
            Spacer(GlanceModifier.height(3.dp))
            Box(
                if (pillBmp != null) {
                    GlanceModifier
                        .background(ImageProvider(pillBmp), ContentScale.FillBounds)
                        .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 4.dp)
                } else {
                    GlanceModifier
                        .cornerRadius(7.dp)
                        .background(badgeBg)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                },
            ) {
                Text(display.badgeLabel, style = style(9, display.accent, FontWeight.Bold), maxLines = 1)
            }
        } else {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    provider = ImageProvider(R.drawable.ic_plane),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(display.accent)),
                    modifier = GlanceModifier.size(16.dp),
                )
                Spacer(GlanceModifier.width(5.dp))
                Text(titleLabel, style = style(12, display.accent, FontWeight.Bold), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    if (pillBmp != null) {
                        GlanceModifier
                            .background(ImageProvider(pillBmp), ContentScale.FillBounds)
                            .padding(start = 9.dp, end = 9.dp, top = 2.dp, bottom = 4.dp)
                    } else {
                        GlanceModifier
                            .cornerRadius(8.dp)
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    },
                ) {
                    Text(display.badgeLabel, style = style(10, display.accent, FontWeight.Bold), maxLines = 1)
                }
            }
        }
        // A narrow, short card (4-column 4x1) has no room for the title: the number is already in the header.
        if (!(narrow && compactLines)) {
            Spacer(GlanceModifier.height(if (compactLines) 2.dp else 4.dp))
            Text(e.title, style = style(if (narrow) 12 else 13, palette.ink, FontWeight.Bold), maxLines = if (compactLines) 1 else 2)
        }
        Spacer(GlanceModifier.height(if (narrow && compactLines) 3.dp else 1.dp))
        Text(display.statusLine, style = style(11, palette.soft), maxLines = if (compactLines) 1 else 2)
    }
}

/** One-line flight status ("✈ LH 455 · ON TIME") for tiles too short for [CompactFlightStrip]. */
@Composable
private fun FlightLine(e: Event, live: LiveFlightStatus?, palette: WidgetPalette, modifier: GlanceModifier = GlanceModifier) {
    val display = buildFlightDisplay(e, live, palette)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(R.drawable.ic_plane),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(display.accent)),
            modifier = GlanceModifier.size(12.dp),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            (e.flightNumber ?: tr(R.string.flight)) + " · " + display.badgeLabel,
            style = style(11, display.accent, FontWeight.Bold),
            maxLines = 1,
        )
    }
}

/** Largest font size (down to 11 sp) at which bold [text] fits [widthDp]; ~0.57 sp per character width. */
private fun fitSp(text: String, widthDp: Float, maxSp: Int): Int {
    var sp = maxSp
    while (sp > 11 && text.length * sp * 0.57f > widthDp) sp--
    return sp
}

/** Single compact flight strip for tiny 2x1 widgets so nothing clips. */
@Composable
private fun CompactFlightStrip(
    e: Event,
    live: LiveFlightStatus?,
    palette: WidgetPalette,
    showScrollCue: Boolean = false,
) {
    val lightBg = palette.ink.luminance() < 0.5f
    val display = buildFlightDisplay(e, live, palette)
    val cardTint = display.accent.copy(alpha = if (lightBg) 0.14f else 0.18f)
    val label = (e.flightNumber ?: tr(R.string.flight)) + " · " + display.badgeLabel
    val stripBmp = if (palette.projectedGlass) {
        remember(display.accent, lightBg) {
            GlassBackdrop.renderProjectedCard(
                widthDp = 156f,
                heightDp = 54f,
                accentArgb = display.accent.toArgb(),
                lightSurface = lightBg,
                cornerRadiusDp = 12f,
            )
        }
    } else null

    val stripModifier = if (stripBmp != null) {
        GlanceModifier
            .fillMaxWidth()
            .background(ImageProvider(stripBmp), ContentScale.FillBounds)
            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 9.dp)
            .clickable(actionStartActivity(eventIntent(e)))
    } else {
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(12.dp)
            .background(cardTint)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .clickable(actionStartActivity(eventIntent(e)))
    }

    Column(stripModifier) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(R.drawable.ic_plane),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(display.accent)),
                modifier = GlanceModifier.size(13.dp),
            )
            Spacer(GlanceModifier.width(4.dp))
            Text(label, style = style(10, display.accent, FontWeight.Bold), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            if (showScrollCue) {
                Spacer(GlanceModifier.width(3.dp))
                Image(
                    provider = ImageProvider(R.drawable.ic_chevron_down),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(display.accent.copy(alpha = 0.80f))),
                    modifier = GlanceModifier.size(10.dp),
                )
            }
        }
        Text(display.statusLine, style = style(10, palette.soft), maxLines = 1)
    }
}

private fun calendarTodayIntent(now: Long) =
    Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(now.toString()).build())

private fun eventIntent(e: Event) =
    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)

/** "12 busy days ahead", or "12 busy days" where the full line (13 sp bold, ~7.5 dp a character) won't fit. */
@Composable
private fun busyWords(n: Int, roomDp: Float = Float.MAX_VALUE): String {
    val l = LocalL10n.current
    val full = l.q(R.plurals.busy_days_ahead, n, n)
    return if (full.length * 7.5f <= roomDp) full else l.q(R.plurals.busy_days_short, n, n)
}

private fun signed(v: Double, digits: Int) = (if (v < 0) "−" else "+") + String.format(Locale.US, "%.${digits}f", kotlin.math.abs(v))

private fun degrees(c: Double, unit: TempUnit) = when (unit) {
    TempUnit.CELSIUS -> "${c.roundToInt()}°C"
    TempUnit.FAHRENHEIT -> "${(c * 1.8 + 32).roundToInt()}°F"
    TempUnit.KELVIN -> "${(c + 273.15).roundToInt()} K"
}

private fun hiLo(hiC: Double, loC: Double, unit: TempUnit) = when (unit) {
    TempUnit.CELSIUS -> "${hiC.roundToInt()}° / ${loC.roundToInt()}°"
    TempUnit.FAHRENHEIT -> "${(hiC * 1.8 + 32).roundToInt()}° / ${(loC * 1.8 + 32).roundToInt()}°"
    TempUnit.KELVIN -> "${(hiC + 273.15).roundToInt()} / ${(loC + 273.15).roundToInt()} K"
}

@Composable
private fun skyWord(c: Int) = tr(
    when {
        c == 0 -> R.string.sky_clear; c == 1 -> R.string.sky_mostly_clear; c == 2 -> R.string.sky_partly_cloudy
        c == 3 -> R.string.sky_overcast; c <= 48 -> R.string.sky_fog; c <= 57 -> R.string.sky_drizzle
        c <= 67 -> R.string.sky_rain; c <= 77 -> R.string.sky_snow; c <= 82 -> R.string.sky_showers
        c <= 86 -> R.string.sky_snow_showers
        else -> R.string.sky_thunderstorm
    },
)

private fun skyIcon(w: Weather): Int = when {
    w.code == 0 -> if (w.isDay) R.drawable.ic_sky_clear else R.drawable.ic_sky_night
    w.code <= 2 -> if (w.isDay) R.drawable.ic_sky_partly else R.drawable.ic_sky_partly_night
    w.code == 3 -> R.drawable.ic_sky_cloud
    w.code <= 48 -> R.drawable.ic_sky_fog
    w.code in 71..77 || w.code == 85 || w.code == 86 -> R.drawable.ic_sky_snow
    w.code >= 95 -> R.drawable.ic_sky_storm
    else -> R.drawable.ic_sky_rain
}

/** Whether the AQI/wind line has anything to show (it also carries the next alarm). */
@Composable
private fun hasAqiOrWind(w: Weather?, st: Settings): Boolean =
    (st.showAqi && w?.aqi != null) || (st.showWind && w?.windKmh != null) || LocalAlarm.current != null

@Composable
private fun AqiWindRow(
    w: Weather?,
    st: Settings,
    palette: WidgetPalette,
    fontSize: Int,
    compactWind: Boolean,
    modifier: GlanceModifier = GlanceModifier,
    boldAqi: Boolean = true,
    roomDp: Float = Float.MAX_VALUE,   // width left for this line; the alarm is dropped rather than cut off
) {
    val aqi = if (st.showAqi) w?.aqi else null
    val fullWind = if (st.showWind && w?.windKmh != null) windText(w, st.tempUnit, compact = compactWind) else null
    val fs = fontScale()
    val aqiText = aqi?.let { "AQI $it" }
    fun fits(t: String, windStr: String?): Boolean {
        // " · " separators only where they're drawn, plus the clock icon and its gap.
        val chars = (aqiText?.length ?: 0) + (windStr?.let { it.length + if (aqiText != null) 3 else 0 } ?: 0) +
            t.length + (if (aqiText != null || windStr != null) 3 else 0)
        return textW(chars, fontSize, fs) + fontSize + 3f <= roomDp
    }
    // The alarm is worth more than the wind's unit: shorten "W 14 km/h" to "W 14" before dropping the alarm.
    val compactFallback = if (!compactWind && w?.windKmh != null && fullWind != null) windText(w, st.tempUnit, compact = true) else null
    var wind = fullWind
    val alarm = LocalAlarm.current?.let { t ->
        when {
            // Alone on the line ("⏰ 07:00") it always fits: the layout already reserved the line for it.
            aqiText == null && fullWind == null -> t
            fits(t, fullWind) -> t
            compactFallback != null && fits(t, compactFallback) -> { wind = compactFallback; t }
            else -> null
        }
    }
    if (aqi == null && wind == null && alarm == null) return
    val lightBg = palette.ink.luminance() < 0.5f

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (aqi != null) {
            Text(
                "AQI $aqi",
                style = style(fontSize, aqiColor(aqi, lightBg), if (boldAqi) FontWeight.Bold else FontWeight.Normal),
                maxLines = 1,
            )
        }
        if (wind != null) {
            val prefix = if (aqi != null) " · " else ""
            Text(
                prefix + wind,
                style = style(fontSize, palette.soft),
                maxLines = 1,
            )
        }
        if (alarm != null) {
            if (aqi != null || wind != null) Text(" · ", style = style(fontSize, palette.soft), maxLines = 1)
            Image(
                provider = ImageProvider(R.drawable.ic_alarm),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                modifier = GlanceModifier.size((fontSize + 1).dp),
            )
            Spacer(GlanceModifier.width(2.dp))
            Text(alarm, style = style(fontSize, palette.soft), maxLines = 1)
        }
    }
}

private fun aqiColor(aqi: Int, lightBg: Boolean): Color = when {
    aqi <= 50 -> if (lightBg) Color(0xFF1B7A46) else Color(0xFF6EE7B7)
    aqi <= 100 -> if (lightBg) Color(0xFF9A6B00) else Color(0xFFFFD66B)
    aqi <= 150 -> if (lightBg) Color(0xFFC45A00) else Color(0xFFFFB74D)
    aqi <= 200 -> if (lightBg) Color(0xFFC62828) else Color(0xFFFF8A80)
    aqi <= 300 -> if (lightBg) Color(0xFF7B1FA2) else Color(0xFFCE93D8)
    else -> if (lightBg) Color(0xFF880E4F) else Color(0xFFF48FB1)
}

@Composable
private fun windCompass(deg: Int): String {
    val dirs = LocalL10n.current.res.getStringArray(R.array.compass_points)
    val normalized = ((deg % 360) + 360) % 360
    return dirs[((normalized + 22.5) / 45.0).toInt() % 8]
}

@Composable
private fun windText(w: Weather, unit: TempUnit, compact: Boolean): String {
    val kmh = w.windKmh ?: return ""
    val useMph = unit == TempUnit.FAHRENHEIT
    val speed = if (useMph) (kmh * 0.621371).roundToInt() else kmh.roundToInt()
    val dir = w.windDirDeg?.let { windCompass(it) + " " }.orEmpty()
    return if (compact) "$dir$speed" else "$dir$speed ${if (useMph) "mph" else "km/h"}"
}

private val MEDIA_CMD_KEY = ActionParameters.Key<String>("media_cmd")

/** Public ActionCallback invoked by Play/Pause and Stop buttons on the Large Now Playing card. */
class MediaControlAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val cmd = parameters[MEDIA_CMD_KEY] ?: return
        NowPlayingListener.dispatchMediaCommand(context, cmd)
    }
}

private fun activeNowPlaying(
    snap: Snapshot,
    st: Settings,
    now: Long,
    includePaused: Boolean = false,
): NowPlaying? = snap.nowPlaying?.takeIf {
    st.showNowPlaying &&
        (includePaused || it.isPlaying) &&
        (now - it.detectedAt) in 0L..SnapshotStore.NOW_PLAYING_MAX_AGE_MS
}

/** Dedicated Now Playing card for Large (4x3+) widgets with Play/Pause and Stop transport controls. */
@Composable
private fun NowPlayingCard(
    track: NowPlaying,
    palette: WidgetPalette,
    modifier: GlanceModifier = GlanceModifier,
    widthDp: Dp = 200.dp,
) {
    // Two "icon + label" buttons need ~170 dp; narrower cards (slim Tall) get icon-only buttons.
    val iconOnly = widthDp < 170.dp
    val context = LocalContext.current
    val lightBg = palette.ink.luminance() < 0.5f
    val accent = palette.accent
    val projected = palette.projectedGlass
    val cardBmp = if (projected) {
        remember(accent, lightBg) {
            GlassBackdrop.renderProjectedCard(
                widthDp = 188f,
                heightDp = if (track.isControllable) 96f else 66f,
                accentArgb = accent.toArgb(),
                lightSurface = lightBg,
                cornerRadiusDp = 14f,
            )
        }
    } else null
    val primaryBtnBmp = if (projected && track.isControllable) {
        remember(accent, lightBg) {
            GlassBackdrop.renderProjectedPill(
                accentArgb = accent.toArgb(),
                lightSurface = lightBg,
                widthDp = 80f,
                heightDp = 26f,
            )
        }
    } else null
    val stopTint = if (lightBg) Color(0xFF3E4750) else Color(0xFFD6DADF)
    val stopBtnBmp = if (projected && track.isControllable) {
        remember(stopTint, lightBg) {
            GlassBackdrop.renderProjectedPill(
                accentArgb = stopTint.toArgb(),
                lightSurface = lightBg,
                widthDp = 72f,
                heightDp = 26f,
            )
        }
    } else null

    val cardModifier = if (cardBmp != null) {
        modifier
            .background(ImageProvider(cardBmp), ContentScale.FillBounds)
            .padding(start = 11.dp, end = 11.dp, top = 10.dp, bottom = 12.dp)
    } else {
        modifier
            .cornerRadius(14.dp)
            .background(accent.copy(alpha = if (lightBg) 0.14f else 0.15f))
            .padding(10.dp)
    }

    val tapIntent = NowPlayingListener.tapIntent(context, track)
    Column(cardModifier) {
        Column(
            GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(tapIntent)),
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    provider = ImageProvider(R.drawable.ic_music_note),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(accent)),
                    modifier = GlanceModifier.size(11.dp),
                )
                Spacer(GlanceModifier.width(4.dp))
                val label = tr(if (track.isPlaying) R.string.now_playing else R.string.paused)
                // Narrow cards (4-column Brief Off) shrink the label a little rather than cutting it ("NOW PLAYI…").
                val room = widthDp.value - 40f
                val labelSp = (10 downTo 8).firstOrNull { textW(label.length, it, fontScale(), bold = true) <= room } ?: 8
                Text(label, style = style(labelSp, accent, FontWeight.Bold), maxLines = 1)
            }
            Spacer(GlanceModifier.height(3.dp))
            // Narrow cards give the title two lines instead of showing the artist, so the card keeps its height.
            Text(track.title, style = style(12, palette.ink, FontWeight.Bold), maxLines = if (iconOnly) 2 else 1)
            if (!iconOnly && !track.artist.isNullOrBlank()) {
                Text(track.artist, style = style(10, palette.soft), maxLines = 1)
            }
        }
        if (track.isControllable) {
            Spacer(GlanceModifier.height(7.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val playPauseAction = actionRunCallback<MediaControlAction>(
                    actionParametersOf(MEDIA_CMD_KEY to NowPlayingListener.CMD_PLAY_PAUSE),
                )
                val stopAction = actionRunCallback<MediaControlAction>(
                    actionParametersOf(MEDIA_CMD_KEY to NowPlayingListener.CMD_STOP),
                )

                val playPauseMod = if (primaryBtnBmp != null) {
                    GlanceModifier
                        .defaultWeight()
                        .height(27.dp)
                        .background(ImageProvider(primaryBtnBmp), ContentScale.FillBounds)
                        .padding(bottom = 2.dp)
                        .clickable(playPauseAction)
                } else {
                    GlanceModifier
                        .defaultWeight()
                        .height(25.dp)
                        .cornerRadius(12.dp)
                        .background(accent.copy(alpha = if (lightBg) 0.22f else 0.26f))
                        .clickable(playPauseAction)
                }
                Row(
                    modifier = playPauseMod,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(if (track.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play),
                        contentDescription = tr(if (track.isPlaying) R.string.media_pause else R.string.media_play),
                        colorFilter = ColorFilter.tint(ColorProvider(palette.ink)),
                        modifier = GlanceModifier.size(13.dp),
                    )
                    if (!iconOnly) {
                        Spacer(GlanceModifier.width(3.dp))
                        Text(
                            tr(if (track.isPlaying) R.string.media_pause else R.string.media_play),
                            style = style(10, palette.ink, FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                }

                Spacer(GlanceModifier.width(6.dp))

                val stopMod = if (stopBtnBmp != null) {
                    GlanceModifier
                        .defaultWeight()
                        .height(27.dp)
                        .background(ImageProvider(stopBtnBmp), ContentScale.FillBounds)
                        .padding(bottom = 2.dp)
                        .clickable(stopAction)
                } else {
                    GlanceModifier
                        .defaultWeight()
                        .height(25.dp)
                        .cornerRadius(12.dp)
                        .background(palette.ink.copy(alpha = if (lightBg) 0.10f else 0.13f))
                        .clickable(stopAction)
                }
                Row(
                    modifier = stopMod,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_media_stop),
                        contentDescription = tr(R.string.media_stop),
                        colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                        modifier = GlanceModifier.size(12.dp),
                    )
                    if (!iconOnly) {
                        Spacer(GlanceModifier.width(3.dp))
                        Text(tr(R.string.media_stop), style = style(10, palette.soft, FontWeight.Bold), maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Renders the "N busy days ahead" / sky line normally, or when audio is playing,
 * alternates between a raised/tinted Now Playing bubble (15 s) and [altText] (5 s) via a native
 * @RemoteView ViewFlipper with zero background wakeups.
 */
@Composable
private fun BusyOrNowPlayingSlot(
    nowPlaying: NowPlaying?,
    altText: String?,
    altFontSize: Int,
    palette: WidgetPalette,
    maxWidthDp: Float,
    modifier: GlanceModifier = GlanceModifier,
) {
    val slot = modifier.height(SLOT_H)
    if (nowPlaying == null) {
        if (altText != null) {
            Box(slot, contentAlignment = Alignment.CenterStart) {
                Text(altText, style = style(altFontSize, palette.accent, FontWeight.Bold), maxLines = 1)
            }
        }
        return
    }

    val context = LocalContext.current
    val lightBg = palette.ink.luminance() < 0.5f
    val label = nowPlaying.displayText(includeArtist = maxWidthDp >= 158f)
    val estWidthDp = (label.length * 6.4f + 34f).coerceIn(64f, maxWidthDp.coerceAtLeast(64f))
    val pillBmp = remember(palette.accent, lightBg, palette.projectedGlass, estWidthDp.roundToInt()) {
        if (palette.projectedGlass) {
            GlassBackdrop.renderProjectedPill(
                accentArgb = palette.accent.toArgb(),
                lightSurface = lightBg,
                widthDp = estWidthDp,
                heightDp = SLOT_H.value,
            )
        } else {
            GlassBackdrop.renderFlatPill(
                accentArgb = palette.accent.toArgb(),
                lightSurface = lightBg,
                widthDp = estWidthDp,
                heightDp = SLOT_H.value,
            )
        }
    }
    // The projected pill carries its cast shadow in the bottom of the bitmap: lift the content off it.
    val shadowLift = if (palette.projectedGlass) 2.dp else 0.dp

    val tapIntent = NowPlayingListener.tapIntent(context, nowPlaying)
    if (altText == null) {
        Box(slot, contentAlignment = Alignment.CenterStart) {
            Row(
                modifier = GlanceModifier
                    .height(SLOT_H)
                    .background(ImageProvider(pillBmp), ContentScale.FillBounds)
                    .padding(start = 7.dp, end = 9.dp, bottom = shadowLift)
                    .clickable(actionStartActivity(tapIntent)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_music_note),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.accent)),
                    modifier = GlanceModifier.size(11.dp),
                )
                Spacer(GlanceModifier.width(4.dp))
                Text(label, style = style(11, palette.ink, FontWeight.Bold), maxLines = 1)
            }
        }
        return
    }

    val rv = RemoteViews(context.packageName, R.layout.view_now_playing_flipper)
    val tapPending = PendingIntent.getActivity(
        context,
        4401,
        tapIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val bubbleIds = intArrayOf(R.id.np_bubble_0, R.id.np_bubble_1, R.id.np_bubble_2)
    val bgIds = intArrayOf(R.id.np_bg_0, R.id.np_bg_1, R.id.np_bg_2)
    val iconIds = intArrayOf(R.id.np_icon_0, R.id.np_icon_1, R.id.np_icon_2)
    val textIds = intArrayOf(R.id.np_text_0, R.id.np_text_1, R.id.np_text_2)
    val accentInt = palette.accent.toArgb()
    val inkInt = palette.ink.toArgb()

    val contentIds = intArrayOf(R.id.np_content_0, R.id.np_content_1, R.id.np_content_2)
    val density = context.resources.displayMetrics.density
    fun px(dp: Float) = (dp * density).roundToInt()

    for (i in 0 until 3) {
        rv.setImageViewBitmap(bgIds[i], pillBmp)
        rv.setViewPadding(contentIds[i], px(7f), 0, px(9f), px(shadowLift.value))
        rv.setInt(iconIds[i], "setColorFilter", accentInt)
        rv.setTextViewText(textIds[i], label)
        rv.setTextColor(textIds[i], inkInt)
        rv.setOnClickPendingIntent(bubbleIds[i], tapPending)
    }
    rv.setTextViewText(R.id.np_alt_text, altText)
    rv.setTextColor(R.id.np_alt_text, accentInt)
    rv.setTextViewTextSize(R.id.np_alt_text, TypedValue.COMPLEX_UNIT_SP, altFontSize.toFloat())

    AndroidRemoteViews(remoteViews = rv, modifier = slot)
}
