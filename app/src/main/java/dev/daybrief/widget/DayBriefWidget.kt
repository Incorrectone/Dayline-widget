package dev.daybrief.widget

import android.app.PendingIntent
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
import dev.daybrief.data.Brief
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
import kotlin.math.roundToInt

private val ON_LEAF_DAY = Color(0xFF101418)

private fun style(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(color = ColorProvider(color), fontSize = size.sp, fontWeight = weight)

private val STAMP = longPreferencesKey("stamp")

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
private fun Content(snap: Snapshot, st: Settings) {
    val context = LocalContext.current
    val size = LocalSize.current
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val view = Brief.build(snap, st, now, zone)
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

    val mode = when {
        size.width >= 300.dp && size.height < 170.dp -> LayoutMode.WIDE_THIN
        size.width >= 300.dp && size.height < 270.dp -> LayoutMode.WIDE_MEDIUM
        size.width >= 300.dp -> LayoutMode.LARGE
        size.height >= 220.dp -> LayoutMode.TALL
        else -> LayoutMode.SMALL
    }

    val horizontal = when (mode) {
        LayoutMode.WIDE_THIN, LayoutMode.WIDE_MEDIUM, LayoutMode.LARGE -> 18.dp
        LayoutMode.TALL, LayoutMode.SMALL -> if (size.width < 190.dp) 12.dp else 14.dp
    }
    val vertical = when (mode) {
        LayoutMode.WIDE_THIN -> if (size.height < 140.dp) 8.dp else 12.dp
        LayoutMode.WIDE_MEDIUM -> if (size.height < 215.dp) 12.dp else 15.dp
        LayoutMode.LARGE -> if (size.height < 340.dp) 13.dp else 16.dp
        LayoutMode.TALL -> if (size.height < 270.dp) 12.dp else 14.dp
        LayoutMode.SMALL -> if (size.height < 130.dp) 10.dp else 13.dp
    }
    val innerW = (size.width - horizontal * 2).coerceAtLeast(80.dp)
    val contentH = (size.height - vertical * 2).coerceAtLeast(64.dp)

    Box(
        GlanceModifier.fillMaxSize().then(ground).cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>()),   // a tap anywhere else opens the app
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
            when (mode) {
                LayoutMode.WIDE_THIN -> WideThinLayout(snap, st, view, palette, now, zone, innerW, contentH, size.height < 140.dp)
                LayoutMode.WIDE_MEDIUM -> WideMediumLayout(snap, st, view, palette, now, zone, innerW)
                LayoutMode.LARGE -> LargeLayout(snap, st, view, palette, now, zone, innerW, size.height)
                LayoutMode.TALL -> TallLayout(snap, st, view, palette, now, zone, innerW)
                LayoutMode.SMALL -> SmallLayout(snap, st, view, palette, now, zone, innerW, size.height)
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
        DayColumn(snap, st, view, palette, now, zone, leftW, compact, GlanceModifier.width(leftW).fillMaxHeight())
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
) {
    val leftW = (innerW.value * 0.42f).coerceIn(138f, 200f).dp
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays

    Row(GlanceModifier.fillMaxSize()) {
        // Grouped into sub-columns so direct children stay well under Glance's 10-child Column limit.
        Column(GlanceModifier.width(leftW).fillMaxHeight()) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Leaf(today, palette, compactWidth = true)
                    Spacer(GlanceModifier.width(9.dp))
                    Column {
                        Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(14, palette.ink, FontWeight.Bold), maxLines = 1)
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
                if (hasAqiOrWind(w, st)) {
                    AqiWindRow(
                        w = w,
                        st = st,
                        palette = palette,
                        fontSize = 11,
                        compactWind = false,
                        modifier = GlanceModifier.padding(top = if (st.showWeather && w != null) 1.dp else 4.dp),
                    )
                }
                if (st.showWeather && w != null && st.placeName.isNotBlank()) {
                    Text(st.placeName, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 1.dp))
                }
            }
            val nowPlaying = activeNowPlaying(snap, st, now)
            if ((st.showDots && busy != null) || nowPlaying != null) {
                Column(GlanceModifier.padding(top = 5.dp)) {
                    BusyOrNowPlayingSlot(
                        nowPlaying = nowPlaying,
                        altText = if (st.showDots && busy != null) busyWords(busy.size) else null,
                        altFontSize = 13,
                        palette = palette,
                        maxWidthDp = leftW.value,
                        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 3.dp),
                    )
                    if (st.showDots && busy != null) {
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
            val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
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
            badgeIcons = true,
            narrowFlight = false,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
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
) {
    val leftW = (innerW.value * 0.44f).coerceIn(146f, 216f).dp
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays
    val useDedicatedNowPlayingCard = totalH >= 420.dp
    val cardNowPlaying = if (useDedicatedNowPlayingCard) activeNowPlaying(snap, st, now, includePaused = true) else null
    val pillNowPlaying = if (!useDedicatedNowPlayingCard) activeNowPlaying(snap, st, now, includePaused = false) else null
    val outlookOnRight = view.flight != null || cardNowPlaying != null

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
                    )
                }
                if (st.showWeather && w != null && st.placeName.isNotBlank()) {
                    Text(st.placeName, style = style(11, palette.soft), maxLines = 1, modifier = GlanceModifier.padding(top = 1.dp))
                }
            }
            if ((st.showDots && busy != null) || pillNowPlaying != null) {
                Column(GlanceModifier.padding(top = 10.dp)) {
                    BusyOrNowPlayingSlot(
                        nowPlaying = pillNowPlaying,
                        altText = if (st.showDots && busy != null) busyWords(busy.size) else null,
                        altFontSize = 13,
                        palette = palette,
                        maxWidthDp = leftW.value,
                        modifier = GlanceModifier.fillMaxWidth().padding(bottom = 4.dp),
                    )
                    if (st.showDots && busy != null) {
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
            val hasLeftCards = (!outlookOnRight && view.outlook != null) || view.flight != null || cardNowPlaying != null
            if (hasLeftCards) {
                LazyColumn(GlanceModifier.defaultWeight().fillMaxWidth().padding(top = 8.dp)) {
                    view.flight?.let { f ->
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
            includeFlight = false,              // displayed on the left side with top priority
            includeOutlook = outlookOnRight,    // moves to right column when flight or Now Playing uses left space
            badgeIcons = true,
            narrowFlight = false,
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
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
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays
    val veryNarrow = innerW < 165.dp

    Column(GlanceModifier.fillMaxSize()) {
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
                )
            }
            val nowPlaying = activeNowPlaying(snap, st, now)
            if ((st.showDots && busy != null) || nowPlaying != null) {
                BusyOrNowPlayingSlot(
                    nowPlaying = nowPlaying,
                    altText = if (st.showDots && busy != null) busyWords(busy.size) else null,
                    altFontSize = 13,
                    palette = palette,
                    maxWidthDp = innerW.value,
                    modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp, bottom = 3.dp),
                )
                if (st.showDots && busy != null) {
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
                        cols = if (innerW >= 150.dp) 15 else 10,
                        palette = palette,
                    )
                }
            }
            val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
            if (ut1 != null) {
                Text(
                    "UT1 − UTC: " + signed(ut1, 3) + " s",
                    style = style(10, palette.soft),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 3.dp),
                )
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        BriefColumn(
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
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val w = snap.weather
    val busy = view.busyDays
    val tiny = totalH < 140.dp
    val veryNarrow = innerW < 165.dp

    if (tiny) {
        // 2x1 / 3x1 compact pill: leaf + temp/day on top, scrollable flight strip + headline + events below.
        val context = LocalContext.current
        val projectedEventIconBmp = if (palette.projectedGlass) {
            remember(palette.soft) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_event, palette.soft.toArgb(), 36) }
        } else null

        Column(GlanceModifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(DateTimeFormatter.ofPattern("EEE", locale).format(today), style = style(12, palette.soft, FontWeight.Medium), maxLines = 1)
                        if (st.showAqi && w?.aqi != null) {
                            val lightBg = palette.ink.luminance() < 0.5f
                            Spacer(GlanceModifier.width(5.dp))
                            Text(
                                "AQI ${w.aqi}",
                                style = style(10, aqiColor(w.aqi, lightBg), FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            val flight = view.flight
            LazyColumn(GlanceModifier.defaultWeight().fillMaxWidth()) {
                if (flight != null) {
                    item(itemId = -3L) {
                        Box(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp)) {
                            CompactFlightStrip(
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
                    EventRow(r, st.tapRows, palette, badgeIcon = false, projectedTileBmp = null, projectedEventIconBmp = projectedEventIconBmp)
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
        )
        val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
        val showEnv = hasAqiOrWind(w, st)
        if (ut1 != null || showEnv || (st.showDots && busy != null)) {
            Spacer(GlanceModifier.height(4.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (ut1 != null) {
                    Text("UT1 − UTC: " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
                } else if (st.showDots && busy != null) {
                    Text(busyWords(busy.size), style = style(13, palette.accent, FontWeight.Bold), maxLines = 1)
                }
                if (showEnv) {
                    if (ut1 != null || (st.showDots && busy != null)) Spacer(GlanceModifier.defaultWeight())
                    AqiWindRow(w, st, palette, fontSize = 10, compactWind = true)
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
    modifier: GlanceModifier,
) {
    Column(modifier) {
        DayHead(snap, st, view, palette, now, zone, width, compact)
        val busy = view.busyDays
        val nowPlaying = activeNowPlaying(snap, st, now)
        val altLine = if (st.showDots && busy != null) {
            busyWords(busy.size)
        } else {
            val w = snap.weather
            when {
                st.showWeather && w != null && w.hiC != null && w.loC != null ->
                    skyWord(w.code) + " · " + hiLo(w.hiC, w.loC, st.tempUnit)
                st.showWeather && w != null -> skyWord(w.code)
                st.showWeather && st.placeName.isNotBlank() -> st.placeName
                else -> null
            }
        }
        val altSize = if (st.showDots && busy != null) 13 else 12
        if (altLine != null || nowPlaying != null) {
            Spacer(GlanceModifier.height(if (compact) 2.dp else 5.dp))
            BusyOrNowPlayingSlot(
                nowPlaying = nowPlaying,
                altText = altLine,
                altFontSize = altSize,
                palette = palette,
                maxWidthDp = width.value,
                modifier = if (compact && nowPlaying != null) {
                    GlanceModifier.fillMaxWidth().height(20.dp)
                } else {
                    GlanceModifier.fillMaxWidth()
                },
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        val ut1 = if (st.showUt1) Ut1Source.at(snap.ut1, now) else null
        val showEnv = hasAqiOrWind(snap.weather, st)
        if (ut1 != null || showEnv) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (ut1 != null) {
                    Text("UT1 − UTC: " + signed(ut1, 3) + " s", style = style(10, palette.soft), maxLines = 1)
                }
                if (showEnv) {
                    if (ut1 != null) Spacer(GlanceModifier.defaultWeight())
                    AqiWindRow(
                        w = snap.weather,
                        st = st,
                        palette = palette,
                        fontSize = if (ut1 != null) 9 else 10,
                        compactWind = ut1 != null,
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
) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val locale = Locale.getDefault()
    val busy = view.busyDays
    val showDots = st.showDots && busy != null
    val w = snap.weather

    Row(verticalAlignment = Alignment.CenterVertically) {
        Leaf(today, palette)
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
                Text(DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(today), style = style(11, palette.soft), maxLines = 1)
            }
        }
    }
}

@Composable
private fun Leaf(day: LocalDate, palette: WidgetPalette, compactWidth: Boolean = false) {
    val locale = Locale.getDefault()
    val w = if (compactWidth) 40.dp else 46.dp
    Column(
        GlanceModifier.width(w).cornerRadius(10.dp).background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(GlanceModifier.fillMaxWidth().background(palette.leafHeader), contentAlignment = Alignment.Center) {
            Text(
                DateTimeFormatter.ofPattern("MMM", locale).format(day),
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
) {
    val context = LocalContext.current
    val rows = 30 / cols
    val chunksPerRow = cols / 5
    val projected = palette.projectedGlass
    val gap = when {
        projected && room < 108.dp -> 0.8.dp
        projected -> if (cols == 10) 1.5.dp else 1.2.dp
        room < 108.dp -> 1.5.dp
        cols == 10 -> 2.5.dp
        else -> 2.dp
    }
    val rowGap = if (projected) (if (cols == 10) 2.5.dp else 2.dp) else (if (cols == 10) 3.5.dp else 3.dp)
    val iconExtra = 1.8f
    fun hasIcon(idx: Int) =
        (idx in flights && flightStyle == FlightMarkerStyle.PLANE) ||
            (idx in birthdays && birthdayStyle == BirthdayStyle.CAKE)
    val maxIconsInRow = (0 until rows).maxOf { r -> (0 until cols).count { c -> hasIcon(r * cols + c) } }
    val maxDot = (if (cols == 10) 6.8f else 6.2f) + (if (projected) 1.5f else 0f)
    val dot = ((room.value - (cols - 1) * gap.value - maxIconsInRow * iconExtra - 4f) / cols.toFloat())
        .coerceIn(if (projected) 5.0f else 4f, maxDot).dp
    val iconSize = (dot.value + iconExtra).coerceAtMost(maxDot + 1.8f).dp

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
                            var m: GlanceModifier = GlanceModifier
                            if (tappable) {
                                val ms = today.plusDays(i.toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
                                m = m.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/$ms"))))
                            }
                            when {
                                isFlight && flightStyle == FlightMarkerStyle.PLANE -> {
                                    if (planeBmp != null) {
                                        Image(ImageProvider(planeBmp), contentDescription = null, modifier = m.size(iconSize))
                                    } else {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_dot_plane),
                                            contentDescription = null,
                                            colorFilter = ColorFilter.tint(ColorProvider(palette.flight)),
                                            modifier = m.size(iconSize),
                                        )
                                    }
                                }
                                isBirthday && birthdayStyle == BirthdayStyle.CAKE -> {
                                    if (cakeBmp != null) {
                                        Image(ImageProvider(cakeBmp), contentDescription = null, modifier = m.size(iconSize))
                                    } else {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_dot_cake),
                                            contentDescription = null,
                                            colorFilter = ColorFilter.tint(ColorProvider(palette.birthday)),
                                            modifier = m.size(iconSize),
                                        )
                                    }
                                }
                                i == 0 -> {
                                    if (todayBmp != null) {
                                        Image(ImageProvider(todayBmp), contentDescription = null, modifier = m.size(dot))
                                    } else {
                                        Image(
                                            provider = ImageProvider(R.drawable.ic_dot_today),
                                            contentDescription = null,
                                            colorFilter = ColorFilter.tint(ColorProvider(todayRingColor)),
                                            modifier = m.size(dot),
                                        )
                                    }
                                }
                                isFlight -> {
                                    if (flightDotBmp != null) {
                                        Image(ImageProvider(flightDotBmp), contentDescription = null, modifier = m.size(dot))
                                    } else {
                                        Box(modifier = m.size(dot).cornerRadius(dot / 2).background(palette.flight)) {}
                                    }
                                }
                                isBirthday -> {
                                    if (bdayDotBmp != null) {
                                        Image(ImageProvider(bdayDotBmp), contentDescription = null, modifier = m.size(dot))
                                    } else {
                                        Box(modifier = m.size(dot).cornerRadius(dot / 2).background(palette.birthday)) {}
                                    }
                                }
                                else -> {
                                    val dotBmp = if (i in busy) busyDotBmp else quietDotBmp
                                    if (dotBmp != null) {
                                        Image(ImageProvider(dotBmp), contentDescription = null, modifier = m.size(dot))
                                    } else {
                                        Box(modifier = m.size(dot).cornerRadius(dot / 2).background(if (i in busy) palette.busyDot else palette.dim)) {}
                                    }
                                }
                            }
                            if (c < 4) Spacer(GlanceModifier.width(gap))
                        }
                    }
                    if (chunk < chunksPerRow - 1) Spacer(GlanceModifier.width(gap))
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
    centerFlight: Boolean = false,
    showScrollHint: Boolean = false,
) {
    val context = LocalContext.current
    val lightBg = palette.ink.luminance() < 0.5f
    val projectedTileBmp = if (palette.projectedGlass && badgeIcons) {
        remember(lightBg) { GlassBackdrop.renderProjectedTile(lightBg) }
    } else null
    val projectedEventIconBmp = if (palette.projectedGlass) {
        remember(palette.soft) { GlassBackdrop.renderProjectedIcon(context, R.drawable.ic_event, palette.soft.toArgb(), 36) }
    } else null
    val moreLabel = when {
        view.rows.size > 1 -> "${view.rows.size} upcoming"
        view.rows.size == 1 -> "1 upcoming"
        includeOutlook && view.outlook != null -> "More below"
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
                                narrow = narrowFlight,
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
                                narrow = narrowFlight,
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
            EventRow(r, st.tapRows, palette, badgeIcons, projectedTileBmp, projectedEventIconBmp)
        }
    }
}

@Composable
private fun EventRow(
    r: BriefRow,
    tappable: Boolean,
    palette: WidgetPalette,
    badgeIcon: Boolean,
    projectedTileBmp: Bitmap?,
    projectedEventIconBmp: Bitmap?,
) {
    var m = GlanceModifier.fillMaxWidth().padding(vertical = if (badgeIcon) 4.dp else 3.dp)
    if (tappable) m = m.clickable(actionStartActivity(eventIntent(r.event)))
    Row(m, verticalAlignment = Alignment.CenterVertically) {
        if (badgeIcon) {
            if (projectedTileBmp != null) {
                Box(
                    GlanceModifier.size(33.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(projectedTileBmp),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = GlanceModifier.fillMaxSize(),
                    )
                    if (projectedEventIconBmp != null) {
                        Image(
                            provider = ImageProvider(projectedEventIconBmp),
                            contentDescription = null,
                            modifier = GlanceModifier.padding(bottom = 2.dp).size(17.dp),
                        )
                    } else {
                        Image(
                            provider = ImageProvider(R.drawable.ic_event),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                            modifier = GlanceModifier.padding(bottom = 2.dp).size(15.dp),
                        )
                    }
                }
                Spacer(GlanceModifier.width(8.dp))
            } else {
                val badgeBg = palette.ink.copy(alpha = 0.10f)
                Box(
                    GlanceModifier.size(28.dp).cornerRadius(8.dp).background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_event),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                        modifier = GlanceModifier.size(15.dp),
                    )
                }
                Spacer(GlanceModifier.width(10.dp))
            }
        } else {
            if (projectedEventIconBmp != null) {
                Image(
                    provider = ImageProvider(projectedEventIconBmp),
                    contentDescription = null,
                    modifier = GlanceModifier.size(16.dp),
                )
            } else {
                Image(
                    provider = ImageProvider(R.drawable.ic_event),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                    modifier = GlanceModifier.size(14.dp),
                )
            }
            Spacer(GlanceModifier.width(7.dp))
        }
        Column(GlanceModifier.defaultWeight()) {
            Text(r.title, style = style(12, palette.ink), maxLines = 2)
            Text(r.meta, style = style(11, palette.soft), maxLines = 1)
        }
    }
}

private data class FlightDisplay(
    val accent: Color,
    val badgeLabel: String,
    val statusLine: String,
)

private fun buildFlightDisplay(e: Event, live: LiveFlightStatus?, palette: WidgetPalette): FlightDisplay {
    val now = System.currentTimeMillis()
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault())
    val mins = ((e.begin - now) / 60_000L).toInt()
    val delay = live?.delayMinutes?.takeIf { it > 0 }
    val lightBg = palette.ink.luminance() < 0.5f

    val (accent, badgeLabel) = when (live?.status) {
        "cancelled" -> (if (lightBg) Color(0xFFB3261E) else Color(0xFFFF8A80)) to "CANCELLED"
        "landed" -> (if (lightBg) Color(0xFF0B6B4F) else Color(0xFFA9F0D0)) to "LANDED"
        "en-route", "active" -> if (delay != null) {
            (if (lightBg) Color(0xFFA85400) else Color(0xFFFFB74D)) to "+${delay}m LATE"
        } else {
            (if (lightBg) Color(0xFF155A9C) else Color(0xFF8EC5FC)) to "IN AIR"
        }
        "scheduled" -> if (delay != null) {
            (if (lightBg) Color(0xFFA85400) else Color(0xFFFFB74D)) to "+${delay}m LATE"
        } else {
            (if (lightBg) Color(0xFF0B6B4F) else Color(0xFF6EE7B7)) to "ON TIME"
        }
        else -> (if (lightBg) Color(0xFF8A5A00) else Color(0xFFFFD66B)) to (if (mins > 0) "SOON" else "IN AIR")
    }

    val gateInfo = buildList {
        live?.depTerminal?.let { add("T$it") }
        live?.depGate?.let { add("Gate $it") }
    }.joinToString(" ")
    val route = if (live?.depIata != null && live.arrIata != null) "${live.depIata} → ${live.arrIata}" else null

    val statusLine = when (live?.status) {
        "cancelled" -> listOfNotNull(route, "Check airline for rebooking").joinToString(" · ")
        "landed" -> listOfNotNull(route, live.arrEstTime?.let { "Arrived $it" } ?: "Arrived").joinToString(" · ")
        "en-route", "active" -> listOfNotNull(
            route,
            live.arrEstTime?.let { "Est. arr $it" } ?: ("Lands " + time.format(Instant.ofEpochMilli(e.end))),
        ).joinToString(" · ")
        "scheduled" -> listOfNotNull(
            live.depEstTime?.let { (if (delay != null) "Est. dep " else "Departs ") + it }
                ?: ("Departs " + time.format(Instant.ofEpochMilli(e.begin))),
            gateInfo.takeIf { it.isNotBlank() } ?: if (mins > 0) {
                "in " + if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
            } else null,
        ).joinToString(" · ")
        else -> if (mins > 0) {
            "Departs " + time.format(Instant.ofEpochMilli(e.begin)) + " · in " +
                if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
        } else {
            "Lands " + time.format(Instant.ofEpochMilli(e.end))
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
    val titleLabel = e.flightNumber ?: "Flight"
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
        Spacer(GlanceModifier.height(if (compactLines) 2.dp else 4.dp))
        Text(e.title, style = style(if (narrow) 12 else 13, palette.ink, FontWeight.Bold), maxLines = if (compactLines) 1 else 2)
        Spacer(GlanceModifier.height(1.dp))
        Text(display.statusLine, style = style(11, palette.soft), maxLines = if (compactLines) 1 else 2)
    }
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
    val label = (e.flightNumber ?: "Flight") + " · " + display.badgeLabel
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

private fun eventIntent(e: Event) =
    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end)

private fun busyWords(n: Int) = if (n == 1) "1 busy day ahead" else "$n busy days ahead"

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

private fun skyWord(c: Int) = when {
    c == 0 -> "Clear"; c == 1 -> "Mostly clear"; c == 2 -> "Partly cloudy"; c == 3 -> "Overcast"
    c <= 48 -> "Fog"; c <= 57 -> "Drizzle"; c <= 67 -> "Rain"; c <= 77 -> "Snow"; c <= 82 -> "Showers"; c <= 86 -> "Snow showers"
    else -> "Thunderstorm"
}

private fun skyIcon(w: Weather): Int = when {
    w.code == 0 -> if (w.isDay) R.drawable.ic_sky_clear else R.drawable.ic_sky_night
    w.code <= 2 -> if (w.isDay) R.drawable.ic_sky_partly else R.drawable.ic_sky_partly_night
    w.code == 3 -> R.drawable.ic_sky_cloud
    w.code <= 48 -> R.drawable.ic_sky_fog
    w.code in 71..77 || w.code == 85 || w.code == 86 -> R.drawable.ic_sky_snow
    w.code >= 95 -> R.drawable.ic_sky_storm
    else -> R.drawable.ic_sky_rain
}

private fun hasAqiOrWind(w: Weather?, st: Settings): Boolean =
    (st.showAqi && w?.aqi != null) || (st.showWind && w?.windKmh != null)

@Composable
private fun AqiWindRow(
    w: Weather?,
    st: Settings,
    palette: WidgetPalette,
    fontSize: Int,
    compactWind: Boolean,
    modifier: GlanceModifier = GlanceModifier,
) {
    val aqi = if (st.showAqi) w?.aqi else null
    val wind = if (st.showWind && w?.windKmh != null) windText(w, st.tempUnit, compact = compactWind) else null
    if (aqi == null && wind == null) return
    val lightBg = palette.ink.luminance() < 0.5f

    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (aqi != null) {
            Text(
                "AQI $aqi",
                style = style(fontSize, aqiColor(aqi, lightBg), FontWeight.Bold),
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

private fun windCompass(deg: Int): String {
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val normalized = ((deg % 360) + 360) % 360
    return dirs[((normalized + 22.5) / 45.0).toInt() % 8]
}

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
) {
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
            .padding(start = 11.dp, end = 11.dp, top = 8.dp, bottom = 11.dp)
    } else {
        modifier
            .cornerRadius(14.dp)
            .background(accent.copy(alpha = if (lightBg) 0.14f else 0.15f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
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
                    modifier = GlanceModifier.size(13.dp),
                )
                Spacer(GlanceModifier.width(4.dp))
                Text(
                    if (track.isPlaying) "NOW PLAYING" else "PAUSED",
                    style = style(9, accent, FontWeight.Bold),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.height(3.dp))
            Text(track.title, style = style(12, palette.ink, FontWeight.Bold), maxLines = 1)
            if (!track.artist.isNullOrBlank()) {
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
                        contentDescription = if (track.isPlaying) "Pause" else "Play",
                        colorFilter = ColorFilter.tint(ColorProvider(palette.ink)),
                        modifier = GlanceModifier.size(13.dp),
                    )
                    Spacer(GlanceModifier.width(3.dp))
                    Text(
                        if (track.isPlaying) "Pause" else "Play",
                        style = style(10, palette.ink, FontWeight.Bold),
                        maxLines = 1,
                    )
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
                        contentDescription = "Stop",
                        colorFilter = ColorFilter.tint(ColorProvider(palette.soft)),
                        modifier = GlanceModifier.size(12.dp),
                    )
                    Spacer(GlanceModifier.width(3.dp))
                    Text("Stop", style = style(10, palette.soft, FontWeight.Bold), maxLines = 1)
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
    if (nowPlaying == null) {
        if (altText != null) {
            Text(altText, style = style(altFontSize, palette.accent, FontWeight.Bold), maxLines = 1, modifier = modifier)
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
                heightDp = 20f,
            )
        } else {
            GlassBackdrop.renderFlatPill(
                accentArgb = palette.accent.toArgb(),
                lightSurface = lightBg,
                widthDp = estWidthDp,
                heightDp = 19f,
            )
        }
    }

    val tapIntent = NowPlayingListener.tapIntent(context, nowPlaying)
    if (altText == null) {
        Row(
            modifier = modifier
                .background(ImageProvider(pillBmp), ContentScale.FillBounds)
                .padding(
                    start = 8.dp,
                    end = 9.dp,
                    top = 3.dp,
                    bottom = if (palette.projectedGlass) 5.dp else 3.dp,
                )
                .clickable(actionStartActivity(tapIntent)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_music_note),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(palette.accent)),
                modifier = GlanceModifier.size(12.dp),
            )
            Spacer(GlanceModifier.width(4.dp))
            Text(label, style = style(11, palette.ink, FontWeight.Bold), maxLines = 1)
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

    for (i in 0 until 3) {
        rv.setImageViewBitmap(bgIds[i], pillBmp)
        rv.setInt(iconIds[i], "setColorFilter", accentInt)
        rv.setTextViewText(textIds[i], label)
        rv.setTextColor(textIds[i], inkInt)
        rv.setOnClickPendingIntent(bubbleIds[i], tapPending)
    }
    rv.setTextViewText(R.id.np_alt_text, altText)
    rv.setTextColor(R.id.np_alt_text, accentInt)
    rv.setTextViewTextSize(R.id.np_alt_text, TypedValue.COMPLEX_UNIT_SP, altFontSize.toFloat())

    AndroidRemoteViews(remoteViews = rv, modifier = modifier)
}
